package com.doraemon.toolbox.system.pomodoro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.doraemon.toolbox.MainActivity
import com.doraemon.toolbox.data.pomodoro.PomodoroScheduler

/**
 * Holds the phase deadline in the system alarm service. A normal ongoing
 * notification supplies the live countdown; this alarm is the authoritative
 * end trigger and survives process death.
 */
class PomodoroAlarmScheduler(private val context: Context) : PomodoroScheduler {

    private val alarmManager: AlarmManager? =
        context.getSystemService(AlarmManager::class.java)

    override fun schedule(
        ownerUserId: String,
        sessionId: String,
        endAtMillis: Long,
    ) {
        val manager = alarmManager ?: return
        val operation = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, PomodoroAlarmReceiver::class.java)
                .setAction(ACTION_POMODORO_ALARM)
                .putExtra(EXTRA_USER_ID, ownerUserId)
                .putExtra(EXTRA_SESSION_ID, sessionId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val exact = canScheduleExact()
        try {
            if (exact) {
                manager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(endAtMillis, showIntent),
                    operation,
                )
            } else {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    endAtMillis,
                    operation,
                )
            }
        } catch (error: SecurityException) {
            runCatching {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    endAtMillis,
                    operation,
                )
            }
        }
    }

    override fun cancel() {
        val manager = alarmManager ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, PomodoroAlarmReceiver::class.java)
                .setAction(ACTION_POMODORO_ALARM),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        manager.cancel(pending)
        pending.cancel()
    }

    override fun canScheduleExact(): Boolean {
        val manager = alarmManager ?: return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            manager.canScheduleExactAlarms()
    }

    companion object {
        const val ACTION_POMODORO_ALARM = "com.doraemon.toolbox.POMODORO_ALARM"
        const val EXTRA_USER_ID = "pomodoro_user_id"
        const val EXTRA_SESSION_ID = "pomodoro_session_id"
        private const val REQUEST_CODE = 41
    }
}