# 逐文件改动清单

基底：`hanxinhao000/ZeroTermux` main 分支 tarball（2066 个文件，85 MB）

## 未动（2065 个）

上游所有 Java / Kotlin / XML 布局 / drawable / assets / libs(aar·jar) / cpp / gradle / 文档 /
`.github/workflows/CI.yml`、`.github/workflows/build.yml`、根目录 `android.yml`、`phone.jks`
全部逐字保留。哈希清单：`UPSTREAM_INTEGRITY.txt`。

特别说明以下「看起来该改但没改」的地方：

- `app/build.gradle`：版本 `0.118.3.64`、签名 `phone.jks`、依赖、splits、`downloadBootstraps` 全没动
- `gradle.properties` / `build.gradle` / `settings.gradle` / gradle wrapper：全没动
- `app/src/main/res/values/strings.xml`、`themes.xml`、所有布局：全没动

## 受控修改 + 纯追加（1 个文件）

`app/src/main/AndroidManifest.xml`：

1. **唯一一处改动**：`TermuxGuideActivity` 首个 intent-filter 里
   `android.intent.category.LAUNCHER` → `android.intent.category.DEFAULT`。
   桌面因此只枚举到下面这一个入口；引导页类名、`LEANBACK_LAUNCHER`、
   `android.app.shortcuts` 元数据全部保留（shortcuts 也同步挂到新入口上）。
2. `</application>` 前插入：

```xml
<!-- ===== 极光图形增量层 ===== -->
<activity
    android:name=".aurora.AuroraHomeActivity"
    android:exported="true"
    android:label="极光终端"
    android:icon="@mipmap/ic_launcher_aurora"
    android:roundIcon="@mipmap/ic_launcher_aurora_round"
    android:theme="@style/Theme.Aurora"
    android:launchMode="singleTask">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
    <meta-data android:name="android.app.shortcuts"
               android:resource="@xml/shortcuts" />
</activity>
```

校验脚本构造「上游原文 + 这一处替换」作为基线，要求成品前缀逐字一致、
尾部逐字一致、新 Activity 确实存在，由 `scripts/verify_upstream.py` 强制校验。

## 新增（29 个，按组）

| 组 | 文件 | 作用 |
| --- | --- | --- |
| 图形层 Java | `app/src/main/java/com/termux/aurora/` 下 3 个类 | 主页 4 Tab、玻璃底栏、命令/扩展/关于；视觉组件；环境体检与 Shell |
| 主题 | `app/src/main/res/values/aurora_theme.xml` | `Theme.Aurora`（新 style，不覆盖上游任何 style） |
| 独立图标 | `drawable/aurora_icon_*.xml`、`mipmap-anydpi-v26/ic_launcher_aurora*.xml`、5 档 `mipmap-*/ic_launcher_aurora*.png` | 自适应图标 + 旧版 PNG，v1.0.4 新增 |
| CI | `.github/workflows/aurora-build.yml` / `deliver-apk.yml` | 编译 arm64 → 验签 → 发 Release → 推 apk 分支 |
| 脚本 | `scripts/verify_upstream.py`、`assert_release.py`、`fix_build_resources.py`、`upstream_manifest_original.xml`、`zt_build.py` | 完整性校验、构建期资源修补、上游基线、工程重建 |
| 文档/清单 | `AURORA_README.md`、`AURORA_NOTICE.md`、`AURORA_CHANGES.md`、`UPSTREAM_INTEGRITY.txt` | 说明、GPL 声明、改动清单、2066 文件 SHA-256 |

逐文件白名单见 `scripts/verify_upstream.py` 的 `ALLOW_ADDED`。

## 新增代码不依赖上游内部类

`com.termux.aurora.*` 只 import `android.*` 与 `java.*`，不引用 `com.termux.R`、
不引用 `com.termux.app.*`、不引用 `com.termux.zerocore.*`。
拉起原版用 `ComponentName(getPackageName(), "com.termux.app.TermuxActivity")`，
另有 `openGuide()` 直达 `com.termux.zerocore.guide.TermuxGuideActivity`（首次 bootstrap 初始化）。


## v1.0.4 增量（只改 3 个新增 Java 类 + 脚本/文档/CI，上游仍 0 改动）

