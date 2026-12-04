package com.clawstack.hermitcloud.data.repository

import android.content.Context
import androidx.work.*
import com.clawstack.hermitcloud.HermitCloudApp
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.media.MediaDiscoveryScanner
import java.util.concurrent.TimeUnit

/**
 * Opt-in background Camera Roll Auto-Backup worker (`WorkManager`).
 * - Reads DataStore directly (`readCurrent()`) so cold background starts never no-op.
 * - Uses isolated `withEphemeralKeys` so foreground UI `VaultLockManager` state is untouched.
 * - Discovers BOTH Images & Videos with `IS_PENDING = 0` and `IS_TRASHED = 0`.
 * - Marks `backed_up_media` ONLY on confirmed `Uploaded` or `Duplicate` outcomes.
 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HermitCloudApp ?: return Result.success()
        val container = app.container
        val vault = container.deviceVault
        val ownerUuid = vault.getOwnerUuid() ?: return Result.success()

        val settings = container.settingsRepository.readCurrent()
        if (!settings.autoBackupEnabled) {
            return Result.success()
        }

        val discovered = MediaDiscoveryScanner.discoverMedia(
            context = applicationContext,
            includeVideos = settings.autoBackupIncludeVideos,
            allowedBucketIds = settings.autoBackupBucketIds,
            maxResults = 250
        )
        if (discovered.isEmpty()) {
            return Result.success()
        }

        val dao = container.database.backedUpMediaDao()
        var uploadedCount = 0
        var retryNeeded = false

        val completed = vault.withEphemeralKeys { shellKey, dedupKey ->
            for (item in discovered) {
                if (isStopped) break
                if (dao.isBackedUp(ownerUuid, item.mediaStoreKey)) continue

                when (
                    val outcome = container.mediaUploadManager.uploadSingleUri(
                        uri = item.uri,
                        shellKey = shellKey,
                        dedupKey = dedupKey,
                        fallbackModifiedMs = item.fallbackCapturedMs
                    )
                ) {
                    is UploadOutcome.Uploaded -> {
                        uploadedCount += 1
                        dao.markBackedUp(
                            BackedUpMediaEntity(
                                mediaStoreKey = item.mediaStoreKey,
                                ownerUuid = ownerUuid,
                                dedupHmac = outcome.dedupHmac,
                                backedUpAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                    is UploadOutcome.Duplicate -> {
                        dao.markBackedUp(
                            BackedUpMediaEntity(
                                mediaStoreKey = item.mediaStoreKey,
                                ownerUuid = ownerUuid,
                                dedupHmac = outcome.dedupHmac,
                                backedUpAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                    is UploadOutcome.Failed -> {
                        retryNeeded = true
                    }
                }
            }
            true
        }

        if (completed == null) {
            return if (runAttemptCount >= 4) Result.failure() else Result.retry()
        }

        if (uploadedCount > 0) {
            runCatching { container.vaultRepository.syncVault() }
        }

        return if (retryNeeded && runAttemptCount < 4) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "hermitcloud_camera_autobackup"
        private const val IMMEDIATE_WORK_NAME = "hermitcloud_camera_autobackup_now"

        fun syncSchedule(
            context: Context,
            enabled: Boolean,
            wifiOnly: Boolean,
            chargingOnly: Boolean
        ) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                wm.cancelUniqueWork(IMMEDIATE_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(chargingOnly)
                .setRequiresBatteryNotLow(true)
                .build()

            val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun triggerNow(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()

            val req = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                req
            )
        }

        fun cancelAll(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }
    }
}
