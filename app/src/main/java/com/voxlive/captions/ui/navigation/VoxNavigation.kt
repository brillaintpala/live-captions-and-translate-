package com.voxlive.captions.ui.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import com.voxlive.captions.ui.theme.LucideIcons

enum class VoxTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    LIVE("live", "Live", LucideIcons.Captions),
    CONVERSE("converse", "Converse", LucideIcons.MessageSquare),
    HISTORY("history", "History", LucideIcons.Clock),
    OFFLINE("offline", "Models", LucideIcons.Download),
    SETTINGS("settings", "Settings", LucideIcons.SlidersHorizontal)
}