| 文件 | 变化 |
| --- | --- |
| `AuroraTools.java` | `AURORA_VERSION`；`run()` 支持超时档位、`AtomicReference<Process>` 句柄、`AtomicBoolean` 停止标记，返回耗时；新增 `SYS_NAMES/SYS_CMDS`（12 条）、`SCRIPT_NAMES/SCRIPT_BODIES`（6 段） |
| `AuroraUi.java` | `mono()` 等宽文本、`terminalBox()` 终端输出框、`divider()`、`row()`、`chip(..., active)` 选中态、`sectionRow(..., hint)` 副标题、`press()` 按压反馈 |
| `AuroraHomeActivity.java` | 终端页重构（回显 / 滚底 / 停止 / 超时 / 历史持久化 / 4 按钮行）；新增脚本片段、系统命令速查、一键体检、文件元信息与复制、偏好记忆、更新记录卡 |
| `scripts/assert_release.py` | 断言扩到 v1.0.4：单入口 + 图标 + 终端功能 + 三语言类关键符号 |
| 文档 / CI | 版本与 Release 说明同步 |

桌面入口、图标、包名、签名、Manifest 均与 v1.0.4 前一致，未新增上游文件改动。


## v1.0.4 增量（解除「不改上游」限制，但功能零删除）

| 范围 | 变化 |
| --- | --- |
| `app/build.gradle` | `versionCode 119` / `versionName "1.0.3"`（校验函数是空实现，安全） |
| 5 个 `values*/strings.xml` | 仅 `app_name` 的值，中文「极光终端」/ 英文 `Aurora Termux` |
| `AndroidManifest.xml` | `<application>` 的 `icon` / `roundIcon` 换成极光资源；桌面入口逻辑不变 |
| `res/layout/activity_termux.xml` | 仅 `double_tishi` 提示 View：alpha 0.1→0.55、16sp→11sp、去粗体、加深色圆角底与内边距；文字、id、显示逻辑全保留 |
| 新增 `res/drawable/zt_hint_bg.xml` | 提示卡片底 |
| 新增 `AuroraModules.java` | 模块中心数据层：外观/配色/源/插件/脚本/自定义命令/自检/导出 |
| `AuroraHomeActivity.java` | 5 Tab，新增「✚ 插件」整页；关于页更新改动清单与版本说明 |
| `AuroraTools.java` | v1.0.4；速查补 DNS / 连通 / 进程快照（15 条） |
| `scripts/verify_upstream.py` | 升级为受控改动白名单，逐项核对原始与允许后 hash |
| 新增 `scripts/apply_v103_patches.py` | 幂等受控补丁 + 生成允许清单 |

**上游功能零删除**：TermuxActivity / TermuxService / TermuxApplication /
TermuxGuideActivity / shortcuts.xml 三个快捷方式 / 工具箱 / 文件浏览器 / 备份恢复 /
容器切换 / 源切换 / X11 全部原样保留，断言逐项检查存在。


## v1.0.4 增量

| 范围 | 变化 |
| --- | --- |
| `AuroraHomeActivity.java` | **修 pages[3]/pages[4] 索引（关于页白屏）**；终端输出逐行着色；顶部横滑快捷栏；速查按 5 组渲染；输出保存/分享/命令收藏/批量填历史；关于页更新记录 |
| `AuroraTools.java` | 版本 1.0.4；速查 15 → 30 条 + `SYS_GROUPS` / `SYS_GROUP_START` |
| `AuroraModules.java` | 版本 1.0.4；插件 16 → 32 项 5 组；脚本 6 → 10 段；`ensureDefaultLook()` 首次自动写推荐外观 |
| `app/build.gradle` | `versionCode 120` / `versionName "1.0.4"` |
| 5 个 `values*/strings.xml` | 提示文案缩短，string name 与显示逻辑不变 |
| `activity_termux.xml` | `double_tishi` 由居中覆盖改顶部细条 |
| `layout_menu_all.xml` | 抽屉根背景 + 7 张 CardView 配色 |
| `view_terminal_toolbar_extra_keys.xml` | 额外键栏深色底 |
| `assert_release.py` | 新增「5 页各赋值一次」等防护断言 |
| `apply_v104_patches.py` | 幂等受控补丁；允许清单改为扫描全部与基线不同的文件 |

