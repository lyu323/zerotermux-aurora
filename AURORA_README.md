# 极光 ZeroTermux · 图形增量层 v1.0.0

**基底**：[hanxinhao000/ZeroTermux](https://github.com/hanxinhao000/ZeroTermux) main 分支（versionName `0.118.3.64`，versionCode `118`）
**做法**：拉上游完整源码，**不改任何上游源码文件**，只做纯增量叠加。

## 一句话

上游 2066 个文件逐字未动，只在 `AndroidManifest.xml` 的 `</application>` 前**追加**了一个新 Activity 声明；另外新增 3 个 Java 类、1 个主题、3 份文档、1 个 CI 工作流与校验/生成脚本。原版所有功能（引导页、终端、备份恢复、容器切换、源切换、Linux 发行版、X11…）一个不少。

## 「不改源码」是可核验的

`UPSTREAM_INTEGRITY.txt` 记录上游每个文件的 SHA-256，`scripts/verify_upstream.py` 逐文件比对：

```bash
python3 scripts/verify_upstream.py
# 上游文件数        = 2066
# 逐字未改          = 2065
# 仅纯追加          = 1 ['app/src/main/AndroidManifest.xml']
# 被改/缺失         = 0
```

Manifest 是唯一特例：上游原文整段保留，新增块插在 `</application>` 之前。校验脚本会确认「原有前缀逐字一致 + 尾部逐字一致 + 新 Activity 确实存在」。

## 新增的图形层

- **Aurora 深色玻璃**：渐变竖条分区、半透明卡片、薄荷描边、三级圆角
- **悬浮胶囊玻璃底栏 4 Tab**：总览 / 命令 / 扩展 / 关于，切页只切 `visibility`，不重建 View
- **只点按切页**：没有长按、没有水滴透镜、没有拖拽吸附
- **字号三档**（右上 `Aa`）、命令历史 8 条、状态重新体检

## 新增的「其他功能」

| 页 | 能做什么 |
| --- | --- |
| 总览 | 设备 / Android 版本 / ABI / `$PREFIX` / 用户态是否已解压 / 私有目录 / 可用空间；一键「打开原版 ZeroTermux」 |
| 命令 | `/system/bin/sh -c` 真执行，stdout+stderr 合并、8 秒超时强杀、退出码；10 条常用命令点一下复制并进原版 |
| 扩展 | 8 种语言运行时安装命令速查；**📂 文件速览**用 SAF 选文件（零权限），显示 URI 与前 20 行文本；边界说明 |
| 关于 | GPLv3 交互声明、上游来源、改动清单、分享环境信息 |

新增代码在 `app/src/main/java/com/termux/aurora/`，**不 import 上游任何类**，只通过显式 `ComponentName("com.termux", "com.termux.app.TermuxActivity")` 拉起原版终端。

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

桌面会多一个「极光 ZeroTermux」图标；点它进图形层，点原图标仍进上游 `TermuxGuideActivity`，两个入口互不影响。想只留一个图标，回一句就能改（需要动 Manifest 一行）。

## 构建

工具链沿用上游（不升级、不改版本）：Gradle 9.2.1 / AGP 8.13.2 / Kotlin 2.2.0 / JDK 17 / compileSdk 36 / minSdk 23 / NDK 29.0.14206865。

```bash
python3 scripts/verify_upstream.py
./gradlew :app:assembleDebug -Darch=arm64
# 产物：app/build/outputs/apk/debug/ZeroTermux-0.118.3.64-debug_arm64-v8a.apk
```

`-Darch=` 可选 `arm` / `arm64` / `x86` / `x86_64` / `all` / `universal`（上游自带逻辑，未改）。

推到 GitHub 后 `.github/workflows/aurora-build.yml` 自动装 SDK/NDK → 编译 arm64 → `apksigner verify` → 上传构件 → 发 Release。上游自带的 `.github/workflows/CI.yml`、`build.yml` 与根目录 `android.yml` 都**原样保留**。

## 如实边界

- **没做真机验证**：编译、bootstrap 下载、签名校验可在 CI 自动跑通，图形层与上游首次引导的交互要装一次才确认。
- 图形页的「系统 Shell」是 Android 系统 `/system/bin/sh`，**不是** ZeroTermux 的 Linux 用户态，没有 `pkg` / `python`。
- 上游 `LICENSE.md` 是 **GPL-3.0-only**，本派生同样以 GPL-3.0-only 授权；详见 `AURORA_NOTICE.md`。
- `phone.jks` 是上游公开在仓库里的签名文件，私钥公开，只保证与上游分发版兼容，不提供安全保证。
- 上游 README 声明「仅用于个人学习交流，不得商用」，本派生沿用该声明。

## 逐文件改动清单

见 `AURORA_CHANGES.md`。
