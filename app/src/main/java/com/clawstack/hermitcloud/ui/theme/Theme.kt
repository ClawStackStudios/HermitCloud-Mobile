package com.clawstack.hermitcloud.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.clawstack.hermitcloud.data.local.ThemeAccent

@Immutable
data class HermitCustomColors(
    val bgBase: Color,
    val bgSurface: Color,
    val bgElevated: Color,
    val bgFloating: Color,
    val textMain: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val primaryAccent: Color,
    val agentAccent: Color,
    val warningBg: Color,
    val warningText: Color,
    val danger: Color,
    val success: Color,
    val isDark: Boolean
)

val LocalHermitColors = staticCompositionLocalOf<HermitCustomColors> {
    error("LocalHermitColors not provided — wrap content in HermitCloudTheme")
}

@Composable
fun HermitCloudTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeAccent: ThemeAccent = ThemeAccent.OCEAN_CYAN,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val accentColor = Color(themeAccent.hex)

    val darkScheme = darkColorScheme(
        primary = accentColor,
        onPrimary = Color(0xFF041318),
        primaryContainer = AbyssalElevatedDark,
        onPrimaryContainer = TextPrimaryDark,
        secondary = WarmAmber,
        onSecondary = Color(0xFF1C1302),
        background = AbyssalBaseDark,
        onBackground = TextPrimaryDark,
        surface = AbyssalSurfaceDark,
        onSurface = TextPrimaryDark,
        surfaceVariant = AbyssalElevatedDark,
        onSurfaceVariant = TextSecondaryDark,
        outline = AbyssalBorderDark,
        outlineVariant = AbyssalBorderStrongDark,
        error = StatusDanger,
        onError = Color.White
    )

    val lightScheme = lightColorScheme(
        primary = accentColor,
        onPrimary = Color.White,
        primaryContainer = MistElevatedLight,
        onPrimaryContainer = TextPrimaryLight,
        secondary = WarmAmberDark,
        onSecondary = Color.White,
        background = MistBaseLight,
        onBackground = TextPrimaryLight,
        surface = MistSurfaceLight,
        onSurface = TextPrimaryLight,
        surfaceVariant = MistElevatedLight,
        onSurfaceVariant = TextSecondaryLight,
        outline = MistBorderLight,
        outlineVariant = MistBorderStrongLight,
        error = StatusDanger,
        onError = Color.White
    )

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkScheme
        else -> lightScheme
    }

    val customColors = HermitCustomColors(
        bgBase = if (darkTheme) AbyssalBaseDark else MistBaseLight,
        bgSurface = if (darkTheme) AbyssalSurfaceDark else MistSurfaceLight,
        bgElevated = if (darkTheme) AbyssalElevatedDark else MistElevatedLight,
        bgFloating = if (darkTheme) AbyssalFloatingDark else MistFloatingLight,
        textMain = if (darkTheme) TextPrimaryDark else TextPrimaryLight,
        textSecondary = if (darkTheme) TextSecondaryDark else TextSecondaryLight,
        textMuted = if (darkTheme) TextMutedDark else TextMutedLight,
        borderSubtle = if (darkTheme) AbyssalBorderDark else MistBorderLight,
        borderStrong = if (darkTheme) AbyssalBorderStrongDark else MistBorderStrongLight,
        primaryAccent = accentColor,
        agentAccent = if (darkTheme) WarmAmber else WarmAmberDark,
        warningBg = if (darkTheme) WarningBannerBgDark else WarningBannerBgLight,
        warningText = if (darkTheme) WarmAmber else WarmAmberDark,
        danger = StatusDanger,
        success = StatusSuccess,
        isDark = darkTheme
    )

    CompositionLocalProvider(LocalHermitColors provides customColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
