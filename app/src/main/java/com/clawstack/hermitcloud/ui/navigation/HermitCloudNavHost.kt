package com.clawstack.hermitcloud.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.clawstack.hermitcloud.data.local.AppSettings
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.screens.albums.AlbumDetailScreen
import com.clawstack.hermitcloud.ui.screens.albums.AlbumsScreen
import com.clawstack.hermitcloud.ui.screens.explore.ExploreScreen
import com.clawstack.hermitcloud.ui.screens.gateway.GatewayScreen
import com.clawstack.hermitcloud.ui.screens.gateway.GatewayViewModel
import com.clawstack.hermitcloud.ui.screens.lightbox.LightboxScreen
import com.clawstack.hermitcloud.ui.screens.settings.*
import com.clawstack.hermitcloud.ui.screens.timeline.PhotosTimelineScreen
import com.clawstack.hermitcloud.ui.screens.timeline.TimelineViewModel
import com.clawstack.hermitcloud.ui.screens.trash.TrashBinScreen

@Composable
fun HermitCloudNavHost(
    navController: NavHostController,
    container: AppContainer,
    appSettings: AppSettings,
    startDestination: String,
    searchVisible: Boolean = false,
    onSelectionModeChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    fun stayLocalAfterDisconnect() {
        navController.navigate(Screen.Timeline.route) {
            popUpTo(0) { inclusive = true }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.Gateway.route) {
            val vm: GatewayViewModel = viewModel(
                factory = simpleFactory { GatewayViewModel(container) }
            )
            GatewayScreen(
                viewModel = vm,
                allowSelfSigned = appSettings.allowSelfSignedCerts,
                onBackClick = { navController.popBackStack() },
                onAuthenticated = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Screen.Timeline.route) {
                            popUpTo(Screen.Gateway.route) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(Screen.Timeline.route) {
            val vm: TimelineViewModel = viewModel(
                factory = simpleFactory { TimelineViewModel(container) }
            )
            PhotosTimelineScreen(
                viewModel = vm,
                compactGrid = appSettings.compactGrid,
                showSearch = searchVisible,
                onSelectionModeChange = onSelectionModeChange,
                onOpenAsset = { assetId ->
                    navController.navigate(Screen.Lightbox.createRoute(assetId))
                },
                onOpenProfile = { navController.navigate(Screen.Settings.route) },
                onOpenNotifications = {},
                onConnectServer = { navController.navigate(Screen.Gateway.route) }
            )
        }

        composable(Screen.Explore.route) {
            ExploreScreen(
                container = container,
                compactGrid = appSettings.compactGrid,
                showSearch = searchVisible,
                onOpenAsset = { assetId ->
                    navController.navigate(Screen.Lightbox.createRoute(assetId))
                },
                onOpenProfile = { navController.navigate(Screen.Settings.route) },
                onOpenNotifications = {}
            )
        }

        composable(Screen.Albums.route) {
            AlbumsScreen(
                container = container,
                showSearch = searchVisible,
                onOpenAlbum = { albumId ->
                    navController.navigate(Screen.AlbumDetail.createRoute(albumId))
                },
                onOpenDeviceFolder = { bucketId ->
                    navController.navigate(Screen.DeviceFolderDetail.createRoute(bucketId))
                },
                onOpenTrash = {
                    navController.navigate(Screen.TrashBin.route)
                },
                onOpenProfile = { navController.navigate(Screen.Settings.route) },
                onOpenNotifications = {}
            )
        }

        composable(Screen.TrashBin.route) {
            TrashBinScreen(
                container = container,
                compactGrid = appSettings.compactGrid,
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.AlbumDetail.route,
            arguments = listOf(navArgument("albumId") { type = NavType.StringType })
        ) { entry ->
            val albumId = entry.arguments?.getString("albumId") ?: ""
            AlbumDetailScreen(
                container = container,
                albumId = albumId,
                compactGrid = appSettings.compactGrid,
                onBackClick = { navController.popBackStack() },
                onOpenAsset = { assetId ->
                    navController.navigate(Screen.Lightbox.createRoute(assetId))
                }
            )
        }

        composable(
            route = Screen.DeviceFolderDetail.route,
            arguments = listOf(navArgument("bucketId") { type = NavType.StringType })
        ) { entry ->
            val bucketId = entry.arguments?.getString("bucketId") ?: ""
            com.clawstack.hermitcloud.ui.screens.albums.DeviceFolderDetailScreen(
                container = container,
                bucketId = bucketId,
                compactGrid = appSettings.compactGrid,
                onBackClick = { navController.popBackStack() },
                onOpenAsset = { assetId ->
                    navController.navigate(Screen.Lightbox.createRoute(assetId))
                }
            )
        }

        composable(
            route = Screen.Lightbox.route,
            arguments = listOf(navArgument("assetId") { type = NavType.StringType })
        ) { entry ->
            val assetId = entry.arguments?.getString("assetId") ?: ""
            LightboxScreen(
                container = container,
                assetId = assetId,
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(Screen.Settings.route) {
            val vm: SettingsViewModel = viewModel(
                factory = simpleFactory { SettingsViewModel(container) }
            )
            SettingsHubScreen(
                viewModel = vm,
                onNavigateProfile = { navController.navigate(Screen.SettingsProfile.route) },
                onNavigateAppearance = { navController.navigate(Screen.SettingsAppearance.route) },
                onNavigateSecurity = { navController.navigate(Screen.SettingsSecurity.route) },
                onNavigateServerBackup = { navController.navigate(Screen.SettingsServerBackup.route) },
                onLoggedOut = {}
            )
        }

        composable(Screen.SettingsProfile.route) {
            val vm: SettingsViewModel = viewModel(
                factory = simpleFactory { SettingsViewModel(container) }
            )
            SettingsProfileScreen(viewModel = vm, onBackClick = { navController.popBackStack() })
        }

        composable(Screen.SettingsAppearance.route) {
            val vm: SettingsViewModel = viewModel(
                factory = simpleFactory { SettingsViewModel(container) }
            )
            SettingsAppearanceScreen(viewModel = vm, onBackClick = { navController.popBackStack() })
        }

        composable(Screen.SettingsSecurity.route) {
            val vm: SettingsViewModel = viewModel(
                factory = simpleFactory { SettingsViewModel(container) }
            )
            SettingsSecurityScreen(
                viewModel = vm,
                onBackClick = { navController.popBackStack() },
                onPanicWipeDone = ::stayLocalAfterDisconnect
            )
        }

        composable(Screen.SettingsServerBackup.route) {
            val vm: SettingsViewModel = viewModel(
                factory = simpleFactory { SettingsViewModel(container) }
            )
            SettingsServerBackupScreen(
                viewModel = vm,
                onBackClick = { navController.popBackStack() },
                onOpenTrash = { navController.navigate(Screen.TrashBin.route) },
                onConnectServer = { navController.navigate(Screen.Gateway.route) }
            )
        }
    }
}

private inline fun <reified VM : ViewModel> simpleFactory(crossinline creator: () -> VM): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
    }
}
