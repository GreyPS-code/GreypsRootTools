package com.greyps.tools.ui.apps

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.greyps.tools.core.shell.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppSectionTab(val label: String) {
    APPS("应用"),
    DEVICE_OWNER("Owner/Admin"),
    FIREWALL("防火墙"),
    USERS("多用户")
}

enum class AppFilter(val label: String) {
    USER("用户"), SYSTEM("系统"), DISABLED("已冻结"), ALL("全部")
}

data class AppItem(
    val label: String,
    val packageName: String,
    val versionName: String,
    val uid: Int,
    val sourceDir: String,
    val dataDir: String,
    val isSystem: Boolean,
    val enabled: Boolean,
    val icon: ImageBitmap?
)

@Composable
fun AppsScreen() {
    var activeTab by remember { mutableStateOf(AppSectionTab.APPS) }
    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = activeTab.ordinal) {
            AppSectionTab.entries.forEach { tab ->
                Tab(selected = activeTab == tab, onClick = { activeTab = tab }, text = { Text(tab.label, maxLines = 1) })
            }
        }
        when (activeTab) {
            AppSectionTab.APPS -> AppsListSection()
            AppSectionTab.DEVICE_OWNER -> DeviceOwnerSection()
            AppSectionTab.FIREWALL -> FirewallSection()
            AppSectionTab.USERS -> MultiUserSection()
        }
    }
}

