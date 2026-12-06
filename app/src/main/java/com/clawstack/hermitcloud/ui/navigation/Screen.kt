package com.clawstack.hermitcloud.ui.navigation

sealed class Screen(val route: String) {
    data object Gateway : Screen("gateway")
    data object Timeline : Screen("timeline")
    data object Explore : Screen("explore")
    data object Albums : Screen("albums")
    data object AlbumDetail : Screen("album_detail/{albumId}") {
        fun createRoute(albumId: String): String = "album_detail/$albumId"
    }
    data object DeviceFolderDetail : Screen("device_folder/{bucketId}") {
        fun createRoute(bucketId: String): String = "device_folder/${android.net.Uri.encode(bucketId)}"
    }
    data object Lightbox : Screen("lightbox/{assetId}") {
        fun createRoute(assetId: String): String = "lightbox/${android.net.Uri.encode(assetId)}"
    }
    data object TrashBin : Screen("trash_bin")
    data object Settings : Screen("settings")
    data object SettingsProfile : Screen("settings/profile")
    data object SettingsAppearance : Screen("settings/appearance")
    data object SettingsSecurity : Screen("settings/security")
    data object SettingsServerBackup : Screen("settings/server_backup")
    data object SettingsLobsterKeys : Screen("settings/lobster_keys")
}
