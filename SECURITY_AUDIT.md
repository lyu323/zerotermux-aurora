# 极光 ZeroTermux v1.0.7 · 代码安全审计

> 范围：本仓库全部 1762 个可解析文本文件（Java / Kotlin / XML / Gradle / MD / YML / SH / PY），
> 重点区分**「极光新增层」**与**「上游 ZeroTermux 自带」**。结论以可复核的静态扫描为准，
> 不做「绝对安全」这种承诺。

## 一、结论

**未在极光新增层发现恶意代码。** 极光层不联网、不读通讯录/短信/定位、不动态加载代码、
不申请任何新权限、不含硬编码凭据。扫描发现 **1 项配置风险**（签名私钥公开）与
**1 项需要注意的上游既有事实**（上游自带 27 个权限与 155 个外联域名），均如实列在下面。

## 二、极光新增层（8 个 Java 文件）

文件：`AuroraHomeActivity` / `AuroraModules` / `AuroraTools` / `AuroraUi` /
`AuroraGuideActivity` / `AuroraLookActivity` / `AuroraLabActivity` /
`term/AuroraTerminalBridge`。

| 检查项 | 命中 | 说明 |
| --- | --- | --- |
| 网络请求 API（`HttpURLConnection` / OkHttp / Retrofit / Socket / DownloadManager / WebView） | **0** | 没有任何主动外联代码 |
| 数据外发（SmsManager / TelephonyManager / ContactsContract / LocationManager / 账号 / 相机 / 录音） | **0** | 不读任何个人数据 |
| 动态代码加载（DexClassLoader / `Class.forName` / `System.loadLibrary`） | **0** | 无热更新、无远程下发 |
| 加密 / 混淆 / Base64 解码执行 | **0** | 无可疑载荷 |
| 危险权限申请 | **0** | 极光层没有新增任何 `<uses-permission>` |
| 硬编码 token / 私钥 / 云厂商密钥 | **0** | 全仓 `ghp_` / `github_pat_` / `AKIA` / `PRIVATE KEY` 均 0 命中 |
| URL 常量 | 7 | 全部是文档说明与 apt 镜像地址，没有请求代码 |
| 反射 | **1 处** | `AuroraTerminalBridge.addMenuCard()` 读上游私有字段 `mLayoutMenuAll`，用于往图114 的左抽屉插一张卡片；仅 `getDeclaredField` + `setAccessible`，失败静默返回，不影响上游 |
| 命令执行 | 5 处 | 全部**用户主动点击**才触发：`AuroraTools.run()` 用 `/system/bin/sh` 跑系统信息速查；脚本库「清理缓存」含 `rm -rf $PREFIX/var/cache/apt/archives/*`（作用域仅限 apt 缓存）；终端控制台通过 `TerminalView.sendTextToTerminal()` 注入用户选中的 `pkg` / `df` / `uname` 等命令 |
| 剪贴板 | 仅写入 | 复制命令 / 输出 / 诊断文本，**从不读取剪贴板内容** |

极光层写文件的位置只有：`getFilesDir()` 下的 `home/.termux/termux.properties`、
`colors.properties`、`usr/etc/apt/sources.list`、`home/aurora-scripts/`、
`home/aurora-lab/`、`aurora-logs/`，以及 SharedPreferences —— **全部是 App 私有目录**，
不申请外部存储权限、不扫描用户文件。

## 三、上游 ZeroTermux 既有的事实（不是本版加的）

### 权限面
上游 `AndroidManifest.xml` 自带 **27 个权限**，其中较为敏感的包括：
`READ_SMS` / `SEND_SMS` / `READ_CONTACTS` / `CAMERA` / `READ_PHONE_STATE` /
`READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` / `MANAGE_EXTERNAL_STORAGE` /
`SYSTEM_ALERT_WINDOW` / `WRITE_SECURE_SETTINGS` / `READ_LOGS` / `DUMP` /
`REQUEST_INSTALL_PACKAGES` / `RECEIVE_BOOT_COMPLETED` / `WAKE_LOCK`。

这些是**上游 ZeroTermux 原本就声明的**（对应它的短信/文件/悬浮窗/X11/容器/开机自启等功能），
极光层一个都没新增、一个都没删。Android 6+ 危险权限仍需运行时授权；
若你不需要这些功能，可在系统设置里逐个关掉，不影响终端本体。

### 外联域名
上游代码/资源里共出现约 **155 个域名**，包含 `api.openai.com`、`api.anthropic.com`、
`api.deepseek.com`（上游自带 AI 功能模块）、`api.github.com`（在线脚本/更新）、
大量 apt 镜像与文档站，以及若干**无法从名字判断用途**的域名
（如 `0daysecurity.com`、`alienryderflex.com`、`api.futureppo.top`）。

