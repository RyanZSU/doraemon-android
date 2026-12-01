package com.doraemon.toolbox.data.pomodoro

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class PomodoroCompletionSource { ALARM, TICKER, RECONCILE }

data class PomodoroUiState(
    val loading: Boolean = true,
    val dashboard: PomodoroDashboard? = null,
    val remainingMillis: Long = 0L,
    val busy: Boolean = false,
    val error: String? = null,
    val syncStatus: PomodoroSyncStatus = PomodoroSyncStatus.Idle,
    val notice: String? = null,
)

/**
 * App-scoped timer engine. The UI only observes [state]; alarms and the
 * foreground ticker both funnel through [completePhase] so a phase is recorded
 * at most once, keyed by [ActiveTimer.sessionId].
 */
class PomodoroController(
    private val gateway: PomodoroGateway,
    private val scheduler: PomodoroScheduler,
    private val notifier: PomodoroNotifier,
    private val now: () -> Long = System::currentTimeMillis,
    private val sessionIdFactory: () -> String = {
        "ps_" + UUID.randomUUID().toString().replace("-", "").take(16)
    },
    private val scope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val collectorScope: CoroutineScope = scope,
) {
    private val _state = MutableStateFlow(PomodoroUiState())
    val state: StateFlow<PomodoroUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PomodoroEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PomodoroEvent> = _events.asSharedFlow()

    private val completionMutex = Mutex()
    private var loadJob: Job? = null
    private var tickerJob: Job? = null
    private var loadedUserId: String? = null
    private var visible = false

    init {
        collectorScope.launch {
            gateway.syncStatus.collect { status ->
                _state.update { it.copy(syncStatus = status) }
            }
        }
    }

    fun ensureLoaded(userId: String?) {
        if (userId == null) {
            _state.update {
                it.copy(loading = false, error = "登录状态已失效，请重新登录")
            }
            return
        }
        if (loadedUserId != null && loadedUserId != userId) {
            stopTicker()
            scheduler.cancel()
            notifier.hideRunning()
            _state.value = PomodoroUiState(loading = true)
        }
        loadedUserId = userId
        loadJob?.cancel()
        loadJob = scope.launch { loadAndReconcile(userId) }
    }

    fun refresh() {
        val userId = loadedUserId ?: return
        loadJob?.cancel()
        loadJob = scope.launch { loadAndReconcile(userId) }
    }

    fun onUiVisible() {
        visible = true
        val dashboard = _state.value.dashboard ?: return
        scope.launch { reconcile(dashboard) }
    }

    fun onUiHidden() {
        visible = false
        stopTicker()
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun start() {
        val dashboard = _state.value.dashboard ?: return
        val active = dashboard.active
        if (active.status == PomodoroStatus.RUNNING) {
            return
        }
        runAction {
            val next = PomodoroEngine.start(
                active,
                dashboard.settings,
                now(),
                sessionIdFactory(),
            )
            val updated = gateway.saveActive(next)
            setDashboard(updated)
            val running = updated.active
            if (running.status == PomodoroStatus.RUNNING) {
                val userId = loadedUserId
                    ?: gateway.currentUserId()
                    ?: throw PomodoroException("登录状态已失效，请重新登录")
                scheduler.schedule(userId, running.sessionId, running.endAt)
                notifier.showRunning(running.phase, running.endAt, running.label)
                if (visible) {
                    startTicker()
                }
            }
        }
    }

    fun pause() {
        val dashboard = _state.value.dashboard ?: return
        val active = dashboard.active
        if (active.status != PomodoroStatus.RUNNING) {
            return
        }
        runAction {
            val remaining = PomodoroEngine.remainingMillis(active, now())
            if (remaining <= 0L) {
                completePhaseInternal(active.sessionId, PomodoroCompletionSource.TICKER)
            } else {
                val updated = gateway.saveActive(PomodoroEngine.pause(active, now()))
                setDashboard(updated)
                scheduler.cancel()
                notifier.hideRunning()
                stopTicker()
            }
        }
    }

    fun reset() {
        val dashboard = _state.value.dashboard ?: return
        runAction {
            val updated = gateway.saveActive(
                PomodoroEngine.reset(dashboard.active, dashboard.settings),
            )
            setDashboard(updated)
            scheduler.cancel()
            notifier.hideRunning()
            stopTicker()
        }
    }

    fun skipBreak() {
        val dashboard = _state.value.dashboard ?: return
        val active = dashboard.active
        if (active.phase == PomodoroPhase.FOCUS) {
            return
        }
        runAction {
            val count = PomodoroEngine.countAfterBreak(
                active.phase,
                active.completedInCycle,
            )
            val next = PomodoroEngine.idle(
                PomodoroPhase.FOCUS,
                dashboard.settings.focusMinutes,
                count,
            )
            val updated = gateway.saveActive(next)
            setDashboard(updated)
            scheduler.cancel()
            notifier.hideRunning()
            stopTicker()
        }
    }

    fun setLabel(label: String) {
        val dashboard = _state.value.dashboard ?: return
        val active = dashboard.active
        if (active.phase != PomodoroPhase.FOCUS) {
            return
        }
        runAction {
            val updated = gateway.saveActive(
                active.copy(label = PomodoroEngine.clampLabel(label)),
            )
            setDashboard(updated)
            if (updated.active.status == PomodoroStatus.RUNNING) {
                notifier.showRunning(
                    updated.active.phase,
                    updated.active.endAt,
                    updated.active.label,
                )
            }
        }
    }

    fun updateSettings(settings: PomodoroSettings) {
        runAction {
            val updated = gateway.saveSettings(settings)
            setDashboard(updated)
        }
    }

    fun requestBackup() {
        runAction { gateway.backupNow() }
    }

    /** Called before signing out, while the session is still valid. */
    suspend fun pauseForSignOut() {
        val dashboard = _state.value.dashboard
            ?: runCatching { gateway.localDashboard() }.getOrNull()
        if (dashboard != null && dashboard.active.status == PomodoroStatus.RUNNING) {
            runCatching {
                gateway.saveActive(PomodoroEngine.pause(dashboard.active, now()))
            }
        }
        scheduler.cancel()
        notifier.hideRunning()
        stopTicker()
        loadJob?.cancel()
        loadedUserId = null
        _state.value = PomodoroUiState(loading = true)
    }

    /**
     * Called by the alarm receiver. The local-only load keeps this path fast
     * even when the cloud is unreachable. [onDone] closes the receiver's
     * `goAsync` result.
     */
    fun handleAlarm(userId: String, sessionId: String, onDone: () -> Unit) {
        scope.launch {
            try {
                if (gateway.currentUserId() != userId) {
                    scheduler.cancel()
                    notifier.hideRunning()
                    return@launch
                }
                val previousUser = loadedUserId
                loadedUserId = userId
                if (_state.value.dashboard == null || previousUser != userId) {
                    setDashboard(gateway.localDashboard())
                }
                completePhaseInternal(sessionId, PomodoroCompletionSource.ALARM)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _events.emit(
                    PomodoroEvent.Message(error.message ?: "计时结束处理失败"),
                )
            } finally {
                onDone()
            }
        }
    }

    // ---- internals -------------------------------------------------------

    private fun runAction(action: suspend () -> Unit) {
        if (_state.value.busy) {
            return
        }
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _events.emit(
                    PomodoroEvent.Message(error.message ?: "操作失败，请重试"),
                )
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun loadAndReconcile(userId: String) {
        try {
            val dashboard = gateway.dashboard()
            if (loadedUserId != userId) {
                return
            }
            setDashboard(dashboard)
            _state.update { it.copy(loading = false, error = null) }
            reconcile(dashboard)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (loadedUserId == userId) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = error.message ?: "数据加载失败，请重试",
                    )
                }
            }
        }
    }

    private suspend fun reconcile(dashboard: PomodoroDashboard) {
        val active = dashboard.active
        when {
            active.status == PomodoroStatus.RUNNING &&
                PomodoroEngine.isDue(active, now()) ->
                completePhaseInternal(
                    active.sessionId,
                    PomodoroCompletionSource.RECONCILE,
                )

            active.status == PomodoroStatus.RUNNING -> {
                scheduleAndShow(active)
                if (visible) {
                    startTicker()
                }
            }

            else -> {
                scheduler.cancel()
                notifier.hideRunning()
                stopTicker()
            }
        }
    }

    private suspend fun completePhaseInternal(
        sessionId: String,
        source: PomodoroCompletionSource,
    ) {
        completionMutex.withLock {
            val dashboard = _state.value.dashboard ?: return
            val active = dashboard.active
            if (active.sessionId != sessionId ||
                active.status != PomodoroStatus.RUNNING
            ) {
                return
            }
            if (!PomodoroEngine.isDue(active, now())) {
                if (source == PomodoroCompletionSource.ALARM) {
                    scheduleAndShow(active)
                }
                return
            }

            val settings = dashboard.settings
            if (active.phase == PomodoroPhase.FOCUS &&
                source == PomodoroCompletionSource.RECONCILE &&
                PomodoroEngine.overdueMillis(active, now()) >
                PomodoroEngine.STALE_OVERDUE_MILLIS
            ) {
                val next = PomodoroEngine.idle(
                    PomodoroPhase.FOCUS,
                    settings.focusMinutes,
                    active.completedInCycle,
                )
                val updated = gateway.saveActive(next)
                setDashboard(updated)
                scheduler.cancel()
                notifier.hideRunning()
                stopTicker()
                _state.update {
                    it.copy(notice = "上次专注已超时，未计入统计")
                }
                return
            }

            val autoStart = source != PomodoroCompletionSource.RECONCILE
            val updated = if (active.phase == PomodoroPhase.FOCUS) {
                val completedCount = active.completedInCycle + 1
                val nextPhase = PomodoroEngine.breakAfterFocus(
                    settings,
                    completedCount,
                )
                val auto = autoStart && settings.autoStartBreaks
                val next = PomodoroEngine.nextBreakActive(
                    settings,
                    nextPhase,
                    completedCount,
                    auto,
                    now(),
                    sessionIdFactory(),
                )
                val session = FocusSession(
                    id = active.sessionId,
                    startedAt = active.startedAt,
                    completedAt = active.endAt,
                    durationMinutes = active.durationMinutes,
                    label = active.label,
                )
                val result = gateway.recordFocusSession(session, next)
                notifier.notifyCompleted(
                    PomodoroPhase.FOCUS,
                    nextPhase,
                    auto,
                    settings,
                )
                result
            } else {
                val count = PomodoroEngine.countAfterBreak(
                    active.phase,
                    active.completedInCycle,
                )
                val auto = autoStart && settings.autoStartFocus
                val next = PomodoroEngine.nextFocusActive(
                    settings,
                    count,
                    auto,
                    now(),
                    sessionIdFactory(),
                )
                val result = gateway.saveActive(next)
                notifier.notifyCompleted(
                    active.phase,
                    PomodoroPhase.FOCUS,
                    auto,
                    settings,
                )
                result
            }

            setDashboard(updated)
            applyRuntime(updated.active)
        }
    }

    private fun applyRuntime(active: ActiveTimer) {
        if (active.status == PomodoroStatus.RUNNING) {
            scheduleAndShow(active)
            if (visible) {
                startTicker()
            } else {
                stopTicker()
            }
        } else {
            scheduler.cancel()
            notifier.hideRunning()
            stopTicker()
        }
    }

    private fun scheduleAndShow(active: ActiveTimer) {
        val userId = loadedUserId ?: return
        scheduler.schedule(userId, active.sessionId, active.endAt)
        notifier.showRunning(active.phase, active.endAt, active.label)
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && visible) {
                val dashboard = _state.value.dashboard ?: break
                val active = dashboard.active
                if (active.status != PomodoroStatus.RUNNING) {
                    break
                }
                val remaining = PomodoroEngine.remainingMillis(active, now())
                _state.update { it.copy(remainingMillis = remaining) }
                if (remaining <= 0L) {
                    completePhaseInternal(
                        active.sessionId,
                        PomodoroCompletionSource.TICKER,
                    )
                    break
                }
                delay(250)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun setDashboard(dashboard: PomodoroDashboard) {
        _state.update {
            it.copy(
                dashboard = dashboard,
                remainingMillis = PomodoroEngine.remainingMillis(
                    dashboard.active,
                    now(),
                ),
            )
        }
    }
}