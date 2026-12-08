# 极光 ZeroTermux · 图形增量层 v1.0.2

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
| 扩展 | **6 段脚本片段一键填入并运行**、8 种语言运行时速查、**📂 文件速览**（SAF 零权限，显示名称/大小/行数/前 20 行 + 复制内容）、边界说明 |
| 关于 | GPLv3 声明、上游来源、改动范围、**v1.0.2 更新记录**、分享环境信息 |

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

**本版起桌面只有一个「极光终端」图标。**上游 `TermuxGuideActivity` 的 `LAUNCHER` 已改为 `DEFAULT`，不再被桌面枚举；它仍可从总览页的「首次初始化 / 引导页」按钮进入，`LEANBACK_LAUNCHER` 与长按快捷方式也保留在极光图标上。

## 构建

工具链沿用上游（不升级、不改版本）：Gradle 9.2.1 / AGP 8.13.2 / Kotlin 2.2.0 / JDK 17 / compileSdk 36 / minSdk 23 / NDK 29.0.14206865。

```bash
python3 scripts/verify_upstream.py
./gradlew :app:assembleDebug -Darch=arm64
# 产物：app/build/outputs/apk/debug/ZeroTermux-0.118.3.64-debug_arm64-v8a.apk
```

`-Darch=` 可选 `arm` / `arm64` / `x86` / `x86_64` / `all` / `universal`（上游自带逻辑，未改）。

推到 GitHub 后 `.github/workflows/aurora-build.yml` 先跑 `scripts/assert_release.py`（单入口 / 图标 / 终端功能 / 版本一致性），再装 SDK/NDK → 编译 arm64 → `apksigner verify` → 上传构件 → 发 Release；`deliver-apk.yml` 再把 APK 推到独立 `apk` 分支便于交付。上游自带的 `.github/workflows/CI.yml`、`build.yml` 与根目录 `android.yml` 都**原样保留**。

## 如实边界

- **没做真机验证**：编译、bootstrap 下载、签名校验可在 CI 自动跑通，图形层与上游首次引导的交互要装一次才确认。
- 图形页的「系统 Shell」是 Android 系统 `/system/bin/sh`，**不是** ZeroTermux 的 Linux 用户态，没有 `pkg` / `python`。
- 上游 `LICENSE.md` 是 **GPL-3.0-only**，本派生同样以 GPL-3.0-only 授权；详见 `AURORA_NOTICE.md`。
- `phone.jks` 是上游公开在仓库里的签名文件，私钥公开，只保证与上游分发版兼容，不提供安全保证。
- 上游 README 声明「仅用于个人学习交流，不得商用」，本派生沿用该声明。

## 逐文件改动清单

见 `AURORA_CHANGES.md`。