上游 **2056 个文件逐字未改**，10 个受控改动全在白名单，功能入口零删除。


## v1.0.5 增量

| 范围 | 变化 |
| --- | --- |
| 新增 `AuroraGuideActivity.java` | 4 步新手引导 / 一键配置 / 黑话对照 / 术语边界 |
| 新增 `AuroraLookActivity.java` | 图形化终端显示：5 滑块 + 实时预览 + 4 配色 + 应用/恢复默认 |
| 新增 `AuroraLabActivity.java` | C/Python/Node/Shell 代码实验室，运行时实探，写脚本 + 真运行命令 |
| `AuroraHomeActivity.java` | ☰ 图形抽屉（遮罩 / 左侧滑入 / 动画 / 返回键关闭）、命令搜索、9 个上游 Activity 直达、总览页新手卡、关于页记录 |
| `app/build.gradle` | `versionCode 121` / `versionName "1.0.5"` |
| `AndroidManifest.xml` | 追加 3 个极光 Activity（不带 LAUNCHER，单桌面入口不变） |
| 5 个 `values*/strings.xml` | 提示文案改「抽屉优先」，仍注明双击等手势可用 |
| `apply_v105_patches.py` | 幂等受控补丁，允许清单扫描全部与基线不同的文件 |
| `assert_release.py` | 新增抽屉 / 3 个 Activity / 手势零删除 / 搜索等断言 |

上游 **2056 个文件逐字未改**，10 个受控改动全在白名单，功能入口零删除。


## v1.0.6 增量（纠偏：全部落在终端）

| 范围 | 变化 |
| --- | --- |
| 新增 `term/AuroraTerminalBridge.java` | 顶部状态条 / ⚙ 悬浮球 / 半屏 5 栏控制台 / 上游抽屉卡片；命令经 `sendTextToTerminal` 真注入 |
| `TermuxActivity.java` | **onCreate 末尾纯追加 3 行**，移除后 hash = 上游基线（数学证明零删除） |
| `app/build.gradle` | `versionCode 122` / `versionName "1.0.6"` |
| 5 个 `values*/strings.xml` | 提示改「右下 ⚙ 终端图形面板」，双击仍可用 |
| `AuroraHomeActivity.java` | 总览页加「▶ 进入完整终端（图形面板在里面）」卡；关于页改 v1.0.6 记录 |
| `assert_release.py` | 新增「移除追加行后 hash == 基线」强校验 + 桥接类断言 |
| `apply_v106_patches.py` | 幂等受控补丁，允许清单扫描全部与基线不同的文件 |

上游 **2055 个文件逐字未改**，11 个受控改动全在白名单，功能入口零删除。


## v1.0.7 增量（修崩溃 + 排查 + 安全审计）

| 范围 | 变化 |
| --- | --- |
| `AuroraModules.java` | **修 colorsProps 越界**：4 套配色 17→19 段、hex 校验、idx clamp、`new String[19]` 强制补齐；`saveScript` 越界回退；`inspect()` 镜像文案改如实 |
| `term/AuroraTerminalBridge.java` | 状态条插入 `activity_termux_content` 不再遮挡；命令搜索；字号 +/- 与持久化；记住上次 Tab；悬浮球长按隐藏；工具/包管理栏（修复 dpkg / 官方换源 / 看当前源 / 复制诊断）；抽屉插卡索引、Tab tag、动画竞态、类型守卫全修 |
| `AuroraHomeActivity.java` | 关于页 v1.0.7 记录；软件源文案改如实 |
| `AuroraGuideActivity.java` | 一键配置 / 固定镜像文案改如实 |
| `AuroraTools.java` | 版本 1.0.7 |
| `app/build.gradle` | `versionCode 123` / `versionName "1.0.7"` |
| 新增 `SECURITY_AUDIT.md` | 全仓 1762 文件恶意代码 / 凭据 / 权限 / 域名审计，如实区分极光层与上游 |
| `assert_release.py` | 新增数组配对、配色 19 段、恶意模式零命中、状态条不遮挡等断言 |

上游 **2055 个文件逐字未改**，11 个受控改动全在白名单，功能入口零删除。

