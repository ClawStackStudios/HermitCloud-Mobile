package com.clawstack.hermitcloud.di

import android.content.Context
import com.clawstack.hermitcloud.crypto.EncryptedDeviceVault
import com.clawstack.hermitcloud.crypto.VaultLockManager
import com.clawstack.hermitcloud.data.local.HermitCloudDatabase
import com.clawstack.hermitcloud.data.local.SettingsRepository
import com.clawstack.hermitcloud.data.local.ThumbnailCacheManager
import com.clawstack.hermitcloud.data.media.LocalThumbnailLoader
import com.clawstack.hermitcloud.data.remote.HermitCloudApiClient
import com.clawstack.hermitcloud.data.repository.AutoBackupWorker
import com.clawstack.hermitcloud.data.repository.LocalMediaRepository
import com.clawstack.hermitcloud.data.repository.MediaUploadManager
import com.clawstack.hermitcloud.data.repository.NotificationRepository
import com.clawstack.hermitcloud.data.repository.VaultRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

interface AppContainer {
    val deviceVault: EncryptedDeviceVault
    val settingsRepository: SettingsRepository
    val vaultLockManager: VaultLockManager
    val database: HermitCloudDatabase
    val apiClient: HermitCloudApiClient
    val thumbnailCache: ThumbnailCacheManager
    val localThumbnailLoader: LocalThumbnailLoader
    val localMediaRepository: LocalMediaRepository
    val vaultRepository: VaultRepository
    val mediaUploadManager: MediaUploadManager
    val notificationRepository: NotificationRepository
    val hasActiveSession: StateFlow<Boolean>
    fun notifySessionChanged()
    fun performLogoutOrWipe(panicWipe: Boolean = false)
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    override val deviceVault: EncryptedDeviceVault by lazy {
        EncryptedDeviceVault(appContext)
    }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }

    private val _hasActiveSession = MutableStateFlow(deviceVault.hasConfiguredSession())
    override val hasActiveSession: StateFlow<Boolean> = _hasActiveSession.asStateFlow()

    override val vaultLockManager: VaultLockManager by lazy {
        VaultLockManager(deviceVault).also { mgr ->
            mgr.registerOnLockListener { thumbnailCache.purgeVolatileMemory() }
        }
    }

    override val database: HermitCloudDatabase by lazy {
        HermitCloudDatabase.getInstance(appContext, deviceVault.getOrCreateDatabasePassphrase())
    }

    override val apiClient: HermitCloudApiClient by lazy {
        HermitCloudApiClient(
            deviceVault = deviceVault,
            allowSelfSignedProvider = { settingsRepository.latestSnapshot.allowSelfSignedCerts },
            onUnauthorized = {
                deviceVault.clearSession()
                thumbnailCache.purgeVolatileMemory()
                _hasActiveSession.value = false
            }
        )
    }

    override val thumbnailCache: ThumbnailCacheManager by lazy {
        ThumbnailCacheManager(appContext, apiClient)
    }

    override val localThumbnailLoader: LocalThumbnailLoader by lazy {
        LocalThumbnailLoader(appContext)
    }

    override val localMediaRepository: LocalMediaRepository by lazy {
        LocalMediaRepository(appContext, database.localMediaStateDao())
    }

    override val vaultRepository: VaultRepository by lazy {
        VaultRepository(deviceVault, database, apiClient, thumbnailCache)
    }

    override val mediaUploadManager: MediaUploadManager by lazy {
        MediaUploadManager(appContext, deviceVault, apiClient, vaultRepository)
    }

    override val notificationRepository: NotificationRepository by lazy {
        NotificationRepository(deviceVault, database, apiClient)
    }

    override fun notifySessionChanged() {
        _hasActiveSession.value = deviceVault.hasConfiguredSession()
    }

    override fun performLogoutOrWipe(panicWipe: Boolean) {
        val ownerUuid = deviceVault.getOwnerUuid()
        AutoBackupWorker.cancelAll(appContext)
        thumbnailCache.wipeDiskAndMemory()
        if (panicWipe) {
            deviceVault.panicWipeAll()
            appContext.deleteDatabase(HermitCloudDatabase.DB_NAME)
            vaultLockManager.markUnlocked()
        } else {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { notificationRepository.clearLocalCacheForOwner(ownerUuid) }
            }
            deviceVault.clearSession()
            if (!deviceVault.hasPinConfigured()) {
                vaultLockManager.markUnlocked()
            }
        }
        _hasActiveSession.value = false
    }
}
