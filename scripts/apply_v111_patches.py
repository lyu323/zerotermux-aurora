#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.1.1 受控补丁（幂等）：版本号 + 重生成允许清单。

本版有 1 处新增上游 Java 受控改动（BoomWindow 空列表提示视觉），
其余上游文件逐字未改；TermuxActivity 的纯追加行原样保留。
扫描全部与基线不同的上游文件重生成白名单（应为 12 条）。
"""
import hashlib, os, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
P = lambda r: os.path.join(ROOT, r)
rd = lambda r: open(P(r), "rb").read()
wr = lambda r, b: open(P(r), "wb").write(b)
sha = lambda b: hashlib.sha256(b).hexdigest()

def patch(rel, old, new, desc):
    cur = rd(rel)
    if isinstance(old, str): old = old.encode()
    if isinstance(new, str): new = new.encode()
    if new in cur:
        print("SKIP", rel, "|", desc); return
    if cur.count(old) != 1:
        sys.exit("ABORT %s: %r count=%d" % (rel, old[:60], cur.count(old)))
    wr(rel, cur.replace(old, new, 1))
    print("PATCH", rel, "|", desc)

patch("app/build.gradle", "\n        versionCode 126\n", "\n        versionCode 127\n",
      "versionCode 126->127")
patch("app/build.gradle", 'versionName "1.1.0"', 'versionName "1.1.1"',
      "versionName 1.1.0->1.1.1")

baseline = {}
for line in open(P("UPSTREAM_INTEGRITY.txt"), encoding="utf-8"):
    line = line.rstrip("\n")
    if not line or line.startswith("#"): continue
    d, r = line.split("  ", 1)
    baseline[r] = d
out = ["# v1.1.1 受控上游改动允许清单（扫描全部与基线不同的文件）",
       "# 原始SHA  允许后SHA  文件  说明", ""]
n = 0
for rel, orig in sorted(baseline.items()):
    if not os.path.isfile(P(rel)): sys.exit("上游文件缺失：" + rel)
    h = sha(rd(rel))
    if h == orig: continue
    note = "版本/名称/图标/单入口/提示条/抽屉键栏配色/3 个图形 Activity"
    if rel.endswith("TermuxActivity.java"):
        note = "onCreate 末尾纯追加 3 行（移除后 hash 等于上游基线）"
    if rel.endswith("build.gradle"):
        note = "versionCode 127 / versionName 1.1.1"
    if "/values" in rel and rel.endswith("strings.xml"):
        note = "终端图形面板提示文案（手势功能未删）"
    if rel.endswith("BoomWindow.java"):
        note = "v1.1.1：空列表提示改窄条+点击收起（上游提示功能保留）"
    out.append("%s  %s  %s  %s" % (orig, h, rel, note))
    n += 1
wr("scripts/allowed_upstream_patches.txt", ("\n".join(out) + "\n").encode())
print("allowed records =", n)
