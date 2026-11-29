package com.doraemon.toolbox.data.checkin

import kotlinx.serialization.Serializable

/**
 * Static choices copied from the mini program's `utils/store.js`, so a backup
 * exported there can be imported here unchanged.
 */
object CheckinCatalog {
    val avatars: List<String> = listOf("🐻", "🐰", "🦊", "🐼", "🐯", "🦁", "🐨", "🐸", "🐧", "🦄")

    val colors: List<String> = listOf(
        "#FF8A3D",
        "#4A90E2",
        "#22B573",
        "#9B6BEA",
        "#F05B8C",
        "#F5B301",
        "#00A9B7",
    )

    val taskEmojis: List<String> = listOf(
        "📖",
        "📜",
        "🧮",
        "✍️",
        "⚽",
        "🧹",
        "🎨",
        "🎹",
        "🧩",
        "🌱",
        "🛏️",
        "✨",
    )

    val defaultTasks: List<DefaultTask> = listOf(
        DefaultTask("读书 20 分钟", 5, "📖"),
        DefaultTask("背一首古诗", 8, "📜"),
        DefaultTask("口算 20 题", 6, "🧮"),
        DefaultTask("练字一页", 5, "✍️"),
        DefaultTask("运动 30 分钟", 8, "⚽"),
        DefaultTask("整理自己的房间", 4, "🧹"),
    )
}

data class DefaultTask(val title: String, val points: Int, val emoji: String)

object LedgerType {
    const val EARN = "earn"
    const val REDEEM = "redeem"
    const val REVOKE = "revoke"
    const val REFUND = "refund"
}

@Serializable
data class CheckinKid(
    val id: String = "",
    val name: String = "",
    val avatar: String = "",
    val color: String = "",
    val createdAt: Long = 0L,
)

@Serializable
data class CheckinTask(
    val id: String = "",
    val title: String = "",
    val points: Int = 0,
    val emoji: String = "✨",
    val enabled: Boolean = true,
    val createdAt: Long = 0L,
)

@Serializable
data class CheckinRecord(
    val id: String = "",
    val date: String = "",
    val taskId: String = "",
    val title: String = "",
    val emoji: String = "✨",
    val points: Int = 0,
    val createdAt: Long = 0L,
)

@Serializable
data class LedgerEntry(
    val id: String = "",
    val type: String = LedgerType.EARN,
    val amount: Int = 0,
    val note: String = "",
    val date: String = "",
    val createdAt: Long = 0L,
    val refId: String = "",
)

@Serializable
data class Redemption(
    val id: String = "",
    val date: String = "",
    val minutes: Int = 0,
    val blocks: Int = 0,
    val cost: Int = 0,
    val createdAt: Long = 0L,
)

@Serializable
data class CheckinSettings(
    val pointsPerBlock: Int = 10,
    val minutesPerBlock: Int = 15,
)

@Serializable
data class KidData(
    val tasks: List<CheckinTask> = emptyList(),
    val checkins: List<CheckinRecord> = emptyList(),
    val ledger: List<LedgerEntry> = emptyList(),
    val redemptions: List<Redemption> = emptyList(),
)

/** Everything belonging to one signed-in account. */
@Serializable
data class CheckinData(
    val kids: List<CheckinKid> = emptyList(),
    val activeId: String = "",
    val settings: CheckinSettings = CheckinSettings(),
    val data: Map<String, KidData> = emptyMap(),
)

/**
 * Clipboard backup format. The field names intentionally match the mini
 * program's `exportAll()` payload, so its backups restore here.
 */
@Serializable
data class CheckinBackup(
    val app: String = "kid-checkin",
    val version: Int = 1,
    val exportedAt: Long = 0L,
    val activeId: String = "",
    val settings: CheckinSettings = CheckinSettings(),
    val kids: List<CheckinKid> = emptyList(),
    val data: Map<String, KidData> = emptyMap(),
)