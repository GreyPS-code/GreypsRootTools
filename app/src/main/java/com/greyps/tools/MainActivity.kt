package com.greyps.tools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.greyps.tools.core.navigation.AppDestination
import com.greyps.tools.core.shell.RootShell
import com.greyps.tools.ui.apps.AppsScreen
import com.greyps.tools.ui.dashboard.DashboardScreen
import com.greyps.tools.ui.files.FilesScreen
import com.greyps.tools.ui.system.SystemScreen
import com.greyps.tools.ui.terminal.TerminalScreen
import com.greyps.tools.ui.theme.GreypsRootToolsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GreypsRootToolsTheme {
                GreypsRootToolsApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GreypsRootToolsApp() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.DASHBOARD) }
    var isRooted by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        isRooted = RootShell.isRootAvailable()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (currentDestination) {
                            AppDestination.DASHBOARD -> "Greyps Root Tools"
                            AppDestination.FILES -> "文件 / Hex / SQLite / KO"
                            AppDestination.APPS -> "应用 / Owner / 防火墙"
                            AppDestination.SYSTEM -> "系统 / 分区 / KO / 网络"
                            AppDestination.TERMINAL -> "终端 / 脚本 / 日志"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar {
                AppDestination.entries.forEach { destination ->
                    val selected = currentDestination == destination
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentDestination = destination },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = destination.label
                            )
                        },
                        label = { Text(destination.label) },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = currentDestination,
                label = "tab_crossfade"
            ) { destination ->
                when (destination) {
                    AppDestination.DASHBOARD -> DashboardScreen(
                        isRooted = isRooted,
                        onNavigate = { currentDestination = it }
                    )
                    AppDestination.FILES -> FilesScreen()
                    AppDestination.APPS -> AppsScreen()
                    AppDestination.SYSTEM -> SystemScreen()
                    AppDestination.TERMINAL -> TerminalScreen()
                }
            }
        }
    }
}
