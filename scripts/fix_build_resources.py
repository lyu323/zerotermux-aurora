#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CI 构建时临时修补上游资源字符串（**不写入仓库**）。

背景：上游 main 分支（含 app/libs 下 aar）大量 <string> 用了双反斜杠转义，
AGP 8.13.2 的 aapt2 报 "Invalid unicode escape sequence in string"。
根因是 Android 资源字符串里的裸 `'` / `"` 必须转义，双反斜杠导致 aapt2
解析出裸引号或残缺转义；上游自带的 CI.yml 在同一工具链下同样全挂。

本派生承诺「上游源码逐字未改」，因此仓库内文件保持原样；
只在 GitHub Actions runner 的工作副本上做一次规范化，编译完即丢弃。

规范化（保真，不丢文案字符）：
  1. 合法 \\uXXXX 还原成真实字符；\\n / \\t / \\r 归一为空格
  2. 删除其余所有反斜杠
  3. 若字符串整体被 "..." 包裹（Android quoted-string 语法），剥掉外层引号
     —— 这层引号本来就不会显示，剥离后内容完全一致
  4. 剩余所有 ASCII 单/双引号按官方规则转义成 \\' / \\"
  5. 以 @ / ? 开头的字符串补 \\@ / \\? 转义

修补范围：所有模块 res/values*/*.xml、本地所有 .aar 内 res/values*/*.xml、
Gradle 缓存里已存在的 transformed/jetified-* 资源副本。

