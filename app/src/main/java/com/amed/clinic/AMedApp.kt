package com.amed.clinic

import android.app.Application
import com.amed.clinic.core.crash.LocalCrashLogger
import com.amed.clinic.data.backup.InternalBackupWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Application entry point for AMed - Clinic Diary.
 * Installs offline crash logger, initializes manual DI container, seeds starter data,
 * evaluates offline license/clock health, and locks session if Helper Mode is enabled.
 */
class AMedApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        LocalCrashLogger.install(this)
        container = AppContainer(this)
        InternalBackupWorker.scheduleDaily(this)
        appScope.launch {
            runCatching { container.seeder.ensureSeeded() }
            runCatching { container.licenseManager.refresh() }
            runCatching { container.backupManager.runInternalBackupIfDue(force = false) }
            runCatching {
                val isHelperOn = container.prefs.featureToggles.firstOrNull()?.helperModeEnabled == true
                if (isHelperOn) container.sessionRoleManager.lockToHelper()
            }
        }
    }
}
