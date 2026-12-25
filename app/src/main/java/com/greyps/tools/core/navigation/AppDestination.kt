package com.greyps.tools.core.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "概览", Icons.Rounded.Dashboard),
    FILES("files", "文件", Icons.Rounded.Folder),
    APPS("apps", "应用", Icons.Rounded.Apps),
    SYSTEM("system", "系统", Icons.Rounded.Tune),
    TERMINAL("terminal", "终端", Icons.Rounded.Terminal)
}
