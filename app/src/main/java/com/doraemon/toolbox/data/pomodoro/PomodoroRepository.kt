package com.doraemon.toolbox.data.pomodoro

import java.time.Clock
import java.time.LocalDate
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface PomodoroGateway {
    val syncStatus: StateFlow<PomodoroSyncStatus>

    suspend fun currentUserId(): String?

    suspend fun dashboard(): PomodoroDashboard

    /** Local-only load for alarm handling; never waits for the network. */
    suspend fun localDashboard(): PomodoroDashboard

    /** Persists the device-local countdown; never triggers a cloud upload. */
    suspend fun saveActive(active: ActiveTimer): PomodoroDashboard

    suspend fun saveSettings(settings: PomodoroSettings): PomodoroDashboard

    /** Appends a completed focus session and stores the next active phase atomically. */
    suspend fun recordFocusSession(
        session: FocusSession,
        nextActive: ActiveTimer,
    ): PomodoroDashboard

    suspend fun backupNow(): PomodoroSyncStatus
}

class PomodoroException(message: String) : Exception(message)

/**
 * Local-first Pomodoro persistence. Settings and completed focus sessions are
 * uploaded as a whole-account snapshot; the active countdown stays on-device.
 * A pending restore keeps local changes instead of overwriting them: when the
 * cloud finally answers, sessions are unioned and the newer settings win.
 */
