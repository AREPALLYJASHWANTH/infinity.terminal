package com.example.terminal

import android.content.Context
import android.os.Build
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

data class TerminalSessionUiState(
    val sessionId: String,
    val distro: DistroId,
    val title: String,
    val isRunning: Boolean,
    val prootActive: Boolean,
    val runtimeModeLabel: String,
    val columns: Int,
    val rows: Int,
    val lines: List<TerminalLine>,
    val commandHistory: List<String>,
)

class PtySessionController(
    val sessionId: String,
    val distro: DistroId,
    val title: String,
    private val context: Context,
    private val storage: StorageLayoutManager,
    maxScrollback: Int,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val buffer = AnsiTerminalBuffer(maxScrollback)
    private val history = mutableListOf<String>()

    private var process: Process? = null
    private var stdinWriter: OutputStreamWriter? = null
    private var readerJob: Job? = null
    private var stderrJob: Job? = null
    private var waitJob: Job? = null

    private var columns = 80
    private var rows = 24
    private var prootActive = false
    private var runtimeModeLabel = "Initializing..."

    private val _bellEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val bellEvents: SharedFlow<Unit> = _bellEvents.asSharedFlow()

    private val _state = MutableStateFlow(
        TerminalSessionUiState(
            sessionId = sessionId,
            distro = distro,
            title = title,
            isRunning = false,
            prootActive = false,
            runtimeModeLabel = runtimeModeLabel,
            columns = columns,
            rows = rows,
            lines = emptyList(),
            commandHistory = emptyList(),
        ),
    )
    val state: StateFlow<TerminalSessionUiState> = _state.asStateFlow()

    fun start() {
        if (process != null) return

        val rootDir = storage.distroRootDir(distro)
        val homeDir = File(rootDir, "root").apply { mkdirs() }
        val tmpDir = File(rootDir, "tmp").apply { mkdirs() }

        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        val prootBinary = File(nativeLibDir, "libproot.so")
        val distroBash = listOf(
            File(rootDir, "bin/bash"),
            File(rootDir, "usr/bin/bash"),
            File(rootDir, "bin/sh"),
        ).firstOrNull { it.exists() }

        val supportsArm64 = Build.SUPPORTED_ABIS.any { it.contains("arm64", ignoreCase = true) }
        val useProot = prootBinary.exists() && prootBinary.canExecute() && supportsArm64 && distroBash != null

        val cmd = if (useProot) {
            prootActive = true
            runtimeModeLabel = "PRoot ARM64 • Bash"
            listOf(
                prootBinary.absolutePath,
                "-0",
                "-r", rootDir.absolutePath,
                "-w", "/root",
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "-b", "${tmpDir.absolutePath}:/tmp",
                "/bin/bash",
                "--login",
                "-i",
            )
        } else {
            prootActive = false
            val hostShell = listOf("/system/bin/sh", "/bin/sh", "sh")
                .firstOrNull { File(it).exists() || it == "sh" } ?: "/system/bin/sh"
            runtimeModeLabel = if (!supportsArm64) {
                "OS Shell (${Build.SUPPORTED_ABIS.firstOrNull() ?: "host"})"
            } else {
                "OS Shell Bridge (RootFS Mounted)"
            }
            listOf(hostShell)
        }

        try {
            val pb = ProcessBuilder(cmd)
            pb.directory(homeDir)
            pb.redirectErrorStream(false)
            val env = pb.environment()
            env["TERM"] = "xterm-256color"
            env["COLORTERM"] = "truecolor"
            env["LANG"] = "C.UTF-8"
            env["COLUMNS"] = columns.toString()
            env["LINES"] = rows.toString()
            env["DISTRO_ID"] = distro.id
            env["DISTRO_NAME"] = distro.displayName
            env["ROOTFS"] = rootDir.absolutePath
            if (useProot) {
                env["HOME"] = "/root"
                env["TMPDIR"] = "/tmp"
                env["PROOT_TMP_DIR"] = tmpDir.absolutePath
                env["PROOT_NO_SECCOMP"] = "1"
            } else {
                env["HOME"] = homeDir.absolutePath
                env["TMPDIR"] = tmpDir.absolutePath
                env["PATH"] = listOf(
                    File(rootDir, "usr/local/bin").absolutePath,
                    File(rootDir, "usr/bin").absolutePath,
                    File(rootDir, "bin").absolutePath,
                    env["PATH"] ?: "/system/bin:/system/xbin",
                ).joinToString(":")
                val promptAnsi = if (distro == DistroId.UBUNTU) "\\033[1;38;5;208m" else "\\033[1;38;5;39m"
                env["PS1"] = "${promptAnsi}root@${distro.hostname}\\033[0m:\\033[1;35m\$PWD\\033[0m# "
            }

            val proc = pb.start()
            process = proc
            stdinWriter = OutputStreamWriter(proc.outputStream, StandardCharsets.UTF_8)

            val accent = if (distro == DistroId.UBUNTU) "\u001B[38;5;208m" else "\u001B[38;5;39m"
            buffer.appendText(
                "${accent}Infinity Terminal\u001B[0m — ${distro.displayName} ${distro.version} (${distro.architecture})\n" +
                    "\u001B[90mRuntime: $runtimeModeLabel | RootFS: ${rootDir.absolutePath}\u001B[0m\n",
            )
            if (!useProot) {
                // Initialize interactive shell prompt & aliases inside the rootfs directory
                sendRaw("cd \"${homeDir.absolutePath}\" && export PS1=\"root@${distro.hostname}:\\\$PWD# \"\n")
            }
            emitSnapshot(running = true)

            readerJob = scope.launch {
                val buf = ByteArray(4096)
                val stream = proc.inputStream
                while (true) {
                    val read = stream.read(buf)
                    if (read == -1) break
                    val text = String(buf, 0, read, StandardCharsets.UTF_8)
                    if (text.contains('\u0007')) {
                        _bellEvents.tryEmit(Unit)
                    }
                    buffer.appendText(text)
                    emitSnapshot(running = true)
                }
            }

            stderrJob = scope.launch {
                val buf = ByteArray(4096)
                val stream = proc.errorStream
                while (true) {
                    val read = stream.read(buf)
                    if (read == -1) break
                    val text = String(buf, 0, read, StandardCharsets.UTF_8)
                    buffer.appendText(text)
                    emitSnapshot(running = true)
                }
            }

            waitJob = scope.launch {
                val exitCode = proc.waitFor()
                buffer.appendText("\n\u001B[33m[Process exited with code $exitCode]\u001B[0m\n")
                process = null
                stdinWriter = null
                emitSnapshot(running = false)
            }
        } catch (e: Exception) {
            buffer.appendText("\u001B[31mFailed to start shell: ${e.message}\u001B[0m\n")
            emitSnapshot(running = false)
        }
    }

    fun executeCommand(command: String) {
        val trimmed = command.trimEnd('\r', '\n')
        if (trimmed.isNotBlank()) {
            history.remove(trimmed)
            history.add(0, trimmed)
            if (history.size > 200) history.removeAt(history.lastIndex)
        }
        val promptPrefix = if (distro == DistroId.UBUNTU) "\u001B[38;5;208m" else "\u001B[38;5;39m"
        buffer.appendText("${promptPrefix}root@${distro.hostname}\u001B[0m# $trimmed\n")
        emitSnapshot(running = process != null)
        sendRaw("$trimmed\n")
    }

    fun sendRaw(sequence: String) {
        scope.launch {
            try {
                stdinWriter?.apply {
                    write(sequence)
                    flush()
                }
            } catch (e: Exception) {
                buffer.appendText("\n\u001B[31mWrite error: ${e.message}\u001B[0m\n")
                emitSnapshot(running = process != null)
            }
        }
    }

    fun sendInterrupt() {
        sendRaw("\u0003")
    }

    fun resize(cols: Int, rows: Int) {
        if (cols <= 0 || rows <= 0) return
        if (this.columns == cols && this.rows == rows) return
        this.columns = cols
        this.rows = rows
        emitSnapshot(running = process != null)
    }

    fun setMaxScrollback(lines: Int) {
        buffer.setMaxScrollback(lines)
        emitSnapshot(running = process != null)
    }

    fun clearScreen() {
        buffer.clear()
        emitSnapshot(running = process != null)
    }

    fun getPlainText(): String = buffer.snapshotPlainText()

    fun stop() {
        try {
            stdinWriter?.close()
        } catch (_: Exception) {
        }
        process?.destroy()
        process = null
        readerJob?.cancel()
        stderrJob?.cancel()
        waitJob?.cancel()
        emitSnapshot(running = false)
    }

    private fun emitSnapshot(running: Boolean) {
        _state.value = TerminalSessionUiState(
            sessionId = sessionId,
            distro = distro,
            title = title,
            isRunning = running,
            prootActive = prootActive,
            runtimeModeLabel = runtimeModeLabel,
            columns = columns,
            rows = rows,
            lines = buffer.snapshotLines(),
            commandHistory = history.toList(),
        )
    }
}
