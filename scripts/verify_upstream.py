#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""核验「上游源码未被改动」。

UPSTREAM_INTEGRITY.txt 记录上游 2066 个文件的 SHA-256；
scripts/upstream_manifest_original.xml 是上游 AndroidManifest.xml 的逐字副本。
本脚本逐文件比对。Manifest 是唯一允许改动的文件，允许且仅允许两处：
  1. 受控单行修改：TermuxGuideActivity 的 LAUNCHER category -> DEFAULT
     （v1.0.1 起桌面只保留一个图标，其余原文字节逐字保留）
  2. 在 </application> 前纯追加极光首页 Activity 声明
除这两处外，上游 2065 个文件逐字未改。

用法：python3 scripts/verify_upstream.py
"""
import hashlib
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MANIFEST = "app/src/main/AndroidManifest.xml"
ORIGINAL = "scripts/upstream_manifest_original.xml"
ALLOW_ADDED = (
    "app/src/main/java/com/termux/aurora/",
    "app/src/main/res/values/aurora_theme.xml",
    "scripts/",
    "AURORA_",
    "UPSTREAM_INTEGRITY.txt",
    ".github/workflows/aurora-build.yml",
    ".github/workflows/deliver-apk.yml",
    "app/src/main/res/drawable/aurora_icon",
    "app/src/main/res/mipmap",
)


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    idx = os.path.join(ROOT, "UPSTREAM_INTEGRITY.txt")
    if not os.path.isfile(idx):
        sys.exit("缺少 UPSTREAM_INTEGRITY.txt")
    expected = {}
    for line in open(idx, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line or line.startswith("#"):
            continue
        digest, rel = line.split("  ", 1)
        expected[rel] = digest

    unchanged, changed, appended = 0, [], []  # appended = 受控修改+追加
    for rel, digest in expected.items():
        p = os.path.join(ROOT, rel)
        if not os.path.isfile(p):
            changed.append("缺失 " + rel)
            continue
        if sha(p) == digest:
            unchanged += 1
        elif rel == MANIFEST:
            orig = open(os.path.join(ROOT, ORIGINAL), "rb").read()
            cur = open(p, "rb").read()
            marker = b"</application>"
            launcher = b'<category android:name="android.intent.category.LAUNCHER" />'
            default = b'<category android:name="android.intent.category.DEFAULT" />'
            # 允许的基线：上游原文里第一个 LAUNCHER 改成 DEFAULT，其余字节不变
            # 上游被注释掉的旧 filter 里也可能含同一串，只替换首个（Guide 的）
            if orig.count(launcher) < 1:
                changed.append("上游基线异常 " + rel)
                continue
            allowed = orig.replace(launcher, default, 1)
            if allowed == orig or allowed.count(launcher) != orig.count(launcher) - 1:
                changed.append("基线替换异常 " + rel)
                continue
            head, tail = allowed.split(marker, 1)
            if cur.startswith(head) \
                    and launcher in cur \
                    and b".aurora.AuroraHomeActivity" in cur \
                    and cur.endswith(marker + tail):
                appended.append(rel)
            else:
                changed.append("非受控修改 " + rel)
        else:
            changed.append("被改 " + rel)

    added = []
    for dp, dn, fn in os.walk(ROOT):
        parts = dp.split(os.sep)
        if ".git" in parts or "build" in parts:
            continue
        for f in fn:
            rel = os.path.relpath(os.path.join(dp, f), ROOT).replace(os.sep, "/")
            if rel not in expected and not rel.startswith(ALLOW_ADDED):
                added.append(rel)

    print("上游文件数        =", len(expected))
    print("逐字未改          =", unchanged)
    print("受控修改+追加      =", len(appended), appended)
    print("新增文件(白名单)  =", sum(
        1 for dp, dn, fn in os.walk(ROOT)
        for f in fn
        if os.path.relpath(os.path.join(dp, f), ROOT).replace(os.sep, "/")
        not in expected
        and os.path.relpath(os.path.join(dp, f), ROOT).replace(os.sep, "/")
        .startswith(ALLOW_ADDED)
    ))
    print("意外新增          =", len(added), added[:10])
    print("被改/缺失         =", len(changed), changed[:10])
    if changed or added:
        sys.exit("完整性校验失败")
    print("OK：上游 2065 文件逐字未改，Manifest 仅一处受控修改 + 一处追加")


if __name__ == "__main__":
    main()
