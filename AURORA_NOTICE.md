# NOTICE · 版权与许可证声明

## 本作品

**极光 ZeroTermux · 图形增量层 v1.0.0**
修改日期：2026-12-07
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
2. **纯追加**：`app/src/main/AndroidManifest.xml` 在 `</application>` 前追加一个
   `.aurora.AuroraHomeActivity` 声明（含 LAUNCHER intent-filter），原有任何一行未删未改。
3. **新增文件**（不覆盖任何上游文件）：
   - `app/src/main/java/com/termux/aurora/AuroraHomeActivity.java`
   - `app/src/main/java/com/termux/aurora/AuroraUi.java`
   - `app/src/main/java/com/termux/aurora/AuroraTools.java`
   - `app/src/main/res/values/aurora_theme.xml`
   - `AURORA_README.md` / `AURORA_CHANGES.md` / `AURORA_NOTICE.md`
   - `UPSTREAM_INTEGRITY.txt`
   - `scripts/verify_upstream.py` / `scripts/upstream_manifest_original.xml` / `scripts/zt_build.py`
   - `.github/workflows/aurora-build.yml` / `.github/workflows/deliver-apk.yml`

## 声明

本项目与 ZeroTermux 原作者、Termux 官方项目均无隶属关系。
未使用其商标、应用商店条目或私有签名密钥；`phone.jks` 是上游自行公开在仓库中的文件。
上游 README 的「仅供个人学习交流、不得商用」声明同样适用于本派生。
不构成法律意见；授权疑问以上游仓库内 LICENSE 文件为准。
