#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.4 交付前静态断言（CI 编译前调用，不依赖 Android SDK）。

覆盖：5 页索引唯一性（防「关于」白屏回归）/ 单桌面入口 / 名称图标版本统一 /
上游受控改动白名单 / 终端提示条与抽屉键栏美化 / 输出着色 / 命令与插件扩量 /
上游功能入口零删除 / 文档与 CI 版本一致。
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


def main():
    j = read("app/src/main/java/com/termux/aurora/AuroraHomeActivity.java")

    # ---------- ① 防白屏回归：每个 pages[i] 恰好被赋值一次 ----------
    idxs = [int(m) for m in re.findall(r"LinearLayout p = pages\[(\d)\]", j)]
    chk("5 个页面各赋值恰好一次", sorted(idxs) == [0, 1, 2, 3, 4],
        "got=%s" % sorted(idxs))
    chk("Tab 5 格 / 数组 5", '"✚ 插件"' in j
        and "new LinearLayout[5]" in j and "new TextView[5]" in j)
    chk("select / dock 循环为 5", j.count("k < 5; k++") >= 1
        and "i < 5; i++" in j)

    # ---------- ② 桌面单入口 ----------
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
    chk("上游 Guide 已改 DEFAULT",
        bool(re.search(r"TermuxGuideActivity.*?"
                       + re.escape('<category android:name="android.intent.category.DEFAULT" />'),
                       clean, re.S)))
    chk("LEANBACK_LAUNCHER 保留", "android.intent.category.LEANBACK_LAUNCHER" in clean)

    # ---------- ③ 名称 / 图标 / 版本 ----------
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
    g = read("app/build.gradle")
    chk("versionCode 120", re.search(r"\n\s*versionCode 120\s*\n", g) is not None)
    chk('versionName "1.0.4"', 'versionName "1.0.4"' in g)
    chk("旧版本串不在 versionName", 'versionName "0.118.3.64"' not in g
        and 'versionName "1.0.3"' not in g)

    # ---------- ④ 终端提示条 / 抽屉 / 键栏 ----------
    lay = read("app/src/main/res/layout/activity_termux.xml")
    blk = re.search(r'<TextView[^>]*android:id="@\+id/double_tishi"[^>]*/>', lay, re.S)
    chk("double_tishi 提示 View 仍在", blk is not None)
    if blk:
        t = blk.group(0)
        for k in ('@string/请双击命令窗口试试', 'android:layout_alignParentTop="true"',
                  'android:maxLines="2"', 'android:ellipsize="end"',
                  'android:textSize="10sp"', '@drawable/zt_hint_bg'):
            chk("提示条含 " + k, k in t)
        chk("提示条不再居中覆盖",
            "centerVertical" not in t and 'android:layout_width="match_parent"' in t)
    for rel in ("app/src/main/res/values/strings.xml",
                "app/src/main/res/values-zh-rCN/strings.xml",
                "app/src/main/res/values-en/strings.xml"):
        v = re.search(r'<string name="请双击命令窗口试试">(.*?)</string>', read(rel), re.S)
        chk("提示文案已缩短 " + rel.split("/")[-2],
            v is not None and len(v.group(1)) < 130,
            "len=%d" % (len(v.group(1)) if v else -1))
    menu = read("app/src/main/res/layout/layout_menu_all.xml")
    chk("抽屉根背景深蓝", 'android:background="#FF080F1C"' in menu)
    chk("抽屉 7 张卡片改玻璃色",
        menu.count('app:cardBackgroundColor="#FF14243A"') == 7)
    ek = read("app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml")
    chk("额外键栏深色底", ek.count('android:background="#FF0A1424"') == 1)
    chk("zt_hint_bg.xml 合法", os.path.isfile(P("app/src/main/res/drawable/zt_hint_bg.xml")))
    for p in ("app/src/main/AndroidManifest.xml",
              "app/src/main/res/layout/activity_termux.xml",
              "app/src/main/res/layout/layout_menu_all.xml",
              "app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml",
              "app/src/main/res/drawable/zt_hint_bg.xml"):
        try:
            ET.parse(P(p)); chk("XML 合法 " + p.split("/")[-1], True)
        except Exception as e:
            chk("XML 合法 " + p.split("/")[-1], False, str(e)[:80])

    # ---------- ⑤ 受控改动白名单 ----------
    chk("允许清单存在", os.path.isfile(P("scripts/allowed_upstream_patches.txt")))
    rows = [l for l in read("scripts/allowed_upstream_patches.txt").splitlines()
            if l and not l.startswith("#")]
    chk("允许清单 10 个文件", len(rows) == 10, "count=%d" % len(rows))
    chk("v1.0.4 补丁脚本存在", os.path.isfile(P("scripts/apply_v104_patches.py")))

    # ---------- ⑥ 上游功能零删除 ----------
    for rel in ("app/src/main/java/com/termux/app/TermuxActivity.java",
                "app/src/main/java/com/termux/app/TermuxService.java",
                "app/src/main/java/com/termux/app/TermuxApplication.java",
                "app/src/main/java/com/termux/zerocore/guide/TermuxGuideActivity.kt",
                "app/src/main/res/xml/shortcuts.xml"):
        chk("上游文件仍在 " + rel.split("/")[-1], os.path.isfile(P(rel)))
    sh = read("app/src/main/res/xml/shortcuts.xml")
    chk("3 个上游 shortcut 全保留",
        all(k in sh for k in ("new_session", "repair_mode", "settings")))

    # ---------- ⑦ 终端与模块中心功能 ----------
    for k in ("colorize(", "saveOutput()", "shareOutput()", "HorizontalScrollView",
              "ensureDefaultLook(", "SYS_GROUPS", "PLUGIN_GROUPS", "refreshCustom()",
              "buildModules()", "renderChecks()", "stopRunning()",
              "AuroraModules.UPSTREAM_VERSION", "ForegroundColorSpan"):
        chk("Java 含 " + k, k in j)
    chk("Java 大括号平衡", brace_depth(j) == 0, "depth=%d" % brace_depth(j))

    t = read("app/src/main/java/com/termux/aurora/AuroraTools.java")
    chk("Tools 版本 1.0.4", 'AURORA_VERSION = "1.0.4"' in t)
    chk("Tools 速查 30 条", 'SYS_GROUP_START = {0, 6, 12, 18, 24}' in t
        and "网络连通" in t and "架构与页大小" in t)
    m = read("app/src/main/java/com/termux/aurora/AuroraModules.java")
    chk("Modules 版本 1.0.4", 'AURORA_VERSION = "1.0.4"' in m)
    chk("Modules 插件 32 项分组", "PLUGIN_GROUP_START = {0, 8, 16, 24, 28}" in m
        and "ripgrep / fd" in m)
    chk("Modules 脚本 10 段", "备份已装包" in m and "启动 Nginx" in m)
    chk("Modules 首次自动外观", "ensureDefaultLook(Context c)" in m
        and "KEY_AUTO_LOOK" in m)

    # ---------- ⑧ 图标 / 文档 / CI ----------
    for q in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
        for n in ("ic_launcher_aurora.png", "ic_launcher_aurora_round.png"):
            chk("图标 %s/%s" % (q, n),
                os.path.isfile(P("app/src/main/res/mipmap-%s" % q, n)))
    for f in ("AURORA_README.md", "AURORA_CHANGES.md", "AURORA_NOTICE.md"):
        chk("文档含 v1.0.4 " + f, "v1.0.4" in read(f))
    for f in (".github/workflows/aurora-build.yml", ".github/workflows/deliver-apk.yml"):
        c = read(f)
        chk("CI 版本 v1.0.4 " + f, "v1.0.4" in c and "v1.0.3" not in c)

    print("静态断言 PASS = %d  FAIL = %d" % (len(ok), len(bad)))
    for b in bad:
        print("  FAIL:", b)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
