package com.doraemon.toolbox.data.checkin

import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.roundToInt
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
import kotlinx.serialization.json.Json

interface CheckinGateway {
    val syncStatus: StateFlow<CheckinSyncStatus>

    suspend fun dashboard(): CheckinDashboard

    suspend fun switchKid(kidId: String): CheckinActionResult

    suspend fun createKid(name: String, avatar: String): CheckinActionResult

    suspend fun updateKid(kidId: String, name: String, avatar: String): CheckinActionResult

    suspend fun deleteKid(kidId: String): CheckinActionResult

    suspend fun saveTask(
        taskId: String?,
        title: String,
        points: Int,
        emoji: String,
    ): CheckinActionResult

    suspend fun deleteTask(taskId: String): CheckinActionResult

    suspend fun checkIn(taskId: String, date: String): CheckinActionResult

    suspend fun revokeCheckIn(checkinId: String): CheckinActionResult

    suspend fun redeem(minutes: Int): CheckinActionResult

    suspend fun revokeRedemption(redemptionId: String): CheckinActionResult

    suspend fun updateSettings(
        pointsPerBlock: Int,
        minutesPerBlock: Int,
    ): CheckinActionResult

    suspend fun backupNow(): CheckinSyncStatus

    suspend fun exportJson(): String

    suspend fun importJson(raw: String): CheckinActionResult
}

class CheckinException(message: String) : Exception(message)

/**
 * Local-first check-in store. Every mutation is written to the app-private
 * JSON file before returning, then uploaded to the backend as a whole-account
 * snapshot. The cloud copy is only read back when this device has no local
 * data (new device / reinstall), so an offline phone never loses its data.
 */
