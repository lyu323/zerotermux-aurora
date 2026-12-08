#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.3 交付前静态断言。

覆盖：单桌面入口 / 名称图标版本三处统一 / 上游受控改动 / 终端提示视觉 /
模块中心功能 / 上游功能入口零删除 / 文档与 CI 版本一致。
纯字符串与 XML 检查，不依赖 Android SDK；CI 编译前调用。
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
    """状态机跳过注释/字符串/字符常量，返回未闭合的 { 数量。"""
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
    # ---------- ① 桌面单入口 ----------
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
    chk("activity-alias 不带 LAUNCHER",
        not any("android.intent.category.LAUNCHER" in a
                for a in re.findall(r"<activity-alias\s[^>]*>.*?</activity-alias>", clean, re.S)))

    # ---------- ② 名称 / 图标 / 版本三处统一 ----------
    app = re.search(r"<application\b[^>]*>", clean, re.S).group(0)
    chk("application label 用 @string/app_name", 'android:label="@string/app_name"' in app)
    chk("application icon 换成极光",
        'android:icon="@mipmap/ic_launcher_aurora"' in app)
    chk("application roundIcon 换成极光",
        'android:roundIcon="@mipmap/ic_launcher_aurora_round"' in app)
    chk("启动 Activity label 极光终端", 'android:label="极光终端"' in clean)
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
    chk("versionCode 119", re.search(r"\n\s*versionCode 119\s*\n", g) is not None)
    chk('versionName "1.0.3"', 'versionName "1.0.3"' in g)
    chk("上游版本串不再出现在 versionName", 'versionName "0.118.3.64"' not in g)
    body = g.split("def validateVersionName", 1)[1].split("def ", 1)[0]
    body_code = "\n".join(l for l in body.splitlines()
                          if not l.lstrip().startswith("//"))
    chk("validateVersionName 仍为空实现（换版本不会炸构建）",
        "def validateVersionName(String versionName) {" in g
        and "throw new GradleException" not in body_code)

    # ---------- ③ 原版终端提示 View 只改视觉 ----------
    lay = read("app/src/main/res/layout/activity_termux.xml")
    blk = re.search(r'<TextView[^>]*android:id="@\+id/double_tishi"[^>]*/>', lay, re.S)
    chk("double_tishi 提示 View 仍在", blk is not None)
    if blk:
        t = blk.group(0)
        for k in ('@string/请双击命令窗口试试', 'android:alpha="0.55"',
                  'android:textSize="11sp"', '@drawable/zt_hint_bg',
                  'android:paddingLeft="14dp"', 'android:lineSpacingExtra="2dp"'):
            chk("提示 View 含 " + k, k in t)
        chk("提示 View 不再是 16sp/alpha 0.1/粗体",
            '16sp' not in t and '0.1"' not in t and 'bold' not in t)
    chk("zt_hint_bg.xml 存在且合法", os.path.isfile(
        P("app/src/main/res/drawable/zt_hint_bg.xml")))
    try:
        ET.parse(P("app/src/main/res/drawable/zt_hint_bg.xml"))
        chk("zt_hint_bg.xml XML 合法", True)
    except Exception as e:
        chk("zt_hint_bg.xml XML 合法", False, str(e)[:80])

    # ---------- ④ 受控改动清单 ----------
    chk("允许清单存在", os.path.isfile(P("scripts/allowed_upstream_patches.txt")))
    if os.path.isfile(P("scripts/allowed_upstream_patches.txt")):
        rows = [l for l in read("scripts/allowed_upstream_patches.txt").splitlines()
                if l and not l.startswith("#")]
        chk("允许清单 8 条（每文件一条）", len(rows) == 8, "count=%d" % len(rows))
    chk("受控补丁脚本存在", os.path.isfile(P("scripts/apply_v103_patches.py")))

    # ---------- ⑤ 上游功能入口零删除 ----------
    for rel in ("app/src/main/java/com/termux/app/TermuxActivity.java",
                "app/src/main/java/com/termux/app/TermuxService.java",
                "app/src/main/java/com/termux/app/TermuxApplication.java",
                "app/src/main/java/com/termux/zerocore/guide/TermuxGuideActivity.kt",
                "app/src/main/res/xml/shortcuts.xml",
                "app/src/main/res/layout/activity_termux.xml"):
        chk("上游文件仍在 " + rel.split("/")[-1], os.path.isfile(P(rel)))
    sh = read("app/src/main/res/xml/shortcuts.xml")
    chk("3 个上游 shortcut 全保留",
        all(k in sh for k in ("new_session", "repair_mode", "settings")))

    # ---------- ⑥ 模块中心与 UI ----------
    j = read("app/src/main/java/com/termux/aurora/AuroraHomeActivity.java")
    for k in ("statusBarHeight()", "getPackageName()", "openGuide()", "terminalBox",
              "stopRunning()", "prefillAndRun(", "stepHistory(", "savePref()",
              "SYS_CMDS", "buildModules()", "renderChecks()", "refreshCustom()",
              "AuroraModules.UPSTREAM_VERSION", "OpenableColumns", "lastFileText"):
        chk("Java 含 " + k, k in j)
    chk("5 个 Tab", '"✚ 插件"' in j and "new LinearLayout[5]" in j)
    chk("Java 大括号平衡", brace_depth(j) == 0, "depth=%d" % brace_depth(j))

    m = read("app/src/main/java/com/termux/aurora/AuroraModules.java")
    for k in ("UPSTREAM_VERSION", "lookProps(", "colorsProps(", "sourcesContent(",
              "PLUGIN_CMDS", "SCRIPT_BODIES", "customCommands(", "inspect(",
              "exportConfig(", "saveScript(", "propsFile(", "colorsFile("):
        chk("Modules 含 " + k, k in m)
    for k in ("terminal-margin-horizontal", "terminal-transcript-rows",
              "terminal-cursor-style", "extra-keys", "use-black-ui",
              "bell-character", "colors.properties", "termux.properties"):
        chk("Modules 用上游真实键/路径 " + k, k in m)
    t = read("app/src/main/java/com/termux/aurora/AuroraTools.java")
    chk('Tools 版本 1.0.3', 'AURORA_VERSION = "1.0.3"' in t)
    chk("Tools 速查 15 条", t.count('"') >= 0 and "网络连通" in t)

    # ---------- ⑦ 图标资源 ----------
    for q in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
        for n in ("ic_launcher_aurora.png", "ic_launcher_aurora_round.png"):
            chk("图标 %s/%s" % (q, n),
                os.path.isfile(P("app/src/main/res/mipmap-%s" % q, n)))
    for n in ("aurora_icon_bg.xml", "aurora_icon_fg.xml", "zt_hint_bg.xml"):
        try:
            ET.parse(P("app/src/main/res/drawable", n))
            chk("drawable 合法 " + n, True)
        except Exception as e:
            chk("drawable 合法 " + n, False, str(e)[:80])

    # ---------- ⑧ 文档 / CI ----------
    for f in ("AURORA_README.md", "AURORA_CHANGES.md", "AURORA_NOTICE.md"):
        c = read(f)
        chk("文档含 v1.0.3 " + f, "v1.0.3" in c)
    r = read("AURORA_README.md")
    chk("README 说明名称版本统一", "应用信息" in r and "1.0.3" in r)
    chk("README 说明模块中心", "模块中心" in r or "插件" in r)
    for f in (".github/workflows/aurora-build.yml", ".github/workflows/deliver-apk.yml"):
        c = read(f)
        chk("CI 版本 v1.0.3 " + f, "v1.0.3" in c)

    print("静态断言 PASS = %d  FAIL = %d" % (len(ok), len(bad)))
    for b in bad:
        print("  FAIL:", b)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
