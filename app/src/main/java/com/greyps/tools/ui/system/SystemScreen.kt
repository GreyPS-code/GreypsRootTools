package com.greyps.tools.ui.system

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.greyps.tools.core.shell.RootShell
import kotlinx.coroutines.launch

enum class SystemTab(val label: String) {
    TUNE("调校/ADB"),
    PARTITIONS("分区/槽位"),
    MODULES("模块"),
    KO("内核KO"),
    NETWORK("网络"),
    PROCESSES("进程"),
    HOSTS("Hosts"),
    SETTINGS("设置表"),
    PROPS("属性")
}

@Composable
fun SystemScreen() {
    var tab by remember { mutableStateOf(SystemTab.TUNE) }
    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 8.dp) {
            SystemTab.entries.forEach { t -> Tab(selected = tab == t, onClick = { tab = t }, text = { Text(t.label) }) }
        }
        when (tab) {
            SystemTab.TUNE -> SystemTuneSection()
            SystemTab.PARTITIONS -> PartitionsSection()
            SystemTab.MODULES -> ModulesSection()
            SystemTab.KO -> KoModuleSection()
            SystemTab.NETWORK -> NetworkSection()
            SystemTab.PROCESSES -> ProcessSection()
            SystemTab.HOSTS -> HostsSection()
            SystemTab.SETTINGS -> SettingsTableSection()
            SystemTab.PROPS -> PropsSection()
        }
    }
}

@Composable
private fun SystemTuneSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selinux by remember { mutableStateOf("未知") }
    var governor by remember { mutableStateOf("未知") }
    var densityInput by remember { mutableStateOf("") }
    var swappiness by remember { mutableStateOf("?") }

    LaunchedEffect(Unit) {
        selinux = RootShell.exec("getenforce", true).outText.ifBlank { "未知" }
        governor = RootShell.exec("cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor", true).outText.trim().ifBlank { "未知" }
        swappiness = RootShell.exec("cat /proc/sys/vm/swappiness", true).outText.trim().ifBlank { "?" }
        densityInput = RootShell.exec("wm density", false).outText.substringAfterLast(":").trim()
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("SELinux 状态", style = MaterialTheme.typography.titleMedium); Text(selinux) }
                Button(onClick = {
                    scope.launch {
                        RootShell.exec("setenforce ${if (selinux.equals("Enforcing", true)) "0" else "1"}", true)
                        selinux = RootShell.exec("getenforce", true).outText.ifBlank { "未知" }
                    }
                }) { Text("切换") }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ADB 无线调试 (5555)", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            RootShell.exec("setprop service.adb.tcp.port 5555 && stop adbd && start adbd", true)
                            Toast.makeText(context, "已开启 ADB 无线调试:5555", Toast.LENGTH_SHORT).show()
                        }
                    }, modifier = Modifier.weight(1f)) { Text("开启") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            RootShell.exec("setprop service.adb.tcp.port -1 && stop adbd && start adbd", true)
                            Toast.makeText(context, "已关闭 ADB 无线调试", Toast.LENGTH_SHORT).show()
                        }
                    }, modifier = Modifier.weight(1f)) { Text("关闭") }
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("内存与 VM (swappiness: $swappiness)", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            RootShell.exec("sync && echo 3 > /proc/sys/vm/drop_caches", true)
                            Toast.makeText(context, "已释放页面缓存", Toast.LENGTH_SHORT).show()
                        }
                    }, modifier = Modifier.weight(1f)) { Text("释放缓存") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            RootShell.exec("echo 60 > /proc/sys/vm/swappiness", true)
                            swappiness = RootShell.exec("cat /proc/sys/vm/swappiness", true).outText.trim()
                        }
                    }, modifier = Modifier.weight(1f)) { Text("设为 60") }
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CPU 调速器: $governor", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("schedutil", "performance", "powersave").forEach { g ->
                        OutlinedButton(onClick = {
                            scope.launch {
                                RootShell.exec("echo $g > /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor", true)
                                governor = RootShell.exec("cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor", true).outText.trim()
                            }
                        }) { Text(g) }
                    }
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("屏幕 DPI 调整", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = densityInput, onValueChange = { densityInput = it }, label = { Text("DPI 值") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { RootShell.exec("wm density $densityInput", true) } }) { Text("应用") }
                    OutlinedButton(onClick = { scope.launch { RootShell.exec("wm density reset", true) } }) { Text("重置") }
                }
            }
        }
    }
}

