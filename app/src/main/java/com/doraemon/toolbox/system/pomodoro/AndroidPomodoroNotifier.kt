package com.doraemon.toolbox.system.pomodoro

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.doraemon.toolbox.MainActivity
import com.doraemon.toolbox.R
import com.doraemon.toolbox.data.pomodoro.PomodoroNotifier
import com.doraemon.toolbox.data.pomodoro.PomodoroPhase
import com.doraemon.toolbox.data.pomodoro.PomodoroSettings

class AndroidPomodoroNotifier(private val context: Context) : PomodoroNotifier {

    private var ringtone: Ringtone? = null

    init {
        createChannels(context)
    }

    override fun showRunning(phase: String, endAtMillis: Long, label: String) {
        if (!hasNotificationPermission()) {
            return
        }
        val title = when (phase) {
            PomodoroPhase.SHORT_BREAK -> "短休息中"
            PomodoroPhase.LONG_BREAK -> "长休息中"
            else -> "专注中"
        }
        val notification = NotificationCompat.Builder(context, RUNNING_CHANNEL)
            .setSmallIcon(R.drawable.ic_pomodoro)
            .setContentTitle(title)
            .setContentText(label.ifBlank { "剩余时间" })
            .setWhen(endAtMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(contentIntent())
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(RUNNING_ID, notification)
        }
    }

    override fun hideRunning() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(RUNNING_ID)
        }
    }

    override fun notifyCompleted(
        completedPhase: String,
        nextPhase: String,
        autoStarted: Boolean,
        settings: PomodoroSettings,
    ) {
        val (title, text) = if (completedPhase == PomodoroPhase.FOCUS) {
            val breakMinutes = if (nextPhase == PomodoroPhase.LONG_BREAK) {
                settings.longBreakMinutes
            } else {
                settings.shortBreakMinutes
            }
            val suffix = if (autoStarted) "已自动开始" else "该休息了"
            "专注完成！" to "休息 $breakMinutes 分钟$suffix"
        } else {
            "休息结束" to if (autoStarted) {
                "下一个专注已开始"
            } else {
                "准备好开始下一个专注了吗？"
            }
        }

        val notificationsAllowed = hasNotificationPermission()
        if (notificationsAllowed) {
            val channel = if (settings.soundEnabled) {
                DONE_SOUND_CHANNEL
            } else {
                DONE_SILENT_CHANNEL
            }
            val notification = NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_pomodoro)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(contentIntent())
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(DONE_ID, notification)
            }
        }

        if (settings.vibrationEnabled) {
            vibrate()
        }
        if (!notificationsAllowed && settings.soundEnabled) {
            playSound()
        }
    }

    override fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun playSound() {
        runCatching {
            ringtone?.stop()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val tone = RingtoneManager.getRingtone(context, uri) ?: return@runCatching
            tone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone = tone
            tone.play()
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 300L, 150L, 300L),
                        -1,
                    ),
                )
            } else {
                vibrator.vibrate(longArrayOf(0L, 300L, 150L, 300L), -1)
            }
        }
    }

    private fun contentIntent(): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val RUNNING_CHANNEL = "pomodoro_running_v1"
        const val DONE_SOUND_CHANNEL = "pomodoro_done_sound_v1"
        const val DONE_SILENT_CHANNEL = "pomodoro_done_silent_v1"
        private const val RUNNING_ID = 4101
        private const val DONE_ID = 4102

        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
                ?: return
            val running = NotificationChannel(
                RUNNING_CHANNEL,
                "番茄钟计时",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            val alarmAudio = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val doneSound = NotificationChannel(
                DONE_SOUND_CHANNEL,
                "番茄钟提醒（声音）",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(alarmSound, alarmAudio)
                enableVibration(false)
                setShowBadge(true)
            }
            val doneSilent = NotificationChannel(
                DONE_SILENT_CHANNEL,
                "番茄钟提醒（静音）",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
            }
            manager.createNotificationChannels(
                listOf(running, doneSound, doneSilent),
            )
        }
    }
}