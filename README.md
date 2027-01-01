# GreypsRootTools

[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20%7C%20Material%203-4285F4)](https://developer.android.com/compose)
[![Version](https://img.shields.io/badge/Version-2.1.0-blue)]()

**GreypsRootTools** 是一款基于 Kotlin + Jetpack Compose 构建的轻量级、零冗余依赖的 Android Root 全能系统工具箱。

不同于仅专注于 Root 授权与模块管理的传统工具，本项目致力于将 **MT 管理器级的文件操作**、**应用与设备所有者管理**、**底层系统/分区/内核调校** 以及 **交互式 Root 终端** 整合在同一个简洁高效的 Material 3 应用中。

---

## 核心功能

### 1. 概览 (Dashboard)
* **Root 状态检测**：自动校验 `su` 权限 (`uid=0`)。
* **设备与内核信息**：实时读取设备型号、Android 版本、ABI、内核版本、SELinux 状态、A/B 活动槽位、电池电量与温度、当前顶层 Activity。
* **高级电源菜单**：一键重启、软重启 (`killall zygote`)、Recovery、Bootloader、Fastbootd、关机。

### 2. 文件管理 (Files)
* **单栏 / 双栏视图**：支持左右双栏自由切换与跨栏复制 / 移动，内置 `/`、`/sdcard`、`/data/data`、`/data/adb/modules`、`/data/local/tmp`、`/system`、`/vendor` 快捷路径。
* **Root 分区与属性控制**：一键重新挂载读写 (`mount -o remount,rw`)，完整支持 `chmod`、`chown`、`chcon`（SELinux 上下文）修改。
* **逆向与实用工具**：
  * 文本编辑器（保存前自动生成 `.bak` 备份）
  * Hex 十六进制预览（前 512 字节）
  * SQLite 数据库表浏览 (`sqlite3`)
  * 目录空间占用分析 (`du -sh` Top 30)
  * APK 覆盖/降级安装 (`pm install -r -d`)
  * `.ko` 内核模块一键 `insmod` 加载与 `modinfo` 查看
  * `zip` / `tar.gz` 解压、MD5 / SHA256 校验、按文件名搜索

### 3. 应用与权限管理 (Apps)
* **多维筛选**：支持 `用户` / `系统` / `已冻结` / `全部` 分类及名称/包名搜索，展示真实图标、版本号与 UID。
* **强制卸载与残留清理**：卸载前自动尝试解除 Active Admin，随后执行卸载并清理 `/data/data/<pkg>`、`/data/user/0/<pkg>`、`/sdcard/Android/data/<pkg>` 残留目录；支持 `cmd package install-existing` 恢复已卸载的系统应用。
* **设备所有者 / Admin 管理器**：查看 `dpm list-owners`，支持 `dpm set-device-owner` 激活与 `dpm remove-active-admin` 强制移除。
* **应用级防火墙 (`iptables`)**：按 UID 一键禁止/恢复指定应用联网，独立防火墙页支持查看与清空 `OUTPUT` 规则。
* **进阶操作**：冻结/解冻、强制停止、清除数据、组件禁用/启用、AppOps 查看、APK + 数据备份、多用户列表。

### 4. 系统管理 (System)
* **调校与 ADB**：SELinux 模式切换、CPU 调速器 (`cpu0`) 切换、屏幕 DPI 调整/重置、一键开启/关闭 5555 端口无线 ADB、释放页面缓存 (`drop_caches`) 与 `swappiness` 查看/修改。
* **分区与槽位**：查看当前 A/B 活动槽位，列出 `/dev/block/by-name/` 分区并支持一键 `dd` 备份为 `.img`。
* **模块管理**：查看 `/data/adb/modules/` 下的 Magisk / KernelSU / APatch 模块，支持一键禁用/启用。
* **内核模块 (KO)**：输入路径及可选参数一键 `insmod` 加载、查看 `modinfo`、列出 `lsmod` 已加载模块并一键 `rmmod` 卸载；加载失败自动附带 `dmesg` 报错。
* **网络、进程与配置**：活跃连接与端口查看 (`ss`/`netstat`)、`ps -ef` 进程过滤与 `kill -9`、`/system/etc/hosts` 编辑器（自动备份）、`settings` 三表 (`global`/`secure`/`system`) 增查、`getprop` 属性过滤。

### 5. 终端与日志 (Terminal)
* **交互式 Shell**：支持 `SU` / `SH` 模式切换，内置常用快捷命令按钮（查权限、查 KO、磁盘、内存、SELinux、查 Owner、查模块、自启脚本）。
* **日志查看器**：内置 **Logcat**（最近 200 行）与 **内核 dmesg**（最近 150 行）关键词过滤查看。

---

## 技术栈与环境要求

* **语言**：Kotlin 2.0+
* **UI 框架**：Jetpack Compose + Material 3（支持动态取色）
* **异步**：Kotlin Coroutines
* **依赖特点**：**零第三方 Root 库依赖**，直接基于 `ProcessBuilder` 封装轻量级 `RootShell`
* **最低系统要求**：Android 8.0 (API 26) 及以上，已获取 Root 权限（Magisk / KernelSU / APatch）
* **编译环境**：Android Gradle Plugin (AGP) 8.7+ / 9.0+，JDK 17，Compile SDK 35

---