class PomodoroRepository(
    private val store: PomodoroStore,
    private val remote: PomodoroRemoteGateway,
    private val userIdProvider: suspend () -> String?,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val syncScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : PomodoroGateway {

    private val mutex = Mutex()
    private val syncMutex = Mutex()

    private val _syncStatus = MutableStateFlow<PomodoroSyncStatus>(PomodoroSyncStatus.Idle)
    override val syncStatus: StateFlow<PomodoroSyncStatus> = _syncStatus.asStateFlow()

    override suspend fun currentUserId(): String? = userIdProvider()

    override suspend fun dashboard(): PomodoroDashboard = mutex.withLock {
        val userId = requireUserId()
        val loaded = read(userId, reconcileRemote = true, pushAfterRead = true)
        build(loaded.data)
    }

    override suspend fun localDashboard(): PomodoroDashboard = mutex.withLock {
        val userId = requireUserId()
        val loaded = read(userId, reconcileRemote = false, pushAfterRead = false)
        build(loaded.data)
    }

    override suspend fun saveActive(active: ActiveTimer): PomodoroDashboard =
        mutex.withLock {
            val userId = requireUserId()
            val loaded = read(userId, reconcileRemote = false, pushAfterRead = false)
            val data = normalize(
                loaded.data.copy(
                    active = PomodoroEngine.normalizeActive(
                        active,
                        loaded.data.settings,
                        clock.millis(),
                    ),
                ),
            )
            persist(userId, data, loaded.pendingRemoteRestore)
            build(data)
        }

    override suspend fun saveSettings(settings: PomodoroSettings): PomodoroDashboard =
        mutex.withLock {
            val userId = requireUserId()
            val error = PomodoroEngine.validateSettings(settings)
            if (error != null) {
                throw PomodoroException(error)
            }
            val loaded = read(userId, reconcileRemote = false, pushAfterRead = false)
            val clean = PomodoroEngine.normalizeSettings(settings)
            val active = if (loaded.data.active.status == PomodoroStatus.IDLE) {
                val minutes = PomodoroEngine.minutesForPhase(clean, loaded.data.active.phase)
                loaded.data.active.copy(
                    durationMinutes = minutes,
                    remainingMillis = PomodoroEngine.durationMillis(minutes),
                )
            } else {
                loaded.data.active
            }
            val data = normalize(
                loaded.data.copy(
                    settings = clean,
                    active = active,
                    settingsUpdatedAt = clock.millis(),
                ),
            )
            persist(userId, data, loaded.pendingRemoteRestore)
            if (loaded.pendingRemoteRestore) {
                _syncStatus.value =
                    PomodoroSyncStatus.Failed("云端备份待连接，设置已保存在本机")
            } else {
                pushLatest(userId)
            }
            build(data)
        }

    override suspend fun recordFocusSession(
        session: FocusSession,
        nextActive: ActiveTimer,
    ): PomodoroDashboard = mutex.withLock {
        val userId = requireUserId()
        if (session.id.isBlank() || session.durationMinutes <= 0) {
            throw PomodoroException("专注记录不完整")
        }
        val loaded = read(userId, reconcileRemote = false, pushAfterRead = false)
        val sessions = PomodoroEngine.normalizeSessions(
            loaded.data.sessions + session,
            clock.millis(),
        )
        val data = normalize(
            loaded.data.copy(sessions = sessions, active = nextActive),
        )
        persist(userId, data, loaded.pendingRemoteRestore)
        if (loaded.pendingRemoteRestore) {
            _syncStatus.value =
                PomodoroSyncStatus.Failed("云端备份待连接，记录已保存在本机")
        } else {
            pushLatest(userId)
        }
        build(data)
    }

    override suspend fun backupNow(): PomodoroSyncStatus = mutex.withLock {
        val userId = requireUserId()
        val loaded = read(userId, reconcileRemote = true, pushAfterRead = false)
        if (loaded.pendingRemoteRestore) {
            if (_syncStatus.value !is PomodoroSyncStatus.Failed) {
                _syncStatus.value = PomodoroSyncStatus.Failed("云端备份待连接")
            }
            return@withLock _syncStatus.value
        }
        syncMutex.withLock { upload(userId, toPayload(loaded.data)) }
        _syncStatus.value
    }

    // ---- local read / cloud restore / backup -----------------------------

    private suspend fun read(
        userId: String,
        reconcileRemote: Boolean,
        pushAfterRead: Boolean,
    ): Loaded {
        val stored = try {
            store.read(userId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }

        if (stored != null) {
            val normalized = normalize(stored.data)
            if (stored.pendingRemoteRestore && reconcileRemote) {
                when (val lookup = fetchRemote(userId)) {
                    is RemoteLookup.Found -> {
                        val merged = merge(normalized, lookup.payload)
                        persist(userId, merged, pendingRemoteRestore = false)
                        markSynced()
                        if (pushAfterRead) {
                            pushLatest(userId)
                        }
                        return Loaded(merged, pendingRemoteRestore = false)
                    }

                    RemoteLookup.Missing -> {
                        persist(userId, normalized, pendingRemoteRestore = false)
                        if (pushAfterRead) {
                            pushLatest(userId)
                        }
                        return Loaded(normalized, pendingRemoteRestore = false)
                    }

                    is RemoteLookup.Failed -> {
                        _syncStatus.value = PomodoroSyncStatus.Failed(lookup.message)
                        return Loaded(normalized, pendingRemoteRestore = true)
                    }
                }
            }

            if (normalized != stored.data) {
                persist(
                    userId,
                    normalized,
                    pendingRemoteRestore = stored.pendingRemoteRestore,
                )
            }
            if (pushAfterRead && !stored.pendingRemoteRestore) {
                pushLatest(userId)
            }
            return Loaded(normalized, stored.pendingRemoteRestore)
        }

        if (!reconcileRemote) {
            // Alarm/local paths must not wait for the network. This state is
            // marked pending so a later dashboard load reconciles it.
            val data = defaultData()
            persist(userId, data, pendingRemoteRestore = true)
            return Loaded(data, pendingRemoteRestore = true)
        }

        val lookup = fetchRemote(userId)
        if (lookup is RemoteLookup.Found) {
            val settings = PomodoroEngine.normalizeSettings(lookup.payload.settings)
            val data = PomodoroData(
                settings = settings,
                sessions = PomodoroEngine.normalizeSessions(
                    lookup.payload.sessions,
                    clock.millis(),
                ),
                active = PomodoroEngine.idle(
                    PomodoroPhase.FOCUS,
                    settings.focusMinutes,
                    completedInCycle = 0,
                ),
                settingsUpdatedAt = lookup.payload.settingsUpdatedAt,
            )
            persist(userId, data, pendingRemoteRestore = false)
            markSynced()
            return Loaded(data, pendingRemoteRestore = false)
        }

        val data = defaultData()
        val pending = lookup is RemoteLookup.Failed
        persist(userId, data, pendingRemoteRestore = pending)
        if (pending) {
            _syncStatus.value = PomodoroSyncStatus.Failed(
                (lookup as RemoteLookup.Failed).message,
            )
        } else if (pushAfterRead) {
            pushLatest(userId)
        }
        return Loaded(data, pendingRemoteRestore = pending)
    }

    private fun merge(local: PomodoroData, remote: PomodoroBackupPayload): PomodoroData {
        val settings = if (local.settingsUpdatedAt > remote.settingsUpdatedAt) {
            local.settings
        } else {
            PomodoroEngine.normalizeSettings(remote.settings)
        }
        return PomodoroData(
            settings = settings,
            sessions = PomodoroEngine.normalizeSessions(
                remote.sessions + local.sessions,
                clock.millis(),
            ),
            active = PomodoroEngine.normalizeActive(
                local.active,
                settings,
                clock.millis(),
            ),
            settingsUpdatedAt = max(local.settingsUpdatedAt, remote.settingsUpdatedAt),
        )
    }

    private fun defaultData(): PomodoroData {
        val settings = PomodoroSettings()
        return PomodoroData(
            settings = settings,
            sessions = emptyList(),
            active = PomodoroEngine.idle(
                PomodoroPhase.FOCUS,
                settings.focusMinutes,
                completedInCycle = 0,
            ),
        )
    }

    private suspend fun fetchRemote(userId: String): RemoteLookup = try {
        val snapshot = remote.fetch(userId)
        val payload = snapshot?.data
        if (payload != null) RemoteLookup.Found(payload) else RemoteLookup.Missing
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        RemoteLookup.Failed(error.message ?: "云端备份暂时不可用")
    }

    private fun pushLatest(userId: String) {
        syncScope.launch {
            syncMutex.withLock {
                val stored = try {
                    store.read(userId)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    null
                } ?: return@withLock
                if (stored.pendingRemoteRestore) {
                    return@withLock
                }
                upload(userId, toPayload(stored.data))
            }
        }
    }

    private suspend fun upload(userId: String, payload: PomodoroBackupPayload) {
        _syncStatus.value = PomodoroSyncStatus.Syncing
        try {
            remote.upload(userId, payload)
            _syncStatus.value = PomodoroSyncStatus.Synced(clock.millis())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _syncStatus.value = PomodoroSyncStatus.Failed(
                error.message ?: "云端备份失败，稍后自动重试",
            )
        }
    }

    private fun markSynced() {
        _syncStatus.value = PomodoroSyncStatus.Synced(clock.millis())
    }

    private suspend fun persist(
        userId: String,
        data: PomodoroData,
        pendingRemoteRestore: Boolean,
    ) {
        try {
            store.write(userId, StoredPomodoro(data, pendingRemoteRestore))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw PomodoroException("本机存储写入失败，请检查手机存储空间")
        }
    }

    // ---- helpers ---------------------------------------------------------

    private suspend fun requireUserId(): String =
        userIdProvider() ?: throw PomodoroException("登录状态已失效，请重新登录")

    private fun normalize(data: PomodoroData): PomodoroData {
        val settings = PomodoroEngine.normalizeSettings(data.settings)
        return data.copy(
            settings = settings,
            sessions = PomodoroEngine.normalizeSessions(data.sessions, clock.millis()),
            active = PomodoroEngine.normalizeActive(data.active, settings, clock.millis()),
        )
    }

    private fun build(data: PomodoroData): PomodoroDashboard {
        val sorted = data.sessions.sortedByDescending { it.completedAt }
        return PomodoroDashboard(
            settings = data.settings,
            sessions = sorted,
            active = data.active,
            today = PomodoroEngine.todayStats(
                sorted,
                LocalDate.now(clock),
                clock.zone,
            ),
        )
    }

    private fun toPayload(data: PomodoroData): PomodoroBackupPayload =
        PomodoroBackupPayload(
            settings = data.settings,
            sessions = data.sessions,
            settingsUpdatedAt = data.settingsUpdatedAt,
        )

    private data class Loaded(
        val data: PomodoroData,
        val pendingRemoteRestore: Boolean,
    )

    private sealed interface RemoteLookup {
        data class Found(val payload: PomodoroBackupPayload) : RemoteLookup
        data object Missing : RemoteLookup
        data class Failed(val message: String) : RemoteLookup
    }
}