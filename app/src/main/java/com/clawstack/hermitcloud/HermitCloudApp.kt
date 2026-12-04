package com.clawstack.hermitcloud

import android.app.Application
import android.util.Log
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.di.DefaultAppContainer

class HermitCloudApp : Application() {

    val container: AppContainer by lazy {
        DefaultAppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && !isRobolectric()) {
            runCatching {
                val nm = getSystemService(android.app.NotificationManager::class.java)
                val channel = android.app.NotificationChannel(
                    BACKUP_CHANNEL_ID,
                    "Camera Roll Encrypted Backup",
                    android.app.NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress while encrypting and uploading new photos and videos."
                    setShowBadge(false)
                }
                nm?.createNotificationChannel(channel)
            }
        }
        if (!isRobolectric()) {
            try {
                System.loadLibrary("sqlcipher")
            } catch (t: Throwable) {
                Log.w("HermitCloudApp", "SQLCipher native preload skipped: ${t.message}")
            }
        }
    }

    companion object {
        const val BACKUP_CHANNEL_ID = "hermitcloud_backup"
    }

    private fun isRobolectric(): Boolean {
        return try {
            Class.forName("org.robolectric.Robolectric") != null
        } catch (_: Throwable) {
            false
        }
    }
}
