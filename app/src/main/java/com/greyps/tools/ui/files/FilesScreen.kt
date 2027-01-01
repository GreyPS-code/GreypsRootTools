package com.greyps.tools.ui.files

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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

enum class FileSortMode(val label: String) {
    NAME("名称"),
    SIZE("大小"),
    EXT("类型")
}

data class FileEntry(
    val name: String,
    val fullPath: String,
    val perms: String,
    val owner: String,
    val sizeRaw: Long,
    val sizeText: String,
    val date: String,
    val isDir: Boolean,
    val linkTarget: String? = null
)

@Composable
fun FilesScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var dualPane by remember { mutableStateOf(true) }
    var activePane by remember { mutableIntStateOf(0) }
    var showHidden by remember { mutableStateOf(true) }
    var sortMode by remember { mutableStateOf(FileSortMode.NAME) }
    var sortDesc by remember { mutableStateOf(false) }

    var leftPath by remember { mutableStateOf("/") }
    var rightPath by remember { mutableStateOf("/sdcard") }
    var leftEntries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var rightEntries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }

    var leftSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var rightSelected by remember { mutableStateOf<Set<String>>(emptySet()) }

    var statusMessage by remember { mutableStateOf<String?>(null) }

    var selectedEntry by remember { mutableStateOf<FileEntry?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var infoDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingEntry by remember { mutableStateOf<FileEntry?>(null) }
    var editorText by remember { mutableStateOf("") }
    var permEntries by remember { mutableStateOf<List<FileEntry>?>(null) }
    var renameEntry by remember { mutableStateOf<FileEntry?>(null) }
    var deleteEntries by remember { mutableStateOf<List<FileEntry>?>(null) }

    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "${bytes}B"
            bytes < 1024 * 1024 -> String.format("%.1fK", bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> String.format("%.1fM", bytes / (1024.0 * 1024.0))
            else -> String.format("%.2fG", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun applySortAndFilter(list: List<FileEntry>): List<FileEntry> {
        val filtered = if (showHidden) list else list.filter { !it.name.startsWith(".") }
        val comparator = when (sortMode) {
            FileSortMode.NAME -> compareBy<FileEntry> { it.name.lowercase() }
            FileSortMode.SIZE -> compareBy<FileEntry> { it.sizeRaw }
            FileSortMode.EXT -> compareBy<FileEntry> { it.name.substringAfterLast(".", "").lowercase() }
                .thenBy { it.name.lowercase() }
        }
        // API 23 (Android 6.0) safe reverse comparator
        val finalComp = if (sortDesc) Comparator { a, b -> comparator.compare(b, a) } else comparator
        return filtered.sortedWith(compareByDescending<FileEntry> { it.isDir }.then(finalComp))
    }

    fun parseLsOutput(parentPath: String, lines: List<String>): List<FileEntry> {
        return lines.mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("total ")) return@mapNotNull null

            val parts = trimmed.split(Regex("\\s+"))
            if (parts.size < 6) return@mapNotNull null

            val perms = parts[0]
            if (perms.length < 10) return@mapNotNull null

            val isDir = perms.startsWith("d")

            // 锚定 YYYY-MM-DD 日期列，兼容 Android 6.0 toolbox 与新版 toybox
            val dateIdx = parts.indexOfFirst { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
            if (dateIdx == -1 || dateIdx + 2 >= parts.size) return@mapNotNull null

            val owner = if (dateIdx >= 3) "${parts[dateIdx - 2]}:${parts[dateIdx - 1]}"
            else "${parts.getOrElse(1) { "?" }}:${parts.getOrElse(2) { "?" }}"

            val sizeLong = if (dateIdx >= 1) parts[dateIdx - 1].toLongOrNull() ?: 0L else 0L
            val date = "${parts[dateIdx]} ${parts[dateIdx + 1]}"

            val rawName = parts.subList(dateIdx + 2, parts.size).joinToString(" ")
            val name = rawName.substringBefore(" -> ")
            val linkTarget = if (rawName.contains(" -> ")) rawName.substringAfter(" -> ") else null

            if (name == "." || name == ".." || name.isBlank()) return@mapNotNull null

            val cleanParent = parentPath.trimEnd('/').ifEmpty { "" }
            val fullPath = "$cleanParent/$name"

            FileEntry(
                name = name,
                fullPath = fullPath,
                perms = perms,
                owner = owner,
                sizeRaw = sizeLong,
                sizeText = formatSize(sizeLong),
                date = date,
                isDir = isDir,
                linkTarget = linkTarget
            )
        }
    }

    fun loadPane(pane: Int, path: String) {
        scope.launch {
            statusMessage = null
            val safePath = path.trimEnd('/').ifEmpty { "/" }.replace("\"", "\\\"")
            val res = RootShell.exec("ls -la \"$safePath/\"", asRoot = true)
            if (res.isSuccess) {
                val parsed = parseLsOutput(path, res.stdout)
                if (pane == 0) {
                    leftPath = path
                    leftEntries = parsed
                    leftSelected = emptySet()
                } else {
                    rightPath = path
                    rightEntries = parsed
                    rightSelected = emptySet()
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
    val activeEntries = applySortAndFilter(if (activePane == 0) leftEntries else rightEntries)
    val activeSelectedSet = if (activePane == 0) leftSelected else rightSelected
    val isMultiSelect = activeSelectedSet.isNotEmpty()

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "已复制: $text", Toast.LENGTH_SHORT).show()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (dualPane) "双栏(${if (activePane == 0) "左" else "右"})" else "单栏",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = 6.dp).weight(1f)
            )
            if (dualPane) {
                IconButton(onClick = {
                    val other = if (activePane == 0) 1 else 0
                    loadPane(other, currentActivePath)
                }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.SyncAlt, contentDescription = "同步到另一栏", modifier = Modifier.size(20.dp))
                }
            }
            Box {
                IconButton(onClick = { showSortMenu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Sort, contentDescription = "排序", modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    FileSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text("${mode.label}${if (sortMode == mode) (if (sortDesc) " ↓" else " ↑") else ""}") },
                            onClick = {
                                if (sortMode == mode) sortDesc = !sortDesc else sortMode = mode
                                showSortMenu = false
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(if (showHidden) "隐藏 . 开头文件" else "显示 . 开头文件") },
                        onClick = {
                            showHidden = !showHidden
                            showSortMenu = false
                        }
                    )
                }
            }
            IconButton(onClick = {
                scope.launch {
                    val res = RootShell.exec("du -sh \"$currentActivePath\"/* 2>/dev/null | sort -hr | head -n 30", true)
                    infoDialog = Pair("空间分析: $currentActivePath", res.outText.ifBlank { "无数据或权限不足" })
                }
            }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.PieChart, contentDescription = "空间分析", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = {
                scope.launch {
                    val res = RootShell.exec("mount -o remount,rw \"$currentActivePath\"", true)
                    Toast.makeText(context, if (res.isSuccess) "已挂载 R/W" else "挂载失败: ${res.errText}", Toast.LENGTH_SHORT).show()
                }
            }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.LockOpen, contentDescription = "挂载读写", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { showSearchDialog = true }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Search, contentDescription = "搜索", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { showNewDialog = true }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = "新建", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = {
                dualPane = !dualPane
                if (dualPane) loadPane(1, rightPath)
            }, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (dualPane) Icons.Rounded.ViewAgenda else Icons.Rounded.VerticalSplit,
                    contentDescription = "切换双栏",
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = { refreshBoth() }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新", modifier = Modifier.size(20.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("/", "/sdcard", "/data/data", "/data/adb/modules", "/data/local/tmp", "/system", "/vendor", "/system/etc").forEach { quick ->
                AssistChip(
                    onClick = { loadPane(activePane, quick) },
                    label = { Text(quick, fontFamily = FontFamily.Monospace) }
                )
            }
        }

        statusMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
        }

        HorizontalDivider()

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            FilePane(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(
                        if (dualPane && activePane == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surface
                    ),
                path = leftPath,
                entries = applySortAndFilter(leftEntries),
                selectedPaths = leftSelected,
                isActive = activePane == 0,
                onActivate = { activePane = 0 },
                onBack = { loadPane(0, if (leftPath == "/") "/" else leftPath.substringBeforeLast("/").ifBlank { "/" }) },
                onEntryClick = { entry ->
                    activePane = 0
                    if (leftSelected.isNotEmpty()) {
                        leftSelected = if (entry.fullPath in leftSelected) leftSelected - entry.fullPath else leftSelected + entry.fullPath
                    } else if (entry.isDir) {
                        loadPane(0, entry.fullPath)
                    } else {
                        selectedEntry = entry
                    }
                },
                onEntryLongClick = { entry ->
                    activePane = 0
                    leftSelected = if (entry.fullPath in leftSelected) leftSelected - entry.fullPath else leftSelected + entry.fullPath
                }
            )
            if (dualPane) {
                VerticalDivider(
                    thickness = 1.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                FilePane(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            if (activePane == 1) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surface
                        ),
                    path = rightPath,
                    entries = applySortAndFilter(rightEntries),
                    selectedPaths = rightSelected,
                    isActive = activePane == 1,
                    onActivate = { activePane = 1 },
                    onBack = { loadPane(1, if (rightPath == "/") "/" else rightPath.substringBeforeLast("/").ifBlank { "/" }) },
                    onEntryClick = { entry ->
                        activePane = 1
                        if (rightSelected.isNotEmpty()) {
                            rightSelected = if (entry.fullPath in rightSelected) rightSelected - entry.fullPath else rightSelected + entry.fullPath
                        } else if (entry.isDir) {
                            loadPane(1, entry.fullPath)
                        } else {
                            selectedEntry = entry
                        }
                    },
                    onEntryLongClick = { entry ->
                        activePane = 1
                        rightSelected = if (entry.fullPath in rightSelected) rightSelected - entry.fullPath else rightSelected + entry.fullPath
                    }
                )
            }
        }

        if (isMultiSelect) {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("已选 ${activeSelectedSet.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
                TextButton(onClick = {
                    val all = activeEntries.map { it.fullPath }.toSet()
                    if (activePane == 0) leftSelected = all else rightSelected = all
                }) { Text("全选") }
                if (dualPane) {
                    TextButton(onClick = {
                        val targets = activeSelectedSet.toList()
                        scope.launch {
                            targets.forEach { p -> RootShell.exec("cp -r \"$p\" \"$otherPanePath/\"", true) }
                            Toast.makeText(context, "已复制 ${targets.size} 项到另一栏", Toast.LENGTH_SHORT).show()
                            refreshBoth()
                        }
                    }) { Text("复制→") }
                    TextButton(onClick = {
                        val targets = activeSelectedSet.toList()
                        scope.launch {
                            targets.forEach { p -> RootShell.exec("mv \"$p\" \"$otherPanePath/\"", true) }
                            Toast.makeText(context, "已移动 ${targets.size} 项到另一栏", Toast.LENGTH_SHORT).show()
                            refreshBoth()
                        }
                    }) { Text("移动→") }
                }
                TextButton(onClick = {
                    val targets = activeSelectedSet.toList()
                    val names = targets.joinToString(" ") { "\"${it.substringAfterLast("/")}\"" }
                    val outZip = "$currentActivePath/archive_${System.currentTimeMillis() % 10000}.zip"
                    scope.launch {
                        RootShell.exec("cd \"$currentActivePath\" && zip -r \"$outZip\" $names", true)
                        Toast.makeText(context, "已打包: $outZip", Toast.LENGTH_SHORT).show()
                        refreshBoth()
                    }
                }) { Text("打包ZIP") }
                TextButton(onClick = {
                    permEntries = activeEntries.filter { it.fullPath in activeSelectedSet }
                }) { Text("权限") }
                TextButton(onClick = {
                    deleteEntries = activeEntries.filter { it.fullPath in activeSelectedSet }
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = {
                    if (activePane == 0) leftSelected = emptySet() else rightSelected = emptySet()
                }) { Text("取消") }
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
                    Text("大小: ${entry.sizeText}  时间: ${entry.date}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    entry.linkTarget?.let { Text("软链指向: $it", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    TextButton(onClick = {
                        copyToClipboard("path", entry.fullPath)
                        selectedEntry = null
                    }, modifier = Modifier.fillMaxWidth()) { Text("复制完整路径") }

                    if (!entry.isDir) {
                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                editorText = RootShell.exec("cat \"${entry.fullPath}\"", true).outText
                                editingEntry = entry
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("打开 / 文本编辑") }

                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                val res = RootShell.exec("od -tx1 -tc -N 512 \"${entry.fullPath}\"", true)
                                infoDialog = Pair("Hex 预览: ${entry.name}", res.outText.ifBlank { res.errText })
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Hex 十六进制预览") }

                        if (entry.name.endsWith(".ko", true)) {
                            TextButton(onClick = {
                                selectedEntry = null
                                scope.launch {
                                    val res = RootShell.exec("insmod \"${entry.fullPath}\"", true)
                                    if (res.isSuccess) Toast.makeText(context, "已加载: ${entry.name}", Toast.LENGTH_SHORT).show()
                                    else {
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
                                    infoDialog = Pair("SQLite 表: ${entry.name}", res.outText.ifBlank { res.errText })
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("查看 SQLite 表") }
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
                                RootShell.exec("cp -r \"${entry.fullPath}\" \"$otherPanePath/\"", true)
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
                        TextButton(onClick = {
                            selectedEntry = null
                            scope.launch {
                                RootShell.exec("ln -s \"${entry.fullPath}\" \"$otherPanePath/${entry.name}\"", true)
                                refreshBoth()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("创建软链接到另一栏") }
                    }

                    TextButton(onClick = { selectedEntry = null; permEntries = listOf(entry) }, modifier = Modifier.fillMaxWidth()) { Text("权限 / 所有者 / SELinux") }
                    TextButton(onClick = { selectedEntry = null; renameEntry = entry }, modifier = Modifier.fillMaxWidth()) { Text("重命名") }
                    TextButton(onClick = { selectedEntry = null; deleteEntries = listOf(entry) }, modifier = Modifier.fillMaxWidth()) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedEntry = null }) { Text("关闭") } }
        )
    }

    permEntries?.let { targets ->
        var mode by remember { mutableStateOf("755") }
        var owner by remember { mutableStateOf(targets.firstOrNull()?.owner ?: "") }
        var seContext by remember { mutableStateOf("") }
        var recursive by remember { mutableStateOf(false) }
        LaunchedEffect(targets) {
            if (targets.size == 1) {
                seContext = RootShell.exec("ls -Zd \"${targets.first().fullPath}\"", true).outText.substringBefore(" ")
            }
        }
        AlertDialog(
            onDismissRequest = { permEntries = null },
            title = { Text("属性修改 (${targets.size} 项)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mode, onValueChange = { mode = it }, label = { Text("chmod 八进制 (如 755 / 644)") }, singleLine = true)
                    OutlinedTextField(value = owner, onValueChange = { owner = it }, label = { Text("chown (user:group)") }, singleLine = true)
                    OutlinedTextField(value = seContext, onValueChange = { seContext = it }, label = { Text("chcon 上下文 (可选)") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = recursive, onCheckedChange = { recursive = it })
                        Text("递归应用到子目录 (-R)")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val rFlag = if (recursive) "-R " else ""
                    scope.launch {
                        targets.forEach { t ->
                            if (mode.isNotBlank()) RootShell.exec("chmod $rFlag$mode \"${t.fullPath}\"", true)
                            if (owner.isNotBlank()) RootShell.exec("chown $rFlag$owner \"${t.fullPath}\"", true)
                            if (seContext.contains(":")) RootShell.exec("chcon $rFlag$seContext \"${t.fullPath}\"", true)
                        }
                        permEntries = null
                        refreshBoth()
                    }
                }) { Text("应用") }
            },
            dismissButton = { TextButton(onClick = { permEntries = null }) { Text("取消") } }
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
                    modifier = Modifier.fillMaxWidth().height(340.dp),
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
        var searchContent by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("在 $currentActivePath 搜索") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = keyword, onValueChange = { keyword = it }, label = { Text("关键词") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = searchContent, onCheckedChange = { searchContent = it })
                        Text("搜索文件内容 (grep)")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showSearchDialog = false
                    scope.launch {
                        val cmd = if (searchContent) "grep -rn \"$keyword\" \"$currentActivePath\" 2>/dev/null | head -n 50"
                        else "find \"$currentActivePath\" -maxdepth 4 -iname '*$keyword*' 2>/dev/null | head -n 80"
                        val res = RootShell.exec(cmd, true)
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

    deleteEntries?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleteEntries = null },
            title = { Text("确认删除 (${targets.size} 项)") },
            text = { Text("确定彻底删除选中的 ${targets.size} 个项目吗？此操作不可恢复。") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        scope.launch {
                            targets.forEach { t -> RootShell.exec("rm -rf \"${t.fullPath}\"", true) }
                            deleteEntries = null
                            refreshBoth()
                        }
                    }
                ) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { deleteEntries = null }) { Text("取消") } }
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
    selectedPaths: Set<String>,
    isActive: Boolean,
    onActivate: () -> Unit,
    onBack: () -> Unit,
    onEntryClick: (FileEntry) -> Unit,
    onEntryLongClick: (FileEntry) -> Unit
) {
    Column(modifier = modifier.clickable { onActivate() }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", modifier = Modifier.size(16.dp))
            }
            Text(
                text = path,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider()
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(entries, key = { it.fullPath }) { entry ->
                val isSelected = entry.fullPath in selectedPaths
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else androidx.compose.ui.graphics.Color.Transparent
                        )
                        .combinedClickable(
                            onClick = { onEntryClick(entry) },
                            onLongClick = { onEntryLongClick(entry) }
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when {
                            isSelected -> Icons.Rounded.CheckCircle
                            entry.linkTarget != null -> Icons.Rounded.Link
                            entry.isDir -> Icons.Rounded.Folder
                            else -> Icons.Rounded.Description
                        },
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            entry.isDir -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${entry.perms.take(4)} ${if (entry.isDir) "<DIR>" else entry.sizeText}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1
                        )
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}
