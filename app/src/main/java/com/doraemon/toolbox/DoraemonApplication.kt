package com.doraemon.toolbox

import android.app.Application
import com.doraemon.toolbox.di.AppContainer
import com.doraemon.toolbox.system.pomodoro.AndroidPomodoroNotifier

class DoraemonApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AndroidPomodoroNotifier.createChannels(this)
    }
}