package com.clawstack.hermitcloud.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.crypto.RetractTimeout
import com.clawstack.hermitcloud.ui.components.PinPadView
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun SettingsSecurityScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onPanicWipeDone: () -> Unit
) {
    val settings by viewModel.appSettings.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val colors = LocalHermitColors.current

    var showPinEnrollDialog by remember { mutableStateOf(false) }
    var draftPin by remember { mutableStateOf("") }
    var showPanicConfirm by remember { mutableStateOf(false) }

    SettingsSubPageScaffold(title = "Security & Auto-Lock", onBackClick = onBackClick) {
        SwitchRowCard(
            title = "Biometric Shell Unlock",
            subtitle = "Unseal hardware-backed session keys with Fingerprint / Face",
            checked = settings.biometricsEnabled,
            onCheckedChange = viewModel::setBiometricsEnabled
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {
                    draftPin = ""
                    showPinEnrollDialog = true
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Text(if (state.hasPinConfigured) "Change 6-Digit PIN" else "Enroll 6-Digit PIN")
            }
            if (state.hasPinConfigured) {
                OutlinedButton(
                    onClick = viewModel::removePin,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Remove PIN")
                }
            }
        }

        Text("Auto-Lock Shell Timeout", fontWeight = FontWeight.SemiBold, color = colors.textMain)
        val currentTimeout = RetractTimeout.fromMillis(settings.retractTimeoutMs)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (option in RetractTimeout.entries) {
                val selected = option == currentTimeout
                val shape = RoundedCornerShape(10.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.bgSurface)
                        .border(1.dp, if (selected) colors.primaryAccent else colors.borderSubtle, shape)
                        .clickable { viewModel.setRetractTimeout(option) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { viewModel.setRetractTimeout(option) }
                    )
                    Text(option.label, style = MaterialTheme.typography.bodyMedium, color = colors.textMain)
                }
            }
        }

        SwitchRowCard(
            title = "Allow Screenshots (Disable FLAG_SECURE)",
            subtitle = "Off by default in release builds to protect decrypted pixels in Recents",
            checked = settings.allowScreenCapture,
            onCheckedChange = viewModel::setAllowScreenCapture
        )

        Button(
            onClick = { showPanicConfirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
        ) {
            Text("Panic Wipe Local Vault & Keys", fontWeight = FontWeight.Bold)
        }
    }

    if (showPinEnrollDialog) {
        AlertDialog(
            onDismissRequest = { showPinEnrollDialog = false },
            title = { Text("Set 6-Digit Vault PIN") },
            text = {
                PinPadView(
                    enteredPin = draftPin,
                    pinLength = 6,
                    onDigit = { ch ->
                        val next = draftPin + ch
                        draftPin = next
                        if (next.length == 6) {
                            viewModel.enrollPin(next)
                            draftPin = ""
                            showPinEnrollDialog = false
                        }
                    },
                    onBackspace = {
                        if (draftPin.isNotEmpty()) draftPin = draftPin.dropLast(1)
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { showPinEnrollDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPanicConfirm) {
        AlertDialog(
            onDismissRequest = { showPanicConfirm = false },
            title = { Text("Execute Local Panic Wipe?") },
            text = {
                Text("Zeroizes RAM keys, deletes EncryptedSharedPreferences, purges SQLCipher Room database, and unlinks cached .enc thumbnails on this device. Server vault remains intact.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPanicConfirm = false
                        viewModel.panicWipeDevice(onPanicWipeDone)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                ) {
                    Text("Wipe Device Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPanicConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SettingsLobsterKeysScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalHermitColors.current
    val clipboard = LocalClipboardManager.current

    var showMintModal by remember { mutableStateOf(false) }
    var agentName by remember { mutableStateOf("") }
    var canWrite by remember { mutableStateOf(true) }
    var canEdit by remember { mutableStateOf(true) }
    var canDelete by remember { mutableStateOf(false) }

    SettingsSubPageScaffold(title = "LobsterKeys©™ (lb-)", onBackClick = onBackClick) {
        Text(
            text = "Scoped Layer-2 agent keys can curate albums, #tags, and dates — they NEVER receive unwrapped FEKs, pixels, ThumbHashes, or GPS.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        Button(
            onClick = { showMintModal = true },
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.agentAccent,
                contentColor = MaterialTheme.colorScheme.onSecondary
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Mint Scoped LobsterKey©™", fontWeight = FontWeight.SemiBold)
        }

        for (key in state.lobsterKeys) {
            val shape = RoundedCornerShape(12.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.bgSurface)
                    .border(1.dp, colors.borderSubtle, shape)
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(key.name, fontWeight = FontWeight.SemiBold, color = colors.textMain)
                    Text(
                        text = "${key.keyFingerprint.ifBlank { "SHA-256 Hash-Only" }} · " +
                            if (key.revokedAt != null) "REVOKED" else "ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (key.revokedAt != null) colors.danger else colors.agentAccent
                    )
                }
                if (key.revokedAt == null) {
                    TextButton(onClick = { viewModel.revokeLobsterKey(key.id) }) {
                        Text("Revoke", color = colors.warningText)
                    }
                }
                IconButton(onClick = { viewModel.deleteLobsterKey(key.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Key", tint = colors.danger)
                }
            }
        }
    }

    if (showMintModal) {
        AlertDialog(
            onDismissRequest = { showMintModal = false },
            title = { Text("Mint Scoped LobsterKey©™") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = agentName,
                        onValueChange = { agentName = it },
                        label = { Text("Agent Label (e.g. AlbumCurator)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = canWrite, onCheckedChange = { canWrite = it })
                        Text("Allow Album Creation (canWrite)")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = canEdit, onCheckedChange = { canEdit = it })
                        Text("Allow Tag & Date Edits (canEdit)")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = canDelete, onCheckedChange = { canDelete = it })
                        Text("Allow Quarantine Trash (canDelete)")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (agentName.isNotBlank()) {
                            viewModel.mintLobsterKey(
                                name = agentName,
                                canRead = true,
                                canWrite = canWrite,
                                canEdit = canEdit,
                                canDelete = canDelete
                            )
                            agentName = ""
                            showMintModal = false
                        }
                    }
                ) {
                    Text("Mint lb- Key")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMintModal = false }) { Text("Cancel") }
            }
        )
    }

    val minted = state.newlyMintedKey
    if (minted?.plaintextKey != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissNewlyMintedKey,
            title = { Text("Copy One-Time LobsterKey©™") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Shown once — HermitCloud stores only its SHA-256 hash at rest.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warningText
                    )
                    Text(
                        text = minted.plaintextKey,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.agentAccent
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(minted.plaintextKey))
                        viewModel.dismissNewlyMintedKey()
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy & Close")
                }
            }
        )
    }
}