**如实说明**：这些域名来自上游 ZeroTermux，不是极光层引入的；本审计只做静态文本扫描，
没有对上游全部网络行为做动态抓包，因此**不替上游背书**。若你在意隐私，
建议自行在上游仓库 `hanxinhao000/ZeroTermux` 复核其在线脚本/AI 模块，
或在防火墙里限制该 App 的出站。

### 私钥公开（唯一确认的配置风险）
仓库根目录存在 `phone.jks`，`app/` 下存在 `dev_keystore.jks`，均为**签名密钥库**。
这是上游 ZeroTermux 自带的、本版沿用上游签名的结果 —— 好处是能与上游 ZeroTermux
直接覆盖升级、不用卸载；代价是**私钥随公开仓库一起公开**，任何人都可用同一证书签名 APK。

- 这不是「恶意代码」，是**发布配置风险**。
- 本仓库是二次开发分发用途，不承载你的个人账号；但请不要用这个证书去签任何
  涉及账号、支付、隐私的正式 App。
- 若要彻底隔离：换一张自己保管的证书重新签名（代价：与官方/上游 Termux 不能共存，
  且覆盖安装需先卸载旧版）。

### 崩溃对话框里的 QQ 群号
你截图里那句「程序出错…开发者群一(QQ):885832352」出自
`app/src/main/java/com/termux/zerocore/config/ZTConstantConfig.java` 与上游 `README.md`，
是**上游 ZeroTermux 自带的崩溃提示文案**，不是极光层加的，也不需要你真的去加群。
群号与用户提供的上游仓库 README 里的群号一致。

## 四、本版修掉的崩溃（回归验证）

`AuroraModules.colorsProps()` 旧实现：4 套配色每段只有 **17 个** `|` 分隔字段，
却按 `background/foreground/cursor + color0..color15 = 19` 段读取，
点第 3/4 套时抛 `ArrayIndexOutOfBoundsException: length=17; index=17`。

v1.0.7 修复：
- 每套固定 **19 段 hex**，逐段校验 `[0-9A-Fa-f]{6}`，不合格回退安全色；
- `idx` 统一 clamp 到 `[0, COLOR_NAMES.length)`，连 `COLOR_NAMES[idx]` 也用安全下标；
- 字段数组强制 `new String[19]`，即使配置被改坏也不越界；
- 所有配色 / 外观点击外层再加 `try-catch`，任何异常只 Toast，不抛回上游。

`assert_release.py` 每轮 CI 都会重新解析 4 套配色的段数与 hex 合法性，
并校验所有 `*_NAMES` / `*_CMDS` / `*_BODIES` 数组等长、GROUP_START 递增且不越界。

## 五、可复核方式

```bash
python3 scripts/assert_release.py     # 79+ 项静态断言（含数组配对、配色 19 段、恶意模式零命中）
python3 scripts/verify_upstream.py    # 上游 2055 文件逐字未改 + 11 处受控改动白名单
```

`TermuxActivity.java` 的「上游零删除」还有一条硬证明：把 onCreate 末尾纯追加的
3 行移除后，文件 SHA-256 与 `UPSTREAM_INTEGRITY.txt` 记录的上游基线完全相等。

## 六、许可与来源

上游：https://github.com/hanxinhao000/ZeroTermux （GPL-3.0-only，非盈利二次开发）
本项目沿用 GPL-3.0-only，详见 `AURORA_NOTICE.md`。


## v1.0.8 复核（新增功能后重扫）

| 检查项 | 结果 |
| --- | --- |
| 极光层 8 个 Java 文件重新扫描 | 网络请求 API **0**、数据外发 API **0**、动态加载 **0**、加密混淆 **0** |
| 硬编码凭据（`ghp_` / `github_pat_` / `AKIA` / PRIVATE KEY） | **0** |
| 反射 | 仍只有 `addMenuCard()` 的 1 处 `getDeclaredField`，用途不变 |
| 新增 Android API | `AlertDialog`（本地确认框）、`android.os.StatFs`（本地磁盘）、`MotionEvent` / `KeyEvent`（拖动与返回键）、`HorizontalScrollView`（布局）—— 均不涉及数据出 App |
| 新增文件写入位置 | `getFilesDir()/home/aurora-data/history.txt` 与 `.../backup/*.properties|list`，**全部 App 私有目录**；不申请 `READ/WRITE_EXTERNAL_STORAGE`、不读剪贴板 |
| 命令执行 | 仍全部由用户主动点击触发；新增的「快捷符号」只是把控制字符/符号送进当前会话，不启动进程 |
| 权限 | 极光层仍 **0 项新增**；Manifest 里 27 项全部是上游既有 |

