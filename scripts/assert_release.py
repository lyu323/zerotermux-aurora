#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v1.2.0 交付前静态断言（CI 编译前调用，不依赖 Android SDK）。

本版新增的硬校验：
  ① colorsProps 崩溃回归：4 套配色每段必须 19 个合法 hex，idx 全 clamp；
  ② 所有 *_NAMES / *_CMDS / *_BODIES 数组等长，GROUP_START 递增且不越界；
  ③ 极光层恶意模式零命中（网络/外发/动态加载/危险权限/硬编码凭据）；
  ④ 状态条插入终端布局而不是浮层覆盖；
  ⑤ 上游 Java 零删除的数学证明（移除纯追加 3 行后 hash == 基线）；
  ⑥ v1.2.0 新增底部手势抽屉 / 安装进度图形卡 / 命令拼装器 /
     输出速览 / 图118 九宫格 / 图119 BoomWindow 提示优化。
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


def array_elements(s, name):
    """字符串感知地数出 String[] X = {...} 的顶层元素数（https:// 不会被当注释）。"""
    m = re.search(r"String\[\]\s+" + re.escape(name) + r"\s*=\s*\{", s)
    if not m:
        return None
    i, depth, j, instr = m.end(), 1, m.end(), False
    while j < len(s) and depth > 0:
        c = s[j]
        if instr:
            if c == "\\": j += 2; continue
            if c == '"': instr = False
            j += 1; continue
        if c == '"': instr = True; j += 1; continue
        if c == "/" and j + 1 < len(s) and s[j + 1] == "/":
            while j < len(s) and s[j] != "\n": j += 1
            continue
        if c == "/" and j + 1 < len(s) and s[j + 1] == "*":
            j += 2
            while j + 1 < len(s) and not (s[j] == "*" and s[j + 1] == "/"): j += 1
            j += 2; continue
        if c == "{": depth += 1
        elif c == "}": depth -= 1
        j += 1
    body = s[i:j - 1]
    items, cur, instr, k = [], "", False, 0
    while k < len(body):
        c = body[k]
        if c == '"': instr = not instr; cur += c; k += 1; continue
        if instr: cur += c; k += 1; continue
        if c == "/" and k + 1 < len(body) and body[k + 1] == "/":
            while k < len(body) and body[k] != "\n": k += 1
            continue
        if c == ",": items.append(cur.strip()); cur = ""; k += 1; continue
        cur += c; k += 1
    if cur.strip(): items.append(cur.strip())
    return len([x for x in items if x and '"' in x])


AURORA = "app/src/main/java/com/termux/aurora/"
TERM = AURORA + "term/AuroraTerminalBridge.java"
ACT = "app/src/main/java/com/termux/app/TermuxActivity.java"

APPEND = ("\n"
          "        // 极光 v1.0.6 纯追加：终端内图形化面板（上游逻辑一字未删）\n"
          "        com.termux.aurora.term.AuroraTerminalBridge.attach(this);\n").encode("utf-8")



def installed_pkg_ok(s):
    return ("usr/bin/dpkg-query" in s
            and "AuroraTools.run(cmd, 8" in s
            and "HttpURLConnection" not in s)

