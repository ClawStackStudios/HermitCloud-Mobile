package com.clawstack.hermitcloud.data.repository

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.clawstack.hermitcloud.HermitCloudApp
import com.clawstack.hermitcloud.R
import com.clawstack.hermitcloud.crypto.ClawCrypto
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.local.entities.UploadQueueEntity
import com.clawstack.hermitcloud.data.media.MediaDiscoveryScanner
import java.util.concurrent.TimeUnit

/**
 * Opt-in background Camera Roll Auto-Backup worker (`WorkManager`).
 * - Reads DataStore directly (`readCurrent()`) so cold background starts never no-op.
 * - Uses isolated `withEphemeralKeys` so foreground UI `VaultLockManager` state is untouched.
 * - Discovers BOTH Images & Videos with `IS_PENDING = 0` and `IS_TRASHED = 0`.
 * - Tracks `upload_queue` + marks `backed_up_media` ONLY on confirmed `Uploaded` / `Duplicate`.
 * - Promotes to `dataSync` ForegroundService (guarded) + re-arms reactive `ContentUriTriggers`.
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
            allowAllFolders = settings.autoBackupAllFolders,
            allowedBucketIds = settings.autoBackupBucketIds,
            maxResults = 250
        )

        val dao = container.database.backedUpMediaDao()
        val queueDao = container.database.uploadQueueDao()
        val pending = discovered.filter { !dao.isBackedUp(ownerUuid, it.mediaStoreKey) }

        if (pending.isEmpty()) {
            scheduleContentUriObserver(applicationContext, enabled = true, wifiOnly = settings.autoBackupWifiOnly)
            return Result.success()
        }

        runCatching { setForeground(createForegroundInfo(0, pending.size)) }
        setProgress(workDataOf(KEY_DONE to 0, KEY_TOTAL to pending.size))

        var processed = 0
        var retryNeeded = false

        val completed = vault.withEphemeralKeys { shellKey, dedupKey ->
            for (item in pending) {
                if (isStopped) break
                val liveSettings = container.settingsRepository.readCurrent()
                if (!liveSettings.autoBackupEnabled) break
                if (!liveSettings.autoBackupAllFolders && !liveSettings.autoBackupBucketIds.contains(item.bucketId)) {
                    continue
                }
                val now = System.currentTimeMillis()
                val queueId = ClawCrypto.generateUuid()
                queueDao.upsert(
                    UploadQueueEntity(
                        id = queueId,
                        ownerUuid = ownerUuid,
                        sourceUri = item.uri.toString(),
                        mediaStoreKey = item.mediaStoreKey,
                        sourceKind = "auto",
                        state = "uploading",
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                )

                when (
                    val outcome = container.mediaUploadManager.uploadSingleUri(
                        uri = item.uri,
                        shellKey = shellKey,
                        dedupKey = dedupKey,
                        fallbackModifiedMs = item.fallbackCapturedMs
                    )
                ) {
                    is UploadOutcome.Uploaded -> {
                        queueDao.updateProgress(queueId, state = "completed", dedupHmac = outcome.dedupHmac)
                        dao.markBackedUp(
                            BackedUpMediaEntity(
                                mediaStoreKey = item.mediaStoreKey,
                                ownerUuid = ownerUuid,
                                dedupHmac = outcome.dedupHmac,
                                dateModifiedSec = item.dateModifiedSec,
                                backedUpAtMs = System.currentTimeMillis(),
                                remoteAssetId = outcome.remoteAssetId
                            )
                        )
                    }
                    is UploadOutcome.Duplicate -> {
                        queueDao.updateProgress(queueId, state = "duplicate", dedupHmac = outcome.dedupHmac)
                        dao.markBackedUp(
                            BackedUpMediaEntity(
                                mediaStoreKey = item.mediaStoreKey,
                                ownerUuid = ownerUuid,
                                dedupHmac = outcome.dedupHmac,
                                dateModifiedSec = item.dateModifiedSec,
                                backedUpAtMs = System.currentTimeMillis(),
                                remoteAssetId = outcome.remoteAssetId
                            )
                        )
                    }
                    is UploadOutcome.Failed -> {
                        queueDao.updateProgress(queueId, state = "failed_retryable", lastError = outcome.errorMessage)
                        retryNeeded = true
                    }
                }

                processed += 1
                setProgress(workDataOf(KEY_DONE to processed, KEY_TOTAL to pending.size))
                runCatching { setForeground(createForegroundInfo(processed, pending.size)) }
            }
            true
        }

        // Re-arm reactive ContentUriTriggers observer so new captures trigger automatically
        scheduleContentUriObserver(applicationContext, enabled = true, wifiOnly = settings.autoBackupWifiOnly)

        if (completed == null) {
            return if (runAttemptCount >= 4) Result.failure() else Result.retry()
        }

        return if (retryNeeded && runAttemptCount < 4) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    private fun createForegroundInfo(done: Int, total: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, HermitCloudApp.BACKUP_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("HermitCloud Encrypted Backup")
            .setContentText("Encrypting & uploading $done of $total media item(s)…")
            .setProgress(total.coerceAtLeast(1), done, false)
            .setOngoing(true)
            .setSilent(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "hermitcloud_camera_autobackup"
        const val IMMEDIATE_WORK_NAME = "hermitcloud_camera_autobackup_now"
        const val CONTENT_URI_WORK_NAME = "hermitcloud_camera_content_observer"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        private const val NOTIFICATION_ID = 6767

        fun syncSchedule(
            context: Context,
            enabled: Boolean,
            wifiOnly: Boolean,
            chargingOnly: Boolean
        ) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                cancelAll(context)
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
            scheduleContentUriObserver(context, enabled = true, wifiOnly = wifiOnly)
        }

        fun scheduleContentUriObserver(context: Context, enabled: Boolean, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(CONTENT_URI_WORK_NAME)
                return
            }
            val constraintsBuilder = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                constraintsBuilder
                    .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
                    .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
                    .setTriggerContentUpdateDelay(15, TimeUnit.SECONDS)
                    .setTriggerContentMaxDelay(5, TimeUnit.MINUTES)
            }

            val req = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setConstraints(constraintsBuilder.build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            wm.enqueueUniqueWork(
                CONTENT_URI_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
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

        fun cancelImmediate(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(IMMEDIATE_WORK_NAME)
        }

        fun cancelAll(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(IMMEDIATE_WORK_NAME)
            wm.cancelUniqueWork(CONTENT_URI_WORK_NAME)
        }
    }
}