@Composable
private fun PartitionsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var slot by remember { mutableStateOf("?") }
    var parts by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        slot = RootShell.exec("getprop ro.boot.slot_suffix", false).outText.trim().ifBlank { "非 A/B" }
        parts = RootShell.exec("ls /dev/block/by-name/", true).stdout
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("当前活动槽位: $slot", style = MaterialTheme.typography.titleMedium)
                Text("点击分区一键备份 .img", style = MaterialTheme.typography.bodySmall)
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(parts) { name ->
                ListItem(
                    headlineContent = { Text(name, fontFamily = FontFamily.Monospace) },
                    trailingContent = {
                        TextButton(onClick = {
                            scope.launch {
                                val out = "/sdcard/Download/${name}.img"
                                val res = RootShell.exec("dd if=/dev/block/by-name/$name of=$out bs=4096", true)
                                Toast.makeText(context, if (res.isSuccess) "已备份到 $out" else "备份失败: ${res.errText}", Toast.LENGTH_LONG).show()
                            }
                        }) { Text("备份") }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ModulesSection() {
    val scope = rememberCoroutineScope()
    var modules by remember { mutableStateOf<List<String>>(emptyList()) }
    fun refresh() { scope.launch { modules = RootShell.exec("ls /data/adb/modules/", true).stdout } }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Magisk / KernelSU / APatch 模块 (/data/adb/modules)", style = MaterialTheme.typography.titleMedium)
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(modules) { mod ->
                ListItem(
                    headlineContent = { Text(mod, fontFamily = FontFamily.Monospace) },
                    trailingContent = {
                        Row {
                            TextButton(onClick = { scope.launch { RootShell.exec("touch /data/adb/modules/$mod/disable", true); refresh() } }) { Text("禁用") }
                            TextButton(onClick = { scope.launch { RootShell.exec("rm -f /data/adb/modules/$mod/disable", true); refresh() } }) { Text("启用") }
                        }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun KoModuleSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var koPath by remember { mutableStateOf("") }
    var koArgs by remember { mutableStateOf("") }
    var loadedModules by remember { mutableStateOf<List<String>>(emptyList()) }
    var outputDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun refresh() {
        scope.launch {
            val res = RootShell.exec("lsmod", asRoot = true)
            loadedModules = res.stdout.drop(1).filter { it.isNotBlank() }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("加载 .ko 内核模块", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = koPath,
                    onValueChange = { koPath = it },
                    label = { Text(".ko 文件路径 (如 /data/local/tmp/test.ko)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = koArgs,
                    onValueChange = { koArgs = it },
                    label = { Text("可选参数 (如 param=1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val path = koPath.trim()
                            if (path.isNotEmpty()) {
                                scope.launch {
                                    val cmd = if (koArgs.isBlank()) "insmod \"$path\""
                                    else "insmod \"$path\" ${koArgs.trim()}"
                                    val res = RootShell.exec(cmd, asRoot = true)
                                    val msg = if (res.isSuccess) "加载成功" else "加载失败: ${res.errText}"
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    if (!res.isSuccess) {
                                        val dmesg = RootShell.exec("dmesg | tail -n 20", asRoot = true).outText
                                        outputDialog = Pair("加载失败详情", "${res.errText}\n\n--- dmesg ---\n$dmesg")
                                    }
                                    refresh()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("insmod 加载") }

                    OutlinedButton(
                        onClick = {
                            val path = koPath.trim()
                            if (path.isNotEmpty()) {
                                scope.launch {
                                    val res = RootShell.exec("modinfo \"$path\"", asRoot = true)
                                    outputDialog = Pair("modinfo", res.outText.ifBlank { res.errText })
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("查看信息") }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("已加载模块 (${loadedModules.size})", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { refresh() }) { Text("刷新") }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(loadedModules) { line ->
                val modName = line.trim().split(Regex("\\s+")).firstOrNull() ?: ""
                ListItem(
                    headlineContent = { Text(modName, fontFamily = FontFamily.Monospace) },
                    supportingContent = {
                        Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    },
                    trailingContent = {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val res = RootShell.exec("rmmod $modName", asRoot = true)
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "已卸载 $modName" else "卸载失败: ${res.errText}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    refresh()
                                }
                            }
                        ) {
                            Text("卸载", color = MaterialTheme.colorScheme.error)
                        }
                    }
                )
                HorizontalDivider()
            }
        }
    }

    outputDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { outputDialog = null },
            title = { Text(title) },
            text = {
                Text(
                    text = body,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { outputDialog = null }) { Text("关闭") }
            }
        )
    }
}

@Composable
private fun NetworkSection() {
    val scope = rememberCoroutineScope()
    var sockets by remember { mutableStateOf("读取中...") }
    fun refresh() { scope.launch { sockets = RootShell.exec("ss -tulnp 2>/dev/null || netstat -tulnp", true).outText.ifBlank { "无数据" } } }
    LaunchedEffect(Unit) { refresh() }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("活跃连接与监听端口", style = MaterialTheme.typography.titleMedium)
            Button(onClick = { refresh() }) { Text("刷新") }
        }
        Card(modifier = Modifier.fillMaxSize()) {
            Text(sockets, modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ProcessSection() {
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    fun refresh() { scope.launch { lines = RootShell.exec("ps -ef", true).stdout.drop(1) } }
    LaunchedEffect(Unit) { refresh() }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("过滤进程") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { refresh() }) { Text("刷新") }
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(lines.filter { it.contains(query, true) }) { line ->
                val pid = line.trim().split(Regex("\\s+")).getOrNull(1) ?: ""
                ListItem(
                    headlineContent = { Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 2) },
                    trailingContent = {
                        if (pid.all { it.isDigit() } && pid.isNotEmpty()) {
                            TextButton(onClick = { scope.launch { RootShell.exec("kill -9 $pid", true); refresh() } }) { Text("杀掉", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun HostsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hostsContent by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { hostsContent = RootShell.exec("cat /system/etc/hosts", true).outText }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("/system/etc/hosts 编辑器 (自动备份 .bak)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(value = hostsContent, onValueChange = { hostsContent = it }, modifier = Modifier.weight(1f).fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace))
        Button(onClick = {
            val escaped = hostsContent.replace("'", "'\"'\"'")
            scope.launch {
                RootShell.exec("mount -o remount,rw /system 2>/dev/null; cp /system/etc/hosts /system/etc/hosts.bak 2>/dev/null", true)
                val res = RootShell.exec("printf '%s' '$escaped' > /system/etc/hosts", true)
                Toast.makeText(context, if (res.isSuccess) "已保存 Hosts" else "失败: ${res.errText}", Toast.LENGTH_LONG).show()
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("保存 Hosts") }
    }
}

@Composable
private fun SettingsTableSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var table by remember { mutableStateOf("global") }
    var keyInput by remember { mutableStateOf("") }
    var valInput by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<String>>(emptyList()) }
    var filter by remember { mutableStateOf("") }
    fun loadTable(t: String) { scope.launch { entries = RootShell.exec("settings list $t", true).stdout } }
    LaunchedEffect(table) { loadTable(table) }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("global", "secure", "system").forEach { t -> FilterChip(selected = table == t, onClick = { table = t }, label = { Text(t) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = keyInput, onValueChange = { keyInput = it }, label = { Text("键") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = valInput, onValueChange = { valInput = it }, label = { Text("值") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { scope.launch { RootShell.exec("settings put $table $keyInput $valInput", true); Toast.makeText(context, "已写入", Toast.LENGTH_SHORT).show(); loadTable(table) } }) { Text("写入") }
        }
        OutlinedTextField(value = filter, onValueChange = { filter = it }, label = { Text("过滤键/值") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(entries.filter { it.contains(filter, true) }) { line ->
                Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun PropsSection() {
    val scope = rememberCoroutineScope()
    var props by remember { mutableStateOf<List<String>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { props = RootShell.exec("getprop", false).stdout }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("过滤系统属性") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(props.filter { it.contains(query, true) }) { line ->
                Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
                HorizontalDivider()
            }
        }
    }
}
