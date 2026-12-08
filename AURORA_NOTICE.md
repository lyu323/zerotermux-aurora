# NOTICE · 版权与许可证声明

## 本作品

**极光 ZeroTermux · 图形增量层 v1.0.2**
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

## v1.0.2 说明

本版只在上述 3 个新增 Java 类、脚本、文档与 CI 中做增量；上游 2065 个文件与
`AndroidManifest.xml` 的受控改动范围均未变化，许可证与声明适用范围不变。

## 声明

本项目与 ZeroTermux 原作者、Termux 官方项目均无隶属关系。
未使用其商标、应用商店条目或私有签名密钥；`phone.jks` 是上游自行公开在仓库中的文件。
上游 README 的「仅供个人学习交流、不得商用」声明同样适用于本派生。
不构成法律意见；授权疑问以上游仓库内 LICENSE 文件为准。
