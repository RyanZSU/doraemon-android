package com.doraemon.toolbox.system.pomodoro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.doraemon.toolbox.DoraemonApplication

class PomodoroAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PomodoroAlarmScheduler.ACTION_POMODORO_ALARM) {
            return
        }
        val userId = intent.getStringExtra(PomodoroAlarmScheduler.EXTRA_USER_ID)
            ?: return
        val sessionId = intent.getStringExtra(PomodoroAlarmScheduler.EXTRA_SESSION_ID)
            ?: return
        val app = context.applicationContext as? DoraemonApplication ?: return

        val pendingResult = goAsync()
        app.container.pomodoroController.handleAlarm(userId, sessionId) {
            pendingResult.finish()
        }
    }
}