用法：python3 scripts/fix_build_resources.py
"""
from __future__ import annotations

import io
import os
import re
import shutil
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

STRING_RE = re.compile(
    r'(<string\s+name="[^"]+"[^>]*>)(.*?)(</string>)', re.DOTALL)
GOOD_U_RE = re.compile(r"\\(u[0-9a-fA-F]{4})")
NEWLINE_ESC_RE = re.compile(r"\\+[ntr]")
BAD_U_RE = re.compile(r"\\u(?![0-9a-fA-F]{4})")
ANY_BACKSLASH_RE = re.compile(r"\\+")
# aapt2 认可的合法转义
VALID_ESC_RE = re.compile(r"\\(?:u[0-9a-fA-F]{4}|[ntr\\'\"@?])")


def normalize(inner: str) -> str:
    s = GOOD_U_RE.sub(lambda m: chr(int(m.group(1)[1:], 16)), inner)
    s = NEWLINE_ESC_RE.sub(" ", s)
    s = BAD_U_RE.sub("u", s)
    s = ANY_BACKSLASH_RE.sub("", s)
    # 剥掉 Android quoted-string 的外层双引号（原本就不显示）
    if len(s) >= 2 and s.startswith('"') and s.endswith('"'):
        s = s[1:-1]
    # 按官方规则转义裸引号
    s = s.replace("\\", "")          # 保险：此时不应再有反斜杠
    s = s.replace("'", "\\'").replace('"', '\\"')
    if s[:1] in ("@", "?"):
        s = "\\" + s
    return s


INNER_TAG_RE = re.compile(r"<[a-zA-Z/!?]")


def needs_fix(inner: str) -> bool:
    # CDATA / 内嵌 XML 标签（如左侧菜单示例）本来就能通过 aapt2，别碰它们，
    # 否则标签属性里的引号会被误转义，反而破坏资源。
    if "<![CDATA[" in inner or INNER_TAG_RE.search(inner):
        return False
    return ("\\" in inner) or ("'" in inner) or ('"' in inner)


def fix_text(s: str):
    hits = [m for m in STRING_RE.finditer(s) if needs_fix(m.group(2))]
    if not hits:
        return s, 0

    def repl(mm):
        v = mm.group(2)
        # 只对需要修补的字符串做规范化；CDATA / 带 XML 标签的原样保留
        return mm.group(1) + (normalize(v) if needs_fix(v) else v) + mm.group(3)

    return STRING_RE.sub(repl, s), len(hits)


def fix_xml_file(p: str, label: str) -> int:
    try:
        s = open(p, encoding="utf-8").read()
    except (UnicodeDecodeError, OSError):
        return 0
    new, n = fix_text(s)
    if n:
        open(p, "w", encoding="utf-8").write(new)
        print("  %s : %s  字符串 = %d" % (label, os.path.relpath(p, ROOT), n))
    return n


def fix_tree() -> int:
    total = 0
    for dp, dn, fn in os.walk(ROOT):
        parts = dp.split(os.sep)
        if ".git" in parts:
            continue
        if not any(p.startswith("values") for p in parts):
            continue
        for f in fn:
            if f.endswith(".xml"):
                total += fix_xml_file(os.path.join(dp, f), "res")
    home = os.path.expanduser("~")
    cache = os.path.join(home, ".gradle", "caches")
    if os.path.isdir(cache):
        for dp, dn, fn in os.walk(cache):
            parts = dp.split(os.sep)
            if "transformed" not in parts:
                continue
            if not any(p.startswith("values") for p in parts):
                continue
            for f in fn:
                if f.endswith(".xml"):
                    total += fix_xml_file(os.path.join(dp, f), "gradle-cache")
    return total


def fix_aar(path: str) -> int:
    try:
        zin = zipfile.ZipFile(path, "r")
    except (zipfile.BadZipFile, OSError):
        return 0
    targets = [i for i in zin.infolist()
               if i.filename.startswith("res/values")
               and i.filename.endswith(".xml")
               and not i.is_dir()]
    if not targets:
        zin.close()
        return 0
    buf = io.BytesIO()
    changed = 0
    with zipfile.ZipFile(buf, "w") as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            if info in targets:
                try:
                    s = data.decode("utf-8")
                except UnicodeDecodeError:
                    zout.writestr(info, data)
                    continue
                new, n = fix_text(s)
                if n:
                    data = new.encode("utf-8")
                    changed += n
            zout.writestr(info, data)
    zin.close()
    if changed:
        tmp = path + ".tmp"
        open(tmp, "wb").write(buf.getvalue())
        shutil.move(tmp, path)
        print("  aar : %s  字符串 = %d" % (os.path.relpath(path, ROOT), changed))
    return changed


def self_check() -> int:
    """修补后自检：反斜杠只允许出现在合法转义里。"""
    bad = 0
    for dp, dn, fn in os.walk(ROOT):
        parts = dp.split(os.sep)
        if ".git" in parts or not any(p.startswith("values") for p in parts):
            continue
        for f in fn:
            if not f.endswith(".xml"):
                continue
            p = os.path.join(dp, f)
            try:
                s = open(p, encoding="utf-8").read()
            except (UnicodeDecodeError, OSError):
                continue
            for m in STRING_RE.finditer(s):
                clean = VALID_ESC_RE.sub("", m.group(2))
                if "\\" in clean:
                    bad += 1
                    if bad <= 5:
                        print("  残留非法转义:", os.path.relpath(p, ROOT),
                              m.group(0)[:120])
    return bad


def main() -> None:
    print("== 构建时资源字符串规范化（仓库源码不改）==")
    n1 = fix_tree()
    n2 = 0
    for dp, dn, fn in os.walk(ROOT):
        if ".git" in dp.split(os.sep):
            continue
        for f in fn:
            if f.endswith(".aar"):
                n2 += fix_aar(os.path.join(dp, f))
    print("res+cache 修补 =", n1, " aar 修补 =", n2, " 合计 =", n1 + n2)
    bad = self_check()
    print("修补后残留非法转义字符串 =", bad)
    key = os.path.join(ROOT, "app", "src", "main", "res", "values", "strings.xml")
    if os.path.isfile(key):
        m = re.search(r'<string name="adb_title_msg"[^>]*>(.*?)</string>',
                      open(key, encoding="utf-8").read(), re.S)
        print("自检样本 adb_title_msg =", m.group(1)[:140] if m else "未找到")
    if bad:
        sys.exit("修补未彻底，终止编译以免浪费时间")
    print("OK：所有资源字符串只含 aapt2 认可的合法转义")


if __name__ == "__main__":
    main()
