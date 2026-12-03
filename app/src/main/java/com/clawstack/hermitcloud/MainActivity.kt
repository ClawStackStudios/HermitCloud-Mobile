package com.clawstack.hermitcloud

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.clawstack.hermitcloud.crypto.RetractTimeout
import com.clawstack.hermitcloud.data.local.AppSettings
import com.clawstack.hermitcloud.data.local.ThemeMode
import com.clawstack.hermitcloud.ui.navigation.HermitCloudNavHost
import com.clawstack.hermitcloud.ui.navigation.Screen
import com.clawstack.hermitcloud.ui.screens.lock.LockScreen
import com.clawstack.hermitcloud.ui.theme.HermitCloudTheme
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (!BuildConfig.DEBUG) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }

        val container = (application as HermitCloudApp).container

        setContent {
            val appSettings by container.settingsRepository.settingsFlow.collectAsState(
                initial = AppSettings()
            )
            val hasActiveSession by container.hasActiveSession.collectAsState()
            val isLocked by container.vaultLockManager.isLocked.collectAsState()

            val darkTheme = when (appSettings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(appSettings.retractTimeoutMs) {
                container.vaultLockManager.retractTimeout =
                    RetractTimeout.fromMillis(appSettings.retractTimeoutMs)
            }

            LaunchedEffect(appSettings.allowScreenCapture) {
                if (appSettings.allowScreenCapture) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else if (!BuildConfig.DEBUG) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                }
            }

            HermitCloudTheme(
                darkTheme = darkTheme,
                themeAccent = appSettings.themeAccent,
                dynamicColor = appSettings.dynamicColors
            ) {
                val colors = LocalHermitColors.current
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route

                val tabs = listOf(
                    BottomNavTab(Screen.Timeline.route, "Photos", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
                    BottomNavTab(Screen.Explore.route, "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
                    BottomNavTab(Screen.Albums.route, "Albums", Icons.Filled.Collections, Icons.Outlined.Collections),
                    BottomNavTab(Screen.Settings.route, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
                )

                val showBottomBar = hasActiveSession &&
                    !isLocked &&
                    tabs.any { it.route == currentRoute }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = colors.bgBase,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (showBottomBar) {
                            Surface(color = colors.bgSurface) {
                                Column(modifier = Modifier.navigationBarsPadding()) {
                                    HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)
                                    NavigationBar(
                                        containerColor = colors.bgSurface,
                                        tonalElevation = 0.dp,
                                        windowInsets = WindowInsets(0, 0, 0, 0),
                                        modifier = Modifier.height(72.dp)
                                    ) {
                                        for (tab in tabs) {
                                            val selected = currentRoute == tab.route
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = {
                                                    navController.navigate(tab.route) {
                                                        popUpTo(Screen.Timeline.route) {
                                                            saveState = true
                                                        }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = { Text(tab.label) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = colors.primaryAccent,
                                                    selectedTextColor = colors.textMain,
                                                    indicatorColor = colors.primaryAccent.copy(alpha = 0.16f),
                                                    unselectedIconColor = colors.textMuted,
                                                    unselectedTextColor = colors.textMuted
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    val startDest = if (container.deviceVault.hasConfiguredSession()) {
                        Screen.Timeline.route
                    } else {
                        Screen.Gateway.route
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        HermitCloudNavHost(
                            navController = navController,
                            container = container,
                            appSettings = appSettings,
                            startDestination = startDest,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )

                        if (isLocked && hasActiveSession) {
                            LockScreen(
                                container = container,
                                biometricsEnabled = appSettings.biometricsEnabled,
                                onFallbackLogout = {
                                    navController.navigate(Screen.Gateway.route) {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        (application as? HermitCloudApp)?.container?.vaultLockManager?.onAppBackgrounded()
    }

    override fun onResume() {
        super.onResume()
        (application as? HermitCloudApp)?.container?.vaultLockManager?.onAppForegrounded()
    }
}
