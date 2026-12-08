#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CI 构建时临时修补上游资源转义（**不写入仓库**）。

背景：上游 main 分支大量 <string> 用了 \\\\' / \\\\" / \\\\n 这类多反斜杠转义，
AGP 8.13.2 自带的 aapt2 一律报 "Invalid unicode escape sequence in string"，
:app:mergeDebugResources 直接失败；app/libs 下 avnc.aar / xh_lib.aar 内的
values-xx 资源也有同样问题。上游自带的 CI.yml 在同一工具链下同样全挂，
不是本派生引入的。

本派生承诺「上游源码逐字未改」，因此仓库内文件保持原样；
只在 GitHub Actions runner 的工作副本上做一次规范化，编译完即丢弃。

规范化策略（最保守：宁可丢换行，也要让 aapt2 没有任何转义可抱怨）：
  * 合法 \\uXXXX 用占位符保护后还原
  * \\n / \\t / \\r（含多反斜杠形式）统一换成空格
  * 其余所有反斜杠一律删除（引号前的转义、孤立反斜杠）
  * 修补范围：所有模块 res/values*/*.xml、本地所有 .aar 内 res/values*/*.xml、
    以及 Gradle 缓存里已存在的 transformed/jetified-* 资源副本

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
PH = "\uE000"

STRING_RE = re.compile(
    r'(<string\s+name="[^"]+"[^>]*>)(.*?)(</string>)', re.DOTALL)
GOOD_U_RE = re.compile(r"\\(u[0-9a-fA-F]{4})")
NEWLINE_ESC_RE = re.compile(r"\\+[ntr]")
BAD_U_RE = re.compile(r"\\u(?![0-9a-fA-F]{4})")
ANY_BACKSLASH_RE = re.compile(r"\\+")


def normalize(inner: str) -> str:
    s = GOOD_U_RE.sub(lambda m: PH + m.group(1), inner)   # 合法 \uXXXX
    s = NEWLINE_ESC_RE.sub(" ", s)                        # \n \t \r -> 空格
    s = BAD_U_RE.sub("u", s)                              # 非法 \u -> u
    s = ANY_BACKSLASH_RE.sub("", s)                       # 其余反斜杠全删
    return s.replace(PH, "\\")                            # 还原合法 unicode


def fix_text(s: str):
    hits = [m for m in STRING_RE.finditer(s) if "\\" in m.group(2)]
    if not hits:
        return s, 0
    return STRING_RE.sub(
        lambda m: m.group(1) + normalize(m.group(2)) + m.group(3), s), len(hits)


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
    # Gradle 缓存里可能已有 jetified 副本（跨 workflow 的 cache 复用）
    home = os.path.expanduser("~")
    cache = os.path.join(home, ".gradle", "caches")
    if os.path.isdir(cache):
        for dp, dn, fn in os.walk(cache):
            if "transformed" not in dp.split(os.sep):
                continue
            if not any(p.startswith("values") for p in dp.split(os.sep)):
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
    """修补后自检：任何 <string> 里都不该再有反斜杠。"""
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
                # 合法 \uXXXX / \n / \t / \r / \\ / \' / \" 不算残留
                clean = re.sub(r"\\(?:u[0-9a-fA-F]{4}|[ntr\\'\"])", "", m.group(2))
                if "\\" in clean:
                    bad += 1
                    if bad <= 5:
                        print("  残留非法反斜杠:", os.path.relpath(p, ROOT),
                              m.group(0)[:120])
    return bad


def main() -> None:
    print("== 构建时资源转义规范化（仓库源码不改）==")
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
    print("修补后残留反斜杠字符串 =", bad)
    # 打印一个标志性字符串，方便在 CI 日志里确认修补真的生效
    key = os.path.join(ROOT, "app", "src", "main", "res", "values", "strings.xml")
    if os.path.isfile(key):
        m = re.search(r'<string name="adb_title_msg"[^>]*>(.*?)</string>',
                      open(key, encoding="utf-8").read(), re.S)
        print("自检样本 adb_title_msg =", m.group(1)[:120] if m else "未找到")
    if bad:
        sys.exit("修补未彻底，终止编译以免浪费时间")
    print("OK：所有资源字符串已无反斜杠")


if __name__ == "__main__":
    main()
