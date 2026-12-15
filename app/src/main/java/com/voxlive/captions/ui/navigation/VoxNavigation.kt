package com.voxlive.captions.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

enum class VoxTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    LIVE("live", "Live", Icons.Rounded.ClosedCaption),
    CONVERSE("converse", "Converse", Icons.Rounded.Forum),
    HISTORY("history", "History", Icons.Rounded.History),
    OFFLINE("offline", "Offline", Icons.Rounded.DownloadForOffline),
    SETTINGS("settings", "Settings", Icons.Rounded.Tune)
}
