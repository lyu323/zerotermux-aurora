#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.3 受控上游改动：只改元数据与一个提示 View 的视觉，不删任何功能。

每次替换都断言原文精确出现 1 次；生成 scripts/allowed_upstream_patches.txt，
供 verify_upstream.py 判定「允许后的 hash」。可重复执行（幂等）。
"""
import hashlib, os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PATCHES = [
    ("app/build.gradle",
     b'        versionCode 118\n', b'        versionCode 119\n',
     "versionCode 118 -> 119"),
    ("app/build.gradle",
     b'versionName "0.118.3.64"', b'versionName "1.0.3"',
     "versionName 0.118.3.64 -> 1.0.3"),
    ("app/src/main/AndroidManifest.xml",
     b'android:extractNativeLibs="true"\n        android:icon="@mipmap/ic_launcher"\n        android:label="@string/app_name"',
     b'android:extractNativeLibs="true"\n        android:icon="@mipmap/ic_launcher_aurora"\n        android:label="@string/app_name"',
     "application icon -> aurora"),
    ("app/src/main/AndroidManifest.xml",
     b'android:roundIcon="@mipmap/ic_launcher_round"',
     b'android:roundIcon="@mipmap/ic_launcher_aurora_round"',
     "application roundIcon -> aurora"),
    ("app/src/main/res/layout/activity_termux.xml",
     b'android:textStyle="bold"\n                    android:textSize="16sp"\n                    android:alpha="0.1"',
     b'android:textStyle="normal"\n                    android:textSize="11sp"\n                    android:alpha="0.55"\n                    android:background="@drawable/zt_hint_bg"\n                    android:paddingLeft="14dp"\n                    android:paddingRight="14dp"\n                    android:paddingTop="10dp"\n                    android:paddingBottom="10dp"\n                    android:lineSpacingExtra="2dp"',
     "double_tishi 提示 View 视觉优化（文字/id/逻辑不动）"),
]
for name, val in [
    ("app/src/main/res/values/strings.xml", "极光终端"),
    ("app/src/main/res/values-zh-rCN/strings.xml", "极光终端"),
    ("app/src/main/res/values-in/strings.xml", "极光终端"),
    ("app/src/main/res/values-pt-rBR/strings.xml", "极光终端"),
    ("app/src/main/res/values-en/strings.xml", "Aurora Termux"),
]:
    PATCHES.append((name,
        b'<string name="app_name">ZeroTermux</string>',
        ('<string name="app_name">%s</string>' % val).encode(),
        "app_name -> " + val))

def sha(b): return hashlib.sha256(b).hexdigest()
def rd(rel): return open(os.path.join(ROOT, rel), "rb").read()
def wr(rel, b): open(os.path.join(ROOT, rel), "wb").write(b)

records = {}   # rel -> (orig_from_baseline, final_hash, desc[])
baseline = {}
for line in open(os.path.join(ROOT, "UPSTREAM_INTEGRITY.txt"), encoding="utf-8"):
    line = line.rstrip("\n")
    if not line or line.startswith("#"):
        continue
    d, r = line.split("  ", 1)
    baseline[r] = d

for rel, old, new, desc in PATCHES:
    cur = rd(rel)
    if new in cur and old not in cur:
        print("SKIP(already applied)", rel, "|", desc)
    else:
        n = cur.count(old)
        if n != 1:
            sys.exit("ABORT %s: expected 1 occurrence, got %d" % (rel, n))
        wr(rel, cur.replace(old, new, 1))
        print("PATCH", rel, "|", desc)
    if rel not in records:
        records[rel] = [baseline.get(rel, sha(cur)), [], []]
    records[rel][2].append(desc)

bg = "app/src/main/res/drawable/zt_hint_bg.xml"
if not os.path.isfile(os.path.join(ROOT, bg)):
    wr(bg, ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n'
            '    <solid android:color="#E608111F"/>\n'
            '    <stroke android:width="1dp" android:color="#667CF0D0"/>\n'
            '    <corners android:radius="12dp"/>\n'
            '</shape>\n').encode())
    print("ADD", bg)

out = ["# v1.0.3 受控上游改动允许清单",
       "# 原始SHA  允许后SHA  文件  说明", ""]
for rel, (orig, _unused, descs) in records.items():
    out.append("%s  %s  %s  %s" % (orig, sha(rd(rel)), rel, "; ".join(descs)))
wr("scripts/allowed_upstream_patches.txt", ("\n".join(out) + "\n").encode())
print("records =", len(records))
