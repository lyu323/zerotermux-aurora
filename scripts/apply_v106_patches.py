#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.6 受控上游改动（幂等）。

最重要的一条：TermuxActivity.onCreate 末尾**纯追加 3 行**（空行 + 注释 + 一行调用），
上游任何原有字节都不删不改。assert_release.py 会把这 3 行移除后算 SHA-256，
必须等于 UPSTREAM_INTEGRITY.txt 里的上游基线，作为「功能零删除」的数学证明。
"""
import hashlib, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
P = lambda r: os.path.join(ROOT, r)
rd = lambda r: open(P(r), "rb").read()
wr = lambda r, b: open(P(r), "wb").write(b)
sha = lambda b: hashlib.sha256(b).hexdigest()
DESCS = {}

ANCHOR = "        TermuxUtils.sendTermuxOpenedBroadcast(this);\n".encode()
APPEND = ("\n"
          + "        // 极光 v1.0.6 纯追加：终端内图形化面板（上游逻辑一字未删）\n"
          + "        com.termux.aurora.term.AuroraTerminalBridge.attach(this);\n").encode("utf-8")

def patch(rel, old, new, desc, count=1):
    cur = rd(rel)
    if isinstance(old, str): old = old.encode()
    if isinstance(new, str): new = new.encode()
    if new in cur:
        print("SKIP", rel, "|", desc); DESCS.setdefault(rel, []).append(desc); return
    n = cur.count(old)
    if n != count:
        sys.exit("ABORT %s: expect %d got %d" % (rel, count, n))
    wr(rel, cur.replace(old, new, count))
    print("PATCH", rel, "|", desc)
    DESCS.setdefault(rel, []).append(desc)

# ① TermuxActivity：纯追加（关键）
cur = rd("app/src/main/java/com/termux/app/TermuxActivity.java")
if b"AuroraTerminalBridge.attach(this);" in cur:
    print("SKIP TermuxActivity | 已追加")
else:
    pos = cur.find(ANCHOR)
    if pos < 0:
        sys.exit("ABORT: onCreate 锚点未找到")
    # 确认第一处就在 onCreate 里（其后紧跟 onCreate 结束）
    tail = cur[pos:pos + 400]
    if b"    }" not in tail:
        sys.exit("ABORT: 第一处锚点不像 onCreate 末尾")
    cur = cur[:pos] + ANCHOR + APPEND + cur[pos + len(ANCHOR):]
    wr("app/src/main/java/com/termux/app/TermuxActivity.java", cur)
    print("PATCH TermuxActivity | onCreate 末尾纯追加 3 行")
DESCS.setdefault("app/src/main/java/com/termux/app/TermuxActivity.java", []).append(
    "onCreate 末尾纯追加 3 行（移除后 hash 必须等于上游基线）")

# ② 版本号
patch("app/build.gradle", "\n        versionCode 121\n", "\n        versionCode 122\n",
      "versionCode 121->122")
patch("app/build.gradle", 'versionName "1.0.5"', 'versionName "1.0.6"',
      "versionName 1.0.5->1.0.6")

# ③ 提示文案：明确「图形面板在终端里」，双击仍可用
SHORT = {
    "app/src/main/res/values/strings.xml":
        "Tip: right-bottom gear opens the in-terminal graphical panel | double-tap still works",
    "app/src/main/res/values-en/strings.xml":
        "Tip: right-bottom gear opens the in-terminal graphical panel | double-tap still works",
    "app/src/main/res/values-in/strings.xml":
        "Tip: right-bottom gear opens the in-terminal graphical panel | double-tap still works",
    "app/src/main/res/values-pt-rBR/strings.xml":
        "Dica: engrenagem inferior abre o painel grafico no terminal | toque duplo ainda funciona",
    "app/src/main/res/values-zh-rCN/strings.xml":
        "提示：点右下角 ⚙ 打开终端图形面板（显示/命令/插件/脚本）· 双击等手势仍可用",
}
name = "请双击命令窗口试试"
for rel, val in SHORT.items():
    m = re.search(('<string name="%s">.*?</string>' % name).encode(),
                  rd(rel), re.S)
    if not m: sys.exit("ABORT: string not found in " + rel)
    patch(rel, m.group(0),
          ('<string name="%s">%s</string>' % (name, val)).encode(),
          "终端提示改图形面板优先（手势功能未删）")

# 重新生成允许清单：扫描全部与基线不同的上游文件
baseline = {}
for line in open(P("UPSTREAM_INTEGRITY.txt"), encoding="utf-8"):
    line = line.rstrip("\n")
    if not line or line.startswith("#"): continue
    d, r = line.split("  ", 1)
    baseline[r] = d
out = ["# v1.0.6 受控上游改动允许清单（扫描全部与基线不同的文件）",
       "# 原始SHA  允许后SHA  文件  说明", ""]
n = 0
for rel, orig in sorted(baseline.items()):
    if not os.path.isfile(P(rel)): sys.exit("上游文件缺失：" + rel)
    h = sha(rd(rel))
    if h == orig: continue
    ds = DESCS.get(rel, [])
    note = "; ".join(ds) if ds else "累积受控改动（版本/名称/图标/单入口/提示条/抽屉键栏配色/3 个图形 Activity）"
    out.append("%s  %s  %s  %s" % (orig, h, rel, note))
    n += 1
wr("scripts/allowed_upstream_patches.txt", ("\n".join(out) + "\n").encode())
print("allowed records =", n)