@Composable
private fun AppsListSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.USER) }
    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedApp by remember { mutableStateOf<AppItem?>(null) }
    var detailOutput by remember { mutableStateOf<Pair<String, String>?>(null) }
    var componentPkg by remember { mutableStateOf<String?>(null) }

    suspend fun refreshApps() {
        loading = true
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) PackageManager.MATCH_DISABLED_COMPONENTS else 0
            pm.getInstalledApplications(flags).map { info ->
                val pkgInfo = runCatching { pm.getPackageInfo(info.packageName, 0) }.getOrNull()
                val iconBitmap = runCatching { pm.getApplicationIcon(info).toBitmap(96, 96).asImageBitmap() }.getOrNull()
                AppItem(
                    label = pm.getApplicationLabel(info).toString(),
                    packageName = info.packageName,
                    versionName = pkgInfo?.versionName ?: "?",
                    uid = info.uid,
                    sourceDir = info.sourceDir ?: "",
                    dataDir = info.dataDir ?: "",
                    isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    enabled = info.enabled,
                    icon = iconBitmap
                )
            }.sortedBy { it.label.lowercase() }
        }
        loading = false
    }

    LaunchedEffect(Unit) { refreshApps() }

    val filtered = apps.filter { app ->
        val matchFilter = when (filter) {
            AppFilter.USER -> !app.isSystem
            AppFilter.SYSTEM -> app.isSystem
            AppFilter.DISABLED -> !app.enabled
            AppFilter.ALL -> true
        }
        matchFilter && (query.isBlank() || app.label.contains(query, true) || app.packageName.contains(query, true))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("搜索应用/包名") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppFilter.entries.forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }) }
            AssistChip(onClick = {
                val pkg = query.trim()
                if (pkg.isNotEmpty()) scope.launch {
                    val res = RootShell.exec("cmd package install-existing $pkg", true)
                    Toast.makeText(context, res.outText.ifBlank { res.errText }, Toast.LENGTH_LONG).show()
                    refreshApps()
                }
            }, label = { Text("恢复系统应用") })
            Text("${filtered.size} 个", style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.CenterVertically))
        }
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filtered, key = { it.packageName }) { app ->
                ListItem(
                    modifier = Modifier.clickable { selectedApp = app },
                    leadingContent = { if (app.icon != null) Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(40.dp)) },
                    headlineContent = { Text(if (app.enabled) app.label else "[冻结] ${app.label}", maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (app.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error) },
                    supportingContent = { Text("${app.packageName}  v${app.versionName}  UID:${app.uid}", style = MaterialTheme.typography.bodySmall, maxLines = 1) }
                )
                HorizontalDivider()
            }
        }
    }

    selectedApp?.let { app ->
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            title = { Text(app.label) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("包名: ${app.packageName}  UID: ${app.uid}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    TextButton(onClick = {
                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let { context.startActivity(it) }
                        selectedApp = null
                    }, modifier = Modifier.fillMaxWidth()) { Text("启动应用") }
                    TextButton(onClick = {
                        selectedApp = null
                        scope.launch { RootShell.exec(if (app.enabled) "pm disable-user ${app.packageName}" else "pm enable ${app.packageName}", true); refreshApps() }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (app.enabled) "冻结应用" else "解冻应用") }
                    TextButton(onClick = {
                        selectedApp = null
                        scope.launch {
                            RootShell.exec("iptables -I OUTPUT -m owner --uid-owner ${app.uid} -j DROP", true)
                            Toast.makeText(context, "已用 iptables 禁止 ${app.label} 联网", Toast.LENGTH_SHORT).show()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("防火墙断网 (iptables DROP)") }
                    TextButton(onClick = {
                        selectedApp = null
                        scope.launch {
                            RootShell.exec("iptables -D OUTPUT -m owner --uid-owner ${app.uid} -j DROP", true)
                            Toast.makeText(context, "已恢复 ${app.label} 联网", Toast.LENGTH_SHORT).show()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("防火墙恢复联网") }
                    TextButton(onClick = { selectedApp = null; componentPkg = app.packageName }, modifier = Modifier.fillMaxWidth()) { Text("组件管理") }
                    TextButton(onClick = {
                        selectedApp = null
                        scope.launch {
                            val res = RootShell.exec("appops get ${app.packageName}", true)
                            detailOutput = Pair("AppOps: ${app.label}", res.outText.ifBlank { res.errText })
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("查看 AppOps") }
                    TextButton(onClick = {
                        selectedApp = null
                        scope.launch {
                            val outDir = "/sdcard/GreypsBackup/${app.packageName}"
                            RootShell.exec("mkdir -p \"$outDir\" && cp \"${app.sourceDir}\" \"$outDir/base.apk\" && tar -czf \"$outDir/data.tar.gz\" -C /data/data ${app.packageName}", true)
                            Toast.makeText(context, "已备份至 $outDir", Toast.LENGTH_LONG).show()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("备份 (APK + 数据)") }
                    TextButton(onClick = {
                        selectedApp = null
                        scope.launch {
                            RootShell.exec("dpm remove-active-admin ${app.packageName} 2>/dev/null; pm uninstall --user 0 ${app.packageName}; rm -rf /data/data/${app.packageName} /data/user/0/${app.packageName} /sdcard/Android/data/${app.packageName}", true)
                            refreshApps()
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("强制卸载 + 清理残留", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton(onClick = { selectedApp = null }) { Text("关闭") } }
        )
    }

    componentPkg?.let { pkg ->
        var compName by remember { mutableStateOf("") }
        var resultText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { componentPkg = null },
            title = { Text("组件管理: $pkg") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = compName, onValueChange = { compName = it }, label = { Text("组件名 (如 .MainActivity)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { scope.launch { resultText = RootShell.exec("pm disable $pkg/$compName", true).let { it.outText.ifBlank { it.errText } } } }) { Text("禁用") }
                        OutlinedButton(onClick = { scope.launch { resultText = RootShell.exec("pm enable $pkg/$compName", true).let { it.outText.ifBlank { it.errText } } } }) { Text("启用") }
                    }
                    if (resultText.isNotBlank()) Text(resultText, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { componentPkg = null }) { Text("关闭") } }
        )
    }

    detailOutput?.let { (t, b) ->
        AlertDialog(
            onDismissRequest = { detailOutput = null },
            title = { Text(t) },
            text = { Text(b, modifier = Modifier.verticalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) },
            confirmButton = { TextButton(onClick = { detailOutput = null }) { Text("关闭") } }
        )
    }
}

@Composable
private fun DeviceOwnerSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ownersOutput by remember { mutableStateOf("读取中...") }
    var componentInput by remember { mutableStateOf("") }

    fun refreshOwners() {
        scope.launch { ownersOutput = RootShell.exec("dpm list-owners", true).outText.ifBlank { "无 Device Owner 或无 Root" } }
    }
    LaunchedEffect(Unit) { refreshOwners() }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("当前 Device Owner / Profile Owner", style = MaterialTheme.typography.titleMedium)
                Text(ownersOutput, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { refreshOwners() }) { Text("刷新") }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("激活 / 解除管理员", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = componentInput, onValueChange = { componentInput = it }, label = { Text("com.pkg/.AdminReceiver") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { Toast.makeText(context, RootShell.exec("dpm set-device-owner $componentInput", true).let { it.outText.ifBlank { it.errText } }, Toast.LENGTH_LONG).show(); refreshOwners() } }, modifier = Modifier.weight(1f)) { Text("设为 Owner") }
                    OutlinedButton(onClick = { scope.launch { Toast.makeText(context, RootShell.exec("dpm remove-active-admin $componentInput", true).let { it.outText.ifBlank { it.errText } }, Toast.LENGTH_LONG).show(); refreshOwners() } }, modifier = Modifier.weight(1f)) { Text("强制移除") }
                }
            }
        }
    }
}

@Composable
private fun FirewallSection() {
    val scope = rememberCoroutineScope()
    var rules by remember { mutableStateOf("读取中...") }
    fun refresh() { scope.launch { rules = RootShell.exec("iptables -L OUTPUT -n -v --line-numbers | grep -E 'owner|DROP'", true).outText.ifBlank { "当前无自定义 UID 断网规则" } } }
    LaunchedEffect(Unit) { refresh() }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前 iptables 断网规则", style = MaterialTheme.typography.titleMedium)
                Text(rules, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { refresh() }) { Text("刷新") }
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("iptables -F OUTPUT", true); refresh() } }) { Text("清空 OUTPUT 规则") }
                }
            }
        }
    }
}

@Composable
private fun MultiUserSection() {
    val scope = rememberCoroutineScope()
    var usersText by remember { mutableStateOf("读取中...") }
    LaunchedEffect(Unit) { usersText = RootShell.exec("pm list users", true).outText.ifBlank { "无法读取用户列表" } }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("系统用户 / 分身列表", style = MaterialTheme.typography.titleMedium)
                Text(usersText, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
