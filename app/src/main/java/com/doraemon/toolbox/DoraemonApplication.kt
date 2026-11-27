package com.doraemon.toolbox

import android.app.Application
import com.doraemon.toolbox.di.AppContainer

class DoraemonApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}