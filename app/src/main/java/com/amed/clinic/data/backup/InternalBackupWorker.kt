package com.amed.clinic.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.amed.clinic.AMedApp
import java.util.concurrent.TimeUnit

class InternalBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AMedApp ?: return Result.failure()
        return runCatching {
            app.container.backupManager.runInternalBackupIfDue(force = false)
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val WORK_NAME = "amed_internal_daily_backup"

        fun scheduleDaily(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<InternalBackupWorker>(24, TimeUnit.HOURS).build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }
    }
}
