package com.clawstack.hermitcloud

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.clawstack.hermitcloud.crypto.RetractTimeout
import com.clawstack.hermitcloud.data.local.AppSettings
import com.clawstack.hermitcloud.data.local.ThemeMode
import com.clawstack.hermitcloud.ui.components.FloatingBottomNavRow
import com.clawstack.hermitcloud.ui.components.FloatingNavTab
import com.clawstack.hermitcloud.ui.components.NotificationsModal
import com.clawstack.hermitcloud.ui.components.ProfileSlideDrawer
import com.clawstack.hermitcloud.ui.navigation.HermitCloudNavHost
import com.clawstack.hermitcloud.ui.navigation.Screen
import com.clawstack.hermitcloud.ui.screens.lock.LockScreen
import com.clawstack.hermitcloud.ui.theme.HermitCloudTheme
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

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
            val unreadCount by remember(hasActiveSession) {
                container.notificationRepository.observeUnreadCount()
            }.collectAsState(initial = 0)

            val darkTheme = when (appSettings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(hasActiveSession, isLocked) {
                if (hasActiveSession && !isLocked) {
                    container.notificationRepository.syncNotifications()
                }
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

                var isSelectionMode by remember { mutableStateOf(false) }
                var searchVisible by remember { mutableStateOf(false) }
                var showProfileDrawer by remember { mutableStateOf(false) }
                var showNotificationsModal by remember { mutableStateOf(false) }

                LaunchedEffect(currentRoute) {
                    isSelectionMode = false
                    searchVisible = false
                    showProfileDrawer = false
                    showNotificationsModal = false
                }

                LaunchedEffect(isLocked) {
                    if (isLocked) {
                        showProfileDrawer = false
                        showNotificationsModal = false
                    }
                }

                BackHandler(enabled = showProfileDrawer && !isLocked) {
                    showProfileDrawer = false
                }

                BackHandler(enabled = showNotificationsModal && !isLocked) {
                    showNotificationsModal = false
                }

                val tabs = listOf(
                    FloatingNavTab(Screen.Timeline.route, "Photos", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
                    FloatingNavTab(Screen.Explore.route, "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
                    FloatingNavTab(Screen.Albums.route, "Albums", Icons.Filled.Collections, Icons.Outlined.Collections)
                )

                val showBottomBar = !isLocked && !isSelectionMode && tabs.any { it.route == currentRoute }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = colors.bgBase,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        HermitCloudNavHost(
                            navController = navController,
                            container = container,
                            appSettings = appSettings,
                            startDestination = Screen.Timeline.route,
                            searchVisible = searchVisible,
                            unreadCount = unreadCount,
                            onSelectionModeChange = { isSelectionMode = it },
                            onOpenProfile = { showProfileDrawer = true },
                            onOpenNotifications = { showNotificationsModal = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )

                        FloatingBottomNavRow(
                            tabs = tabs,
                            currentRoute = currentRoute,
                            visible = showBottomBar,
                            searchActive = searchVisible,
                            onSelectTab = { route ->
                                navController.navigate(route) {
                                    popUpTo(Screen.Timeline.route) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onToggleSearch = { searchVisible = !searchVisible },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        ProfileSlideDrawer(
                            visible = showProfileDrawer && !isLocked,
                            container = container,
                            appSettings = appSettings,
                            onDismiss = { showProfileDrawer = false },
                            onConnectServer = { navController.navigate(Screen.Gateway.route) },
                            onNavigateProfile = { navController.navigate(Screen.SettingsProfile.route) },
                            onNavigateAppearance = { navController.navigate(Screen.SettingsAppearance.route) },
                            onNavigateSecurity = { navController.navigate(Screen.SettingsSecurity.route) },
                            onNavigateServerBackup = { navController.navigate(Screen.SettingsServerBackup.route) },
                            onNavigateTrash = { navController.navigate(Screen.TrashBin.route) }
                        )

                        NotificationsModal(
                            visible = showNotificationsModal && !isLocked,
                            container = container,
                            onDismiss = { showNotificationsModal = false },
                            onNavigateTarget = { targetType ->
                                when (targetType) {
                                    "share" -> navController.navigate(Screen.Albums.route)
                                    "trash" -> navController.navigate(Screen.TrashBin.route)
                                    "settings_profile" -> navController.navigate(Screen.SettingsProfile.route)
                                    "settings_security" -> navController.navigate(Screen.SettingsSecurity.route)
                                }
                            }
                        )

                        if (isLocked) {
                            LockScreen(
                                container = container,
                                biometricsEnabled = appSettings.biometricsEnabled,
                                onFallbackLogout = {
                                    navController.navigate(Screen.Timeline.route) {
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
