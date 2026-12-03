package com.clawstack.hermitcloud.ui.screens.gateway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clawstack.hermitcloud.crypto.AssetStreamCrypto
import com.clawstack.hermitcloud.crypto.ClawCrypto
import com.clawstack.hermitcloud.crypto.IdentityFilePayload
import com.clawstack.hermitcloud.crypto.ShellCryptionEngine
import com.clawstack.hermitcloud.data.remote.models.RegisterRequestDto
import com.clawstack.hermitcloud.data.remote.models.SignupStatusDto
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.components.SegmentedEndpointState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class GatewayTab { CLAW_IN, HATCH }

data class GatewayUiState(
    val endpoint: SegmentedEndpointState = SegmentedEndpointState(),
    val activeTab: GatewayTab = GatewayTab.CLAW_IN,
    val clawKeyInput: String = "",
    val importedIdentityLabel: String? = null,
    val hatchUsername: String = "",
    val hatchDisplayName: String = "",
    val inviteToken: String = "",
    val pendingHatchPayload: IdentityFilePayload? = null,
    val backupSavedConfirmed: Boolean = false,
    val signupStatus: SignupStatusDto? = null,
    val serverHealthLabel: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class GatewayViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        GatewayUiState(
            endpoint = SegmentedEndpointState.fromSavedUrl(container.deviceVault.getServerUrl())
        )
    )
    val uiState: StateFlow<GatewayUiState> = _uiState.asStateFlow()

    fun updateEndpoint(next: SegmentedEndpointState) {
        _uiState.update { it.copy(endpoint = next, errorMessage = null, serverHealthLabel = null) }
    }

    fun selectTab(tab: GatewayTab) {
        _uiState.update { it.copy(activeTab = tab, errorMessage = null) }
        if (tab == GatewayTab.HATCH && _uiState.value.signupStatus == null && _uiState.value.endpoint.host.isNotBlank()) {
            probeServer()
        }
    }

    fun updateClawKeyInput(raw: String) {
        _uiState.update {
            it.copy(clawKeyInput = raw, importedIdentityLabel = null, errorMessage = null)
        }
    }

    fun onIdentityFileLoaded(rawText: String) {
        try {
            val parsed = ClawCrypto.parseIdentityInput(rawText)
            val label = if (parsed.username.isNotBlank()) {
                "Loaded identity: @${parsed.username}"
            } else {
                "Loaded 67-char hu- ClawKey"
            }
            _uiState.update {
                it.copy(
                    clawKeyInput = parsed.token,
                    importedIdentityLabel = label,
                    errorMessage = null
                )
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = e.message ?: "Invalid identity file") }
        }
    }

    fun updateHatchFields(username: String? = null, displayName: String? = null, invite: String? = null) {
        _uiState.update { prev ->
            prev.copy(
                hatchUsername = username ?: prev.hatchUsername,
                hatchDisplayName = displayName ?: prev.hatchDisplayName,
                inviteToken = invite ?: prev.inviteToken,
                errorMessage = null
            )
        }
    }

    fun setAllowSelfSigned(allow: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAllowSelfSignedCerts(allow)
        }
    }

    fun probeServer() {
        val baseUrl = _uiState.value.endpoint.buildBaseUrl()
        if (baseUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter your HermitCloud server host first") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val health = container.apiClient.getHealth(baseUrl)
                val signup = container.apiClient.getSignupStatus(
                    baseUrlOverride = baseUrl,
                    inviteToken = _uiState.value.inviteToken.ifBlank { null }
                )
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        signupStatus = signup,
                        serverHealthLabel = "${health.service} v${health.version} · Zero-ML=${!health.machineLearning}"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        serverHealthLabel = null,
                        errorMessage = e.message ?: "Unable to reach HermitCloud Carapace API"
                    )
                }
            }
        }
    }

    fun submitClawIn(onSuccess: () -> Unit) {
        val state = _uiState.value
        val baseUrl = state.endpoint.buildBaseUrl()
        if (baseUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Configure your Carapace server endpoint first") }
            return
        }
        val cleanKey = ClawCrypto.cleanKeyString(state.clawKeyInput)
        if (!ClawCrypto.isValidClawKey(cleanKey)) {
            _uiState.update { it.copy(errorMessage = "ClawKey must be 67 chars starting with hu-") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val keyHash = ClawCrypto.sha256Hex(cleanKey)
                val exchange = container.apiClient.exchangeToken(baseUrl, keyHash)
                val ownerUuid = exchange.user.uuid
                val shellKey = ShellCryptionEngine.deriveShellKey(cleanKey, ownerUuid)
                val dedupKey = AssetStreamCrypto.deriveDedupKey(cleanKey, ownerUuid)

                container.deviceVault.saveSession(
                    token = exchange.token,
                    serverUrl = baseUrl,
                    ownerUuid = ownerUuid,
                    username = exchange.user.username,
                    hashedKey = keyHash,
                    shellKey = shellKey,
                    dedupKey = dedupKey
                )
                shellKey.fill(0)
                dedupKey.fill(0)

                container.vaultLockManager.markUnlocked()
                container.notifySessionChanged()
                launch { container.vaultRepository.syncVault() }

                _uiState.update { it.copy(isLoading = false, clawKeyInput = "") }
                onSuccess()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "Claw In failed")
                }
            }
        }
    }

    fun generateHatchIdentityPreview() {
        val username = _uiState.value.hatchUsername.trim()
        if (!Regex("^[a-zA-Z0-9_-]{2,32}$").matches(username)) {
            _uiState.update {
                it.copy(errorMessage = "Username must be 2–32 letters, numbers, underscores, or hyphens")
            }
            return
        }
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val payload = IdentityFilePayload(
            username = username,
            uuid = ClawCrypto.generateUuid(),
            token = ClawCrypto.generateClawKey(),
            createdAt = isoFmt.format(Date())
        )
        _uiState.update {
            it.copy(
                pendingHatchPayload = payload,
                backupSavedConfirmed = false,
                errorMessage = null
            )
        }
    }

    fun confirmHatchBackupSaved() {
        _uiState.update { it.copy(backupSavedConfirmed = true, errorMessage = null) }
    }

    fun cancelPendingHatch() {
        _uiState.update { it.copy(pendingHatchPayload = null, backupSavedConfirmed = false) }
    }

    fun finalizeHatchAndClawIn(onSuccess: () -> Unit) {
        val state = _uiState.value
        val baseUrl = state.endpoint.buildBaseUrl()
        val payload = state.pendingHatchPayload ?: return
        if (baseUrl.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Configure your Carapace server endpoint first") }
            return
        }
        if (!state.backupSavedConfirmed) {
            _uiState.update { it.copy(errorMessage = "Save your .json Identity File backup before continuing") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val keyHash = ClawCrypto.sha256Hex(payload.token)
                container.apiClient.registerOwner(
                    baseUrl = baseUrl,
                    payload = RegisterRequestDto(
                        uuid = payload.uuid,
                        username = payload.username,
                        keyHash = keyHash,
                        displayName = state.hatchDisplayName.trim().ifBlank { null },
                        inviteToken = state.inviteToken.trim().ifBlank { null }
                    )
                )
                val exchange = container.apiClient.exchangeToken(baseUrl, keyHash)
                val shellKey = ShellCryptionEngine.deriveShellKey(payload.token, payload.uuid)
                val dedupKey = AssetStreamCrypto.deriveDedupKey(payload.token, payload.uuid)

                container.deviceVault.saveSession(
                    token = exchange.token,
                    serverUrl = baseUrl,
                    ownerUuid = payload.uuid,
                    username = payload.username,
                    hashedKey = keyHash,
                    shellKey = shellKey,
                    dedupKey = dedupKey
                )
                shellKey.fill(0)
                dedupKey.fill(0)

                container.vaultLockManager.markUnlocked()
                container.notifySessionChanged()
                _uiState.update {
                    it.copy(isLoading = false, pendingHatchPayload = null, backupSavedConfirmed = false)
                }
                onSuccess()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "Identity hatch failed")
                }
            }
        }
    }
}
