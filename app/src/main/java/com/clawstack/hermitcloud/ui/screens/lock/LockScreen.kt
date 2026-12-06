package com.clawstack.hermitcloud.ui.screens.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.clawstack.hermitcloud.crypto.BiometricAuthManager
import com.clawstack.hermitcloud.crypto.PinAuthManager
import com.clawstack.hermitcloud.crypto.PinVerifyResult
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.components.PinPadView
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

@Composable
fun LockScreen(
    container: AppContainer,
    biometricsEnabled: Boolean,
    onFallbackLogout: () -> Unit
) {
    val colors = LocalHermitColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val hasPin = remember { container.deviceVault.hasPinConfigured() }
    val canBiometric = remember(biometricsEnabled) {
        biometricsEnabled && BiometricAuthManager.canAuthenticate(context)
    }

    var enteredPin by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showClawKeyDialog by remember { mutableStateOf(false) }
    var fallbackKeyInput by remember { mutableStateOf("") }

    fun triggerBiometric() {
        val activity = context as? FragmentActivity ?: return
        BiometricAuthManager.authenticate(
            activity = activity,
            onSuccess = {
                container.vaultLockManager.unlockWithBiometricOrPinSuccess()
            },
            onError = { msg ->
                statusMessage = msg
            }
        )
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric) {
            triggerBiometric()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgBase)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.primaryAccent.copy(alpha = 0.14f))
                    .border(1.dp, colors.primaryAccent, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Shell Locked",
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(28.dp)
                )
            }

            val hasServerSession = remember { container.deviceVault.hasConfiguredSession() }

            Text(
                text = "Shell Locked",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textMain
            )
            Text(
                text = if (hasServerSession) {
                    "@${container.deviceVault.getUsername() ?: "owner"} · Decrypted bitmaps purged from RAM"
                } else {
                    "Local Gallery · Enter PIN or Biometrics to unlock"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger
                )
            }

            if (hasPin) {
                PinPadView(
                    enteredPin = enteredPin,
                    pinLength = 6,
                    showBiometricButton = canBiometric,
                    onDigit = { digit ->
                        val next = enteredPin + digit
                        enteredPin = next
                        statusMessage = null
                        if (next.length == 6) {
                            scope.launch {
                                when (val res = PinAuthManager.verifyPin(next, container.deviceVault)) {
                                    is PinVerifyResult.Success -> {
                                        enteredPin = ""
                                        container.vaultLockManager.unlockWithBiometricOrPinSuccess()
                                    }
                                    is PinVerifyResult.Invalid -> {
                                        enteredPin = ""
                                        statusMessage = "Incorrect PIN (${res.remainingAttempts} attempts remaining)"
                                    }
                                    is PinVerifyResult.Cooldown -> {
                                        enteredPin = ""
                                        statusMessage = "Too many attempts — try again in ${res.remainingSeconds}s"
                                    }
                                    is PinVerifyResult.LockedOut -> {
                                        enteredPin = ""
                                        statusMessage = "PIN locked out — unseal with your hu- ClawKey"
                                    }
                                    is PinVerifyResult.NotConfigured -> {
                                        enteredPin = ""
                                    }
                                }
                            }
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                        }
                    },
                    onBiometricClick = ::triggerBiometric
                )
            } else if (canBiometric) {
                Button(
                    onClick = ::triggerBiometric,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unlock with Biometrics")
                }
            }

            if (hasServerSession) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    TextButton(onClick = { showClawKeyDialog = true }) {
                        Text("Use ClawKey©™", color = colors.primaryAccent)
                    }
                    TextButton(
                        onClick = {
                            container.performLogoutOrWipe(panicWipe = false)
                            onFallbackLogout()
                        }
                    ) {
                        Text("Disconnect Server", color = colors.danger)
                    }
                }
            }
        }
    }

    if (showClawKeyDialog) {
        AlertDialog(
            onDismissRequest = { showClawKeyDialog = false },
            title = { Text("Unseal with ClawKey©™") },
            text = {
                OutlinedTextField(
                    value = fallbackKeyInput,
                    onValueChange = { fallbackKeyInput = it },
                    label = { Text("hu-...") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ok = container.vaultLockManager.unlockWithClawKey(fallbackKeyInput)
                        fallbackKeyInput = ""
                        if (ok) {
                            showClawKeyDialog = false
                        } else {
                            statusMessage = "ClawKey does not match active vault owner"
                            showClawKeyDialog = false
                        }
                    }
                ) {
                    Text("Unseal")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClawKeyDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
