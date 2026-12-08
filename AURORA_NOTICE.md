# NOTICE · 版权与许可证声明

## 本作品

**极光 ZeroTermux · 图形增量层 v1.0.4**
修改日期：2026-12-08
基于 `hanxinhao000/ZeroTermux`（versionName `0.118.3.64`）的修改版本。

上游 `LICENSE.md` 声明该仓库以 **GNU General Public License v3.0 only（GPL-3.0-only）** 授权。
本作品整体同样以 **GPL-3.0-only** 授权，完整源码随本仓库公开。

App 内「关于 → 法律声明」按 GPLv3 要求展示了交互式声明。

## 上游许可证与例外（逐字保留，未删改）

- 上游 `LICENSE.md`、**`termux-shared/LICENSE.md`**、`app/src/main/jniLibs/LICENSE` 均原样保留。
- terminal-emulator / terminal-view：源自 jackpal/Android-Terminal-Emulator，**Apache-2.0**
- libcore/ojluni（`com.termux.shared.file`）：**GPLv2 only + Classpath exception**
- libsuperuser（`StreamGobbler`）：**Apache-2.0**
- 其余第三方 Maven / JitPack / 本地 aar·jar 依赖：各自许可证，见上游工程依赖声明

上游版权声明、作者信息、README 内的免责与非商用声明全部逐字保留。

## 本派生做了哪些修改

1. **未修改**：上游 2066 个文件中的 2065 个，逐字未动（SHA-256 见 `UPSTREAM_INTEGRITY.txt`）。
2. **受控修改 + 纯追加**（`app/src/main/AndroidManifest.xml`，唯一被改的文件）：
   - 把 `TermuxGuideActivity` 首个 `LAUNCHER` category 改为 `DEFAULT`，桌面只保留一个图标；
     引导页类名、`LEANBACK_LAUNCHER`、`shortcuts` 全部保留。
   - 在 `</application>` 前追加 `.aurora.AuroraHomeActivity` 声明（唯一 LAUNCHER、独立图标）。
   除此之外上游原文任何一行未删未改，由 `scripts/verify_upstream.py` 逐字节校验。
3. **新增文件**（不覆盖任何上游文件）：
   - `app/src/main/java/com/termux/aurora/AuroraHomeActivity.java`
   - `app/src/main/java/com/termux/aurora/AuroraUi.java`
   - `app/src/main/java/com/termux/aurora/AuroraTools.java`
   - `app/src/main/res/values/aurora_theme.xml`
   - `app/src/main/res/drawable/aurora_icon_bg.xml` / `aurora_icon_fg.xml`
   - `app/src/main/res/mipmap-anydpi-v26/ic_launcher_aurora*.xml` 及各密度 `ic_launcher_aurora*.png`
   - `AURORA_README.md` / `AURORA_CHANGES.md` / `AURORA_NOTICE.md`
   - `UPSTREAM_INTEGRITY.txt`
   - `scripts/verify_upstream.py` / `assert_release.py` / `scripts/upstream_manifest_original.xml` / `scripts/zt_build.py` / `scripts/fix_build_resources.py`
   - `.github/workflows/aurora-build.yml` / `.github/workflows/deliver-apk.yml`

## v1.0.4 说明

本版按需求允许修改上游，但改动仅限版本号、应用名、图标引用与一个提示 View 的视觉属性，
全部记录在 `scripts/allowed_upstream_patches.txt`（逐项核对原始与允许后 hash）；任何上游类、方法、资源引用、
权限声明与功能入口均未删除。GPL-3.0-only 授权与上游许可证声明适用范围不变。

## 声明

本项目与 ZeroTermux 原作者、Termux 官方项目均无隶属关系。
未使用其商标、应用商店条目或私有签名密钥；`phone.jks` 是上游自行公开在仓库中的文件。
上游 README 的「仅供个人学习交流、不得商用」声明同样适用于本派生。
不构成法律意见；授权疑问以上游仓库内 LICENSE 文件为准。


## v1.0.5 说明

