package com.github.damontecres.wholphin.mobile

import android.app.Application
import timber.log.Timber

class MobileApplication : Application() {
    lateinit var container: MobileContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        container = MobileContainer(this)
    }
}
