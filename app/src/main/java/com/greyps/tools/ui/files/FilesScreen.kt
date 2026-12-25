package com.greyps.tools.ui.files

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.greyps.tools.core.shell.RootShell
import kotlinx.coroutines.launch

data class FileEntry(
    val name: String,
    val fullPath: String,
    val perms: String,
    val owner: String,
    val size: String,
    val isDir: Boolean,
    val linkTarget: String? = null
)

@Composable
fun FilesScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dualPane by remember { mutableStateOf(false) }
    var activePane by remember { mutableIntStateOf(0) }

    var leftPath by remember { mutableStateOf("/") }
    var rightPath by remember { mutableStateOf("/sdcard") }
    var leftEntries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var rightEntries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var selectedEntry by remember { mutableStateOf<FileEntry?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var editorText by remember { mutableStateOf("") }
    var permEntry by remember { mutableStateOf<FileEntry?>(null) }
    var renameEntry by remember { mutableStateOf<FileEntry?>(null) }
    var deleteEntry by remember { mutableStateOf<FileEntry?>(null) }

    fun parseLsOutput(parentPath: String, lines: List<String>): List<FileEntry> {
        return lines.mapNotNull { line ->
            if (line.startsWith("total ") || line.isBlank()) return@mapNotNull null
            val parts = line.trim().split(Regex("\\s+"), limit = 8)
            if (parts.size < 8) return@mapNotNull null
            val perms = parts[0]
            val owner = "${parts[2]}:${parts[3]}"
            val size = parts[4]
            val rawName = parts.last()
            val name = rawName.substringBefore(" -> ")
            val linkTarget = if (rawName.contains(" -> ")) rawName.substringAfter(" -> ") else null
            if (name == "." || name == "..") return@mapNotNull null
            val fullPath = if (parentPath == "/") "/$name" else "$parentPath/$name"
            FileEntry(name, fullPath, perms, owner, size, perms.startsWith("d"), linkTarget)
        }.sortedWith(compareByDescending<FileEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    fun loadPane(pane: Int, path: String) {
        scope.launch {
            statusMessage = null
            val safePath = path.replace("\"", "\\\"")
            val res = RootShell.exec("ls -la \"$safePath\"", asRoot = true)
            if (res.isSuccess) {
                val parsed = parseLsOutput(path, res.stdout)
                if (pane == 0) {
                    leftPath = path
                    leftEntries = parsed
                } else {
                    rightPath = path
                    rightEntries = parsed
                }
            } else {
                statusMessage = res.errText.ifBlank { "无法读取目录: $path" }
            }
        }
    }

    fun refreshBoth() {
        loadPane(0, leftPath)
        if (dualPane) loadPane(1, rightPath)
    }

    LaunchedEffect(Unit) {
        loadPane(0, "/")
        loadPane(1, "/sdcard")
    }

    val currentActivePath = if (activePane == 0) leftPath else rightPath
    val otherPanePath = if (activePane == 0) rightPath else leftPath

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (dualPane) "双栏 (${if (activePane == 0) "左" else "右"})" else "单栏",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = {
                scope.launch {
                    val res = RootShell.exec("du -sh \"$currentActivePath\"/* 2>/dev/null | sort -hr | head -n 30", true)
                    infoDialog = Pair("空间分析: $currentActivePath", res.outText.ifBlank { "无数据或权限不足" })
                }
            }) { Icon(Icons.Rounded.PieChart, contentDescription = "空间分析") }
            IconButton(onClick = {
                scope.launch {
                    val res = RootShell.exec("mount -o remount,rw \"$currentActivePath\"", true)
                    Toast.makeText(context, if (res.isSuccess) "已挂载 R/W" else "挂载失败", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Rounded.LockOpen, contentDescription = "挂载读写") }
            IconButton(onClick = { showSearchDialog = true }) { Icon(Icons.Rounded.Search, contentDescription = "搜索") }
            IconButton(onClick = { showNewDialog = true }) { Icon(Icons.Rounded.CreateNewFolder, contentDescription = "新建") }
            IconButton(onClick = {
                dualPane = !dualPane
                if (dualPane) loadPane(1, rightPath)
            }) {
                Icon(if (dualPane) Icons.Rounded.ViewAgenda else Icons.Rounded.VerticalSplit, contentDescription = "双栏")
            }
            IconButton(onClick = { refreshBoth() }) { Icon(Icons.Rounded.Refresh, contentDescription = "刷新") }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("/", "/sdcard", "/data/data", "/data/adb/modules", "/data/local/tmp", "/system", "/vendor").forEach { quick ->
                AssistChip(onClick = { loadPane(activePane, quick) }, label = { Text(quick, fontFamily = FontFamily.Monospace) })
            }
        }

        statusMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
        }

        HorizontalDivider()

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            FilePane(
                modifier = Modifier.weight(1f).fillMaxHeight().background(
                    if (dualPane && activePane == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface
                ),
                path = leftPath,
                entries = leftEntries,
                onActivate = { activePane = 0 },
                onBack = { loadPane(0, if (leftPath == "/") "/" else leftPath.substringBeforeLast("/").ifBlank { "/" }) },
                onEntryClick = { activePane = 0; if (it.isDir) loadPane(0, it.fullPath) else selectedEntry = it },
                onEntryLongClick = { activePane = 0; selectedEntry = it }
            )
            if (dualPane) {
                VerticalDivider()
                FilePane(
                    modifier = Modifier.weight(1f).fillMaxHeight().background(
                        if (activePane == 1) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface
                    ),
                    path = rightPath,
                    entries = rightEntries,
                    onActivate = { activePane = 1 },
                    onBack = { loadPane(1, if (rightPath == "/") "/" else rightPath.substringBeforeLast("/").ifBlank { "/" }) },
                    onEntryClick = { activePane = 1; if (it.isDir) loadPane(1, it.fullPath) else selectedEntry = it },
                    onEntryLongClick = { activePane = 1; selectedEntry = it }
                )
            }
        }
    }

    selectedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { selectedEntry = null },
            title = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("路径: ${entry.fullPath}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text("权限: ${entry.perms}  所有者: ${entry.owner}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    if (!entry.isDir) {
                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                editorText = RootShell.exec("cat \"${entry.fullPath}\"", true).outText
                                editingEntry = entry
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("打开 / 文本编辑 (含 SharedPrefs XML)") }
                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                val res = RootShell.exec("od -tx1 -tc -N 512 \"${entry.fullPath}\"", true)
                                infoDialog = Pair("Hex 预览 (前512字节): ${entry.name}", res.outText.ifBlank { res.errText })
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Hex 十六进制预览") }
                        if (entry.name.endsWith(".ko", true)) {
                            TextButton(onClick = {
                                selectedEntry = null
                                scope.launch {
                                    val res = RootShell.exec("insmod \"${entry.fullPath}\"", true)
                                    if (res.isSuccess) {
                                        Toast.makeText(context, "已加载模块: ${entry.name}", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val dmesg = RootShell.exec("dmesg | tail -n 15", true).outText
                                        infoDialog = Pair("insmod 失败", "${res.errText}\n\n--- dmesg ---\n$dmesg")
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("insmod 加载内核模块") }
                            TextButton(onClick = {
                                selectedEntry = null
                                scope.launch {
                                    val res = RootShell.exec("modinfo \"${entry.fullPath}\"", true)
                                    infoDialog = Pair("modinfo: ${entry.name}", res.outText.ifBlank { res.errText })
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("查看模块信息 (modinfo)") }
                        }
                        if (entry.name.endsWith(".db", true) || entry.name.endsWith(".sqlite", true)) {
                            TextButton(onClick = {
                                selectedEntry = null
                                scope.launch {
                                    val res = RootShell.exec("sqlite3 \"${entry.fullPath}\" '.tables'", true)
                                    infoDialog = Pair("SQLite 表列表: ${entry.name}", res.outText.ifBlank { "未安装 sqlite3 或无表: ${res.errText}" })
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("查看 SQLite 表 (sqlite3)") }
                        }
                        if (entry.name.endsWith(".apk", true)) {
                            TextButton(onClick = {
                                selectedEntry = null
                                scope.launch {
                                    val res = RootShell.exec("pm install -r -d \"${entry.fullPath}\"", true)
                                    Toast.makeText(context, if (res.isSuccess) "安装成功" else "安装失败: ${res.errText}", Toast.LENGTH_LONG).show()
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("覆盖/降级安装 APK") }
                        }
                        if (entry.name.endsWith(".zip", true) || entry.name.endsWith(".tar.gz", true)) {
                            TextButton(onClick = {
                                selectedEntry = null
                                scope.launch {
                                    val cmd = if (entry.name.endsWith(".zip", true)) "unzip -o \"${entry.fullPath}\" -d \"$currentActivePath\""
                                    else "tar -xzf \"${entry.fullPath}\" -C \"$currentActivePath\""
                                    RootShell.exec(cmd, true)
                                    refreshBoth()
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("解压到当前目录") }
                        }
                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                val md5 = RootShell.exec("md5sum \"${entry.fullPath}\"", true).outText.substringBefore(" ")
                                val sha = RootShell.exec("sha256sum \"${entry.fullPath}\"", true).outText.substringBefore(" ")
                                infoDialog = Pair("校验值: ${entry.name}", "MD5:\n$md5\n\nSHA256:\n$sha")
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("计算 MD5 / SHA256") }
                    }
                    if (dualPane) {
                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                val flag = if (entry.isDir) "-r " else ""
                                RootShell.exec("cp $flag\"${entry.fullPath}\" \"$otherPanePath/\"", true)
                                refreshBoth()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("复制到另一栏 ($otherPanePath)") }
                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                RootShell.exec("mv \"${entry.fullPath}\" \"$otherPanePath/\"", true)
                                refreshBoth()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("移动到另一栏 ($otherPanePath)") }
                    }
                    TextButton(onClick = { selectedEntry = null; permEntry = entry }, modifier = Modifier.fillMaxWidth()) { Text("权限 / 所有者 / SELinux") }
                    TextButton(onClick = { selectedEntry = null; renameEntry = entry }, modifier = Modifier.fillMaxWidth()) { Text("重命名") }
                    TextButton(onClick = { selectedEntry = null; deleteEntry = entry }, modifier = Modifier.fillMaxWidth()) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedEntry = null }) { Text("关闭") } }
        )
    }

    permEntry?.let { entry ->
        var mode by remember { mutableStateOf("755") }
        var owner by remember { mutableStateOf(entry.owner) }
        var seContext by remember { mutableStateOf("") }
        LaunchedEffect(entry) {
            seContext = RootShell.exec("ls -Zd \"${entry.fullPath}\"", true).outText.substringBefore(" ")
        }
        AlertDialog(
            onDismissRequest = { permEntry = null },
            title = { Text("属性修改: ${entry.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mode, onValueChange = { mode = it }, label = { Text("chmod 八进制") }, singleLine = true)
                    OutlinedTextField(value = owner, onValueChange = { owner = it }, label = { Text("chown (user:group)") }, singleLine = true)
                    OutlinedTextField(value = seContext, onValueChange = { seContext = it }, label = { Text("chcon 上下文") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        if (mode.isNotBlank()) RootShell.exec("chmod $mode \"${entry.fullPath}\"", true)
                        if (owner.isNotBlank()) RootShell.exec("chown $owner \"${entry.fullPath}\"", true)
                        if (seContext.contains(":")) RootShell.exec("chcon $seContext \"${entry.fullPath}\"", true)
                        permEntry = null
                        refreshBoth()
                    }
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { permEntry = null }) { Text("取消") } }
        )
    }

    editingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("编辑: ${entry.name}") },
            text = {
                OutlinedTextField(
                    value = editorText,
                    onValueChange = { editorText = it },
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace)
                )
            },
            confirmButton = {
                Button(onClick = {
                    val escaped = editorText.replace("'", "'\"'\"'")
                    scope.launch {
                        RootShell.exec("cp \"${entry.fullPath}\" \"${entry.fullPath}.bak\" 2>/dev/null", true)
                        RootShell.exec("printf '%s' '$escaped' > \"${entry.fullPath}\"", true)
                        Toast.makeText(context, "已保存（已自动生成 .bak 备份）", Toast.LENGTH_SHORT).show()
                        editingEntry = null
                        refreshBoth()
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editingEntry = null }) { Text("取消") } }
        )
    }

    if (showSearchDialog) {
        var keyword by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("搜索文件名") },
            text = { OutlinedTextField(value = keyword, onValueChange = { keyword = it }, label = { Text("关键词") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    showSearchDialog = false
                    scope.launch {
                        val res = RootShell.exec("find \"$currentActivePath\" -maxdepth 3 -iname '*$keyword*' 2>/dev/null | head -n 50", true)
                        infoDialog = Pair("搜索结果", res.outText.ifBlank { "未找到" })
                    }
                }) { Text("搜索") }
            },
            dismissButton = { TextButton(onClick = { showSearchDialog = false }) { Text("取消") } }
        )
    }

    infoDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { infoDialog = null },
            title = { Text(title) },
            text = {
                Text(body, modifier = Modifier.verticalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            },
            confirmButton = { TextButton(onClick = { infoDialog = null }) { Text("关闭") } }
        )
    }

    renameEntry?.let { entry ->
        var newName by remember { mutableStateOf(entry.name) }
        AlertDialog(
            onDismissRequest = { renameEntry = null },
            title = { Text("重命名") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("新名称") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    val parent = entry.fullPath.substringBeforeLast("/").ifBlank { "" }
                    scope.launch { RootShell.exec("mv \"${entry.fullPath}\" \"$parent/$newName\"", true); renameEntry = null; refreshBoth() }
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { renameEntry = null }) { Text("取消") } }
        )
    }

    deleteEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteEntry = null },
            title = { Text("确认删除") },
            text = { Text("确定彻底删除 \"${entry.fullPath}\" 吗？") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { scope.launch { RootShell.exec("rm -rf \"${entry.fullPath}\"", true); deleteEntry = null; refreshBoth() } }
                ) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleteEntry = null }) { Text("取消") } }
        )
    }

    if (showNewDialog) {
        var name by remember { mutableStateOf("") }
        var isDir by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("在 $currentActivePath 新建") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isDir, onClick = { isDir = true }, label = { Text("文件夹") })
                        FilterChip(selected = !isDir, onClick = { isDir = false }, label = { Text("文件") })
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val t = name.trim()
                    if (t.isNotEmpty()) {
                        val target = if (currentActivePath == "/") "/$t" else "$currentActivePath/$t"
                        scope.launch { RootShell.exec(if (isDir) "mkdir -p \"$target\"" else "touch \"$target\"", true); showNewDialog = false; refreshBoth() }
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { showNewDialog = false }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilePane(
    modifier: Modifier,
    path: String,
    entries: List<FileEntry>,
    onActivate: () -> Unit,
    onBack: () -> Unit,
    onEntryClick: (FileEntry) -> Unit,
    onEntryLongClick: (FileEntry) -> Unit
) {
    Column(modifier = modifier.clickable { onActivate() }) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", modifier = Modifier.size(18.dp))
            }
            Text(path, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        HorizontalDivider()
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(entries, key = { it.fullPath }) { entry ->
                ListItem(
                    modifier = Modifier.combinedClickable(onClick = { onEntryClick(entry) }, onLongClick = { onEntryLongClick(entry) }),
                    headlineContent = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${entry.perms} ${entry.owner} ${if (entry.isDir) "" else entry.size}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1) },
                    leadingContent = {
                        Icon(
                            imageVector = when {
                                entry.linkTarget != null -> Icons.Rounded.Link
                                entry.isDir -> Icons.Rounded.Folder
                                else -> Icons.Rounded.Description
                            },
                            contentDescription = null,
                            tint = if (entry.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }
    }
}