本版新增 3 个极光自写 Activity 与一个图形抽屉，均为新增 Java 文件，
`AndroidManifest.xml` 仅追加 3 条不带 LAUNCHER 的声明；上游 Java / Kotlin /
资源引用与全部功能入口未改动、未删除。`doubleClicke()` 与 `DrawerConsumer`
原样保留，双击等手势继续可用。GPL-3.0-only 授权与上游许可证声明适用范围不变。


## v1.0.6 说明

本版新增的图形化全部挂载在 `TermuxActivity` 内，不是独立界面。
`TermuxActivity.java` 仅在 `onCreate` 末尾纯追加一行调用，移除该追加后文件
SHA-256 与上游基线一致，可验证上游任何原有逻辑、权限声明与功能入口均未删除、
未修改。`doubleClicke()` / `DrawerConsumer` / 全部上游菜单与工具箱照旧可用。
GPL-3.0-only 授权与上游许可证声明适用范围不变。


## v1.0.7 说明

本版为崩溃修复与全面排查版，未新增任何网络访问、数据收集或权限申请。
`SECURITY_AUDIT.md` 记录了全仓静态审计的范围、命中与限制；其中「私钥公开」
与「上游自带 27 权限 / 155 域名」是上游既有事实，不是本版引入。
GPL-3.0-only 授权与上游许可证声明适用范围不变。


## v1.0.8 说明

本版新增的命令历史、配置备份与偏好数据全部存放在 App 私有 `getFilesDir()` 下的
`home/aurora-data/`，不申请存储权限、不读取剪贴板内容、不访问外部存储。
本机环境信息通过纯 Java 读取 `/proc/meminfo` 与 `StatFs` 获得，不执行 shell、不联网。
`SECURITY_AUDIT.md` 已复核上述结论。GPL-3.0-only 授权与上游许可证声明适用范围不变。

## v1.0.9 说明

本版新增的图形化命令表单只把用户**主动填入并点击执行**的命令送进当前终端会话，
参数用单引号转义，不自动执行任何内容、不联网、不收集输入。
「已装包」读取为本地 `dpkg-query`，结果只在面板内显示，不写出 App。
`SECURITY_AUDIT.md` 已复核。GPL-3.0-only 授权与上游许可证声明适用范围不变。

## v1.1.0 说明

本版新增的宏、屏幕日志、脚本文件列表全部存放在 App 私有目录
（`home/aurora-data/`、`home/aurora-logs/`、`home/aurora-scripts/`），
不申请存储权限、不读取剪贴板内容、不访问外部存储。
「本地包搜索」只调用本地 `apt-cache` 索引，不联网、不下载索引。
宏在连跑前会列出全部步骤由用户确认，不自动执行。
`SECURITY_AUDIT.md` 已复核。GPL-3.0-only 授权与上游许可证声明适用范围不变。

## v1.1.1 说明

本版新增的底部手势抽屉与安装进度卡只做两件只读的事：观察 `MotionEvent`、
读取 `TerminalView.getVisibleTerminalText()`。不执行命令、不联网、不上传、
不申请任何新权限、不读取剪贴板内容、不写外部存储。
手势观察器永远返回 `false`，终端与上游全部触摸交互原样保留。
`BoomWindow` 的受控改动只调整空列表提示的视觉并增加点击收起，未删除上游任何功能。
`SECURITY_AUDIT.md` 已复核。GPL-3.0-only 授权与上游许可证声明适用范围不变。

## v1.2.0 说明

本版「命令行图形化」与「内网穿透图形化」**只做本地字符串拼接**：
不联网、不下载客户端、不内置任何穿透二进制、不替用户登录、不读取剪贴板内容。
生成的命令由用户主动点「▶ 执行」才注入当前终端会话，预览框所见即所执行。
「上游与许可」卡展示的仓库与签名目录地址仅提供**复制**，不自动打开浏览器。
上游 ZeroTermux 是基于 Termux 二次开发的**非盈利软件**，本包保留其全部功能与 GPL 声明。
`SECURITY_AUDIT.md` 已复核。