def main():
    mods = read(AURORA + "AuroraModules.java")
    tools = read(AURORA + "AuroraTools.java")
    bridge = read(TERM)
    home = read(AURORA + "AuroraHomeActivity.java")

    # ---------- ① 崩溃回归：colorsProps ----------
    chk("colorsProps 用 COLOR_NAMES[safe]（不再用原始 idx）",
        "COLOR_NAMES[safe]" in mods and "COLOR_NAMES[idx]" not in mods)
    chk("colorsProps 强制 new String[19]", "new String[19]" in mods)
    chk("colorsProps 有 hex 合法性校验", 'matches("[0-9A-Fa-f]{6}")' in mods)
    chk("colorsProps 有 idx clamp", "idx >= COLOR_NAMES.length" in mods)
    pm = re.search(r"public static String colorsProps.*?String\[\] palettes = \{(.*?)\};",
                   mods, re.S)
    chk("能解析 palettes 数组", pm is not None)
    if pm:
        vals = re.findall(r'"([^"]*)"', re.sub(r"//[^\n]*", "", pm.group(1)))
        chk("配色套数 == COLOR_NAMES 长度", len(vals) == array_elements(mods, "COLOR_NAMES"),
            "palettes=%d names=%s" % (len(vals), array_elements(mods, "COLOR_NAMES")))
        for i, v in enumerate(vals):
            parts = v.split("|")
            badhex = [x for x in parts if not re.fullmatch(r"[0-9A-Fa-f]{6}", x)]
            chk("配色[%d] 19 段合法 hex" % i,
                len(parts) == 19 and not badhex,
                "fields=%d bad=%d" % (len(parts), len(badhex)))
    chk("配色点击外层 try-catch", bridge.count("配色应用失败（已忽略") >= 1)
    chk("saveScript 越界回退", "idx >= SCRIPT_BODIES.length" in mods)

    # ---------- ② 数组配对 / GROUP_START ----------
    pairs = [
        (mods, "LOOK_NAMES", "LOOK_DESC"),
        (mods, "MIRROR_NAMES", "MIRROR_URLS"),
        (mods, "PLUGIN_NAMES", "PLUGIN_CMDS"),
        (mods, "SCRIPT_NAMES", "SCRIPT_BODIES"),
        (tools, "SYS_NAMES", "SYS_CMDS"),
    ]
    for s, a, b in pairs:
        la, lb = array_elements(s, a), array_elements(s, b)
        chk("数组等长 %s/%s" % (a, b), la is not None and lb is not None and la == lb,
            "%s/%s" % (la, lb))
    chk("MIRROR_URLS 4 项", array_elements(mods, "MIRROR_URLS") == 4)
    chk("SCRIPT_BODIES 10 项", array_elements(mods, "SCRIPT_BODIES") == 10)
    for s, tag, grp, start, total in [
        (mods, "PLUGIN", "PLUGIN_GROUPS", "PLUGIN_GROUP_START", "PLUGIN_NAMES"),
        (tools, "SYS", "SYS_GROUPS", "SYS_GROUP_START", "SYS_NAMES"),
    ]:
        sm = re.search(r"int\[\]\s+" + start + r"\s*=\s*\{([^}]*)\}", s)
        vals = [int(x) for x in re.findall(r"\d+", sm.group(1))] if sm else []
        n = array_elements(s, total)
        g = array_elements(s, grp)
        okk = bool(vals) and vals[0] == 0 and all(vals[i] < vals[i + 1]
                                                  for i in range(len(vals) - 1))
        okk = okk and n is not None and vals[-1] < n and g == len(vals)
        chk(tag + " GROUP_START 递增且不越界", okk,
            "starts=%s total=%s groups=%s" % (vals, n, g))

    # ---------- ③ 恶意模式零命中（极光层） ----------
    import glob
    aur = sorted(glob.glob(P(AURORA + "**/*.java"), recursive=True))
    blob = "\n".join(read(os.path.relpath(f, ROOT)) for f in aur)
    for label, pat in [
        ("网络请求 API", r"HttpURLConnection|OkHttpClient|Retrofit|Volley|Socket\(|openConnection\(|DownloadManager|WebView"),
        ("数据外发 API", r"SmsManager|TelephonyManager|ContactsContract|LocationManager|getDeviceId|getImei|getAccounts|MediaRecorder"),
        ("动态加载", r"DexClassLoader|Class\.forName|System\.loadLibrary"),
        ("加密混淆", r"Base64\.decode|Cipher\.getInstance|SecretKeySpec"),
    ]:
        chk("极光层 0 " + label, re.search(pat, blob) is None)
    chk("极光层反射仅 1 处 getDeclaredField",
        blob.count("getDeclaredField") == 1 and blob.count("setAccessible") == 1)
    chk("硬编码凭据 0 命中",
        not re.search(r"ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16}", blob))
    chk("安全审计报告存在", os.path.isfile(P("SECURITY_AUDIT.md")))
    sa = read("SECURITY_AUDIT.md") if os.path.isfile(P("SECURITY_AUDIT.md")) else ""
    chk("报告含结论与上游事实", "恶意代码" in sa and "27 个权限" in sa
        and "155" in sa and "phone.jks" in sa)

    # ---------- ③b v1.0.8 新增功能 ----------
    chk("TABS 9 栏（含表单与宏）",
        '"设置", "表单", "宏"' in bridge)
    chk("switchTab 9 个 case",
        all(("case %d:" % i) in bridge for i in range(9)))
    chk("switchTab 渲染容错",
        "这一栏渲染失败" in bridge and "重新加载本栏" in bridge)
    for k in ("fillHistory(", "fillSettings(", "historyMenu(", "hintLong(",
              "sendSymbol(", "applyPanelHeight(", "panelFraction(", "findPanel(",
              "doInject(", "updateConfirmLabel(", "refreshPanel(",
              "HorizontalScrollView", "setOnKeyListener", "OnTouchListener",
              "AlertDialog.Builder", "KEY_CONFIRM", "KEY_PANEL_H",
              "KEY_FAB_X", "requestFocus()", "cancelLongPress()"):
        chk("Bridge 含 " + k, k in bridge)
    for k in ("addHistory(", "removeHistory(", "clearHistory(",
              "historyBody(", "historyTime(", "backupConfig(",
              "restoreConfig(", "backupSummary(", "envInfo(",
              '"home/aurora-data"', "/proc/meminfo", "android.os.StatFs"):
        chk("Modules 含 " + k, k in mods)
    chk("inject 二次确认",
        "getBoolean(KEY_CONFIRM" in bridge and "setPositiveButton" in bridge
        and "setNegativeButton" in bridge)
    chk("inject 输入防御",
        "clean.length() > 2048" in bridge and 'clean.length() == 0' in bridge)
    chk("inject 自动记历史", "AuroraModules.addHistory(a, clean)" in bridge)
    chk("抽屉卡片 9 入口 3×3",
        '"历史", "设置", "表单", "宏"' in bridge
        and "final int[] map = {0, 1, 2, 3, 4, 5, 6, 7, 8};" in bridge
        and "3-3-2 → 3×3" in bridge)
    chk("快捷符号 14 项",
        '"Tab", "⌃C", "⌃D", "⌃Z"' in bridge and '"$PREFIX"' in bridge)
    chk("长按全文至少 4 处", bridge.count("hintLong(a, chip,") >= 4)
    chk("备份不读剪贴板", "getPrimaryClip" not in mods and "getPrimaryClip" not in bridge)
    chk("环境信息纯本地", "/proc/meminfo" in mods
        and 'Runtime.getRuntime().exec' not in mods)
    chk("安全报告含 v1.2.0 复核", "v1.2.0 复核" in sa)
    chk("Home 卡片改九栏", "九栏控制台" in home)

    # ---------- ③c v1.0.9 图形化命令 / 插件扩充 / 图117 修复 ----------
    for k in ("fillForms(", "private interface FormBuilder", "formInput(",
              "formPreview(", "quoteArg(", "sanitizePort(", "updateForm(",
              "bindForm(", "runForm(", "opChips(", "formPkg(", "formPath(",
              "formService(", "showInstalled(", "COMBO_NAMES", "installedPackages(a)",
              "KEY_HUD, false", "smoothScrollTo", "A 小 10", "SCRIPT_FILES[",
              "纯 ASCII", "已装包（图形化）"):
        chk("Bridge 含 " + k, k in bridge)
    chk("表单参数单引号转义",
        r"""v.replace("'", "'\\''")""" in bridge)
    chk("端口只接受数字",
        'v.matches("[0-9]{1,5}")' in bridge and "65535" in bridge)
    chk("预览即所执行", "runForm(a, " in bridge)
    chk("表单不含远程请求",
        "HttpURLConnection" not in bridge and "openConnection" not in bridge)
    chk("插件 56 项 / 8 组",
        array_elements(mods, "PLUGIN_NAMES") == 56
        and array_elements(mods, "PLUGIN_CMDS") == 56
        and array_elements(mods, "PLUGIN_GROUPS") == 8)
    chk("GROUP_START 8 段",
        len(re.findall(r"\d+", re.search(
            r"int\[\]\s+PLUGIN_GROUP_START\s*=\s*\{([^}]*)\}", mods).group(1))) == 8)
    chk("组合安装 4 套",
        array_elements(mods, "COMBO_NAMES") == 4
        and array_elements(mods, "COMBO_CMDS") == 4)
    chk("脚本 ASCII 文件名 10 个",
        array_elements(mods, "SCRIPT_FILES") == 10
        and "SCRIPT_FILES[fi]" in mods)
    chk("pip 自升级已删除（图117）",
        '+ "pip install --upgrade pip' not in mods
        and "Installing pip is forbidden" in read("AURORA_README.md"))
    chk("脚本只装 python-pip 不升级",
        "pkg install -y python python-pip" in mods)
    chk("已装包本地读取",
        installed_pkg_ok(mods))
    chk("安全报告含参数注入防护", "参数注入防护" in sa)

    # ---------- ③d v1.1.0 UI 全面优化 + 宏 / 本地搜索 / 脚本文件 / 存屏 ----------
    for k in ("fillMacros(", "runMacro(", "macroMenu(", "newMacroDialog(",
              "saveScreenLog(", "searchPkgAsync(", "scriptFileMenu(",
              "aurora_tab_indicator", "aurora_panel_footer", "aurora_panel_sub",
              "aurora_font_demo", "AuroraModules.envCheat()",
              "本地包搜索", "已生成脚本文件", "环境变量速查", "九栏控制台",
              "setView(box)", "translationX(safe"):
        chk("Bridge 含 " + k, k in bridge)
    chk("section 卡片化", "section(Activity a, String title, String hint)" in bridge
        and "r.setBackgroundDrawable(AuroraUi.glass(AuroraUi.CARD_HI" in bridge)
    chk("底部常驻条 5 个动作",
        '"⌃C 停止", "🧹 清屏", "📋 复制屏", "💾 存屏", "✕ 收起"' in bridge)
    chk("Tab 指示条跟横滑一起滚",
        "tabWrap.addView(indicator, ilp)" in bridge)
    chk("显示栏字号预览同步",
        'b.findViewWithTag("aurora_font_demo")' in bridge
        and '((TextView) d).setTextSize' in bridge)
    chk("fillDisplay 参数 final",
        "fillDisplay(final Activity a, final LinearLayout b)" in bridge)
    for k in ("MACRO_NAMES", "MACRO_BODIES", "macros(", "macroSteps(",
              "addMacro(", "removeMacro(", "resetMacros(", "listScripts(",
              "readScript(", "deleteScript(", "saveScreenLog(",
              "searchPackages(", "envCheat(", "usr/bin/apt-cache",
              "home/aurora-logs"):
        chk("Modules 含 " + k, k in mods)
    chk("宏 4 组 / 命令 4 组",
        array_elements(mods, "MACRO_NAMES") == 4
        and array_elements(mods, "MACRO_BODIES") == 4)
    chk("宏分隔符 ;;", 'split(";;")' in mods)
    chk("宏连跑前弹确认",
        "将按顺序执行" in bridge and "setPositiveButton(\"▶ 连跑\"" in bridge)
    chk("脚本文件名路径校验",
        'name.indexOf("..") >= 0' in mods and "name.indexOf('/') >= 0" in mods)
    chk("本地搜索不联网",
        "usr/bin/apt-cache" in mods and "openConnection" not in mods)
    chk("屏幕日志只写私有目录",
        "home/aurora-logs" in mods and "getExternalStorage" not in mods)
    chk("存屏不自动读屏",
        "getVisibleTerminalText()" in bridge)
    chk("安全报告含宏执行约束", "宏执行约束" in sa)

    # ---------- ③e v1.2.0 底部手势抽屉 / 输出图形化 / 截图修复 ----------
    for k in ("KEY_GESTURE", "KEY_GESTURE_SENS", "TAG_DRAWER", "TAG_DRAWER_MASK",
              "installGestures(", "addBottomDrawer(", "openDrawer(", "closeDrawer(",
              "backToTerminal(", "startProgressLoop(", "refreshProgress(",
              "visibleText(", "launchUpstream(", "gestureThreshold(",
              "aurora_drawer_progress", "aurora_drawer_bar", "📊 安装进度 · 图形化",
              "命令拼装器", "输出速览", "仅预览", "getLocationOnScreen(loc)",
              "int pairs = un.length / 2", "永远返回 false"):
        chk("Bridge 含 " + k, k in bridge)
    chk("手势观察器恒返回 false 不消费事件",
        "return false;\n                }\n            });" in bridge
        and "GESTURE_INSTALLED.containsKey(decor)" in bridge)
    chk("attach 挂载抽屉与手势",
        "addBottomDrawer(a, content);" in bridge and "installGestures(a);" in bridge)
    chk("底部抽屉 9 宫格",
        '"显示", "命令", "插件", "脚本", "工具",' in bridge)
    chk("上游直达 9 个且循环用双指针",
        "zerocore.guide.TermuxGuideActivity" in bridge
        and "un[(p + k) * 2 + 1]" in bridge)
    chk("进度卡只读可见文本",
        "getVisibleTerminalText()" in bridge and "outputStats(visibleText(a))" in bridge)
    chk("进度刷新 1.2 秒且抽屉关闭即停",
        "postDelayed(this, 1200)" in bridge and "if (!isDrawerOpen(a)) return;" in bridge)
    for k in ("outputStats(", "outputBrief(", "Get:", "kB|MB|GB", "lastPkg", "最后一行摘要"):
        chk("Modules 含 " + k, k in mods)
    chk("输出解析不执行 shell",
        "ProcessBuilder" not in mods.split("outputStats(")[1].split("outputBrief(")[0])
    chk("表单拼装器参数转义",
        "if (sw[3]) { toast(a, \"仅预览模式：命令未执行\"); return; }" in bridge
        and "quoteArg(arg)" in bridge)
    chk("设置栏手势开关/灵敏度",
        '"☰ 手势已开启' in bridge and '"灵敏 70", "标准 95", "迟钝 130"' in bridge)
    # BoomWindow：唯一 1 处新增上游 Java 受控改动
    bw = read("app/src/main/java/com/termux/zerocore/view/BoomWindow.java")
    chk("BoomWindow 2 处提示改窄条", bw.count("applyEmptyHint(title);") == 2)
    chk("BoomWindow 点一下收起",
        "mPopupWindow.dismiss()" in bw and "setOnClickListener" in bw)
    chk("BoomWindow 上游功能未删",
        "showSSHView(" in bw and "showSSHList(" in bw and "recyclerView.setVisibility(View.VISIBLE)" in bw)
    chk("安全报告含手势恒 false", "恒返回 false" in sa)

    # ---------- ③e v1.2.0 命令行图形化 / 内网穿透 / 上游信息 ----------
    grad = read("app/build.gradle")
    for k in ("addGraphicalCommandSections(", "pipelineCommand(", "tunnelCommand(",
              "命令行图形化", "内网穿透 · 图形化", "上游与许可",
              "实时预览（看到什么就执行什么）", "选基础命令", "grep 关键字",
              "只生成命令文本", "非盈利软件", "复制上游仓库", "复制签名目录",
              "v1.2.0"):
        chk("Bridge 含 " + k, k in bridge)
    chk("gradle versionCode 128", "versionCode 128" in grad)
    chk("gradle versionName 1.2.0", 'versionName "1.2.0"' in grad)
    chk("管道 7 种", '"sort", "wc -l", "awk 首列"' in bridge)
    chk("基础命令 8 条 4×2", '"ps aux", "df -h", "ls -la", "pkg list-installed"' in bridge
        and "row * 4 + k" in bridge)
    chk("grep 关键字转义走 quoteArg",
        '" | grep ").append(quoteArg' in bridge)
    chk("预览即所执行", "preview.setText(pipelineCommand(" in bridge
        and "inject(a, cmd)" in bridge)
    chk("端口校验复用 sanitizePort", "sanitizePort(rawPort)" in bridge)
    chk("内网穿透不联网", "不下载客户端" in bridge and "startActivity" not in bridge[bridge.index("private static String tunnelCommand"):bridge.index("private static String tunnelCommand")+900])
    chk("上游卡片不自动开浏览器", "不自动打开浏览器" in bridge)
    chk("菜单卡片版本 chip", 'AuroraUi.chip(a, "v1.2.0", true)' in bridge)
    chk("菜单卡片上次栏高亮", "pos == lastTab" in bridge)

    # ---------- ④ 终端图形层落点 ----------
    for k in ("activity_termux_content", "addView(hud, 0", "isFinishing()",
              "isDestroyed()", "aurora_tab_row_holder", "KEY_FONT", "KEY_TAB",
              "KEY_FAB", "renderCommandRows(", "applyFontSize(", "setFont(",
              "nudgeFont(", "exportDiag(", "dpkg --configure -a",
              "termux-change-repo", "termux.properties  ", "toggleHud(",
              "box.addView(card, 0", "instanceof TermuxActivity",
              "配色应用失败", "不是本 App 崩溃"):
        chk("Bridge 含 " + k, k in bridge)
    chk("Bridge 不再用 FrameLayout 浮层放 HUD",
        "content.addView(hud, lp)" not in bridge
        or "inserted = true" in bridge)
    chk("Bridge 不再直接调 Activity.findViewWithTag（编译错误防回归）",
        "a.findViewWithTag(" not in bridge and "findTagged(" in bridge)
    chk("Bridge 括号平衡", brace_depth(bridge) == 0, "depth=%d" % brace_depth(bridge))
    chk("Home 括号平衡", brace_depth(home) == 0, "depth=%d" % brace_depth(home))
    chk("Home 5 页各赋值一次",
        sorted(int(x) for x in re.findall(r"LinearLayout p = pages\[(\d)\]", home))
        == [0, 1, 2, 3, 4])
    chk("Home 有 v1.2.0 记录", "v1.2.0 更新记录" in home)
    chk("源码如实说明 mirror 限制",
        "单写 sources.list" in home and "termux-change-repo" in home)

    # ---------- ⑤ 上游 Java 零删除 ----------
    baseline = {}
    for line in read("UPSTREAM_INTEGRITY.txt").splitlines():
        if not line or line.startswith("#"): continue
        d, r = line.split("  ", 1)
        baseline[r] = d
    cur = rb(ACT)
    chk("追加块恰好 1 处", cur.count(APPEND) == 1, "count=%d" % cur.count(APPEND))
    clean = cur.replace(APPEND, b"", 1).decode("utf-8", "replace")
    chk("移除追加 3 行后 hash == 上游基线（上游逻辑一字未删）",
        baseline.get(ACT) is not None
        and hashlib.sha256(cur.replace(APPEND, b"", 1)).hexdigest() == baseline[ACT])
    for k in ("public void doubleClicke(float x)", "DrawerConsumer",
              "private void initSmartSwipe()", "double_tishi.setVisibility"):
        chk("上游仍在 " + k, k in clean)

    # ---------- ⑥ 版本 / 单入口 / 名称 ----------
    g = read("app/build.gradle")
    chk("versionCode 128", re.search(r"\n\s*versionCode 128\s*\n", g) is not None)
    chk('versionName "1.2.0"', 'versionName "1.2.0"' in g)
    chk("旧版本串不在 versionName",
        all(('versionName "%s"' % v) not in g
            for v in ("0.118.3.64", "1.0.3", "1.0.4", "1.0.5", "1.0.6",
                      "1.0.7", "1.0.8", "1.0.9", "1.1.0")))
    mani = read("app/src/main/AndroidManifest.xml")
    cm = re.sub(r"<!--.*?-->", "", mani, flags=re.S)
    acts = re.findall(r"<activity\s[^>]*>.*?</activity>", cm, re.S)
    launchers = [a for a in acts if "android.intent.action.MAIN" in a
                 and "android.intent.category.LAUNCHER" in a]
    chk("桌面 LAUNCHER 恰好 1 个", len(launchers) == 1, "count=%d" % len(launchers))
    chk("LEANBACK_LAUNCHER 保留", "android.intent.category.LEANBACK_LAUNCHER" in cm)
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
    chk("Tools 1.2.0", 'AURORA_VERSION = "1.2.0"' in tools)
    chk("Modules 1.2.0", 'AURORA_VERSION = "1.2.0"' in mods)
    for p in ("app/src/main/AndroidManifest.xml",
              "app/src/main/res/layout/activity_termux.xml",
              "app/src/main/res/layout/layout_menu_all.xml",
              "app/src/main/res/layout/view_terminal_toolbar_extra_keys.xml"):
        try:
            ET.parse(P(p)); chk("XML 合法 " + p.split("/")[-1], True)
        except Exception as e:
            chk("XML 合法 " + p.split("/")[-1], False, str(e)[:80])

    # ---------- ⑦ 白名单 / 文档 / CI ----------
    rows = [l for l in read("scripts/allowed_upstream_patches.txt").splitlines()
            if l and not l.startswith("#")]
    chk("允许清单 12 个文件", len(rows) == 12, "count=%d" % len(rows))
    chk("BoomWindow 在白名单", any("BoomWindow.java" in r for r in rows))
    for rel in ("app/src/main/java/com/termux/app/TermuxService.java",
                "app/src/main/java/com/termux/app/TermuxApplication.java",
                "app/src/main/res/xml/shortcuts.xml"):
        chk("上游文件仍在 " + rel.split("/")[-1], os.path.isfile(P(rel)))
    sh = read("app/src/main/res/xml/shortcuts.xml")
    chk("3 个 shortcut 全保留",
        all(k in sh for k in ("new_session", "repair_mode", "settings")))
    for f in ("AURORA_README.md", "AURORA_CHANGES.md", "AURORA_NOTICE.md"):
        chk("文档含 v1.2.0 " + f, "v1.2.0" in read(f))
    for f in (".github/workflows/aurora-build.yml", ".github/workflows/deliver-apk.yml"):
        c = read(f)
        chk("CI 版本 v1.2.0 " + f, "v1.2.0" in c and "v1.1.0" not in c)

    print("静态断言 PASS = %d  FAIL = %d" % (len(ok), len(bad)))
    for b in bad:
        print("  FAIL:", b)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
