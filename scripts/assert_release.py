#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.0.2 交付前静态断言：单桌面入口、图标资源、Manifest 受控改动、终端功能、文档一致。

纯字符串/XML 检查，不依赖 Android SDK；CI 在编译前调用，挡住回归。
用法：python3 scripts/assert_release.py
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


def read(rel):
    with open(P(rel), encoding="utf-8") as f:
        return f.read()


def main():
    s = read("app/src/main/AndroidManifest.xml")
    # 剥离 XML 注释后再统计，注释掉的旧 filter 不算入口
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
    chk("独立图标 + 圆形图标",
        "@mipmap/ic_launcher_aurora" in s and "@mipmap/ic_launcher_aurora_round" in s)
    chk("标签为短名", 'android:label="极光终端"' in s)
    chk("shortcuts 资源存在", os.path.isfile(P("app/src/main/res/xml/shortcuts.xml")))

    for q in ("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"):
        for n in ("ic_launcher_aurora.png", "ic_launcher_aurora_round.png"):
            chk("图标 %s/%s" % (q, n),
                os.path.isfile(P("app/src/main/res/mipmap-%s" % q, n)))
    for n in ("aurora_icon_bg.xml", "aurora_icon_fg.xml"):
        p = P("app/src/main/res/drawable", n)
        try:
            ET.parse(p)
            chk("vector 合法 " + n, True)
        except Exception as e:
            chk("vector 合法 " + n, False, str(e)[:90])
    for n in ("ic_launcher_aurora.xml", "ic_launcher_aurora_round.xml"):
        p = P("app/src/main/res/mipmap-anydpi-v26", n)
        try:
            ET.parse(p)
            chk("adaptive 合法 " + n, True)
        except Exception as e:
            chk("adaptive 合法 " + n, False, str(e)[:90])

    j = read("app/src/main/java/com/termux/aurora/AuroraHomeActivity.java")
    for k in ("statusBarHeight()", "getPackageName()", "openGuide()", "单桌面入口",
              "上游改动范围", "terminalBox", "stopRunning()", "prefillAndRun(",
              "stepHistory(", "savePref()", "SYS_CMDS", "SCRIPT_BODIES",
              "AuroraTools.AURORA_VERSION", "lastFileText", "OpenableColumns"):
        chk("Java 含 " + k, k in j)
    chk("Java 不硬编码包名", 'ComponentName("com.termux"' not in j)
    chk("Java 大括号平衡", j.count("{") == j.count("}"),
        "%d/%d" % (j.count("{"), j.count("}")))
    chk("Java 无 v1.0.1 残留", "v1.0.1" not in j)

    t = read("app/src/main/java/com/termux/aurora/AuroraTools.java")
    for k in ('AURORA_VERSION = "1.0.2"', "AtomicBoolean", "AtomicReference",
              "SYS_NAMES", "SYS_CMDS", "SCRIPT_NAMES", "SCRIPT_BODIES", "cancelled", "millis"):
        chk("Tools 含 " + k, k in t)
    u = read("app/src/main/java/com/termux/aurora/AuroraUi.java")
    for k in ("mono(", "terminalBox(", "press(", "divider(", "sectionRow(Context c, String s, String hint)"):
        chk("Ui 含 " + k, k in u)

    z = read("scripts/zt_build.py")
    chk("重建脚本含 LAUNCHER→DEFAULT", "s.replace(LAUNCHER, DEFAULT, 1)" in z)
    chk("重建脚本含新入口块", 'android:label="极光终端"' in z)

    for f in ("AURORA_README.md", "AURORA_CHANGES.md", "AURORA_NOTICE.md"):
        c = read(f)
        chk("文档含 v1.0.2 " + f, "v1.0.2" in c)
        chk("文档无 v1.0.0 " + f, "v1.0.0" not in c)
    r = read("AURORA_README.md")
    chk("README 已删双图标旧文案",
        "桌面会多一个" not in r and "两个入口互不影响" not in r)
    chk("README 说明单入口", "桌面只有一个" in r)
    for f in (".github/workflows/aurora-build.yml", ".github/workflows/deliver-apk.yml"):
        c = read(f)
        chk("CI 版本 v1.0.2 " + f, "v1.0.2" in c and "v1.0.0" not in c)
    chk("Release 说明无旧文案",
        "只在 Manifest 末尾纯追加" not in read(".github/workflows/aurora-build.yml"))

    print("静态断言 PASS = %d  FAIL = %d" % (len(ok), len(bad)))
    for b in bad:
        print("  FAIL:", b)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
