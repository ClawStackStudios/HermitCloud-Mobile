package com.clawstack.hermitcloud.ui.screens.gateway

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.crypto.ClawCrypto
import com.clawstack.hermitcloud.ui.components.SegmentedUrlBar
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import java.nio.charset.StandardCharsets

@Composable
fun GatewayScreen(
    viewModel: GatewayViewModel,
    allowSelfSigned: Boolean,
    onAuthenticated: () -> Unit,
    onBackClick: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalHermitColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showRawKey by remember { mutableStateOf(false) }

    val openIdentityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    String(it.readBytes(), StandardCharsets.UTF_8)
                } ?: ""
                viewModel.onIdentityFileLoaded(raw)
            }
        }
    }

    val saveIdentityLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = state.pendingHatchPayload
        if (uri != null && payload != null) {
            val written = runCatching {
                val jsonBytes = ClawCrypto.serializeIdentityJson(payload).toByteArray(StandardCharsets.UTF_8)
                context.contentResolver.openOutputStream(uri)?.use { it.write(jsonBytes) }
                true
            }.getOrDefault(false)
            if (written) {
                viewModel.confirmHatchBackupSaved()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgBase)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBackClick != null) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Settings",
                        tint = colors.textMain
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.primaryAccent.copy(alpha = 0.16f))
                    .border(1.dp, colors.primaryAccent, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = "HermitCloud",
                    tint = colors.primaryAccent
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "HermitCloud©™",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMain
                )
                Text(
                    text = "Zero-Knowledge Chronological Photo Vault · Zero ML",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        // Endpoint Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.bgSurface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            SegmentedUrlBar(
                state = state.endpoint,
                allowSelfSigned = allowSelfSigned,
                onStateChange = viewModel::updateEndpoint,
                onAllowSelfSignedChange = viewModel::setAllowSelfSigned
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = viewModel::probeServer,
                    enabled = !state.isLoading,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Connection")
                }

                if (state.serverHealthLabel != null) {
                    Text(
                        text = state.serverHealthLabel!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.success
                    )
                }
            }
        }

        // Mode Tabs (Claw In vs Hatch Identity)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            TabPillButton(
                label = "Claw In",
                selected = state.activeTab == GatewayTab.CLAW_IN,
                onClick = { viewModel.selectTab(GatewayTab.CLAW_IN) },
                modifier = Modifier.weight(1f)
            )
            TabPillButton(
                label = "Hatch Identity",
                selected = state.activeTab == GatewayTab.HATCH,
                onClick = { viewModel.selectTab(GatewayTab.HATCH) },
                modifier = Modifier.weight(1f)
            )
        }

        // Error Banner
        if (!state.errorMessage.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.danger.copy(alpha = 0.14f))
                    .border(1.dp, colors.danger.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(12.dp)
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = state.errorMessage!!, style = MaterialTheme.typography.bodySmall, color = colors.danger)
            }
        }

        // Active Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.bgSurface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.activeTab == GatewayTab.CLAW_IN) {
                OutlinedButton(
                    onClick = { openIdentityLauncher.launch("*/*") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(state.importedIdentityLabel ?: "Upload Identity File (.json)")
                }

                OutlinedTextField(
                    value = state.clawKeyInput,
                    onValueChange = viewModel::updateClawKeyInput,
                    label = { Text("ClawKey©™ (hu-...)") },
                    singleLine = true,
                    visualTransformation = if (showRawKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showRawKey = !showRawKey }) {
                            Icon(
                                imageVector = if (showRawKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showRawKey) "Hide ClawKey" else "Show ClawKey"
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                val keyValid = ClawCrypto.isValidClawKey(state.clawKeyInput)
                Button(
                    onClick = { viewModel.submitClawIn(onAuthenticated) },
                    enabled = !state.isLoading && keyValid,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Key, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Claw In to Vault", fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                val pending = state.pendingHatchPayload
                if (pending == null) {
                    OutlinedTextField(
                        value = state.hatchUsername,
                        onValueChange = { viewModel.updateHatchFields(username = it) },
                        label = { Text("USERNAME *") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.hatchDisplayName,
                        onValueChange = { viewModel.updateHatchFields(displayName = it) },
                        label = { Text("DISPLAY NAME (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.inviteToken,
                        onValueChange = { viewModel.updateHatchFields(invite = it) },
                        label = { Text("INVITE TOKEN (inv_... if required)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = viewModel::generateHatchIdentityPreview,
                        enabled = !state.isLoading && state.hatchUsername.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Text("Mint Sovereign ClawKey©™", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text(
                        text = "Save Your Sovereign ClawKey©™",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textMain
                    )
                    Text(
                        text = "The server NEVER receives this hu- key. If lost, encrypted photos cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warningText
                    )
                    SelectionBox(
                        text = if (showRawKey) pending.token else "hu-••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••••",
                        onToggleShow = { showRawKey = !showRawKey },
                        onCopy = { clipboard.setText(AnnotatedString(pending.token)) }
                    )
                    OutlinedButton(
                        onClick = { saveIdentityLauncher.launch(ClawCrypto.identityFileName(pending.username)) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (state.backupSavedConfirmed) "Identity Backup Saved ✓" else "Save .json Identity Backup *")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = viewModel::cancelPendingHatch,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                        ) {
                            Text("Back")
                        }
                        Button(
                            onClick = { viewModel.finalizeHatchAndClawIn(onAuthenticated) },
                            enabled = state.backupSavedConfirmed && !state.isLoading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(2f)
                                .heightIn(min = 50.dp)
                        ) {
                            Text("Complete Hatch & Claw In")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    val shape = RoundedCornerShape(10.dp)
    Button(
        onClick = onClick,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) colors.primaryAccent else colors.bgSurface,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else colors.textSecondary
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, if (selected) colors.primaryAccent else colors.borderSubtle, shape)
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SelectionBox(
    text: String,
    onToggleShow: () -> Unit,
    onCopy: () -> Unit
) {
    val colors = LocalHermitColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.bgElevated)
            .border(1.dp, colors.borderStrong, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            color = colors.primaryAccent,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onToggleShow) {
            Icon(Icons.Default.Visibility, contentDescription = "Toggle key visibility", tint = colors.textSecondary)
        }
        IconButton(onClick = onCopy) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy ClawKey", tint = colors.textSecondary)
        }
    }
}
