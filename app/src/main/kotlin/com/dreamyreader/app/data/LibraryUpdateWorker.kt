package com.dreamyreader.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dreamyreader.app.DreamyApplication
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class LibraryUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DreamyApplication ?: return Result.failure()
        val repo = app.container.repository
        val settings = repo.settingsFlow.first()
        if (!settings.notificationsEnabled) return Result.success()

        val result = repo.checkForLibraryUpdates()
        return result.fold(
            onSuccess = { newUpdates ->
                if (newUpdates.isNotEmpty()) {
                    UpdateNotificationHelper.showUpdateNotifications(applicationContext, newUpdates)
                }
                Result.success()
            },
            onFailure = {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            },
        )
    }

    companion object {
        private const val WORK_NAME = "dreamy_library_update_check"

        fun schedule(context: Context, settings: AppSettings) {
            val wm = WorkManager.getInstance(context)
            if (!settings.notificationsEnabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val intervalHours = settings.checkIntervalHours.coerceAtLeast(1).toLong()
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (settings.wifiOnlyChecks) NetworkType.UNMETERED else NetworkType.CONNECTED,
                )
                .build()
            val request = PeriodicWorkRequestBuilder<LibraryUpdateWorker>(
                intervalHours,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
