package com.clawstack.hermitcloud.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clawstack.hermitcloud.crypto.PinAuthManager
import com.clawstack.hermitcloud.crypto.RetractTimeout
import com.clawstack.hermitcloud.data.local.AppSettings
import com.clawstack.hermitcloud.data.local.ThemeAccent
import com.clawstack.hermitcloud.data.local.ThemeMode
import com.clawstack.hermitcloud.data.remote.models.KeyPermissionsDto
import com.clawstack.hermitcloud.data.remote.models.LobsterKeyDto
import com.clawstack.hermitcloud.data.remote.models.MeResponseDto
import com.clawstack.hermitcloud.data.remote.models.MintLobsterKeyRequestDto
import com.clawstack.hermitcloud.data.repository.AutoBackupWorker
import com.clawstack.hermitcloud.di.AppContainer
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SettingsUiState(
    val me: MeResponseDto? = null,
    val lobsterKeys: List<LobsterKeyDto> = emptyList(),
    val newlyMintedKey: LobsterKeyDto? = null,
    val hasPinConfigured: Boolean = false,
    val backedUpMediaCount: Int = 0,
    val statusMessage: String? = null
)

class SettingsViewModel(
    val container: AppContainer
) : ViewModel() {

    val appSettings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.settingsRepository.latestSnapshot)

    private val _uiState = MutableStateFlow(
        SettingsUiState(hasPinConfigured = container.deviceVault.hasPinConfigured())
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        refreshAccountAndKeys()
    }

    fun refreshAccountAndKeys() {
        viewModelScope.launch {
            runCatching { container.apiClient.getMe() }.onSuccess { me ->
                _uiState.update { it.copy(me = me) }
                container.settingsRepository.setTrashRetentionDays(me.trashRetentionDays)
            }
            runCatching { container.apiClient.listLobsterKeys() }.onSuccess { keys ->
                _uiState.update { it.copy(lobsterKeys = keys) }
            }
            val owner = container.deviceVault.getOwnerUuid()
            if (owner != null) {
                runCatching { container.database.backedUpMediaDao().countBackedUp(owner) }.onSuccess { cnt ->
                    _uiState.update { it.copy(backedUpMediaCount = cnt) }
                }
            }
            _uiState.update { it.copy(hasPinConfigured = container.deviceVault.hasPinConfigured()) }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun updateDisplayName(displayName: String) {
        viewModelScope.launch {
            runCatching {
                val updated = container.apiClient.updateProfile(displayName = displayName.trim())
                _uiState.update { prev ->
                    prev.copy(
                        me = prev.me?.copy(displayName = updated.displayName),
                        statusMessage = "Profile display name updated"
                    )
                }
            }.onFailure { e ->
                _uiState.update { it.copy(statusMessage = e.message ?: "Profile update failed") }
            }
        }
    }

    fun setTrashRetentionDays(days: Int) {
        val normalized = com.clawstack.hermitcloud.data.local.SettingsRepository.normalizeRetentionDays(days)
        viewModelScope.launch {
            container.settingsRepository.setTrashRetentionDays(normalized)
            runCatching {
                val updated = container.apiClient.updateProfile(trashRetentionDays = normalized)
                container.settingsRepository.setTrashRetentionDays(updated.trashRetentionDays)
                _uiState.update { prev ->
                    prev.copy(
                        me = prev.me?.copy(trashRetentionDays = updated.trashRetentionDays),
                        statusMessage = "Trash Bin retention set to ${updated.trashRetentionDays} days (device photos are never deleted)"
                    )
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(statusMessage = "Saved locally; server sync failed: ${e.message ?: "offline"}")
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settingsRepository.setThemeMode(mode) }
    }

    fun setThemeAccent(accent: ThemeAccent) {
        viewModelScope.launch { container.settingsRepository.setThemeAccent(accent) }
    }

    fun setDynamicColors(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDynamicColors(enabled) }
    }

    fun setCompactGrid(compact: Boolean) {
        viewModelScope.launch { container.settingsRepository.setCompactGrid(compact) }
    }

    fun setBiometricsEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setBiometricsEnabled(enabled) }
    }

    fun setRetractTimeout(timeout: RetractTimeout) {
        container.vaultLockManager.retractTimeout = timeout
        viewModelScope.launch { container.settingsRepository.setRetractTimeout(timeout) }
    }

    fun setAllowScreenCapture(allow: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAllowScreenCapture(allow) }
    }

    fun setAllowSelfSignedCerts(allow: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAllowSelfSignedCerts(allow) }
    }

    fun enrollPin(pin: String) {
        viewModelScope.launch {
            runCatching {
                PinAuthManager.enrollPin(pin, container.deviceVault)
                _uiState.update {
                    it.copy(hasPinConfigured = true, statusMessage = "6-digit PBKDF2 Vault PIN enrolled")
                }
            }.onFailure { e ->
                _uiState.update { it.copy(statusMessage = e.message ?: "PIN enrollment failed") }
            }
        }
    }

    fun removePin() {
        container.deviceVault.clearPinCredentials()
        _uiState.update { it.copy(hasPinConfigured = false, statusMessage = "Vault PIN removed") }
    }

    fun setStatusMessage(message: String?) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun configureAutoBackup(
        context: Context,
        enabled: Boolean,
        wifiOnly: Boolean,
        chargingOnly: Boolean
    ) {
        viewModelScope.launch {
            container.settingsRepository.setAutoBackup(enabled, wifiOnly, chargingOnly)
            runCatching {
                AutoBackupWorker.syncSchedule(context, enabled, wifiOnly, chargingOnly)
            }
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) "Background Camera Auto-Backup scheduled" else "Auto-Backup disabled"
                )
            }
        }
    }

    fun triggerBackupNow(context: Context) {
        val settings = appSettings.value
        AutoBackupWorker.triggerNow(context, wifiOnly = settings.autoBackupWifiOnly)
        _uiState.update { it.copy(statusMessage = "Camera Roll backup queued in WorkManager") }
    }

    fun setAutoBackupIncludeVideos(includeVideos: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAutoBackupIncludeVideos(includeVideos)
        }
    }

    fun toggleAutoBackupBucket(context: Context, bucketId: String) {
        viewModelScope.launch {
            container.settingsRepository.toggleAutoBackupBucket(bucketId)
            AutoBackupWorker.cancelImmediate(context)
        }
    }

    fun setAutoBackupAllFolders(context: Context, allFolders: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAutoBackupAllFolders(allFolders)
            AutoBackupWorker.cancelImmediate(context)
        }
    }

    fun mintLobsterKey(
        name: String,
        canRead: Boolean,
        canWrite: Boolean,
        canEdit: Boolean,
        canDelete: Boolean
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val created = container.apiClient.mintLobsterKey(
                    MintLobsterKeyRequestDto(
                        name = name.trim(),
                        permissions = KeyPermissionsDto(
                            canRead = canRead,
                            canWrite = canWrite,
                            canEdit = canEdit,
                            canDelete = canDelete
                        )
                    )
                )
                val list = container.apiClient.listLobsterKeys()
                _uiState.update { it.copy(newlyMintedKey = created, lobsterKeys = list) }
            }.onFailure { e ->
                _uiState.update { it.copy(statusMessage = e.message ?: "Failed to mint LobsterKey") }
            }
        }
    }

    fun dismissNewlyMintedKey() {
        _uiState.update { it.copy(newlyMintedKey = null) }
    }

    fun revokeLobsterKey(id: String) {
        viewModelScope.launch {
            runCatching {
                container.apiClient.revokeLobsterKey(id)
                _uiState.update { it.copy(lobsterKeys = container.apiClient.listLobsterKeys()) }
            }
        }
    }

    fun deleteLobsterKey(id: String) {
        viewModelScope.launch {
            runCatching {
                container.apiClient.deleteLobsterKey(id)
                _uiState.update { it.copy(lobsterKeys = container.apiClient.listLobsterKeys()) }
            }
        }
    }

    fun signOut(onDone: () -> Unit) {
        viewModelScope.launch {
            container.apiClient.logout()
            container.performLogoutOrWipe(panicWipe = false)
            onDone()
        }
    }

    fun panicWipeDevice(onDone: () -> Unit) {
        viewModelScope.launch {
            container.performLogoutOrWipe(panicWipe = true)
            onDone()
        }
    }
}
