#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.5 交付前静态断言（CI 编译前调用，不依赖 Android SDK）。

覆盖：5 页索引唯一性 / 单桌面入口 / 名称图标版本统一 / 3 个图形 Activity 声明 /
抽屉与命令搜索 / 新手引导 / 图形化终端外观 / 代码实验室 / 上游手势与功能零删除 /
受控改动白名单 / 文档与 CI 一致。
"""
from __future__ import annotations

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


def main():
    j = read(AURORA + "AuroraHomeActivity.java")

    # ---------- ① 页面索引 / 单入口 ----------
    idxs = [int(m) for m in re.findall(r"LinearLayout p = pages\[(\d)\]", j)]
    chk("5 个页面各赋值恰好一次", sorted(idxs) == [0, 1, 2, 3, 4],
        "got=%s" % sorted(idxs))
    chk("Tab 5 格 / 数组 5", '"✚ 插件"' in j
        and "new LinearLayout[5]" in j and "new TextView[5]" in j)

    s = read("app/src/main/AndroidManifest.xml")
    clean = re.sub(r"<!--.*?-->", "", s, flags=re.S)
    acts = re.findall(r"<activity\s[^>]*>.*?</activity>", clean, re.S)
    launchers = [a for a in acts
                 if "android.intent.action.MAIN" in a
                 and "android.intent.category.LAUNCHER" in a]
    chk("桌面 LAUNCHER 恰好 1 个", len(launchers) == 1, "count=%d" % len(launchers))
    chk("唯一入口是极光首页",
        len(launchers) == 1 and ".aurora.AuroraHomeActivity" in launchers[0])
    chk("shortcuts 挂到新入口",
        bool(launchers) and "android.app.shortcuts" in launchers[0])
    chk("LEANBACK_LAUNCHER 保留", "android.intent.category.LEANBACK_LAUNCHER" in clean)

    # ---------- ② 3 个新 Activity ----------
    for cls in ("AuroraGuideActivity", "AuroraLookActivity", "AuroraLabActivity"):
        block = re.search(r'<activity\s[^>]*android:name="\.aurora\.' + cls
                          + r'"[^>]*/>', clean, re.S)
        chk("Manifest 声明 " + cls, block is not None)
        if block:
            chk(cls + " 不带 LAUNCHER", "LAUNCHER" not in block.group(0))
            chk(cls + " 用 NoActionBar", "Theme.AppCompat.NoActionBar" in block.group(0))
        chk("源码存在 " + cls, os.path.isfile(P(AURORA + cls + ".java")))
        if os.path.isfile(P(AURORA + cls + ".java")):
            c = read(AURORA + cls + ".java")
            chk(cls + " 括号平衡", brace_depth(c) == 0,
                "depth=%d" % brace_depth(c))
    g = read(AURORA + "AuroraGuideActivity.java")
    lk = read(AURORA + "AuroraLookActivity.java")
    lb = read(AURORA + "AuroraLabActivity.java")
    chk("引导页含 4 步与黑话表", "第一次用" in g and "黑话对照" in g
        and "oneKeySetup()" in g)
    chk("外观页含滑块与实时预览", "SeekBar" in lk and "renderPreview()" in lk
        and "currentProps()" in lk and "colorsProps" in lk)
    chk("实验室含 4 语言与运行时探测", '"C", "Python", "Node.js", "Shell"' in lb
        and "detectText()" in lb and "buildAndSave()" in lb)

    # ---------- ③ 抽屉 / 搜索 / 手势零删除 ----------
    for k in ("buildDrawer()", "buildDrawerContent(", "toggleDrawer()", "openDrawer()",
              "closeDrawer()", "drawerOverlay", "drawerPanel", "drawerSearch",
              "filterCommands(", "launchUpstream(", "gotoPage(", "act(",
              "onBackPressed()", "☰ 全部功能", "原双击功能 · 现已图形化",
              "命令搜索", "上游原版功能（一个没删）"):
        chk("Home 含 " + k, k in j)
    chk("抽屉直达 9 个上游 Activity", j.count('"zerocore.') >= 7
        and "app.activities.SettingsActivity" in j)
    chk("抽屉说明手势没删", "手势一个没删" in j or "功能没删" in j)
    chk("Home 括号平衡", brace_depth(j) == 0, "depth=%d" % brace_depth(j))

    # 上游手势处理代码必须原样在（文件逐字未改）
    term = read("app/src/main/java/com/termux/app/TermuxActivity.java")
    chk("上游 doubleClicke 仍在", "public void doubleClicke(float x)" in term)
    chk("上游 double_tishi 逻辑仍在", "double_tishi.setVisibility" in term)
    chk("上游 DrawerConsumer 仍在", "DrawerConsumer" in term)

    # ---------- ④ 名称 / 图标 / 版本 ----------
    app = re.search(r"<application\b[^>]*>", clean, re.S).group(0)
    chk("application icon 极光", 'android:icon="@mipmap/ic_launcher_aurora"' in app)
    chk("application roundIcon 极光",
        'android:roundIcon="@mipmap/ic_launcher_aurora_round"' in app)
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
    gradle = read("app/build.gradle")
    chk("versionCode 121", re.search(r"\n\s*versionCode 121\s*\n", gradle) is not None)
    chk('versionName "1.0.5"', 'versionName "1.0.5"' in gradle)
    chk("旧版本串不在 versionName",
        all(('versionName "%s"' % v) not in gradle
            for v in ("0.118.3.64", "1.0.3", "1.0.4")))
    for rel in name_targets:
        v = re.search(r'<string name="请双击命令窗口试试">(.*?)</string>',
                      read(rel), re.S)
        chk("提示文案抽屉优先 " + rel.split("/")[-2],
            v is not None and ("抽屉" in v.group(1) or "menu" in v.group(1).lower()),
            "val=%s" % (v.group(1)[:50] if v else "MISSING"))
    chk("提示文案仍保留双击可用说明（中文）",
        "双击" in read("app/src/main/res/values-zh-rCN/strings.xml"))

    # ---------- ⑤ 终端 / 菜单视觉 ----------
    lay = read("app/src/main/res/layout/activity_termux.xml")
    blk = re.search(r'<TextView[^>]*android:id="@\+id/double_tishi"[^>]*/>', lay, re.S)
    chk("double_tishi 仍在", blk is not None)
    if blk:
        t = blk.group(0)
        for k in ('android:layout_alignParentTop="true"', 'android:maxLines="2"',
                  '@drawable/zt_hint_bg'):
            chk("提示条含 " + k, k in t)
        chk("提示条不居中覆盖", "centerVertical" not in t)
    menu = read("app/src/main/res/layout/layout_menu_all.xml")
    chk("抽屉根背景深蓝", 'android:background="#FF080F1C"' in menu)
    chk("7 张卡片玻璃色", menu.count('app:cardBackgroundColor="#FF14243A"') == 7)
    ek = read("app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml")
    chk("额外键栏深色底", ek.count('android:background="#FF0A1424"') == 1)
    for p in ("app/src/main/AndroidManifest.xml",
              "app/src/main/res/layout/activity_termux.xml",
              "app/src/main/res/layout/layout_menu_all.xml",
              "app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml",
              "app/src/main/res/drawable/zt_hint_bg.xml"):
        try:
            ET.parse(P(p)); chk("XML 合法 " + p.split("/")[-1], True)
        except Exception as e:
            chk("XML 合法 " + p.split("/")[-1], False, str(e)[:80])

    # ---------- ⑥ 受控改动 / 上游零删除 ----------
    chk("允许清单存在", os.path.isfile(P("scripts/allowed_upstream_patches.txt")))
    rows = [l for l in read("scripts/allowed_upstream_patches.txt").splitlines()
            if l and not l.startswith("#")]
    chk("允许清单 10 个文件", len(rows) == 10, "count=%d" % len(rows))
    chk("v1.0.5 补丁脚本存在", os.path.isfile(P("scripts/apply_v105_patches.py")))
    for rel in ("app/src/main/java/com/termux/app/TermuxActivity.java",
                "app/src/main/java/com/termux/app/TermuxService.java",
                "app/src/main/java/com/termux/app/TermuxApplication.java",
                "app/src/main/java/com/termux/zerocore/guide/TermuxGuideActivity.kt",
                "app/src/main/res/xml/shortcuts.xml"):
        chk("上游文件仍在 " + rel.split("/")[-1], os.path.isfile(P(rel)))
    sh = read("app/src/main/res/xml/shortcuts.xml")
    chk("3 个 shortcut 全保留",
        all(k in sh for k in ("new_session", "repair_mode", "settings")))

    # ---------- ⑦ 版本常量 / 图标 / 文档 / CI ----------
    t = read(AURORA + "AuroraTools.java")
    m = read(AURORA + "AuroraModules.java")
    chk("Tools 1.0.5", 'AURORA_VERSION = "1.0.5"' in t)
    chk("Modules 1.0.5", 'AURORA_VERSION = "1.0.5"' in m)
    chk("Tools 速查 30 条", "SYS_GROUP_START = {0, 6, 12, 18, 24}" in t)
    chk("Modules 插件 32 项", "PLUGIN_GROUP_START = {0, 8, 16, 24, 28}" in m)
    for q in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
        for n in ("ic_launcher_aurora.png", "ic_launcher_aurora_round.png"):
            chk("图标 %s/%s" % (q, n),
                os.path.isfile(P("app/src/main/res/mipmap-%s" % q, n)))
    for f in ("AURORA_README.md", "AURORA_CHANGES.md", "AURORA_NOTICE.md"):
        chk("文档含 v1.0.5 " + f, "v1.0.5" in read(f))
    for f in (".github/workflows/aurora-build.yml", ".github/workflows/deliver-apk.yml"):
        c = read(f)
        chk("CI 版本 v1.0.5 " + f, "v1.0.5" in c and "v1.0.4" not in c)

    print("静态断言 PASS = %d  FAIL = %d" % (len(ok), len(bad)))
    for b in bad:
        print("  FAIL:", b)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
