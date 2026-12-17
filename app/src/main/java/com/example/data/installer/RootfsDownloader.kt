package com.example.data.installer

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class DownloadPausedException : CancellationException("Download paused")

class RootfsDownloader(private val client: OkHttpClient) {

    suspend fun downloadWithResume(
        url: String,
        partFile: File,
        destFile: File,
        isPauseRequested: () -> Boolean,
        onProgress: (bytesDownloaded: Long, totalBytes: Long, speedBps: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        partFile.parentFile?.mkdirs()
        destFile.parentFile?.mkdirs()

        if (destFile.exists() && destFile.length() > 0L) {
            onProgress(destFile.length(), destFile.length(), 0L)
            return@withContext destFile
        }

        val maxAttempts = 3
        var lastError: Exception? = null

        for (attempt in 1..maxAttempts) {
            try {
                executeDownloadAttempt(
                    url = url,
                    partFile = partFile,
                    destFile = destFile,
                    isPauseRequested = isPauseRequested,
                    onProgress = onProgress,
                )
                return@withContext destFile
            } catch (e: DownloadPausedException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt < maxAttempts) {
                    delay(1500L * attempt)
                }
            }
        }

        throw IOException("Download failed after $maxAttempts attempts: ${lastError?.message}", lastError)
    }

    private fun executeDownloadAttempt(
        url: String,
        partFile: File,
        destFile: File,
        isPauseRequested: () -> Boolean,
        onProgress: (bytesDownloaded: Long, totalBytes: Long, speedBps: Long) -> Unit,
    ) {
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val requestBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "InfinityTerminal/1.0 (Android ARM64)")

        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            val supportsRange = response.code == 206
            if (!response.isSuccessful && response.code != 206) {
                if (response.code == 416 && existingBytes > 0L) {
                    // Range not satisfiable; clear part file and retry cleanly
                    partFile.delete()
                }
                throw IOException("HTTP ${response.code} downloading rootfs")
            }

            val body = response.body ?: throw IOException("Empty response body")
            val append = supportsRange && existingBytes > 0L
            if (!append && existingBytes > 0L) {
                partFile.delete()
            }

            val startingOffset = if (append) existingBytes else 0L
            val contentLength = body.contentLength()
            val totalBytes = if (contentLength > 0L) startingOffset + contentLength else -1L

            var downloaded = startingOffset
            val buffer = ByteArray(64 * 1024)
            var lastTickMs = System.currentTimeMillis()
            var bytesSinceTick = 0L

            body.byteStream().use { input ->
                FileOutputStream(partFile, append).use { output ->
                    while (true) {
                        if (isPauseRequested()) {
                            output.flush()
                            throw DownloadPausedException()
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        bytesSinceTick += read

                        val now = System.currentTimeMillis()
                        val elapsed = now - lastTickMs
                        if (elapsed >= 250L) {
                            val speed = (bytesSinceTick * 1000L) / elapsed.coerceAtLeast(1L)
                            onProgress(downloaded, totalBytes, speed)
                            lastTickMs = now
                            bytesSinceTick = 0L
                        }
                    }
                    output.flush()
                }
            }

            onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded, 0L)
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
        }
    }
}
