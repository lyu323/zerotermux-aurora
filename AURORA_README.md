# 极光 ZeroTermux · 图形增量层 v1.0.4

**基底**：[hanxinhao000/ZeroTermux](https://github.com/hanxinhao000/ZeroTermux) main 分支（versionName `0.118.3.64`，versionCode `118`）
**做法**：拉上游完整源码，**Java / Kotlin / 资源 / gradle / 签名配置全不碰**，只在 `AndroidManifest.xml` 做一处受控修改，再纯增量叠加图形层。

## 一句话

上游 **2065 个文件逐字未动**；`AndroidManifest.xml` 只做两件事：把上游引导页的 `LAUNCHER` category 改成 `DEFAULT`（桌面不再重复出图标），并在 `</application>` 前**追加**极光首页声明。另外新增 3 个 Java 类、独立图标资源、主题、文档与 CI 工作流。原版所有功能（引导页、终端、备份恢复、容器切换、源切换、Linux 发行版、X11…）一个不少，桌面只留「极光终端」一个图标。

## 「不改源码」是可核验的

`UPSTREAM_INTEGRITY.txt` 记录上游每个文件的 SHA-256，`scripts/verify_upstream.py` 逐文件比对：

```bash
python3 scripts/verify_upstream.py
# 上游文件数        = 2066
# 逐字未改          = 2065
# 受控修改+追加      = 1 ['app/src/main/AndroidManifest.xml']
# 新增文件(白名单)  = 29
# 被改/缺失         = 0
```

Manifest 是唯一特例，允许且仅允许两处：① 上游 `TermuxGuideActivity` 首个 `LAUNCHER` category 改为 `DEFAULT`；② `</application>` 前追加新 Activity。校验脚本构造「上游原文 + 这一处替换」作为基线，要求成品前缀逐字一致、尾部逐字一致、新 Activity 确实存在，且引导页类名 / `LEANBACK_LAUNCHER` / shortcuts 都还在。

## 新增的图形层

- **Aurora 深色玻璃**：渐变竖条分区、半透明卡片、薄荷描边、三级圆角
- **悬浮胶囊玻璃底栏 4 Tab**：总览 / 命令 / 扩展 / 关于，切页只切 `visibility`，不重建 View
- **只点按切页**：没有长按、没有水滴透镜、没有拖拽吸附
- **字号三档**（右上 `Aa`）、命令历史 8 条、状态重新体检
- **独立自适应图标**（薄荷 `>_` + 深蓝极光带），与上游图标一眼可分
- **状态栏安全边距**（按 `status_bar_height` 动态算），挖孔屏不压标题
- **选中态薄荷描边 + 加粗**，当前在哪个 Tab 一眼看清
- **按钮按压反馈**（140ms 自动复位，不依赖 UP 回调）、分区标题可带右侧副标题
- **字号与超时偏好重启后保留**（SharedPreferences）

## 新增的「其他功能」

| 页 | 能做什么 |
| --- | --- |
| 总览 | 设备 / Android 版本 / ABI / `$PREFIX` / 用户态是否已解压 / 私有目录 / 可用空间；单入口说明、「进入完整终端」+「首次初始化」+ **一键系统体检** |
| 终端 | `/system/bin/sh -c` 真执行；等宽输出 + 命令回显 + 自动滚底、耗时与退出码、**可手动停止**、8/15/30 秒三档超时、20 条历史持久化与上/下翻、12 条系统命令速查 |
| 插件 | **模块中心**：环境自检、4 套终端外观预设（写 `termux.properties`）、4 套配色（写 `colors.properties`）、4 个镜像一键固定 `sources.list`、16 项插件速装、6 段脚本库（真保存到 home）、自定义命令持久化、配置导出 |
| 扩展 | **6 段脚本片段一键填入并运行**、8 种语言运行时速查、**📂 文件速览**（SAF 零权限，显示名称/大小/行数/前 20 行 + 复制内容）、边界说明 |
| 关于 | GPLv3 声明、上游来源、改动范围、**v1.0.4 更新记录**、分享环境信息 |

新增代码在 `app/src/main/java/com/termux/aurora/`，**不 import 上游任何类**，通过 `ComponentName(getPackageName(), ...)` 显式拉起原版终端与引导页（不再硬编码包名）。

## 包名与签名（重要，装前看）

本版**沿用上游原样**：

- 包名 `com.termux`（manifestPlaceholders / namespace / sharedUserId 全没动）
- 签名用仓库自带的 `phone.jks`（alias `phone1`，与上游 ZeroTermux 分发版同一证书）
- bootstrap 走上游 `downloadBootstraps` 任务，版本 `2026.08.02-r1+apt.android-7`

因此：

| 和谁 | 结果 |
| --- | --- |
| 上游 ZeroTermux 分发版 | ✅ 同签名，**可直接覆盖升级** |
| 官方 Termux（F-Droid / GitHub） | ❌ 同包名不同证书，`INSTALL_FAILED_UPDATE_INCOMPATIBLE`，**装前需卸载官方版** |

这是「不改源码」的必然代价。要既不动上游源码又和官方共存，只能改 `applicationId` + 重编译 bootstrap，那就得动配置与二进制，不在本版范围内。

**桌面、应用信息页、关于页三处名称/图标/版本已统一**：都显示「极光终端」、
薄荷自适应图标、版本 `1.0.3`；上游基线 `0.118.3.64` 在关于页如实保留。
之前不一致是因为系统应用详情页读 `<application>` 的 label/icon 与
`build.gradle` 的 `versionName`，桌面却读启动 Activity 自己的 label/icon。

**本版起桌面只有一个「极光终端」图标。**上游 `TermuxGuideActivity` 的 `LAUNCHER` 已改为 `DEFAULT`，不再被桌面枚举；它仍可从总览页的「首次初始化 / 引导页」按钮进入，`LEANBACK_LAUNCHER` 与长按快捷方式也保留在极光图标上。

## 构建

工具链沿用上游（不升级、不改版本）：Gradle 9.2.1 / AGP 8.13.2 / Kotlin 2.2.0 / JDK 17 / compileSdk 36 / minSdk 23 / NDK 29.0.14206865。

```bash
python3 scripts/verify_upstream.py
./gradlew :app:assembleDebug -Darch=arm64
# 产物：app/build/outputs/apk/debug/ZeroTermux-0.118.3.64-debug_arm64-v8a.apk
```

`-Darch=` 可选 `arm` / `arm64` / `x86` / `x86_64` / `all` / `universal`（上游自带逻辑，未改）。

推到 GitHub 后 `.github/workflows/aurora-build.yml` 先跑 `scripts/assert_release.py`（单入口 / 名称图标版本统一 / 受控改动 / 上游功能零删除 / 模块中心），再装 SDK/NDK → 编译 arm64 → `apksigner verify` → 上传构件 → 发 Release；`deliver-apk.yml` 再把 APK 推到独立 `apk` 分支便于交付。上游自带的 `.github/workflows/CI.yml`、`build.yml` 与根目录 `android.yml` 都**原样保留**。

## 如实边界

- **没做真机验证**：编译、bootstrap 下载、签名校验可在 CI 自动跑通，图形层与上游首次引导的交互要装一次才确认。
- 图形页的「系统 Shell」是 Android 系统 `/system/bin/sh`，**不是** ZeroTermux 的 Linux 用户态，没有 `pkg` / `python`。
- 上游 `LICENSE.md` 是 **GPL-3.0-only**，本派生同样以 GPL-3.0-only 授权；详见 `AURORA_NOTICE.md`。
- `phone.jks` 是上游公开在仓库里的签名文件，私钥公开，只保证与上游分发版兼容，不提供安全保证。
- 上游 README 声明「仅用于个人学习交流，不得商用」，本派生沿用该声明。

## 逐文件改动清单

见 `AURORA_CHANGES.md`。


## v1.0.4 名称与版本说明

| 位置 | 之前 | 现在 |
| --- | --- | --- |
| 桌面启动器 | 极光终端 / 薄荷图标 | 极光终端 / 薄荷图标 |
| 系统「应用信息」 | ZeroTermux / 黑图标 / 0.118.3.64 | **极光终端 / 薄荷图标 / 1.0.6** |
| 上游关于页 | ZeroTermux | 极光终端（app_name 统一） |

`versionCode 118 → 122`，`versionName "0.118.3.64" → "1.0.6"`；上游 `validateVersionName()`
本身是空实现，换版本名不会触发构建失败。包名 `com.termux` 与签名证书不变。


## v1.0.4 终端与菜单全面优化

- **修白屏**：Tab 扩到 5 格后扩展/关于页索引未后移，「关于」空白。新增断言
  「5 个页面各赋值恰好一次」杜绝回归。
- **提示条**：原版终端的 `double_tishi` 从「居中盖住代码」改成**顶部细条**
  （alignParentTop / 10sp / 两行截断 / 短文案），文字、id 与上游
  `setVisibility` 逻辑一字未动。
- **菜单栏**：上游抽屉根背景改深蓝、7 张卡片改玻璃色；额外键栏加深色底。
- **输出着色**：命令回显薄荷加粗、错误红、成功绿、元数据蓝、分隔线暗。
- **更多命令**：顶部横滑快捷栏 10 条；速查 15 → **30 条**按 5 组。
- **更多插件**：16 → **32 项**按 5 组；脚本库 6 → **10 段**。
- **其他功能**：输出保存为 txt / 分享 / 命令收藏 / 批量填历史 /
  首次启动自动写推荐终端外观（已有配置绝不覆盖）。


## v1.0.5 图形抽屉与新手友好

**核心变化：主入口从「手势」迁移到「抽屉」。**

点左上角 **☰**（或总览页「🆕 第一次用？」）打开抽屉，分组提供：

| 分组 | 内容 |
| --- | --- |
| 🆕 新手与图形化 | 4 步引导、图形化终端外观、代码实验室 |
| ✋ 原双击功能 · 现已图形化 | 快捷命令栏 / 工具箱 / 文件浏览器 / 会话菜单栏 |
| 🔎 命令搜索 | 30 条速查按关键字过滤，点结果直接在系统 Shell 执行 |
| 📄 主页面 | 5 个 Tab 一键直达 |
| ⚙ 上游原版功能 | 设置、ZeroTermux 设置、菜单、X11、容器、换源、在线脚本、关于、引导页（9 个，逐字取自上游 Manifest） |

**上游的双击 / 音量键 / 双指单击 / 右侧菜单手势一个没删**，`TermuxActivity.doubleClicke()`
与 `DrawerConsumer` 原样保留；只是提示文案改成「抽屉优先」，并在抽屉里给出等价的
图形化路径。图112 那个上游抽屉本身也还在，配色已与极光统一。

**新增三个独立页**（纯代码布局，不占主底栏）：

- `AuroraGuideActivity`：4 步引导、一键新手配置（外观 + 换源 + 装包命令）、黑话对照表
- `AuroraLookActivity`：5 个滑块（内边距 / 回滚行 / 工具栏 / 光标闪烁）+ 实时预览 +
  4 套配色，写 `termux.properties` / `colors.properties`，键名逐字取自上游 `TermuxPropertyConstants`
- `AuroraLabActivity`：C / Python / Node / Shell 代码编辑，按 `$PREFIX/bin` 实探运行时，
  写入 `~/aurora-lab/` 并生成真编译/运行命令（你截图里的 clangd 21.1.8 现在就能跑 C）

**如实边界**：实验室不内置编译器/解释器、不下载二进制、不提权；探测 ✗ 就在完整终端
`pkg install` 装一次。极光层只写配置和脚本，不接管用户态。


## v1.0.6 纠偏：图形化在「完整终端」里

上一版把新手引导、图形外观、代码实验室做成了独立界面，**理解偏了**。
本版不再给终端之外加新界面，所有东西都装进 `TermuxActivity` 本体：

| 终端内新增 | 说明 |
| --- | --- |
| 顶部状态条 | 会话 pid / 架构 / 时钟，⚙ 直接开面板，可 × 隐藏 |
| 右下 ⚙ 悬浮球 | 常驻、不挡输入，点开半屏控制台 |
| 半屏图形控制台 | 显示 / 命令 / 插件 / 脚本 / 工具 五栏 |
| 上游左抽屉卡片 | 图114 那个菜单里多一张「✦ 极光终端图形面板」 |

**显示栏**：字号滑块调 `TerminalView.setTextSize()` **实时生效**；4 套配色写
`colors.properties`、4 套外观预设写 `termux.properties`（键名逐字取自上游
`TermuxPropertyConstants`），配「↻ 重进终端」按钮。

**命令 / 插件 / 脚本栏**：30 条速查、32 项 `pkg install`、10 段脚本，点一下
调用 `TerminalView.sendTextToTerminal(cmd + "\n")` **直接写进当前会话执行**，
不是复制到剪贴板、不是跳到别的页面。脚本先存到 `~/aurora-scripts/` 再注入 `sh` 运行。

**工具栏**：Ctrl+C（`TerminalSession.write(new byte[]{3})`）、清屏、
复制当前屏幕文本（`getVisibleTerminalText()`）、自定义命令收藏、
以及上游左抽屉 / 右菜单 / 工具箱 / 键盘的图形化直达（调用 `doubleClicke(x)`，
手势本身一个没删）。

**上游零删除的硬证明**：`TermuxActivity.onCreate` 末尾只**纯追加 3 行**
（空行 + 注释 + 一行 `AuroraTerminalBridge.attach(this)`）。把这 3 行移除后，
文件 SHA-256 与 `UPSTREAM_INTEGRITY.txt` 记录的上游基线**完全相等**；
`assert_release.py` 每轮 CI 都核验这一点。2055 个上游文件逐字未改，
11 个受控改动全在白名单内。


## v1.0.7 修崩溃 + 全面排查

### 修了什么
- **崩溃**：点「配色」第 3/4 套抛 `ArrayIndexOutOfBoundsException: length=17; index=17`。
  根因是 4 套配色每段只有 17 个字段，代码却按 `3 + 16 = 19` 段读。现在固定 19 段、
  逐段 hex 校验、`idx` 全 clamp、点击外层再包 `try-catch`，任何异常都不会抛回上游。
- **图116 状态条盖住 `~ $` 命令行**：状态条从 FrameLayout 浮层改成**插入
  `activity_termux_content` 的第 0 项**，终端被自然往下挤，不再叠字；高度压到 4dp。
- **图116 两行报错**（如实说明，不是 App 崩溃）：
  - `E: dpkg was interrupted` → 工具栏「🔧 修复 dpkg」注入 `dpkg --configure -a`
  - `No mirror or mirror group selected` → 来自上游 termux-tools 的 mirror group 机制，
    单写 `sources.list` 不保证消除；「🪞 官方换源」注入 `termux-change-repo`，
    「🪞 看当前源」「📋 复制诊断」一并加上。所有「已固定」文案改成如实表述。

### 新增 / 优化
- 终端控制台：命令搜索框过滤 30 条速查、字号 `A−/A＋` 与持久化、记住上次打开的 Tab
- 悬浮球长按隐藏/恢复、状态条一键开关、字号重进后自动恢复
- 修抽屉插卡索引（`Math.min(1, ...)` → 固定 0）、Tab 行改用 tag 定位、
  关闭动画竞态、`doubleClicke` 加类型判断、Handler 加 `isFinishing/isDestroyed` 守卫
- 全量排查：所有 `*_NAMES/*_CMDS/*_BODIES` 数组等长、GROUP_START 递增不越界、
  `saveScript` 越界回退、反射失败静默、所有 `getChildAt` 有边界检查

### 安全审计
见 `SECURITY_AUDIT.md`：极光层 0 网络请求 / 0 数据外发 / 0 动态加载 / 0 新权限 /
0 硬编码凭据；唯一确认的风险是上游自带的 `phone.jks` 私钥随公开仓库公开。
上游 27 个权限与 155 个域名是上游既有事实，报告里逐项列明，不替上游背书。

> 说明：崩溃截图里「开发者群一(QQ):885832352」是上游 `ZTConstantConfig.java`
> 自带的提示文案，不是极光层加的，不需要真的去加群。

> 编译修正：`Activity` 没有 `findViewWithTag()`，状态条/悬浮球开关统一改走 content View 查找；断言已加防回归。


## v1.0.8 加功能 + 抠细节（全部仍在完整终端内）

控制台 **5 栏 → 7 栏**，Tab 改横滑，标题显示当前栏名。

### 新增「历史」栏
- 每次通过图形面板注入的命令**自动记历史**（同命令去重、最多 40 条、带时间）
- 点一下重跑；长按弹菜单：重新执行 / 删除这条 / 复制命令 / 看全文
- 一键复制全部、一键清空、刷新

### 新增「设置」栏
| 组 | 内容 |
| --- | --- |
| 执行安全 | 二次确认开关（默认关；开了执行前弹确认框，防误点） |
| 面板高度 | 50% / 66% / 85%，立即生效并持久化 |
| 悬浮球 | 重置位置、显示/隐藏、字号复位 |
| 配置备份 | 备份 / 恢复 `termux.properties`、`colors.properties`、`sources.list` 到 App 私有目录；不读剪贴板、不写外部存储 |
| 本机环境 | 纯 Java 读 `/proc/meminfo` + `StatFs`：内存、私有存储、CPU 核、堆上限、bootstrap/配置/脚本目录状态、版本；**不联网、不执行 shell、不读隐私** |
| 重置 | 重置极光偏好、清空历史、复制诊断 |

### 工具栏新增 14 个快捷按键/符号
`Tab` `⌃C` `⌃D` `⌃Z` `ESC` `↑` `↓` `|` `>` `&&` `$PREFIX` `~` `/` `#`
—— 点一下直接送进当前会话、不自动回车；控制字符走 `TerminalView.sendTextToTerminal()`。

### 细节优化
- **命令 / 插件 / 脚本 / 收藏项长按显示完整命令**，名字被截断也不会误点
- 悬浮球**长按拖动改位置**并记住；原来的「长按隐藏」移到「工具」「设置」栏开关，避免和拖动抢事件
- **返回键先收面板**，不直接退出终端
- 任一栏渲染异常只在该栏显示错误 + 「↻ 重新加载本栏」，**不再把崩溃抛回上游终端**
- `inject()` 统一入口：空串/超长防御 → 可选二次确认 → 记历史 → 真注入会话
- 切栏自动滚回顶部；抽屉卡片 4 入口 → 6 入口（显示/命令/插件/脚本/历史/设置）

### 安全审计复核
`SECURITY_AUDIT.md` 已追加 v1.0.8 复核：新增的历史文件、备份文件、偏好全部落在
`getFilesDir()/home/aurora-data/` 私有目录；极光层仍 **0 网络请求 / 0 数据外发 /
0 动态加载 / 0 新权限 / 0 硬编码凭据**；唯一新增的 Android API 是 `AlertDialog`
（本地确认框）、`StatFs`（本地磁盘）、`MotionEvent`（拖动），均不涉及数据出 App。

## v1.0.9 命令行图形化 + 修图117

### ① 第 8 栏「表单」：不用手打命令行
| 表单 | 填什么 | 生成什么 |
| --- | --- | --- |
| 包管理 pkg | 操作（安装/卸载/搜索/查看/更新索引/升级/清理）+ 包名 | `pkg install -y 'git'` 等 |
| Python 包 | 库名 | `python -m pip install 'requests'` |
| Git | 仓库 URL | `git clone '...'` |
| 一键起服务 | 端口 + Python/PHP/BusyBox | `python -m http.server 8080 --bind 0.0.0.0` 等 |
| 路径操作 | 路径 + cd/ls/mkdir/cat/du | `ls -la '~/projects'` 等 |
| 自定义模板 | 模板 + 参数 | `{ARG}` 替换成参数 |

**交互**：选操作 → 填参数 → 预览框实时显示最终命令 → 点「▶ 执行预览命令」。
参数统一用**单引号**包裹并转义内部单引号，含 `&`、`|`、`;` 也不会被 shell 拆开或注入；
预览里看到什么就执行什么，不猜、不拼黑盒命令。所有命令仍走 `inject()`，
因此自动记历史、可选二次确认、终端不可用时自动复制。

### ② 图117 的几个真问题
- **`ERROR: Installing pip is forbidden, this will break the python-pip package (Termux)`**
  → 是脚本库「Python 环境」里 `pip install --upgrade pip` 触发的。Termux 的 pip 由
  `python-pip` 包提供，**禁止自升级**。已删掉那两行，改成 `pkg install -y python python-pip`
  + `python -m pip --version`，并补一句人话说明。
- **`sh ~/aurora-scripts/aurora` 换行 `境.sh`** → 不是命令被截断，是窄屏**折行**，
  但中文文件名让折行看起来特别像坏了。脚本文件名改成纯 ASCII
  （`aurora_06_python.sh` 等 10 个），并在显示栏加 **10/14/18sp 三档字号预设**。
- **顶部青色圆角状态条挤掉终端第一行** → 默认改为**隐藏**，开启时也压成
  2dp 贴边细条、去掉大圆角。「工具」「设置」栏随时可再打开。
- **`No mirror or mirror group selected`** → 仍是上游 termux-tools 的提示，不是崩溃；
  工具栏「🪞 官方换源」注入 `termux-change-repo` 照旧可用。
- 右上角那个小说悬浮窗是**手机上其它应用的系统悬浮窗**，不是本 App 的层，
  本 App 管不到也不去动它。

### ③ 更多插件 / 模块
- 插件 **32 → 56 项**，分组 **5 → 8 组**：基础与仓库 / 语言运行时 / 更多语言 /
  服务与网络 / 网络诊断 / 图形与桌面 / 效率工具 / 文档与效率
- 新增 **4 套一键组合安装**：基础开发 / Web 后端 / 数据科学 / 网络工具
- 新增 **「已装包」图形化读取**：子线程调本地 `dpkg-query`，结果直接显示在面板里，
  不用敲命令、不联网、不写外部存储；bootstrap 未解压时给可解释提示
- 包名以 Termux 官方仓库为准，万一某个包改名，`pkg search <关键字>` 表单可直接查

### ④ UI / 细节
8 栏横滑自动滚到选中项、悬浮球 44→38dp 且更淡、抽屉卡片 6→7 入口、
脚本栏显示 ASCII 文件全名（长按）、每栏渲染异常仍只在该栏提示。

## v1.1.0 UI 全面优化 + 第 9 栏「宏」

### UI 优化（一处改，九栏全生效）
| 处 | 之前 | 现在 |
| --- | --- | --- |
| 分区标题 | 纯文字 | 深色玻璃卡片 + 圆角描边 + 内边距 |
| Tab 栏 | 只有选中变色 | 加 **2dp 薄荷指示条**，随选中动画滑动，跟着横滑一起滚，位置永远对齐 |
| 面板底部 | 随内容滚走 | **常驻操作条**：`⌃C 停止 / 🧹 清屏 / 📋 复制屏 / 💾 存屏 / ✕ 收起` |
| 头部 | 固定副标题 | 标题显示当前栏；副标题显示「极光版本 · 上游版本 · 当前时间」 |
| 显示栏 | 只能去终端看效果 | **实时字号预览框**，拖滑块立刻看到样例文字折行变化 |
| 历史空状态 | 一行小字 | 居中图标卡片，窄屏更易读 |

### ⑨ 宏栏：多条命令一键连跑
- 4 组内置：Python 项目起步 / Node 项目起步 / Git 提交一波 / 服务体检
- 命令之间用 `;;` 分隔；点一下**先弹窗列出全部步骤**，确认后才逐条 `inject()`
- 支持「＋ 新建宏」（名称 + 命令串）、长按「连跑 / 看步骤 / 复制 / 删除」、
  「↺ 恢复内置」；同名再建覆盖，最多 24 组
- 存 App 私有 `home/aurora-data/macros.txt`，不联网、不写外部存储

### 其他新功能
- **本地包搜索**：插件栏输入关键字 → 子线程调本地 `apt-cache` 索引（不联网、不下载索引）
  → 结果直接显示；关键字单引号转义，8 秒超时
- **已生成脚本文件**：脚本栏列出 `~/aurora-scripts/*.sh`，点运行、长按「看内容 / 复制 / 删除」；
  文件名做 `/` 与 `..` 校验，防路径越界
- **💾 存屏**：把 `TerminalView` 可见文本存到私有 `~/aurora-logs/screen-时间戳.txt` 并复制，
  排查报错时不用再截图
- **环境变量速查**：设置栏加纯文本说明卡（`$PREFIX` / `$HOME` / `$PATH` / `pkg` 等），
  另有「▶ printenv 排序查看真实变量」

### 边界
`apt-cache search` 读的是**本地索引**，首次使用前需 `pkg update` 才有完整结果；
它可能列出未安装但仓库里存在的包，点「安装」仍需走插件栏或表单栏。
