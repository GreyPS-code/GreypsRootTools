package com.greyps.tools.ui.dashboard

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.greyps.tools.core.navigation.AppDestination
import com.greyps.tools.core.shell.RootShell
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    isRooted: Boolean?,
    onNavigate: (AppDestination) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selinux by remember { mutableStateOf("读取中...") }
    var kernel by remember { mutableStateOf("读取中...") }
    var batteryInfo by remember { mutableStateOf("读取中...") }
    var topActivity by remember { mutableStateOf("读取中...") }
    var slotInfo by remember { mutableStateOf("未知") }

    fun refreshStats() {
        scope.launch {
            kernel = RootShell.exec("uname -r", asRoot = false).outText.ifBlank { "未知" }
            selinux = RootShell.exec("getenforce", asRoot = isRooted == true).outText.ifBlank { "未知" }
            slotInfo = RootShell.exec("getprop ro.boot.slot_suffix", asRoot = false).outText.trim().ifBlank { "非 A/B 分区" }
            val cap = RootShell.exec("cat /sys/class/power_supply/battery/capacity", asRoot = isRooted == true).outText.trim()
            val tempRaw = RootShell.exec("cat /sys/class/power_supply/battery/temp", asRoot = isRooted == true).outText.trim().toIntOrNull()
            val temp = if (tempRaw != null) "${tempRaw / 10.0}℃" else "未知"
            batteryInfo = "${cap.ifBlank { "?" }}%  温度: $temp"
            topActivity = RootShell.exec("dumpsys activity top | grep ACTIVITY | tail -n 1", asRoot = isRooted == true)
                .outText.trim().ifBlank { "需 Root 权限读取" }
        }
    }

    LaunchedEffect(isRooted) { refreshStats() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = when (isRooted) {
                        true -> Icons.Rounded.CheckCircle
                        false -> Icons.Rounded.Error
                        null -> Icons.Rounded.HourglassTop
                    },
                    contentDescription = null,
                    tint = when (isRooted) {
                        true -> MaterialTheme.colorScheme.primary
                        false -> MaterialTheme.colorScheme.error
                        null -> MaterialTheme.colorScheme.outline
                    }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Root 状态", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when (isRooted) {
                            true -> "已获取 Root 权限 (uid=0)"
                            false -> "未获取到 Root 权限"
                            null -> "正在检测..."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                TextButton(onClick = { refreshStats() }) { Text("刷新") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("设备与内核", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text("型号：${Build.MANUFACTURER} ${Build.MODEL}")
                Text("Android：${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                Text("ABI：${Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"}")
                Text("内核：$kernel")
                Text("SELinux：$selinux")
                Text("活动槽位：$slotInfo")
                Text("电池：$batteryInfo")
                Text("顶层 Activity：$topActivity", style = MaterialTheme.typography.bodySmall)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("快捷入口", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigate(AppDestination.FILES) }, modifier = Modifier.weight(1f)) { Text("文件/Hex/KO") }
                    OutlinedButton(onClick = { onNavigate(AppDestination.APPS) }, modifier = Modifier.weight(1f)) { Text("应用/防火墙") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigate(AppDestination.SYSTEM) }, modifier = Modifier.weight(1f)) { Text("分区/模块/KO") }
                    OutlinedButton(onClick = { onNavigate(AppDestination.TERMINAL) }, modifier = Modifier.weight(1f)) { Text("终端/脚本/日志") }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("高级电源菜单", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("reboot", true) } }, modifier = Modifier.weight(1f), enabled = isRooted == true) { Text("重启") }
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("killall zygote", true) } }, modifier = Modifier.weight(1f), enabled = isRooted == true) { Text("软重启") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("reboot recovery", true) } }, modifier = Modifier.weight(1f), enabled = isRooted == true) { Text("Recovery") }
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("reboot bootloader", true) } }, modifier = Modifier.weight(1f), enabled = isRooted == true) { Text("Bootloader") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("reboot fastboot", true) } }, modifier = Modifier.weight(1f), enabled = isRooted == true) { Text("Fastbootd") }
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("reboot -p", true) } }, modifier = Modifier.weight(1f), enabled = isRooted == true) { Text("关机") }
                }
            }
        }
    }
}
