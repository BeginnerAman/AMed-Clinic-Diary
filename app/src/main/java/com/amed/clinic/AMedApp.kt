package com.amed.clinic

import android.app.Application

/**
 * Application entry point for AMed - Clinic Diary.
 * Database, DataStore, crash logger, and backup schedulers are wired in Phases 2-3 and 10.
 */
class AMedApp : Application() {
    override fun onCreate() {
        super.onCreate()
    }
}
