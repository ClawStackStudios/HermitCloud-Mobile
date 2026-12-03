package com.clawstack.hermitcloud.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import androidx.work.*
import com.clawstack.hermitcloud.HermitCloudApp
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import java.util.concurrent.TimeUnit

/**
 * Opt-in background Camera Roll Auto-Backup worker (`WorkManager`).
 * Never runs unless explicitly enabled by the user in `Settings -> Server & Backup`.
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

        if (!container.settingsRepository.latestSnapshot.autoBackupEnabled) {
            return Result.success()
        }

        // Only proceed when unlocked or if KeyStore-sealed keys are available
        val wasLocked = vault.getUnlockedShellKey() == null
        if (wasLocked && !vault.unsealKeysIntoMemory()) {
            return Result.retry()
        }

        return try {
            val dedupKey = vault.getUnlockedDedupKey() ?: return Result.retry()
            val dao = container.database.backedUpMediaDao()
            val pendingUris = queryRecentCameraMedia(applicationContext, maxItems = 25)

            for ((key, uri) in pendingUris) {
                if (dao.isBackedUp(ownerUuid, key)) continue
                val hmac = container.mediaUploadManager.computeUriDedupHmac(uri, dedupKey)
                container.mediaUploadManager.uploadUris(listOf(uri))
                dao.markBackedUp(
                    BackedUpMediaEntity(
                        mediaStoreKey = key,
                        ownerUuid = ownerUuid,
                        dedupHmac = hmac,
                        backedUpAtMs = System.currentTimeMillis()
                    )
                )
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            if (wasLocked) {
                vault.zeroizeMemory()
            }
        }
    }

    private fun queryRecentCameraMedia(context: Context, maxItems: Int): List<Pair<String, android.net.Uri>> {
        val results = ArrayList<Pair<String, android.net.Uri>>()
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED)
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (cursor.moveToNext() && results.size < maxItems) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    results.add("img:$id" to uri)
                }
            }
        }
        return results
    }

    companion object {
        private const val WORK_NAME = "hermitcloud_camera_autobackup"

        fun syncSchedule(
            context: Context,
            enabled: Boolean,
            wifiOnly: Boolean,
            chargingOnly: Boolean
        ) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(chargingOnly)
                .build()

            val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }
    }
}
