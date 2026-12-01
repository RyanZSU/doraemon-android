package com.doraemon.toolbox.data.pomodoro

/** System alarm wrapper; the implementation uses AlarmManager. */
interface PomodoroScheduler {
    fun schedule(ownerUserId: String, sessionId: String, endAtMillis: Long)

    fun cancel()

    fun canScheduleExact(): Boolean
}

/** Notifications and the direct sound/vibration fallback. */
interface PomodoroNotifier {
    fun showRunning(phase: String, endAtMillis: Long, label: String)

    fun hideRunning()

    fun notifyCompleted(
        completedPhase: String,
        nextPhase: String,
        autoStarted: Boolean,
        settings: PomodoroSettings,
    )

    fun hasNotificationPermission(): Boolean
}