# 逐文件改动清单

基底：`hanxinhao000/ZeroTermux` main 分支 tarball（2066 个文件，85 MB）

## 未动（2065 个）

上游所有 Java / Kotlin / XML 布局 / drawable / assets / libs(aar·jar) / cpp / gradle / 文档 /
`.github/workflows/CI.yml`、`.github/workflows/build.yml`、根目录 `android.yml`、`phone.jks`
全部逐字保留。哈希清单：`UPSTREAM_INTEGRITY.txt`。

特别说明以下「看起来该改但没改」的地方：

- `app/build.gradle`：版本 `0.118.3.64`、签名 `phone.jks`、依赖、splits、`downloadBootstraps` 全没动
- `gradle.properties` / `build.gradle` / `settings.gradle` / gradle wrapper：全没动
- `app/src/main/AndroidManifest.xml` 的 `package`、`sharedUserId`、权限、原有 activity/service/provider：全没动
- `app/src/main/res/values/strings.xml`、`themes.xml`、所有布局：全没动

## 纯追加（1 个）

`app/src/main/AndroidManifest.xml` —— 在 `</application>` 前插入：

```xml
<!-- ===== 极光图形增量层：以下为纯追加，上方原有内容逐字未改 ===== -->
<activity
    android:name=".aurora.AuroraHomeActivity"
    android:exported="true"
    android:label="极光 ZeroTermux"
    android:icon="@mipmap/ic_launcher"
    android:theme="@style/Theme.Aurora"
    android:launchMode="singleTask">
    <intent-filter>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent-filter>
</activity>
```

上游原文是成品的**前缀**，成品尾部与上游 `</application>` 之后的内容逐字一致，由
`scripts/verify_upstream.py` 强制校验。

## 新增（12 个）

| 文件 | 作用 |
| --- | --- |
| `app/src/main/java/com/termux/aurora/AuroraHomeActivity.java` | 图形主页：4 Tab、玻璃底栏、字号、命令、扩展、关于 |
| `app/src/main/java/com/termux/aurora/AuroraUi.java` | Aurora 视觉组件（纯代码，无 XML 布局） |
| `app/src/main/java/com/termux/aurora/AuroraTools.java` | 环境体检、系统 Shell、命令/运行时速查表 |
| `app/src/main/res/values/aurora_theme.xml` | `Theme.Aurora`（新 style，不覆盖上游任何 style） |
| `.github/workflows/aurora-build.yml` / `.github/workflows/deliver-apk.yml` | 独立 CI：编译 arm64 → 验签 → 发 Release |
| `scripts/verify_upstream.py` | 完整性校验脚本 |
| `scripts/upstream_manifest_original.xml` | 上游 Manifest 逐字副本，供校验比对 |
| `UPSTREAM_INTEGRITY.txt` | 上游 2066 文件 SHA-256 清单 |
| `AURORA_README.md` | 中文项目说明 |
| `AURORA_NOTICE.md` | GPLv3 合规声明 |
| `AURORA_CHANGES.md` | 本文件 |
| `scripts/zt_build.py` | 从上游 tarball 重建本工程的生成脚本 |

## 新增代码不依赖上游内部类

`com.termux.aurora.*` 只 import `android.*` 与 `java.*`，不引用 `com.termux.R`、
不引用 `com.termux.app.*`、不引用 `com.termux.zerocore.*`。
拉起原版终端用显式 `ComponentName("com.termux", "com.termux.app.TermuxActivity")`，
失败时回退到 `com.termux.zerocore.guide.TermuxGuideActivity`。
