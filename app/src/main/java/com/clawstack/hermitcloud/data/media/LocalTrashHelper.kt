package com.clawstack.hermitcloud.data.media

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Helpers for Android OS Trash (`MediaStore.createTrashRequest`, API 30+ with 30-day OS retention)
 * and permanent local media deletion (`MediaStore.createDeleteRequest` on API 30+ or
 * `ContentResolver.delete` on API 24-29).
 */
object LocalTrashHelper {

    const val CLOUD_TRASH_DAYS = 60
    const val LOCAL_TRASH_DAYS = 30

    fun supportsOsTrash(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun createTrashIntentSender(
        context: Context,
        uris: List<Uri>,
        trashed: Boolean
    ): IntentSender? {
        if (uris.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            MediaStore.createTrashRequest(context.contentResolver, uris, trashed).intentSender
        }.getOrNull()
    }

    fun createPermanentDeleteIntentSender(
        context: Context,
        uris: List<Uri>
    ): IntentSender? {
        if (uris.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
        }.getOrNull()
    }

    suspend fun deleteLegacyLocalUris(
        context: Context,
        uris: List<Uri>
    ): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        for (uri in uris) {
            runCatching {
                deleted += context.contentResolver.delete(uri, null, null)
            }
        }
        deleted
    }
}
