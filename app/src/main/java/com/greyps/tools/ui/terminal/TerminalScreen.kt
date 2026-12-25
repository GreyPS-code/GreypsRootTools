package com.greyps.tools.ui.terminal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.greyps.tools.core.shell.RootShell
import kotlinx.coroutines.launch

enum class TerminalTab(val label: String) {
    SHELL("交互终端"),
    LOGCAT("Logcat"),
    DMESG("内核 dmesg")
}

@Composable
fun TerminalScreen() {
    var tab by remember { mutableStateOf(TerminalTab.SHELL) }
    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab.ordinal) {
            TerminalTab.entries.forEach { t -> Tab(selected = tab == t, onClick = { tab = t }, text = { Text(t.label) }) }
        }
        when (tab) {
            TerminalTab.SHELL -> ShellSection()
            TerminalTab.LOGCAT -> LogViewerSection("logcat -d -t 200", "Logcat")
            TerminalTab.DMESG -> LogViewerSection("dmesg | tail -n 150", "内核 dmesg")
        }
    }
}

@Composable
private fun ShellSection() {
    val scope = rememberCoroutineScope()
    var command by remember { mutableStateOf("") }
    var useRoot by remember { mutableStateOf(true) }
    var logs by remember { mutableStateOf(listOf("# Greyps Root Shell Ready")) }

    fun runCmd(cmd: String) {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty()) return
        logs = logs + "${if (useRoot) "#" else "$"} $trimmed"
        scope.launch {
            val res = RootShell.exec(trimmed, asRoot = useRoot)
            val out = buildList {
                if (res.outText.isNotBlank()) add(res.outText)
                if (res.errText.isNotBlank()) add("[err] ${res.errText}")
                add("[exit ${res.exitCode}]")
            }
            logs = logs + out
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "id" to "查权限",
                "lsmod" to "查KO",
                "df -h" to "磁盘",
                "free -m" to "内存",
                "getenforce" to "SELinux",
                "dpm list-owners" to "查Owner",
                "ls /data/adb/modules" to "查模块",
                "ls /data/adb/service.d" to "自启脚本"
            ).forEach { (cmd, label) -> AssistChip(onClick = { runCmd(cmd) }, label = { Text(label) }) }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = command, onValueChange = { command = it }, label = { Text(if (useRoot) "su 命令" else "sh 命令") }, singleLine = true, modifier = Modifier.weight(1f))
            FilterChip(selected = useRoot, onClick = { useRoot = !useRoot }, label = { Text("SU") })
            Button(onClick = { val c = command; command = ""; runCmd(c) }) { Text("执行") }
        }
        Card(modifier = Modifier.fillMaxSize()) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(logs) { line -> Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun LogViewerSection(cmd: String, title: String) {
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    fun refresh() { scope.launch { lines = RootShell.exec(cmd, true).stdout } }
    LaunchedEffect(cmd) { refresh() }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = filter, onValueChange = { filter = it }, label = { Text("过滤 $title") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { refresh() }) { Text("刷新") }
        }
        Card(modifier = Modifier.fillMaxSize()) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                items(lines.filter { it.contains(filter, true) }) { line -> Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
