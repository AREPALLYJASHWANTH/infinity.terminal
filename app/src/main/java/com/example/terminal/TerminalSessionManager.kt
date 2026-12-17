package com.example.terminal

import android.content.Context
import com.example.data.local.db.DistroEnvironmentDao
import com.example.data.local.db.TerminalSessionDao
import com.example.data.local.db.TerminalSessionEntity
import com.example.data.storage.StorageLayoutManager
import com.example.domain.model.DistroId
import com.example.service.LinuxRuntimeService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class TerminalSessionManager(
    private val context: Context,
    private val storage: StorageLayoutManager,
    private val environmentDao: DistroEnvironmentDao,
    private val sessionDao: TerminalSessionDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val controllers = ConcurrentHashMap<String, PtySessionController>()

    private val _sessions = MutableStateFlow<List<PtySessionController>>(emptyList())
    val sessions: StateFlow<List<PtySessionController>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    fun openOrCreateSession(
        distro: DistroId,
        maxScrollback: Int = 2000,
        forceNew: Boolean = false,
    ): String {
        if (!forceNew) {
            val existing = _sessions.value.firstOrNull { it.distro == distro }
            if (existing != null) {
                _activeSessionId.value = existing.sessionId
                if (!existing.state.value.isRunning) {
                    existing.start()
                }
                return existing.sessionId
            }
        }

        val countForDistro = _sessions.value.count { it.distro == distro } + 1
        val sessionId = UUID.randomUUID().toString()
        val title = "${distro.displayName} #$countForDistro"
        val controller = PtySessionController(
            sessionId = sessionId,
            distro = distro,
            title = title,
            context = context,
            storage = storage,
            maxScrollback = maxScrollback,
        )
        controllers[sessionId] = controller
        _sessions.update { it + controller }
        _activeSessionId.value = sessionId
        controller.start()

        scope.launch {
            environmentDao.markLaunched(distro.id, System.currentTimeMillis())
            sessionDao.upsert(
                TerminalSessionEntity(
                    sessionId = sessionId,
                    distroId = distro.id,
                    title = title,
                    createdAtEpochMs = System.currentTimeMillis(),
                    isActive = true,
                ),
            )
            LinuxRuntimeService.startOrUpdate(
                context,
                "Infinity Terminal Active",
                "${_sessions.value.size} active Linux session(s)",
            )
        }
        return sessionId
    }

    fun selectSession(sessionId: String) {
        if (controllers.containsKey(sessionId)) {
            _activeSessionId.value = sessionId
        }
    }

    fun closeSession(sessionId: String) {
        val controller = controllers.remove(sessionId) ?: return
        controller.stop()
        _sessions.update { list -> list.filterNot { it.sessionId == sessionId } }
        if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = _sessions.value.firstOrNull()?.sessionId
        }
        scope.launch {
            sessionDao.deleteById(sessionId)
            val stillRunningForDistro = _sessions.value.any { it.distro == controller.distro }
            if (!stillRunningForDistro) {
                environmentDao.setRunning(controller.distro.id, false)
            }
            if (_sessions.value.isEmpty()) {
                LinuxRuntimeService.stop(context)
            }
        }
    }

    fun stopAllForDistro(distro: DistroId) {
        val matching = _sessions.value.filter { it.distro == distro }.map { it.sessionId }
        matching.forEach { closeSession(it) }
    }

    fun updateScrollbackForAll(lines: Int) {
        controllers.values.forEach { it.setMaxScrollback(lines) }
    }

    fun controllerFor(sessionId: String?): PtySessionController? =
        sessionId?.let { controllers[it] }
}
