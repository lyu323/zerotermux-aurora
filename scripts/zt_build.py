#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 ZeroTermux 上游 tarball 生成「极光 ZeroTermux」工程。

铁律：上游源码一个字都不改。唯一例外是 AndroidManifest.xml 的纯追加。
"""
import hashlib
import os
import shutil
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
UP = os.path.join(ROOT, "zt-upstream")
OUT = os.path.join(ROOT, "zerotermux-aurora")
PAYLOAD = os.path.join(ROOT, "tools", "zt_payload")
MANIFEST = "app/src/main/AndroidManifest.xml"

ADD_BLOCK = """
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


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def all_files():
    out = []
    for dp, dn, fn in os.walk(OUT):
        if ".git" in dp.split(os.sep):
            continue
        for f in fn:
            out.append(os.path.relpath(os.path.join(dp, f), OUT).replace(os.sep, "/"))
    return sorted(out)


def main():
    if not os.path.isdir(UP):
        sys.exit("缺少上游源码 " + UP)
    shutil.rmtree(OUT, ignore_errors=True)
    copy_plain(UP, OUT)
    log("上游源码复制完成")

    # 1) 先记录上游全部文件的哈希（此时 Manifest 还是原文）
    files = all_files()
    with open(os.path.join(OUT, "UPSTREAM_INTEGRITY.txt"), "w", encoding="utf-8") as f:
        f.write("# hanxinhao000/ZeroTermux main · SHA-256 · 生成于派生前\n")
        for rel in files:
            f.write(sha(os.path.join(OUT, rel)) + "  " + rel + "\n")
    log("完整性清单：%d 个上游文件" % len(files))

    os.makedirs(os.path.join(OUT, "scripts"), exist_ok=True)
    shutil.copyfile(os.path.join(OUT, MANIFEST),
                    os.path.join(OUT, "scripts", "upstream_manifest_original.xml"))

    # 2) 唯一一次「动」上游文件：在 </application> 前纯追加
    p = os.path.join(OUT, MANIFEST)
    s = open(p, encoding="utf-8").read()
    marker = "</application>"
    assert s.count(marker) == 1, "Manifest 里 </application> 不唯一"
    head, tail = s.split(marker, 1)
    open(p, "w", encoding="utf-8").write(head + ADD_BLOCK + "        " + marker + tail)
    log("Manifest 已纯追加新 Activity（原有行逐字保留）")

    # 3) 装入全部新增文件
    mapping = [
        ("AuroraHomeActivity.java", "app/src/main/java/com/termux/aurora/AuroraHomeActivity.java"),
        ("AuroraUi.java", "app/src/main/java/com/termux/aurora/AuroraUi.java"),
        ("AuroraTools.java", "app/src/main/java/com/termux/aurora/AuroraTools.java"),
        ("aurora_theme.xml", "app/src/main/res/values/aurora_theme.xml"),
        ("aurora-build.yml", ".github/workflows/aurora-build.yml"),
        ("verify_upstream.py", "scripts/verify_upstream.py"),
        ("AURORA_README.md", "AURORA_README.md"),
        ("AURORA_NOTICE.md", "AURORA_NOTICE.md"),
        ("AURORA_CHANGES.md", "AURORA_CHANGES.md"),
    ]
    for src, dst in mapping:
        d = os.path.join(OUT, dst)
        os.makedirs(os.path.dirname(d), exist_ok=True)
        shutil.copyfile(os.path.join(PAYLOAD, src), d)
    shutil.copyfile(os.path.join(ROOT, "tools", "zt_build.py"),
                    os.path.join(OUT, "scripts", "zt_build.py"))
    log("已装入 %d 个新增文件" % (len(mapping) + 1))

    # 4) 校验
    r = subprocess.run([sys.executable, os.path.join(OUT, "scripts", "verify_upstream.py")],
                       capture_output=True, text=True)
    print(r.stdout.strip())
    if r.returncode != 0:
        print(r.stderr.strip())
        sys.exit("完整性校验未通过")
    log("完成 -> " + OUT)


if __name__ == "__main__":
    main()
