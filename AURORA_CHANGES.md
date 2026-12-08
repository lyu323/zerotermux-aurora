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
| 独立图标 | `drawable/aurora_icon_*.xml`、`mipmap-anydpi-v26/ic_launcher_aurora*.xml`、5 档 `mipmap-*/ic_launcher_aurora*.png` | 自适应图标 + 旧版 PNG，v1.0.2 新增 |
| CI | `.github/workflows/aurora-build.yml` / `deliver-apk.yml` | 编译 arm64 → 验签 → 发 Release → 推 apk 分支 |
| 脚本 | `scripts/verify_upstream.py`、`assert_release.py`、`fix_build_resources.py`、`upstream_manifest_original.xml`、`zt_build.py` | 完整性校验、构建期资源修补、上游基线、工程重建 |
| 文档/清单 | `AURORA_README.md`、`AURORA_NOTICE.md`、`AURORA_CHANGES.md`、`UPSTREAM_INTEGRITY.txt` | 说明、GPL 声明、改动清单、2066 文件 SHA-256 |

逐文件白名单见 `scripts/verify_upstream.py` 的 `ALLOW_ADDED`。

## 新增代码不依赖上游内部类

`com.termux.aurora.*` 只 import `android.*` 与 `java.*`，不引用 `com.termux.R`、
不引用 `com.termux.app.*`、不引用 `com.termux.zerocore.*`。
拉起原版用 `ComponentName(getPackageName(), "com.termux.app.TermuxActivity")`，
另有 `openGuide()` 直达 `com.termux.zerocore.guide.TermuxGuideActivity`（首次 bootstrap 初始化）。


## v1.0.2 增量（只改 3 个新增 Java 类 + 脚本/文档/CI，上游仍 0 改动）

| 文件 | 变化 |
| --- | --- |
| `AuroraTools.java` | `AURORA_VERSION`；`run()` 支持超时档位、`AtomicReference<Process>` 句柄、`AtomicBoolean` 停止标记，返回耗时；新增 `SYS_NAMES/SYS_CMDS`（12 条）、`SCRIPT_NAMES/SCRIPT_BODIES`（6 段） |
| `AuroraUi.java` | `mono()` 等宽文本、`terminalBox()` 终端输出框、`divider()`、`row()`、`chip(..., active)` 选中态、`sectionRow(..., hint)` 副标题、`press()` 按压反馈 |
| `AuroraHomeActivity.java` | 终端页重构（回显 / 滚底 / 停止 / 超时 / 历史持久化 / 4 按钮行）；新增脚本片段、系统命令速查、一键体检、文件元信息与复制、偏好记忆、更新记录卡 |
| `scripts/assert_release.py` | 断言扩到 v1.0.2：单入口 + 图标 + 终端功能 + 三语言类关键符号 |
| 文档 / CI | 版本与 Release 说明同步 |

桌面入口、图标、包名、签名、Manifest 均与 v1.0.2 前一致，未新增上游文件改动。
