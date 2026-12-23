package dev.lsands.tvhome

import android.app.Application

class HomeApp : Application() {
    lateinit var crashes: CrashGuard
        private set

    override fun onCreate() {
        super.onCreate()
        crashes = CrashGuard(this).apply { install() }
    }
}