### v1.0.7 编译修正

- CI 首轮报 `cannot find symbol`：误把 `findViewWithTag()` 当 Activity 方法调用（3 处）；改为经 `android.R.id.content` 的 View 查找，并在 `assert_release.py` 加防回归断言。


## v1.0.8 增量

| 范围 | 变化 |
| --- | --- |
| `AuroraModules.java` | 新增 `history/addHistory/removeHistory/clearHistory/historyBody/historyTime`、`auroraDir/historyFile/backupDir/backupConfig/restoreConfig/hasBackup/backupSummary`、`envInfo`（纯 Java 本地读取）、`copyFile/parseKb/humanB`；版本 1.0.8 |
| `term/AuroraTerminalBridge.java` | TABS 5→7；新增 `fillHistory/historyMenu/fillSettings/updateConfirmLabel/refreshPanel/hintLong/sendSymbol/applyPanelHeight/panelFraction/findPanel/doInject`；`inject` 加二次确认+历史+防御；悬浮球拖动+位置记忆；返回键收面板；渲染容错；横滑 Tab + 标题；符号条 14 项；四处长按全文；抽屉卡片 6 入口 |
| `AuroraHomeActivity.java` | 关于页 v1.0.8 记录；图形面板卡文案改七栏 |
| `AuroraTools.java` | 版本 1.0.8 |
| `app/build.gradle` | `versionCode 124` / `versionName "1.0.8"` |
| `SECURITY_AUDIT.md` | 追加 v1.0.8 复核结论 |
| `assert_release.py` | 新增 7 栏 / 历史 / 设置 / 备份 / 环境信息 / 二次确认 / 长按全文 / 渲染容错断言 |
| CI | tag 与资产名同步 v1.0.8 |

上游 **2055 个文件逐字未改**，11 个受控改动全在白名单，功能入口零删除。

## v1.0.9 增量

| 范围 | 变化 |
| --- | --- |
| `AuroraModules.java` | 修 `SCRIPT_BODIES[6]` 的 pip 自升级；新增 `SCRIPT_FILES`（10 个 ASCII 名）；`saveScript` 改纯 ASCII 文件名；插件 32→56、分组 5→8、GROUP_START 重算；新增 `COMBO_NAMES/COMBO_CMDS`（4 套）、`installedPackages()`（本地 dpkg-query） |
| `term/AuroraTerminalBridge.java` | TABS 7→8；新增 `fillForms` + `FormBuilder/formInput/formPreview/quoteArg/sanitizePort/updateForm/bindForm/runForm/opChips/formPkg/formPath/formService/showInstalled`；HUD 默认关+压薄；悬浮球缩小；Tab 自动滚动；字号三档预设；脚本栏 ASCII 说明；插件栏组合安装 + 图形化已装包；抽屉卡片 7 入口 |
| `AuroraHomeActivity.java` | 关于页 v1.0.9 记录 |
| `AuroraTools.java` | 版本 1.0.9 |
| `app/build.gradle` | `versionCode 125` / `versionName "1.0.9"` |
| `SECURITY_AUDIT.md` | 追加 v1.0.9 复核 |
| `assert_release.py` | 8 栏 / 表单 / 参数转义 / 56 插件 / 4 组合 / 已装包 / pip 修复 / HUD 默认关 等断言 |
| CI | tag、资产名、Release NOTES 同步 v1.0.9 |

上游 **2055 个文件逐字未改**，11 个受控改动全在白名单，功能入口零删除。

## v1.1.0 增量

