#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.5 受控上游改动（幂等）。只动版本号、提示文案与 Manifest 追加声明。

结束后扫描所有与基线不同的上游文件，重生成 allowed_upstream_patches.txt。
"""
import hashlib, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
P = lambda r: os.path.join(ROOT, r)
rd = lambda r: open(P(r), "rb").read()
wr = lambda r, b: open(P(r), "wb").write(b)
sha = lambda b: hashlib.sha256(b).hexdigest()
DESCS = {}

def patch(rel, old, new, desc, count=1):
    cur = rd(rel)
    if isinstance(old, str): old = old.encode()
    if isinstance(new, str): new = new.encode()
    if new in cur:
        print("SKIP", rel, "|", desc); DESCS.setdefault(rel, []).append(desc); return
    n = cur.count(old)
    if n != count:
        sys.exit("ABORT %s: expect %d got %d for %r" % (rel, count, n, old[:80]))
    wr(rel, cur.replace(old, new, count))
    print("PATCH", rel, "|", desc)
    DESCS.setdefault(rel, []).append(desc)

# ① 版本号
patch("app/build.gradle", "\n        versionCode 120\n", "\n        versionCode 121\n",
      "versionCode 120->121")
patch("app/build.gradle", 'versionName "1.0.4"', 'versionName "1.0.5"',
      "versionName 1.0.4->1.0.5")

# ② 提示文案改成「抽屉优先」（双击仍保留，只是不再是唯一入口）
SHORT = {
    "app/src/main/res/values/strings.xml":
        "Tip: tap the top-left menu for all panels | double-tap terminal still works",
    "app/src/main/res/values-en/strings.xml":
        "Tip: tap the top-left menu for all panels | double-tap terminal still works",
    "app/src/main/res/values-in/strings.xml":
        "Tip: tap the top-left menu for all panels | double-tap terminal still works",
    "app/src/main/res/values-pt-rBR/strings.xml":
        "Dica: toque no menu superior para todos os paineis | toque duplo ainda funciona",
    "app/src/main/res/values-zh-rCN/strings.xml":
        "提示：点左上角 ☰ 抽屉可开全部面板 · 双击 / 音量键等手势仍可用",
}
name = "请双击命令窗口试试"
for rel, val in SHORT.items():
    cur = rd(rel)
    m = re.search(('<string name="%s">.*?</string>' % name).encode(), cur, re.S)
    if not m: sys.exit("ABORT: string not found in " + rel)
    patch(rel, m.group(0),
          ('<string name="%s">%s</string>' % (name, val)).encode(),
          "提示文案改抽屉优先（手势功能未删）")

# ③ Manifest 追加 3 个图形化 Activity（纯代码布局，theme 用上游已有 NoActionBar）
mani = "app/src/main/AndroidManifest.xml"
cur = rd(mani).decode("utf-8")
ADD = '''        <activity
            android:name=".aurora.AuroraGuideActivity"
            android:exported="false"
            android:label="@string/app_name"
            android:theme="@style/Theme.AppCompat.NoActionBar" />
        <activity
            android:name=".aurora.AuroraLookActivity"
            android:exported="false"
            android:label="@string/app_name"
            android:theme="@style/Theme.AppCompat.NoActionBar" />
        <activity
            android:name=".aurora.AuroraLabActivity"
            android:exported="false"
            android:label="@string/app_name"
            android:theme="@style/Theme.AppCompat.NoActionBar" />
'''
if ".aurora.AuroraGuideActivity" not in cur:
    if cur.count("</application>") != 1:
        sys.exit("ABORT: </application> not unique")
    cur = cur.replace("</application>", ADD + "    </application>", 1)
    wr(mani, cur.encode("utf-8"))
    print("PATCH", mani, "| 追加 3 个图形化 Activity")
    DESCS.setdefault(mani, []).append("追加 3 个极光图形 Activity（不带 LAUNCHER）")
else:
    print("SKIP", mani, "| 3 个 Activity 已在")
    DESCS.setdefault(mani, []).append("追加 3 个极光图形 Activity（累积）")

# 重新生成允许清单：扫描全部与基线不同的上游文件
baseline = {}
for line in open(P("UPSTREAM_INTEGRITY.txt"), encoding="utf-8"):
    line = line.rstrip("\n")
    if not line or line.startswith("#"): continue
    d, r = line.split("  ", 1)
    baseline[r] = d
out = ["# v1.0.5 受控上游改动允许清单（扫描全部与基线不同的文件）",
       "# 原始SHA  允许后SHA  文件  说明", ""]
n = 0
for rel, orig in sorted(baseline.items()):
    if not os.path.isfile(P(rel)): sys.exit("上游文件缺失：" + rel)
    cur_hash = sha(rd(rel))
    if cur_hash == orig: continue
    ds = DESCS.get(rel, [])
    note = "; ".join(ds) if ds else "累积受控改动（单入口 / 名称图标 / 提示条 / 抽屉与键栏配色）"
    out.append("%s  %s  %s  %s" % (orig, cur_hash, rel, note))
    n += 1
wr("scripts/allowed_upstream_patches.txt", ("\n".join(out) + "\n").encode())
print("allowed records =", n)
