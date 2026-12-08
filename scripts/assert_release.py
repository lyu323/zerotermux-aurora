#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.6 交付前静态断言（CI 编译前调用，不依赖 Android SDK）。

本版最关键的一条：把 TermuxActivity.java 里纯追加的 3 行移除后，
SHA-256 必须等于 UPSTREAM_INTEGRITY.txt 记录的上游基线 —— 数学证明
上游 Java 逻辑一字未删、只多了一行图形层挂载调用。

其余覆盖：终端内图形控制台 / 命令真注入 / 上游抽屉卡片 / 版本号 /
单桌面入口 / 提示文案 / 白名单 / 文档与 CI 一致。
"""
from __future__ import annotations

import hashlib
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
P = lambda *a: os.path.join(ROOT, *a)
ok, bad = [], []


def chk(name, cond, extra=""):
    (ok if cond else bad).append(name + (" | " + extra if extra else ""))


def read(rel, enc="utf-8"):
    with open(P(rel), encoding=enc) as f:
        return f.read()


def rb(rel):
    with open(P(rel), "rb") as f:
        return f.read()


def brace_depth(s):
    depth, i, state = 0, 0, "code"
    while i < len(s):
        c = s[i]
        n = s[i + 1] if i + 1 < len(s) else ""
        if state == "code":
            if c == "/" and n == "/": state = "linecomment"; i += 2; continue
            if c == "/" and n == "*": state = "blockcomment"; i += 2; continue
            if c == '"': state = "string"; i += 1; continue
            if c == "'": state = "char"; i += 1; continue
            if c == "{": depth += 1
            elif c == "}": depth -= 1
        elif state == "linecomment":
            if c == "\n": state = "code"
        elif state == "blockcomment":
            if c == "*" and n == "/": state = "code"; i += 2; continue
        elif state == "string":
            if c == "\\": i += 2; continue
            if c == '"': state = "code"
        elif state == "char":
            if c == "\\": i += 2; continue
            if c == "'": state = "code"
        i += 1
    return depth


AURORA = "app/src/main/java/com/termux/aurora/"
TERM = "app/src/main/java/com/termux/aurora/term/AuroraTerminalBridge.java"
ACT = "app/src/main/java/com/termux/app/TermuxActivity.java"

APPEND = ("\n"
          "        // 极光 v1.0.6 纯追加：终端内图形化面板（上游逻辑一字未删）\n"
          "        com.termux.aurora.term.AuroraTerminalBridge.attach(this);\n").encode("utf-8")


def main():
    # ---------- ① 上游 Java 零删除的数学证明 ----------
    baseline = {}
    for line in read("UPSTREAM_INTEGRITY.txt").splitlines():
        if not line or line.startswith("#"):
            continue
        d, r = line.split("  ", 1)
        baseline[r] = d
    cur = rb(ACT)
    chk("追加块恰好 1 处", cur.count(APPEND) == 1,
        "count=%d" % cur.count(APPEND))
    clean = cur.replace(APPEND, b"", 1)
    chk("移除追加 3 行后 hash == 上游基线（上游逻辑一字未删）",
        baseline.get(ACT) is not None
        and hashlib.sha256(clean).hexdigest() == baseline[ACT],
        "clean=%s" % hashlib.sha256(clean).hexdigest()[:16])
    chk("追加行调用的是终端桥接类",
        b"com.termux.aurora.term.AuroraTerminalBridge.attach(this);" in cur)
    chk("上游 doubleClicke 仍在", "public void doubleClicke(float x)" in clean.decode("utf-8", "replace"))
    chk("上游 DrawerConsumer / initSmartSwipe 仍在",
        "DrawerConsumer" in clean.decode("utf-8", "replace")
        and "private void initSmartSwipe()" in clean.decode("utf-8", "replace"))
    chk("上游 double_tishi 控制逻辑仍在",
        "double_tishi.setVisibility" in clean.decode("utf-8", "replace"))

    # ---------- ② 终端桥接类 ----------
    chk("终端桥接类存在", os.path.isfile(P(TERM)))
    if os.path.isfile(P(TERM)):
        b = read(TERM)
        for k in ("public static void attach(", "public static void open(",
                  "addHud(", "addFab(", "addMenuCard(", "switchTab(",
                  "fillDisplay(", "fillCommands(", "fillPlugins(",
                  "fillScripts(", "fillTools(", "sendTextToTerminal(",
                  "setTextSize(", "getCurrentSession()", "getVisibleTerminalText()",
                  "write(new byte[]{3}", "doubleClicke(x)", "scrollView_main",
                  "restartTerminal(", "ctrlC(", "copyScreen(", "inject(",
                  "AuroraModules.PLUGIN_CMDS", "AuroraTools.SYS_CMDS",
                  "AuroraModules.SCRIPT_NAMES", "customCommands("):
            chk("Bridge 含 " + k, k in b)
        chk("Bridge 括号平衡", brace_depth(b) == 0, "depth=%d" % brace_depth(b))
        chk("Bridge 是终端内而非新界面",
            "不是另一个界面" in b and "class AuroraTerminalBridge" in b
            and "extends Activity" not in b)

    # ---------- ③ 版本 / 名称 / 单入口 ----------
    g = read("app/build.gradle")
    chk("versionCode 122", re.search(r"\n\s*versionCode 122\s*\n", g) is not None)
    chk('versionName "1.0.6"', 'versionName "1.0.6"' in g)
    chk("旧版本串不在 versionName",
        all(('versionName "%s"' % v) not in g
            for v in ("0.118.3.64", "1.0.3", "1.0.4", "1.0.5")))
    s = read("app/src/main/AndroidManifest.xml")
    clean_m = re.sub(r"<!--.*?-->", "", s, flags=re.S)
    acts = re.findall(r"<activity\s[^>]*>.*?</activity>", clean_m, re.S)
    launchers = [a for a in acts if "android.intent.action.MAIN" in a
                 and "android.intent.category.LAUNCHER" in a]
    chk("桌面 LAUNCHER 恰好 1 个", len(launchers) == 1,
        "count=%d" % len(launchers))
    chk("LEANBACK_LAUNCHER 保留",
        "android.intent.category.LEANBACK_LAUNCHER" in clean_m)
    for cls in ("AuroraGuideActivity", "AuroraLookActivity", "AuroraLabActivity"):
        chk("Manifest 仍有 " + cls, ".aurora." + cls in clean_m)
    name_targets = {
        "app/src/main/res/values/strings.xml": "极光终端",
        "app/src/main/res/values-zh-rCN/strings.xml": "极光终端",
        "app/src/main/res/values-in/strings.xml": "极光终端",
        "app/src/main/res/values-pt-rBR/strings.xml": "极光终端",
        "app/src/main/res/values-en/strings.xml": "Aurora Termux",
    }
    for rel, val in name_targets.items():
        chk("app_name " + rel.split("/")[-2],
            '<string name="app_name">%s</string>' % val in read(rel))
    for rel in name_targets:
        v = re.search(r'<string name="请双击命令窗口试试">(.*?)</string>',
                      read(rel), re.S)
        chk("提示指向终端图形面板 " + rel.split("/")[-2],
            v is not None and ("图形面板" in v.group(1)
                               or "graphical panel" in v.group(1).lower()
                               or "painel grafico" in v.group(1).lower()),
            "val=%s" % (v.group(1)[:60] if v else "MISSING"))
    chk("中文提示仍声明手势可用",
        "双击" in read("app/src/main/res/values-zh-rCN/strings.xml"))

    # ---------- ④ 终端视觉 / 上游资源 ----------
    lay = read("app/src/main/res/layout/activity_termux.xml")
    blk = re.search(r'<TextView[^>]*android:id="@\+id/double_tishi"[^>]*/>', lay, re.S)
    chk("double_tishi 提示条仍在", blk is not None)
    if blk:
        chk("提示条在顶部不盖代码",
            'android:layout_alignParentTop="true"' in blk.group(0))
    menu = read("app/src/main/res/layout/layout_menu_all.xml")
    chk("上游抽屉 7 张卡片配色", menu.count('app:cardBackgroundColor="#FF14243A"') == 7)
    ek = read("app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml")
    chk("额外键栏深色底", ek.count('android:background="#FF0A1424"') == 1)
    for p in ("app/src/main/AndroidManifest.xml",
              "app/src/main/res/layout/activity_termux.xml",
              "app/src/main/res/layout/layout_menu_all.xml",
              "app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml"):
        try:
            ET.parse(P(p)); chk("XML 合法 " + p.split("/")[-1], True)
        except Exception as e:
            chk("XML 合法 " + p.split("/")[-1], False, str(e)[:80])

    # ---------- ⑤ 白名单 / 上游零删除 ----------
    rows = [l for l in read("scripts/allowed_upstream_patches.txt").splitlines()
            if l and not l.startswith("#")]
    chk("允许清单 11 个文件", len(rows) == 11, "count=%d" % len(rows))
    chk("v1.0.6 补丁脚本存在", os.path.isfile(P("scripts/apply_v106_patches.py")))
    for rel in ("app/src/main/java/com/termux/app/TermuxService.java",
                "app/src/main/java/com/termux/app/TermuxApplication.java",
                "app/src/main/java/com/termux/zerocore/guide/TermuxGuideActivity.kt",
                "app/src/main/res/xml/shortcuts.xml"):
        chk("上游文件仍在 " + rel.split("/")[-1], os.path.isfile(P(rel)))
    sh = read("app/src/main/res/xml/shortcuts.xml")
    chk("3 个 shortcut 全保留",
        all(k in sh for k in ("new_session", "repair_mode", "settings")))

    # ---------- ⑥ Home 与常量 ----------
    j = read(AURORA + "AuroraHomeActivity.java")
    idxs = [int(m) for m in re.findall(r"LinearLayout p = pages\[(\d)\]", j)]
    chk("Home 5 页各赋值一次", sorted(idxs) == [0, 1, 2, 3, 4],
        "got=%s" % sorted(idxs))
    chk("Home 说明图形面板在终端", "终端里的图形面板" in j
        and "进入完整终端（图形面板在里面）" in j)
    chk("Home 括号平衡", brace_depth(j) == 0, "depth=%d" % brace_depth(j))
    chk("Tools 1.0.6", 'AURORA_VERSION = "1.0.6"' in read(AURORA + "AuroraTools.java"))
    chk("Modules 1.0.6", 'AURORA_VERSION = "1.0.6"' in read(AURORA + "AuroraModules.java"))

    # ---------- ⑦ 文档 / CI ----------
    for f in ("AURORA_README.md", "AURORA_CHANGES.md", "AURORA_NOTICE.md"):
        chk("文档含 v1.0.6 " + f, "v1.0.6" in read(f))
    for f in (".github/workflows/aurora-build.yml", ".github/workflows/deliver-apk.yml"):
        c = read(f)
        chk("CI 版本 v1.0.6 " + f, "v1.0.6" in c and "v1.0.5" not in c)

    print("静态断言 PASS = %d  FAIL = %d" % (len(ok), len(bad)))
    for b in bad:
        print("  FAIL:", b)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