结论不变：**未在极光新增层发现恶意代码**。上游 27 权限 / 155 域名 / 公开 `phone.jks`
私钥仍是上游既有事实，不替上游背书。

### 新增的崩溃防御
- `inject()`：null / 空串 / >2048 字符一律忽略；二次确认弹窗失败时降级为直接执行
- `switchTab()`：每栏渲染包 `try-catch`，异常只在该栏显示 + 重新加载按钮
- `AuroraModules.colorsProps()`（v1.0.7 修复）继续保持 19 段 + idx clamp + hex 校验
- 所有数组配对、GROUP_START 边界、反射失败静默、Handler 生命周期守卫照旧由
  `assert_release.py` 每轮 CI 核验

## v1.0.9 复核（图形化命令表单 + 插件扩充后重扫）

| 检查项 | 结果 |
| --- | --- |
| 极光层 8 个 Java 文件重新扫描 | 网络请求 API **0**、数据外发 API **0**、动态加载 **0**、加密混淆 **0** |
| 硬编码凭据 | **0** |
| 反射 | 仍只有 `addMenuCard()` 的 1 处 `getDeclaredField` |
| 新增 Android API | `EditText` / `AlertDialog` / `HorizontalScrollView` / `Thread` + `runOnUiThread` —— 均为本地 UI 与本地进程 |
| 命令执行（新增） | `AuroraModules.installedPackages()` 调系统 `/system/bin/sh -c` 执行**本地** `dpkg-query -W`，只读已装包列表、8 秒超时、不联网、不写外部存储；所有 `inject()` 仍只在用户点击后触发 |
| **参数注入防护** | `quoteArg()` 用单引号包裹并转义内部单引号；`sanitizePort()` 只接受 1~65535 数字；模板长度上限 300、参数上限 200；`inject()` 另有空串/2048 字符防御与可选二次确认 |
| 新增文件写入 | 仅 ASCII 脚本文件到 `~/aurora-scripts/`（App 私有目录），其余沿用 v1.0.8 的 `home/aurora-data/` |
| 权限 | 极光层仍 **0 项新增**；Manifest 里 27 项全部是上游既有 |

结论不变：**未在极光新增层发现恶意代码**。上游 27 权限 / 155 域名 /
公开 `phone.jks` 私钥仍是上游既有事实，不替上游背书。

### 本版修掉的真实报错
`pip install --upgrade pip` → Termux 报 `Installing pip is forbidden`；已从脚本库移除，
改为安装 `python-pip` 包并只读版本号。详见 `AURORA_README.md` v1.0.9 段。

## v1.1.0 复核（宏 / 本地搜索 / 屏幕日志 / UI 重做后重扫）

| 检查项 | 结果 |
| --- | --- |
| 极光层 8 个 Java 文件重新扫描 | 网络请求 API **0**、数据外发 API **0**、动态加载 **0**、加密混淆 **0** |
| 硬编码凭据 | **0** |
| 反射 | 仍只有 `addMenuCard()` 的 1 处 `getDeclaredField` |
| 新增 Android API | `ViewPropertyAnimator`（Tab 指示条）、`AlertDialog.setView`（新建宏对话框）、`Thread` + `runOnUiThread`（本地搜索）—— 均为本地 UI 与本地进程 |
| 本地进程执行（新增） | `AuroraModules.searchPackages()` 调系统 `/system/bin/sh -c` 执行 `apt-cache search '<kw>' \| head -40`，**只读本地索引**、8 秒超时、不联网、不写外部存储；关键字单引号转义 |
| **宏执行约束** | 连跑前 `AlertDialog` 列出全部步骤，用户点确认才逐条 `inject()`；每条仍走空串/2048 字符防御、可选二次确认、自动记历史 |
| **路径校验** | `readScript/deleteScript` 拒绝含 `/`、`..` 或非 `.sh` 的名字，防越界删除；`addMacro` 限制名称 40 字符、命令串 1024 字符、最多 24 组 |
| 新增文件写入 | `home/aurora-data/macros.txt`、`home/aurora-logs/screen-*.txt`（上限 256 KiB）、`home/aurora-scripts/*.sh` —— 全部 App 私有目录 |
| 屏幕文本 | `getVisibleTerminalText()` 只用于用户主动点「复制屏 / 存屏」，不自动读取、不上传 |
| 权限 | 极光层仍 **0 项新增**；Manifest 里 27 项全部是上游既有 |

