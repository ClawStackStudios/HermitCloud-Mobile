package com.clawstack.hermitcloud.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun PinPadView(
    enteredPin: String,
    pinLength: Int = 6,
    showBiometricButton: Boolean = false,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onBiometricClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {
        // PIN dot indicators
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 16.dp)
        ) {
            repeat(pinLength) { idx ->
                val filled = idx < enteredPin.length
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (filled) colors.primaryAccent else colors.bgElevated)
                        .border(1.dp, if (filled) colors.primaryAccent else colors.borderStrong, CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf(if (showBiometricButton) "BIO" else "", "0", "DEL")
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in rows) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (key in row) {
                        when (key) {
                            "" -> Spacer(modifier = Modifier.size(68.dp))
                            "BIO" -> {
                                PinKeyButton(
                                    onClick = { onBiometricClick?.invoke() }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = "Unlock with Biometrics",
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            "DEL" -> {
                                PinKeyButton(onClick = onBackspace) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = "Backspace",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            else -> {
                                PinKeyButton(
                                    onClick = {
                                        if (enteredPin.length < pinLength) {
                                            onDigit(key[0])
                                        }
                                    }
                                ) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textMain
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = LocalHermitColors.current
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderSubtle, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
