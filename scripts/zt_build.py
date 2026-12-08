#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 ZeroTermux 上游 tarball 重建「极光 ZeroTermux」工程。

铁律：上游 Java / Kotlin / 资源 / gradle / 签名配置一个字都不改。
唯一被改的上游文件是 `app/src/main/AndroidManifest.xml`，且只允许两处：
  1. `TermuxGuideActivity` 首个 LAUNCHER category -> DEFAULT（桌面单图标）
  2. `</application>` 前纯追加极光首页 Activity 声明

做法：先把当前工程里「不属于上游」的增量层备份到临时目录，
再用上游 tarball 重建目录、施加上述两处改动、把增量层复制回来，
最后调用 verify_upstream.py 逐字节校验。可从任意一次 v1.0.1+ 工程自举。
"""
import hashlib
import os
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
UP = os.path.join(ROOT, "zt-upstream")
OUT = os.path.join(ROOT, "zerotermux-aurora")
MANIFEST = "app/src/main/AndroidManifest.xml"

LAUNCHER = '<category android:name="android.intent.category.LAUNCHER" />'
DEFAULT = '<category android:name="android.intent.category.DEFAULT" />'

ADD_BLOCK = """
        <!-- ===== 极光图形增量层 =====
             v1.0.1：上方仅一处受控修改 —— TermuxGuideActivity 的 LAUNCHER
             category 改为 DEFAULT，桌面因此只显示下面这一个图标；
             引导页类名、LEANBACK_LAUNCHER、shortcuts 资源全部保留。
             其余 2065 个上游文件逐字未改。 -->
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
            <meta-data
                android:name="android.app.shortcuts"
                android:resource="@xml/shortcuts" />
        </activity>
"""


def log(*a):
    print("[build]", *a)


def copy_plain(src, dst):
    os.makedirs(dst, exist_ok=True)
    for name in os.listdir(src):
        s, d = os.path.join(src, name), os.path.join(dst, name)
        if os.path.islink(s):
            try:
                os.symlink(os.readlink(s), d)
            except OSError:
                pass
        elif os.path.isdir(s):
            copy_plain(s, d)
        else:
            shutil.copyfile(s, d)


def rel_files(base):
    out = []
    for dp, dn, fn in os.walk(base):
        parts = dp.split(os.sep)
        if ".git" in parts or "build" in parts:
            continue
        for f in fn:
            out.append(os.path.relpath(os.path.join(dp, f), base).replace(os.sep, "/"))
    return sorted(out)


def main():
    if not os.path.isdir(UP):
        sys.exit("缺少上游源码 " + UP)
    if UP == OUT:
        sys.exit("上游目录与输出目录不能相同")

    upstream = set(rel_files(UP))
    increment = [r for r in rel_files(OUT) if r not in upstream]
    log("上游文件 %d，增量层文件 %d" % (len(upstream), len(increment)))

    backup = tempfile.mkdtemp(prefix="zt-increment-")
    for rel in increment:
        src = os.path.join(OUT, rel)
        dst = os.path.join(backup, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copyfile(src, dst)

    # 1) 用上游原文重建目录
    shutil.rmtree(OUT, ignore_errors=True)
    copy_plain(UP, OUT)
    log("上游源码复制完成")

    # 2) 在 Manifest 还是原文时记录 SHA-256 清单与逐字副本
    with open(os.path.join(OUT, "UPSTREAM_INTEGRITY.txt"), "w", encoding="utf-8") as f:
        f.write("# hanxinhao000/ZeroTermux main · SHA-256 · 生成于派生前\n")
        for rel in sorted(upstream):
            p = os.path.join(OUT, rel)
            h = hashlib.sha256()
            with open(p, "rb") as fh:
                for chunk in iter(lambda: fh.read(1 << 20), b""):
                    h.update(chunk)
            f.write(h.hexdigest() + "  " + rel + "\n")
    os.makedirs(os.path.join(OUT, "scripts"), exist_ok=True)
    shutil.copyfile(os.path.join(OUT, MANIFEST),
                    os.path.join(OUT, "scripts", "upstream_manifest_original.xml"))

    # 3) Manifest 两处改动
    p = os.path.join(OUT, MANIFEST)
    s = open(p, encoding="utf-8").read()
    if s.count(LAUNCHER) < 1:
        sys.exit("上游 Manifest 没有预期的 LAUNCHER 行")
    s = s.replace(LAUNCHER, DEFAULT, 1)              # 受控单行修改
    marker = "</application>"
    if s.count(marker) != 1:
        sys.exit("Manifest 里 </application> 不唯一")
    head, tail = s.split(marker, 1)
    open(p, "w", encoding="utf-8").write(head + ADD_BLOCK + "        " + marker + tail)
    log("Manifest：1 处 LAUNCHER→DEFAULT + 1 处纯追加")

    # 4) 复制回增量层（含文档、CI、图标、校验脚本、完整性清单）
    copy_plain(backup, OUT)
    shutil.rmtree(backup, ignore_errors=True)
    log("增量层已还原")

    # 5) 校验
    r = subprocess.run([sys.executable, os.path.join(OUT, "scripts", "verify_upstream.py")],
                       capture_output=True, text=True)
    print(r.stdout.strip())
    if r.returncode != 0:
        print(r.stderr.strip())
        sys.exit("完整性校验未通过")
    log("完成 -> " + OUT)


if __name__ == "__main__":
    main()