结论不变：**未在极光新增层发现恶意代码**。上游 27 权限 / 155 域名 /
公开 `phone.jks` 私钥仍是上游既有事实，不替上游背书。

## v1.1.1 复核（底部手势抽屉 / 输出图形化 / BoomWindow 受控改动后重扫）

| 检查项 | 结果 |
| --- | --- |
| 极光层 8 个 Java 文件 + 1 处上游 Java 重新扫描 | 网络请求 API **0**、数据外发 API **0**、动态加载 **0**、加密混淆 **0** |
| 硬编码凭据 | **0** |
| 反射 | 仍只有 `addMenuCard()` 的 1 处 `getDeclaredField`；上游 Activity 直达用 `Intent.setClassName(a, "com.termux." + 固定白名单类名)`，不做动态加载、不含用户输入 |
| 手势观察器 | `decorView.setOnTouchListener` 的 `onTouch()` **恒返回 false**，不消费事件；只读 `getRawX/getRawY`，不记录、不持久化、不上传；`GESTURE_INSTALLED` 与 `PROGRESS_LOOPS` 均为 `WeakHashMap`，不泄漏 Activity |
| 屏幕文本读取 | `getVisibleTerminalText()` 仅在用户打开抽屉（进度卡 1.2s 刷新）或点「输出速览 / 复制屏 / 存屏」时调用；结果只在本地 UI 显示 / 写 App 私有 `home/aurora-logs/` / 放剪贴板（**写**，从不读剪贴板内容） |
| 进度解析 | `AuroraModules.outputStats()` 是纯字符串正则解析，**不执行 shell、不启动进程、不联网**；上限 60000 字符、只取最后 90 行 |
| 命令拼装器 | 参数仍走 `quoteArg()` 单引号转义；「仅预览」开关打开时 `runForm()` 直接返回，不注入；所有注入仍走 `inject()` 的空串/2048 防御 + 可选二次确认 + 历史记录 |
| 上游 Activity 直达 | 类名是代码内固定白名单（9 个，逐字取自上游 Manifest），不接受外部输入；`startActivity` 失败只 toast，不崩溃 |
| **BoomWindow 受控改动** | 只把空列表 `title` 的文案/字号/padding/ellipsize/父容器 alpha 改小，并加 `setOnClickListener → mPopupWindow.dismiss()`；上游「无自定义命令时显示提示」功能、SSH 列表、命令列表、全部点击逻辑一字未删 |
| 新增文件写入 | 无新增文件（进度卡只在内存刷新） |
| 权限 | 极光层仍 **0 项新增**；Manifest 里 27 项全部是上游既有 |

结论不变：**未在极光新增层发现恶意代码**。上游 27 权限 / 155 域名 /
公开 `phone.jks` 私钥仍是上游既有事实，不替上游背书。

## v1.2.0 复核（命令行图形化 / 内网穿透 / 上游信息卡后重扫）

| 检查项 | 结果 |
| --- | --- |
| 极光层重新全量扫描 | 网络请求 API **0**、数据外发 API **0**、动态加载 **0**、加密混淆 **0** |
| 硬编码凭据 | **0** |
| 反射 | 仍只有 `addMenuCard()` 的 1 处 `getDeclaredField` |
| 新增 API | `HorizontalScrollView`（管道 chip 横滑）、`EditText`/`TextView` 预览、`ClipboardManager` 复制 —— 均本地 UI |
| **命令拼装约束** | `pipelineCommand()` 纯字符串拼接；关键字经 `quoteArg()` 单引号转义；基础命令与管道都是**固定白名单常量**，不接受自由输入组合成任意 shell |
| **内网穿透约束** | `tunnelCommand()` 只返回 4 条固定模板文本 + 端口；端口经 `sanitizePort()` 限 1–65535；**不联网、不下载、不内置二进制、不自动登录、不启动外部 Activity**；是否执行完全由用户点「▶ 注入终端」决定 |
| **上游信息卡** | 只展示文本 + `copy()` 到剪贴板，**无 `Intent.ACTION_VIEW`、无浏览器跳转** |
| 手势层 | `decor.setOnTouchListener` 永远 `return false`，不消费事件；只读 `MotionEvent` 坐标，不记录、不上传 |
| 进度卡 | 只读 `getVisibleTerminalText()`，抽屉打开期间每 1.2s 刷新，关闭即停；不执行命令、不联网 |
| 权限 | 极光层仍 **0 项新增**；Manifest 27 项全部上游既有 |

结论不变：**未在极光新增层发现恶意代码**。上游 27 权限 / 155 域名 /
公开 `phone.jks` 私钥仍是上游既有事实，不替上游背书。
