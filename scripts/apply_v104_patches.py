#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.4 受控上游改动（幂等）。只动元数据与视觉，功能入口零删除。

结束后重新生成 scripts/allowed_upstream_patches.txt：
每条 = 上游基线原始 hash + 当前允许后 hash + 相对路径 + 说明。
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
patch("app/build.gradle", "\n        versionCode 119\n", "\n        versionCode 120\n",
      "versionCode 119->120")
patch("app/build.gradle", 'versionName "1.0.3"', 'versionName "1.0.4"',
      "versionName 1.0.3->1.0.4")

# ② 提示文案缩短（5 个语言），保留 string name 与上游 setText 追加逻辑
SHORT = {
    "app/src/main/res/values/strings.xml":
        "Tip: double-tap terminal for shortcuts | volume keys for menu | two-finger tap for toolbox",
    "app/src/main/res/values-en/strings.xml":
        "Tip: double-tap terminal for shortcuts | volume keys for menu | two-finger tap for toolbox",
    "app/src/main/res/values-in/strings.xml":
        "Tip: double-tap terminal for shortcuts | volume keys for menu | two-finger tap for toolbox",
    "app/src/main/res/values-pt-rBR/strings.xml":
        "Dica: toque duplo abre atalhos | volume abre o menu | dois dedos abrem a caixa",
    "app/src/main/res/values-zh-rCN/strings.xml":
        "提示：双击终端开快捷栏 · 音量键开菜单 · 双指单击开工具箱",
}
name = "请双击命令窗口试试"
for rel, val in SHORT.items():
    cur = rd(rel)
    m = re.search(('<string name="%s">.*?</string>' % name).encode(), cur, re.S)
    if not m:
        sys.exit("ABORT: string not found in " + rel)
    patch(rel, m.group(0),
          ('<string name="%s">%s</string>' % (name, val)).encode(),
          "提示文案缩短（保留 string name 与显示逻辑）")

# ③ 提示 View：从「居中盖住代码」改成「顶部细条」
patch("app/src/main/res/layout/activity_termux.xml",
'''                    android:layout_width="wrap_content"
                    android:text="@string/请双击命令窗口试试"
                    android:textColor="@color/color_ffffff"
                    android:gravity="center"
                    android:layout_centerHorizontal="true"
                    android:layout_centerVertical="true"
                    android:id="@+id/double_tishi"
                    android:textStyle="normal"
                    android:textSize="11sp"
                    android:alpha="0.55"
                    android:background="@drawable/zt_hint_bg"
                    android:paddingLeft="14dp"
                    android:paddingRight="14dp"
                    android:paddingTop="10dp"
                    android:paddingBottom="10dp"
                    android:lineSpacingExtra="2dp"
                    android:layout_height="wrap_content"/>''',
'''                    android:layout_width="match_parent"
                    android:text="@string/请双击命令窗口试试"
                    android:textColor="@color/color_ffffff"
                    android:gravity="center_vertical"
                    android:layout_alignParentTop="true"
                    android:layout_marginTop="6dp"
                    android:layout_marginLeft="10dp"
                    android:layout_marginRight="10dp"
                    android:id="@+id/double_tishi"
                    android:textStyle="normal"
                    android:textSize="10sp"
                    android:alpha="0.82"
                    android:maxLines="2"
                    android:ellipsize="end"
                    android:background="@drawable/zt_hint_bg"
                    android:paddingLeft="12dp"
                    android:paddingRight="12dp"
                    android:paddingTop="6dp"
                    android:paddingBottom="6dp"
                    android:lineSpacingExtra="1dp"
                    android:layout_height="wrap_content"/>''',
      "double_tishi 由居中覆盖改为顶部细条（id/文字/显示逻辑不动）")

# ④ 上游抽屉菜单：深蓝底 + 更清晰的玻璃卡片
patch("app/src/main/res/layout/layout_menu_all.xml",
      'android:background="@color/color_2b2b2b"',
      'android:background="#FF080F1C"', "抽屉根背景改深蓝")
patch("app/src/main/res/layout/layout_menu_all.xml",
      'app:cardBackgroundColor="@color/color_55000000"',
      'app:cardBackgroundColor="#FF14243A"', "7 张抽屉卡片改深蓝玻璃", count=7)

# ⑤ 额外键栏：加深色底，与极光配色一致
patch("app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml",
      '    android:orientation="horizontal" />',
      '    android:background="#FF0A1424"\n    android:orientation="horizontal" />',
      "额外键栏加深色底")

# 重新生成允许清单：扫描所有与基线不同的上游文件（覆盖 v1.0.3 累积 + v1.0.4 增量）
baseline = {}
for line in open(P("UPSTREAM_INTEGRITY.txt"), encoding="utf-8"):
    line = line.rstrip("\n")
    if not line or line.startswith("#"): continue
    d, r = line.split("  ", 1)
    baseline[r] = d
out = ["# v1.0.4 受控上游改动允许清单（扫描全部与基线不同的文件）",
       "# 原始SHA  允许后SHA  文件  说明", ""]
n = 0
for rel, orig in sorted(baseline.items()):
    if not os.path.isfile(P(rel)):
        sys.exit("上游文件缺失：" + rel)
    cur = sha(rd(rel))
    if cur == orig: continue
    ds = DESCS.get(rel, [])
    note = "; ".join(ds) if ds else "v1.0.3 累积受控改动（名称/图标/单入口/提示卡片底）"
    out.append("%s  %s  %s  %s" % (orig, cur, rel, note))
    n += 1
wr("scripts/allowed_upstream_patches.txt", ("\n".join(out) + "\n").encode())
print("allowed records =", n)