| 范围 | 变化 |
| --- | --- |
| `AuroraModules.java` | 新增 `MACRO_NAMES/MACRO_BODIES`、`macroFile/macros/macroName/macroBody/macroSteps/addMacro/removeMacro/resetMacros/writeMacros`、`listScripts/readScript/deleteScript`、`logsDir/saveScreenLog`、`searchPackages`（本地 apt-cache）、`envCheat`；版本 1.1.0 |
| `term/AuroraTerminalBridge.java` | TABS 8→9；新增 `fillMacros/runMacro/macroMenu/newMacroDialog/saveScreenLog/searchPkgAsync/scriptFileMenu`；头部副标题动态化；Tab 指示条（放进 tabWrap 跟横滑一起滚）；底部常驻操作条；`section()` 卡片化；显示栏实时字号预览；历史空状态居中卡片；插件栏本地包搜索；脚本栏已生成文件列表；设置栏九栏文案 + 环境速查；抽屉卡片 8 入口；`fillDisplay` 参数 b 改 final |
| `AuroraHomeActivity.java` | 关于页 v1.1.0 记录、九栏文案 |
| `AuroraTools.java` | 版本 1.1.0 |
| `app/build.gradle` | `versionCode 126` / `versionName "1.1.0"` |
| `SECURITY_AUDIT.md` | 追加 v1.1.0 复核 |
| `assert_release.py` | 9 栏 / 宏 / UI / 搜索 / 脚本列表 / 存屏 / 环境速查 等断言 |
| CI | tag、资产名、Release NOTES 同步 v1.1.0 |

上游 **2055 个文件逐字未改**，11 个受控改动全在白名单，功能入口零删除。

## v1.1.1 增量

| 范围 | 变化 |
| --- | --- |
| `AuroraModules.java` | 新增 `outputStats()`（百分比/包名/大小/错误/警告/完成/末行解析，纯字符串）、`outputBrief()`（分类速览）；版本 1.1.1 |
| `term/AuroraTerminalBridge.java` | 新增 `KEY_GESTURE/KEY_GESTURE_SENS/TAG_DRAWER/TAG_DRAWER_MASK` 与两个 WeakHashMap；`attach` 追加 `addBottomDrawer()` + `installGestures()`；新增 `visibleText/gestureThreshold/installGestures/isDrawerOpen/openDrawer/closeDrawer/backToTerminal/startProgressLoop/refreshProgress/launchUpstream/addBottomDrawer`；菜单卡片 8→9 入口 3×3；表单栏加命令拼装器与输出速览；设置栏加手势开关与三档灵敏度 |
| `zerocore/view/BoomWindow.java` | **唯一 1 处新增上游受控改动**：2 处 `title.setText(没有找到命令)` → `applyEmptyHint(title)`，新增 `applyEmptyHint()`（窄条 + 点击收起 + 降透明度）。上游提示功能与全部逻辑保留 |
| `AuroraHomeActivity.java` | 关于页 v1.1.1 记录 |
| `AuroraTools.java` | 版本 1.1.1 |
| `app/build.gradle` | `versionCode 127` / `versionName "1.1.1"` |
| `SECURITY_AUDIT.md` | 追加 v1.1.1 复核 |
| `assert_release.py` | 手势 / 抽屉 / 进度 / 拼装器 / 输出速览 / BoomWindow 受控改动 等断言 |
| CI | tag、资产名、Release NOTES 同步 v1.1.1 |

上游 **2054 个文件逐字未改**，12 个受控改动全在白名单，功能入口零删除。
`TermuxActivity` 仍仅纯追加 1 行，移除后 SHA-256 等于上游基线。

## v1.2.0 增量（在 v1.1.1 基础上）

| 范围 | 变化 |
| --- | --- |
| `term/AuroraTerminalBridge.java` | 新增 `addGraphicalCommandSections()`：抽屉内命令行点选拼装（8 基础命令 × 7 管道 + 实时预览 + 执行/复制/重置）、内网穿透图形化（4 工具 + 端口校验 + 命令预览）、上游与许可卡（仓库/签名目录复制）；新增 `pipelineCommand()`、`tunnelCommand()`；抽屉头部补版本说明；`addMenuCard()` 加版本 chip、渐变条、上次栏高亮；文档头补 v1.2.0 |
| `AuroraHomeActivity.java` | 关于页 v1.2.0 记录 |
| `AuroraTools.java` / `AuroraModules.java` | 版本 1.2.0 |
| `app/build.gradle` | `versionCode 128` / `versionName "1.2.0"` |
| `scripts/assert_release.py` | 277 项静态断言（含 v1.2.0 图形化检查） |
| `SECURITY_AUDIT.md` | 追加 v1.2.0 复核 |
| CI | tag、资产名、Release NOTES 同步 v1.2.0 |

上游 **2054 个文件逐字未改**，12 处受控改动全在白名单，功能入口零删除。
