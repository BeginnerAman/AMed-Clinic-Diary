package com.amed.clinic

import android.content.Context
import com.amed.clinic.core.security.SessionRoleManager
import com.amed.clinic.data.backup.BackupManager
import com.amed.clinic.data.local.db.AMedDatabase
import com.amed.clinic.data.local.db.EarliestRecordScanner
import com.amed.clinic.data.local.db.seed.DatabaseSeeder
import com.amed.clinic.data.local.prefs.AppPrefs
import com.amed.clinic.data.repository.AccountRepository
import com.amed.clinic.data.repository.InventoryRepository
import com.amed.clinic.data.repository.MaintenanceRepository
import com.amed.clinic.data.repository.PatientRepository
import com.amed.clinic.data.repository.VisitRepository
import com.amed.clinic.data.update.GitHubUpdater
import com.amed.clinic.domain.licensing.LicenseManager

/**
 * Lightweight manual dependency container (avoids Hilt/Dagger APK overhead).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val prefs: AppPrefs by lazy { AppPrefs(appContext) }
    val database: AMedDatabase by lazy { AMedDatabase.build(appContext) }
    val seeder: DatabaseSeeder by lazy { DatabaseSeeder(database, prefs) }
    val maintenanceRepository: MaintenanceRepository by lazy { MaintenanceRepository(database) }
    val patientRepository: PatientRepository by lazy { PatientRepository(database) }
    val inventoryRepository: InventoryRepository by lazy { InventoryRepository(database) }
    val visitRepository: VisitRepository by lazy { VisitRepository(database) }
    val accountRepository: AccountRepository by lazy { AccountRepository(database) }
    val licenseManager: LicenseManager by lazy {
        LicenseManager(
            context = appContext,
            prefs = prefs,
            earliestRecordDayProvider = { EarliestRecordScanner.readFromRoom(database) }
        )
    }
    val sessionRoleManager: SessionRoleManager by lazy { SessionRoleManager() }
    val backupManager: BackupManager by lazy { BackupManager(appContext, database, prefs) }
    val githubUpdater: GitHubUpdater by lazy { GitHubUpdater(appContext, prefs) }
}
