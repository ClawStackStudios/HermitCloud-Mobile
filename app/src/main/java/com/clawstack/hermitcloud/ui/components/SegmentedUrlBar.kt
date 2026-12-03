package com.clawstack.hermitcloud.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

data class SegmentedEndpointState(
    val protocol: String = "https://",
    val host: String = "",
    val port: String = "6767"
) {
    fun buildBaseUrl(): String {
        val cleanHost = host.trim().trimEnd('/')
        if (cleanHost.isBlank()) return ""
        val cleanPort = port.trim()
        return if (cleanPort.isNotBlank() && !cleanHost.contains(":")) {
            "$protocol$cleanHost:$cleanPort"
        } else {
            "$protocol$cleanHost"
        }
    }

    companion object {
        fun fromRawInput(current: SegmentedEndpointState, rawHostInput: String): SegmentedEndpointState {
            var trimmed = rawHostInput.trim()
            var nextProto = current.protocol
            if (trimmed.startsWith("https://", ignoreCase = true)) {
                nextProto = "https://"
                trimmed = trimmed.substring(8)
            } else if (trimmed.startsWith("http://", ignoreCase = true)) {
                nextProto = "http://"
                trimmed = trimmed.substring(7)
            }
            trimmed = trimmed.substringBefore("/")
            return if (trimmed.contains(":")) {
                val hostPart = trimmed.substringBefore(":")
                val portPart = trimmed.substringAfter(":").filter { it.isDigit() }
                SegmentedEndpointState(
                    protocol = nextProto,
                    host = hostPart,
                    port = portPart
                )
            } else {
                current.copy(protocol = nextProto, host = trimmed)
            }
        }

        fun fromSavedUrl(savedUrl: String?): SegmentedEndpointState {
            if (savedUrl.isNullOrBlank()) return SegmentedEndpointState()
            return fromRawInput(SegmentedEndpointState(port = ""), savedUrl)
        }
    }
}

@Composable
fun SegmentedUrlBar(
    state: SegmentedEndpointState,
    allowSelfSigned: Boolean,
    onStateChange: (SegmentedEndpointState) -> Unit,
    onAllowSelfSignedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    val shape = RoundedCornerShape(10.dp)

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "CARAPACE SERVER ENDPOINT",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textMuted
        )
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Protocol pill toggle
            Box(
                modifier = Modifier
                    .height(56.dp)
                    .clip(shape)
                    .background(colors.bgElevated)
                    .border(1.dp, colors.borderStrong, shape)
                    .clickable {
                        val next = if (state.protocol == "https://") "http://" else "https://"
                        onStateChange(state.copy(protocol = next))
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = state.protocol,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.protocol == "https://") colors.primaryAccent else colors.agentAccent
                )
            }

            // Host input
            OutlinedTextField(
                value = state.host,
                onValueChange = { raw ->
                    onStateChange(SegmentedEndpointState.fromRawInput(state, raw))
                },
                placeholder = { Text("192.168.1.50 or vault.domain.tld", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                shape = shape,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
            )

            // Port input
            OutlinedTextField(
                value = state.port,
                onValueChange = { digits ->
                    onStateChange(state.copy(port = digits.filter { it.isDigit() }.take(5)))
                },
                placeholder = { Text("6767", style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                shape = shape,
                modifier = Modifier
                    .width(86.dp)
                    .heightIn(min = 56.dp)
            )
        }

        if (state.protocol == "http://") {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.warningBg)
                    .border(1.dp, colors.warningText.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "LAN HTTP Warning",
                    tint = colors.warningText,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Cleartext HTTP enabled for trusted Home-Lab LAN / Tailscale. Pixels & keys stay E2EE client-side.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warningText
                )
            }
        } else {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onAllowSelfSignedChange(!allowSelfSigned) }
            ) {
                Checkbox(
                    checked = allowSelfSigned,
                    onCheckedChange = onAllowSelfSignedChange
                )
                Text(
                    text = "Trust self-signed Home-Lab TLS certificates",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }
}
