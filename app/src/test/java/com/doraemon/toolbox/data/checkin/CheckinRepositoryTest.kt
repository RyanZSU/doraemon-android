package com.doraemon.toolbox.data.checkin

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CheckinRepositoryTest {

    private val clock: Clock = Clock.fixed(
        Instant.parse("2026-11-30T08:00:00Z"),
        ZoneOffset.UTC,
    )

    private class MemoryStore : CheckinStore {
        val users = mutableMapOf<String, StoredCheckin>()

        override suspend fun read(userId: String): StoredCheckin? = users[userId]

        override suspend fun write(userId: String, stored: StoredCheckin) {
            users[userId] = stored
        }
    }

    private class FakeRemote : CheckinRemoteGateway {
        var snapshot: CheckinRemoteSnapshot? = null
        var fetchError: Exception? = null
        var uploadError: Exception? = null
        val uploads = mutableListOf<CheckinData>()

        override suspend fun fetch(ownerUserId: String): CheckinRemoteSnapshot? {
            fetchError?.let { throw it }
            return snapshot
        }

        override suspend fun upload(
            ownerUserId: String,
            data: CheckinData,
        ): CheckinRemoteSnapshot {
            uploadError?.let { throw it }
            uploads += data
            return CheckinRemoteSnapshot(
                exists = true,
                data = data,
                updatedAt = "2026-11-30T08:00:00.000Z",
            )
        }
    }

    private fun TestScope.repository(
        store: CheckinStore,
        remote: CheckinRemoteGateway,
        userId: String? = "user-1",
    ): CheckinRepository = CheckinRepository(
        store = store,
        remote = remote,
        currentUserId = { userId },
        clock = clock,
        syncScope = this,
    )

    private fun cloudData(name: String): CheckinData {
        val kid = CheckinKid("kid-cloud", name, "🐰", "#4A90E2", 1L)
        val task = CheckinTask("task-cloud", "云端任务", 7, "📚", true, 1L)
        val checkin = CheckinRecord(
            id = "ci-cloud",
            date = "2026-11-30",
            taskId = task.id,
            title = task.title,
            emoji = task.emoji,
            points = task.points,
            createdAt = 1_000L,
        )
        val ledger = LedgerEntry(
            id = "lg-cloud",
            type = LedgerType.EARN,
            amount = task.points,
            note = "完成「${task.title}」",
            date = checkin.date,
            createdAt = checkin.createdAt,
            refId = checkin.id,
        )
        return CheckinData(
            kids = listOf(kid),
            activeId = kid.id,
            settings = CheckinSettings(10, 15),
            data = mapOf(
                kid.id to KidData(
                    tasks = listOf(task),
                    checkins = listOf(checkin),
                    ledger = listOf(ledger),
                ),
            ),
        )
    }

    @Test
    fun `seeds defaults on first use and uploads them when the cloud is empty`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)

        val dashboard = repo.dashboard()
        advanceUntilIdle()

        assertEquals("宝贝", dashboard.kid.name)
        assertEquals(6, dashboard.todayTasks.size)
        assertEquals(0, dashboard.summary.balance)
        assertEquals(1, remote.uploads.size)
        assertFalse(store.users.getValue("user-1").pendingRemoteRestore)
    }

    @Test
    fun `restores the cloud snapshot when local storage is empty`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote().apply {
            snapshot = CheckinRemoteSnapshot(
                exists = true,
                data = cloudData("云端"),
                updatedAt = "2026-11-30T07:00:00.000Z",
            )
        }
        val repo = repository(store, remote)

        val dashboard = repo.dashboard()
        advanceUntilIdle()

        assertEquals("云端", dashboard.kid.name)
        assertEquals(7, dashboard.summary.balance)
        assertEquals(1, dashboard.summary.todayDone)
        assertEquals("云端", store.users.getValue("user-1").data.kids.first().name)
        assertTrue(remote.uploads.isEmpty())
        assertTrue(repo.syncStatus.value is CheckinSyncStatus.Synced)
    }

    @Test
    fun `keeps local data when the cloud also has a copy`() = runTest {
        val store = MemoryStore().apply {
            users["user-1"] = StoredCheckin(cloudData("本机"))
        }
        val remote = FakeRemote().apply {
            snapshot = CheckinRemoteSnapshot(exists = true, data = cloudData("云端"))
        }
        val repo = repository(store, remote)

        val dashboard = repo.dashboard()
        advanceUntilIdle()

        assertEquals("本机", dashboard.kid.name)
        assertEquals("本机", remote.uploads.last().kids.first().name)
    }

    @Test
    fun `offline first launch seeds without upload and reconciles on the next try`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote().apply {
            fetchError = RuntimeException("无法连接服务器")
        }
        val repo = repository(store, remote)

        val seeded = repo.dashboard()
        advanceUntilIdle()

        assertEquals("宝贝", seeded.kid.name)
        assertTrue(store.users.getValue("user-1").pendingRemoteRestore)
        assertTrue(remote.uploads.isEmpty())
        assertTrue(repo.syncStatus.value is CheckinSyncStatus.Failed)

        remote.fetchError = null
        remote.snapshot = CheckinRemoteSnapshot(exists = true, data = cloudData("云端"))
        val restored = repo.dashboard()
        advanceUntilIdle()

        assertEquals("云端", restored.kid.name)
        assertFalse(store.users.getValue("user-1").pendingRemoteRestore)
    }

    @Test
    fun `check in adds points and rejects a duplicate`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)
        val task = repo.dashboard().todayTasks.first()
        advanceUntilIdle()

        val result = repo.checkIn(task.id, "2026-11-30")
        advanceUntilIdle()

        assertEquals(task.points, result.dashboard.summary.balance)
        assertEquals(1, result.dashboard.summary.todayDone)
        assertEquals("真棒！+${task.points} 积分", result.message)
        assertEquals(task.points, result.dashboard.kids.first().balance)

        val error = runCatching {
            repo.checkIn(task.id, "2026-11-30")
        }.exceptionOrNull()
        assertTrue(error is CheckinException)
        assertEquals("今天已经打过卡啦", error?.message)
    }

    @Test
    fun `can backfill a past day and revoke that record`() = runTest {
        val store = MemoryStore()
        val repo = repository(store, FakeRemote())
        val task = repo.dashboard().todayTasks.first()

        val backfilled = repo.checkIn(task.id, "2026-11-29")
        advanceUntilIdle()

        assertEquals(task.points, backfilled.dashboard.summary.balance)
        assertEquals(0, backfilled.dashboard.summary.todayDone)
        assertEquals("已补打卡，+${task.points} 积分", backfilled.message)
        val past = backfilled.dashboard.history.checkins
            .first { it.date == "2026-11-29" }
        assertEquals("补打卡「${task.title}」", backfilled.dashboard.history.ledger
            .first { it.refId == past.id }.note)

        val revoked = repo.revokeCheckIn(past.id)
        assertEquals(0, revoked.dashboard.summary.balance)
        assertTrue(revoked.dashboard.history.checkins.none { it.date == "2026-11-29" })
    }

    @Test
    fun `rejects future and malformed check-in dates`() = runTest {
        val repo = repository(MemoryStore(), FakeRemote())
        val task = repo.dashboard().todayTasks.first()

        val future = runCatching { repo.checkIn(task.id, "2026-12-01") }
            .exceptionOrNull()
        assertTrue(future is CheckinException)
        assertEquals("不能给未来的日期打卡", future?.message)

        val malformed = runCatching { repo.checkIn(task.id, "not-a-date") }
            .exceptionOrNull()
        assertTrue(malformed is CheckinException)
        assertEquals("日期格式不正确", malformed?.message)
    }

    @Test
    fun `redeeming spends points and revoking refunds them`() = runTest {
        val store = MemoryStore()
        val repo = repository(store, FakeRemote())
        var dashboard = repo.dashboard()
        dashboard.todayTasks.forEach { task ->
            dashboard = repo.checkIn(task.id, "2026-11-30").dashboard
        }
        val balance = dashboard.summary.balance
        assertEquals(36, balance)

        val redeemed = repo.redeem(10)
        assertEquals(balance - 10, redeemed.dashboard.summary.balance)
        assertEquals(15, redeemed.dashboard.summary.todayRedeemedMinutes)
        assertEquals(15, redeemed.dashboard.summary.redeemedMinutes)
        assertEquals("兑换成功！15 分钟游戏时间", redeemed.message)

        val redemption = redeemed.dashboard.history.redemptions.first()
        val refunded = repo.revokeRedemption(redemption.id)
        assertEquals(balance, refunded.dashboard.summary.balance)
        assertEquals(0, refunded.dashboard.summary.todayRedeemedMinutes)
        assertEquals("已撤销，退回 10 分", refunded.message)
    }

    @Test
    fun `redeeming without enough points is rejected`() = runTest {
        val repo = repository(MemoryStore(), FakeRemote())
        repo.dashboard()

        val error = runCatching { repo.redeem(10) }.exceptionOrNull()

        assertTrue(error is CheckinException)
        assertEquals("积分不够啦，还差 10 分", error?.message)
    }

    @Test
    fun `kids and tasks stay isolated from each other`() = runTest {
        val repo = repository(MemoryStore(), FakeRemote())
        val first = repo.dashboard()
        val firstKidId = first.kid.id

        val created = repo.createKid("妹妹", "🐰")
        val secondKidId = created.dashboard.kid.id
        assertEquals("妹妹", created.dashboard.kid.name)
        assertEquals(6, created.dashboard.todayTasks.size)

        repo.switchKid(firstKidId)
        val added = repo.saveTask(null, "背单词", 3, "📚")
        assertEquals(7, added.dashboard.tasks.size)
        assertEquals(6, repo.switchKid(secondKidId).dashboard.tasks.size)

        val firstTaskId = added.dashboard.tasks.first().id
        repo.switchKid(firstKidId)
        assertEquals(6, repo.deleteTask(firstTaskId).dashboard.tasks.size)

        val afterDelete = repo.deleteKid(secondKidId)
        assertEquals(1, afterDelete.dashboard.kids.size)
        val error = runCatching { repo.deleteKid(afterDelete.dashboard.kid.id) }
            .exceptionOrNull()
        assertEquals("至少要保留一个小朋友哦", error?.message)
    }

    @Test
    fun `settings and clipboard backup round trip`() = runTest {
        val repo = repository(MemoryStore(), FakeRemote())
        repo.dashboard()

        val updated = repo.updateSettings(5, 10)
        assertEquals(CheckinSettings(5, 10), updated.dashboard.settings)

        val exported = repo.exportJson()
        assertTrue(exported.contains("\"app\":\"kid-checkin\""))
        assertTrue(exported.contains("\"pointsPerBlock\":5"))

        val imported = repo.importJson(exported)
        assertEquals(1, imported.dashboard.kids.size)
        assertEquals("已恢复 1 个小朋友", imported.message)
    }

    @Test
    fun `imports a mini program backup with unknown fields ignored`() = runTest {
        val repo = repository(MemoryStore(), FakeRemote())
        val raw = """
            {
              "app": "kid-checkin",
              "version": 1,
              "exportedAt": 1764489600000,
              "activeId": "kid-mini",
              "settings": { "pointsPerBlock": 6, "minutesPerBlock": 20 },
              "kids": [
                { "id": "kid-mini", "name": "小谭", "avatar": "🦊", "color": "#22B573", "createdAt": 1 }
              ],
              "data": {
                "kid-mini": {
                  "tasks": [
                    { "id": "task-mini", "title": "练字", "points": 4, "emoji": "✍️", "enabled": true, "createdAt": 1 }
                  ],
                  "checkins": [],
                  "ledger": [],
                  "redemptions": [],
                  "unknownField": true
                }
              },
              "futureField": "ignored"
            }
        """.trimIndent()

        val imported = repo.importJson(raw)
        advanceUntilIdle()

        assertEquals("小谭", imported.dashboard.kid.name)
        assertEquals(1, imported.dashboard.todayTasks.size)
        assertEquals(CheckinSettings(6, 20), imported.dashboard.settings)
    }

    @Test
    fun `a failed upload keeps local data and retries on the next open`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)
        val task = repo.dashboard().todayTasks.first()
        advanceUntilIdle()

        remote.uploadError = RuntimeException("网络错误")
        val result = repo.checkIn(task.id, "2026-11-30")
        advanceUntilIdle()

        assertEquals(task.points, result.dashboard.summary.balance)
        assertTrue(repo.syncStatus.value is CheckinSyncStatus.Failed)
        assertFalse(store.users.getValue("user-1").pendingRemoteRestore)

        remote.uploadError = null
        repo.dashboard()
        advanceUntilIdle()
        assertTrue(repo.syncStatus.value is CheckinSyncStatus.Synced)
    }

    @Test
    fun `backup now uploads the latest local snapshot`() = runTest {
        val store = MemoryStore()
        val remote = FakeRemote()
        val repo = repository(store, remote)
        repo.dashboard()
        advanceUntilIdle()
        remote.uploads.clear()

        val status = repo.backupNow()

        assertTrue(status is CheckinSyncStatus.Synced)
        assertEquals(1, remote.uploads.size)
    }

    @Test
    fun `a signed-out caller is rejected`() = runTest {
        val repo = repository(MemoryStore(), FakeRemote(), userId = null)

        val error = runCatching { repo.dashboard() }.exceptionOrNull()

        assertTrue(error is CheckinException)
        assertEquals("登录状态已失效，请重新登录", error?.message)
    }
}