class CheckinRepository(
    private val store: CheckinStore,
    private val remote: CheckinRemoteGateway,
    private val currentUserId: suspend () -> String?,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val syncScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : CheckinGateway {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val syncMutex = Mutex()

    private val _syncStatus = MutableStateFlow<CheckinSyncStatus>(CheckinSyncStatus.Idle)
    override val syncStatus: StateFlow<CheckinSyncStatus> = _syncStatus.asStateFlow()

    override suspend fun dashboard(): CheckinDashboard = mutex.withLock {
        val userId = requireUserId()
        val data = readData(userId, pushAfterRead = true)
        buildDashboard(data, today())
    }

    override suspend fun switchKid(kidId: String): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        val data = readData(userId)
        if (data.kids.none { it.id == kidId }) {
            fail("这个小朋友不存在")
        }
        val next = data.copy(activeId = kidId)
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(buildDashboard(next, today()))
    }

    override suspend fun createKid(name: String, avatar: String): CheckinActionResult =
        mutex.withLock {
            val userId = requireUserId()
            val data = readData(userId)
            val cleanName = validKidName(name)
            val kids = data.kids
            val kid = CheckinKid(
                id = newId("kid"),
                name = cleanName,
                avatar = avatar.ifBlank {
                    CheckinCatalog.avatars[kids.size % CheckinCatalog.avatars.size]
                },
                color = CheckinCatalog.colors[kids.size % CheckinCatalog.colors.size],
                createdAt = clock.millis(),
            )
            val next = data.copy(
                kids = kids + kid,
                activeId = kid.id,
                data = data.data + (kid.id to KidData(tasks = defaultTasks(clock.millis()))),
            )
            persist(userId, next)
            pushLatest(userId)
            CheckinActionResult(
                buildDashboard(next, today()),
                "已添加，并切换为当前小朋友",
            )
        }

    override suspend fun updateKid(
        kidId: String,
        name: String,
        avatar: String,
    ): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        val data = readData(userId)
        val index = data.kids.indexOfFirst { it.id == kidId }
        if (index == -1) {
            fail("这个小朋友不存在")
        }
        val cleanName = validKidName(name)
        val kids = data.kids.toMutableList()
        val current = kids[index]
        kids[index] = current.copy(
            name = cleanName,
            avatar = avatar.ifBlank { current.avatar },
        )
        val next = data.copy(kids = kids)
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(buildDashboard(next, today()), "已保存")
    }

    override suspend fun deleteKid(kidId: String): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        val data = readData(userId)
        if (data.kids.size <= 1) {
            fail("至少要保留一个小朋友哦")
        }
        if (data.kids.none { it.id == kidId }) {
            fail("这个小朋友不存在")
        }
        val kids = data.kids.filter { it.id != kidId }
        val activeId = if (data.activeId == kidId) kids.first().id else data.activeId
        val next = data.copy(
            kids = kids,
            activeId = activeId,
            data = data.data - kidId,
        )
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(buildDashboard(next, today()), "已删除")
    }

    override suspend fun saveTask(
        taskId: String?,
        title: String,
        points: Int,
        emoji: String,
    ): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        val data = readData(userId)
        val kidData = data.data[data.activeId] ?: KidData()
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            fail("请填写任务名称")
        }
        if (cleanTitle.length > 20) {
            fail("任务名称最多 20 个字")
        }
        if (points !in 1..99) {
            fail("积分请填写 1-99 的整数")
        }
        val cleanEmoji = emoji.trim().ifBlank { "✨" }.take(8)
        val now = clock.millis()
        val tasks = if (taskId == null) {
            kidData.tasks + CheckinTask(
                id = newId("task"),
                title = cleanTitle,
                points = points,
                emoji = cleanEmoji,
                enabled = true,
                createdAt = now,
            )
        } else {
            val index = kidData.tasks.indexOfFirst { it.id == taskId }
            if (index == -1) {
                fail("这个任务已不存在")
            }
            kidData.tasks.toMutableList().apply {
                this[index] = this[index].copy(
                    title = cleanTitle,
                    points = points,
                    emoji = cleanEmoji,
                )
            }
        }
        val next = data.withKidData(data.activeId, kidData.copy(tasks = tasks))
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(
            buildDashboard(next, today()),
            if (taskId == null) "任务已添加" else "任务已更新",
        )
    }

    override suspend fun deleteTask(taskId: String): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        val data = readData(userId)
        val kidData = data.data[data.activeId] ?: KidData()
        val tasks = kidData.tasks.filter { it.id != taskId }
        if (tasks.size == kidData.tasks.size) {
            fail("这个任务已不存在")
        }
        val next = data.withKidData(data.activeId, kidData.copy(tasks = tasks))
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(buildDashboard(next, today()), "任务已删除")
    }

    override suspend fun checkIn(
        taskId: String,
        date: String,
    ): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        val targetDate = parseCheckinDate(date)
        val today = today()
        if (targetDate.isAfter(today)) {
            fail("不能给未来的日期打卡")
        }
        val dateKey = targetDate.toString()
        val backfilled = targetDate != today
        val data = readData(userId)
        val kidData = data.data[data.activeId] ?: KidData()
        val task = kidData.tasks.firstOrNull { it.id == taskId && it.enabled }
            ?: fail("任务不存在，请刷新后重试")
        if (kidData.checkins.any { it.date == dateKey && it.taskId == taskId }) {
            fail(if (backfilled) "这一天已经打过卡啦" else "今天已经打过卡啦")
        }
        val now = clock.millis()
        val checkin = CheckinRecord(
            id = newId("ci"),
            date = dateKey,
            taskId = task.id,
            title = task.title,
            emoji = task.emoji,
            points = task.points,
            createdAt = now,
        )
        val ledger = LedgerEntry(
            id = newId("lg"),
            type = LedgerType.EARN,
            amount = task.points,
            note = if (backfilled) "补打卡「${task.title}」" else "完成「${task.title}」",
            date = dateKey,
            createdAt = now,
            refId = checkin.id,
        )
        val next = data.withKidData(
            data.activeId,
            kidData.copy(
                checkins = kidData.checkins + checkin,
                ledger = kidData.ledger + ledger,
            ),
        )
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(
            buildDashboard(next, today),
            if (backfilled) {
                "已补打卡，+${task.points} 积分"
            } else {
                "真棒！+${task.points} 积分"
            },
        )
    }

    override suspend fun revokeCheckIn(checkinId: String): CheckinActionResult =
        mutex.withLock {
            val userId = requireUserId()
            val data = readData(userId)
            val kidData = data.data[data.activeId] ?: KidData()
            val index = kidData.checkins.indexOfFirst { it.id == checkinId }
            if (index == -1) {
                fail("这条打卡记录不存在")
            }
            val checkin = kidData.checkins[index]
            val ledger = LedgerEntry(
                id = newId("lg"),
                type = LedgerType.REVOKE,
                amount = -checkin.points,
                note = "撤销「${checkin.title}」",
                date = checkin.date,
                createdAt = clock.millis(),
                refId = checkin.id,
            )
            val checkins = kidData.checkins.toMutableList().apply { removeAt(index) }
            val next = data.withKidData(
                data.activeId,
                kidData.copy(checkins = checkins, ledger = kidData.ledger + ledger),
            )
            persist(userId, next)
            pushLatest(userId)
            CheckinActionResult(
                buildDashboard(next, today()),
                "已撤销，扣回 ${checkin.points} 分",
            )
        }

    override suspend fun redeem(minutes: Int): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        if (minutes !in 1..600) {
            fail("请填写 1-600 之间的游戏分钟数")
        }
        val data = readData(userId)
        val today = today()
        val date = today.toString()
        val settings = data.settings
        val blocks = ceil(minutes.toDouble() / settings.minutesPerBlock).toInt()
        val actualMinutes = blocks * settings.minutesPerBlock
        val cost = blocks * settings.pointsPerBlock
        val kidData = data.data[data.activeId] ?: KidData()
        val balance = ledgerBalance(kidData.ledger)
        if (balance < cost) {
            fail("积分不够啦，还差 ${cost - balance} 分")
        }
        val now = clock.millis()
        val redemption = Redemption(
            id = newId("rd"),
            date = date,
            minutes = actualMinutes,
            blocks = blocks,
            cost = cost,
            createdAt = now,
        )
        val ledger = LedgerEntry(
            id = newId("lg"),
            type = LedgerType.REDEEM,
            amount = -cost,
            note = "兑换 $actualMinutes 分钟游戏时间",
            date = date,
            createdAt = now,
            refId = redemption.id,
        )
        val next = data.withKidData(
            data.activeId,
            kidData.copy(
                redemptions = kidData.redemptions + redemption,
                ledger = kidData.ledger + ledger,
            ),
        )
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(
            buildDashboard(next, today),
            "兑换成功！$actualMinutes 分钟游戏时间",
        )
    }

    override suspend fun revokeRedemption(redemptionId: String): CheckinActionResult =
        mutex.withLock {
            val userId = requireUserId()
            val data = readData(userId)
            val date = today().toString()
            val kidData = data.data[data.activeId] ?: KidData()
            val index = kidData.redemptions.indexOfFirst { it.id == redemptionId }
            if (index == -1) {
                fail("这条兑换记录不存在")
            }
            val redemption = kidData.redemptions[index]
            if (redemption.date != date) {
                fail("只能撤销今天的兑换哦")
            }
            val ledger = LedgerEntry(
                id = newId("lg"),
                type = LedgerType.REFUND,
                amount = redemption.cost,
                note = "退回 ${redemption.minutes} 分钟游戏时间",
                date = redemption.date,
                createdAt = clock.millis(),
                refId = redemption.id,
            )
            val redemptions = kidData.redemptions.toMutableList().apply { removeAt(index) }
            val next = data.withKidData(
                data.activeId,
                kidData.copy(redemptions = redemptions, ledger = kidData.ledger + ledger),
            )
            persist(userId, next)
            pushLatest(userId)
            CheckinActionResult(
                buildDashboard(next, today()),
                "已撤销，退回 ${redemption.cost} 分",
            )
        }

    override suspend fun updateSettings(
        pointsPerBlock: Int,
        minutesPerBlock: Int,
    ): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        if (pointsPerBlock !in 1..100 || minutesPerBlock !in 1..120) {
            fail("积分请填 1-100，分钟请填 1-120")
        }
        val data = readData(userId)
        val next = data.copy(
            settings = CheckinSettings(
                pointsPerBlock = pointsPerBlock,
                minutesPerBlock = minutesPerBlock,
            ),
        )
        persist(userId, next)
        pushLatest(userId)
        CheckinActionResult(buildDashboard(next, today()), "兑换规则已保存")
    }

    override suspend fun backupNow(): CheckinSyncStatus = mutex.withLock {
        val userId = requireUserId()
        readData(userId, pushAfterRead = false)
        val stored = store.read(userId) ?: fail("本机还没有打卡数据")
        // A seed created while the cloud was unreachable must not overwrite a
        // real backup until a fetch has confirmed which copy is authoritative.
        if (stored.pendingRemoteRestore) {
            return@withLock _syncStatus.value
        }
        syncMutex.withLock { upload(userId, stored.data) }
        _syncStatus.value
    }

    override suspend fun exportJson(): String = mutex.withLock {
        val userId = requireUserId()
        val data = readData(userId, pushAfterRead = false)
        json.encodeToString(
            CheckinBackup(
                exportedAt = clock.millis(),
                activeId = data.activeId,
                settings = data.settings,
                kids = data.kids,
                data = data.data,
            ),
        )
    }

    override suspend fun importJson(raw: String): CheckinActionResult = mutex.withLock {
        val userId = requireUserId()
        val payload = try {
            json.decodeFromString<CheckinBackup>(raw)
        } catch (error: Exception) {
            fail("备份内容格式不正确")
        }
        if (payload.app != "kid-checkin") {
            fail("备份内容格式不正确")
        }
        val kids = payload.kids
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .map { kid ->
                kid.copy(
                    name = kid.name.trim().take(12),
                    avatar = kid.avatar.ifBlank { CheckinCatalog.avatars.first() },
                    color = kid.color.ifBlank { CheckinCatalog.colors.first() },
                    createdAt = kid.createdAt.takeIf { it > 0 } ?: clock.millis(),
                )
            }
        if (kids.isEmpty()) {
            fail("备份里没有可用的小朋友档案")
        }
        val activeId = payload.activeId
            .takeIf { id -> kids.any { it.id == id } }
            ?: kids.first().id
        val imported = CheckinData(
            kids = kids,
            activeId = activeId,
            settings = normalizeSettings(payload.settings),
            data = kids.associate { kid ->
                kid.id to normalizeKidData(payload.data[kid.id] ?: KidData())
            },
        )
        persist(userId, imported)
        pushLatest(userId)
        CheckinActionResult(
            buildDashboard(imported, today()),
            "已恢复 ${kids.size} 个小朋友",
        )
    }

    // ---- local read / cloud restore / backup -----------------------------

    private suspend fun readData(
        userId: String,
        pushAfterRead: Boolean = false,
    ): CheckinData {
        val stored = try {
            store.read(userId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }
        if (stored != null && stored.data.kids.isNotEmpty()) {
            if (stored.pendingRemoteRestore) {
                when (val lookup = fetchRemote(userId)) {
                    is RemoteLookup.Found -> {
                        val restored = normalize(lookup.data)
                        persist(userId, restored)
                        markSynced()
                        return restored
                    }
                    RemoteLookup.Missing -> {
                        val local = normalize(stored.data)
                        persist(userId, local)
                        if (pushAfterRead) {
                            pushLatest(userId)
                        }
                        return local
                    }
                    is RemoteLookup.Failed -> {
                        _syncStatus.value = CheckinSyncStatus.Failed(lookup.message)
                        return normalize(stored.data)
                    }
                }
            }
            val local = normalize(stored.data)
            if (local != stored.data) {
                persist(userId, local)
            }
            if (pushAfterRead) {
                pushLatest(userId)
            }
            return local
        }

        // Nothing usable on this device: restore the cloud copy, otherwise seed.
        val lookup = fetchRemote(userId)
        if (lookup is RemoteLookup.Found) {
            val restored = normalize(lookup.data)
            persist(userId, restored)
            markSynced()
            return restored
        }
        val seeded = normalize(seedData())
        val pending = lookup is RemoteLookup.Failed
        persist(userId, seeded, pendingRemoteRestore = pending)
        if (pending) {
            _syncStatus.value = CheckinSyncStatus.Failed(
                (lookup as RemoteLookup.Failed).message,
            )
        } else if (pushAfterRead) {
            pushLatest(userId)
        }
        return seeded
    }

    private suspend fun fetchRemote(userId: String): RemoteLookup = try {
        val snapshot = remote.fetch(userId)
        val data = snapshot?.data
        if (data != null) RemoteLookup.Found(data) else RemoteLookup.Missing
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        RemoteLookup.Failed(error.message ?: "云端备份暂时不可用")
    }

    private fun pushLatest(userId: String) {
        syncScope.launch {
            syncMutex.withLock {
                val latest = try {
                    store.read(userId)?.data
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    null
                } ?: return@withLock
                upload(userId, latest)
            }
        }
    }

    private suspend fun upload(userId: String, data: CheckinData) {
        _syncStatus.value = CheckinSyncStatus.Syncing
        try {
            remote.upload(userId, data)
            _syncStatus.value = CheckinSyncStatus.Synced(clock.millis())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _syncStatus.value = CheckinSyncStatus.Failed(
                error.message ?: "云端备份失败，稍后自动重试",
            )
        }
    }

    private fun markSynced() {
        _syncStatus.value = CheckinSyncStatus.Synced(clock.millis())
    }

    private suspend fun persist(
        userId: String,
        data: CheckinData,
        pendingRemoteRestore: Boolean = false,
    ) {
        try {
            store.write(userId, StoredCheckin(data, pendingRemoteRestore))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw CheckinException("本机存储写入失败，请检查手机存储空间")
        }
    }

    // ---- data shape helpers ----------------------------------------------

    private suspend fun requireUserId(): String =
        currentUserId() ?: fail("登录状态已失效，请重新登录")

    private fun today(): LocalDate = LocalDate.now(clock)

    private fun parseCheckinDate(date: String): LocalDate =
        runCatching { LocalDate.parse(date) }.getOrElse { fail("日期格式不正确") }

    private fun validKidName(name: String): String {
        val clean = name.trim()
        if (clean.isEmpty()) {
            fail("请填写小朋友的名字")
        }
        if (clean.length > 12) {
            fail("名字最多 12 个字")
        }
        return clean
    }

    private fun seedData(): CheckinData {
        val now = clock.millis()
        val kid = CheckinKid(
            id = newId("kid"),
            name = "宝贝",
            avatar = CheckinCatalog.avatars.first(),
            color = CheckinCatalog.colors.first(),
            createdAt = now,
        )
        return CheckinData(
            kids = listOf(kid),
            activeId = kid.id,
            settings = CheckinSettings(),
            data = mapOf(kid.id to KidData(tasks = defaultTasks(now))),
        )
    }

    private fun defaultTasks(now: Long): List<CheckinTask> =
        CheckinCatalog.defaultTasks.map { task ->
            CheckinTask(
                id = newId("task"),
                title = task.title,
                points = task.points,
                emoji = task.emoji,
                enabled = true,
                createdAt = now,
            )
        }

    private fun normalize(data: CheckinData): CheckinData {
        val kids = data.kids.filter { it.id.isNotBlank() && it.name.isNotBlank() }
        if (kids.isEmpty()) {
            return seedData()
        }
        val activeId = data.activeId
            .takeIf { id -> kids.any { it.id == id } }
            ?: kids.first().id
        val normalized = data.data
            .filterKeys { id -> kids.any { kid -> kid.id == id } }
            .mapValues { (_, kidData) -> normalizeKidData(kidData) }
        return CheckinData(
            kids = kids,
            activeId = activeId,
            settings = normalizeSettings(data.settings),
            data = kids.associate { kid -> kid.id to (normalized[kid.id] ?: KidData()) },
        )
    }

    private fun normalizeKidData(kidData: KidData): KidData = KidData(
        tasks = kidData.tasks
            .filter { it.id.isNotBlank() && it.title.isNotBlank() && it.points in 1..99 }
            .map { it.copy(emoji = it.emoji.ifBlank { "✨" }) },
        checkins = kidData.checkins
            .filter { it.id.isNotBlank() && it.taskId.isNotBlank() && it.date.isNotBlank() },
        ledger = kidData.ledger.filter { it.id.isNotBlank() },
        redemptions = kidData.redemptions.filter { it.id.isNotBlank() },
    )

    private fun normalizeSettings(settings: CheckinSettings): CheckinSettings =
        CheckinSettings(
            pointsPerBlock = settings.pointsPerBlock
                .takeIf { it in 1..100 }
                ?: CheckinSettings().pointsPerBlock,
            minutesPerBlock = settings.minutesPerBlock
                .takeIf { it in 1..120 }
                ?: CheckinSettings().minutesPerBlock,
        )

    private fun buildDashboard(data: CheckinData, today: LocalDate): CheckinDashboard {
        val kid = data.kids.firstOrNull { it.id == data.activeId } ?: data.kids.first()
        val date = today.toString()
        val todayCheckins = data.data[kid.id]?.checkins
            ?.filter { it.date == date }
            ?.associateBy { it.taskId }
            ?: emptyMap()

        val kids = data.kids.mapIndexed { index, item ->
            val kidData = data.data[item.id] ?: KidData()
            val enabled = kidData.tasks.filter { it.enabled }
            val done = kidData.checkins
                .filter { it.date == date }
                .map { it.taskId }
                .toSet()
            KidSummary(
                id = item.id,
                name = item.name,
                avatar = item.avatar,
                color = item.color.ifBlank {
                    CheckinCatalog.colors[index % CheckinCatalog.colors.size]
                },
                isActive = item.id == kid.id,
                balance = ledgerBalance(kidData.ledger),
                todayDone = enabled.count { it.id in done },
                todayTotal = enabled.size,
            )
        }

        val kidData = data.data[kid.id] ?: KidData()
        val enabledTasks = kidData.tasks.filter { it.enabled }
        val todayTasks = enabledTasks.map { task ->
            val checkin = todayCheckins[task.id]
            TodayTask(
                id = task.id,
                title = task.title,
                emoji = task.emoji,
                points = task.points,
                done = checkin != null,
                checkinId = checkin?.id,
                createdAt = checkin?.createdAt,
            )
        }
        val doneCount = todayTasks.count { it.done }
        val totalCount = todayTasks.size
        val summary = CheckinSummary(
            balance = ledgerBalance(kidData.ledger),
            totalEarned = kidData.ledger
                .filter { it.type == LedgerType.EARN && it.amount > 0 }
                .sumOf { it.amount },
            totalSpent = kidData.ledger
                .filter { it.type == LedgerType.REDEEM && it.amount < 0 }
                .sumOf { -it.amount },
            todayEarned = kidData.ledger
                .filter { it.type == LedgerType.EARN && it.amount > 0 && it.date == date }
                .sumOf { it.amount },
            todayDone = doneCount,
            todayTotal = totalCount,
            progressPercent = if (totalCount == 0) {
                0
            } else {
                ((doneCount.toDouble() / totalCount) * 100).roundToInt()
            },
            streakDays = calculateStreak(kidData.checkins, today),
            totalCheckins = kidData.checkins.size,
            redeemedMinutes = kidData.redemptions.sumOf { it.minutes },
            todayRedeemedMinutes = kidData.redemptions
                .filter { it.date == date }
                .sumOf { it.minutes },
        )

        return CheckinDashboard(
            kid = kid,
            kids = kids,
            summary = summary,
            todayTasks = todayTasks,
            tasks = kidData.tasks,
            settings = data.settings,
            history = CheckinHistory(
                // Date first so backfilled records stay inside their day; the
                // recording time only orders records within the same day.
                checkins = kidData.checkins.sortedWith(
                    compareByDescending<CheckinRecord> { it.date }
                        .thenByDescending { it.createdAt },
                ),
                ledger = kidData.ledger.sortedByDescending { it.createdAt },
                redemptions = kidData.redemptions.sortedByDescending { it.createdAt },
            ),
            today = today,
        )
    }

    private fun CheckinData.withKidData(kidId: String, kidData: KidData): CheckinData =
        copy(data = data + (kidId to kidData))

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun fail(message: String): Nothing = throw CheckinException(message)

    private sealed interface RemoteLookup {
        data class Found(val data: CheckinData) : RemoteLookup
        data object Missing : RemoteLookup
        data class Failed(val message: String) : RemoteLookup
    }
}