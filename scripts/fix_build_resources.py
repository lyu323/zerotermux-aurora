#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CI 构建时临时修补上游资源转义（**不写入仓库**）。

背景：上游 main 分支大量 <string> 用了 \\\\' / \\\\" 这类双反斜杠转义，
AGP 8.13 自带的 aapt2 报 "Invalid unicode escape sequence in string"，
:app:mergeDebugResources 直接失败；连 app/libs/avnc.aar 内的 values.xml 也有。
上游自带的 .github/workflows/CI.yml 在同一工具链下同样全挂，不是本派生引入的。

本派生承诺「上游源码逐字未改」，因此仓库内文件保持原样；
只在 GitHub Actions runner 的工作副本上做一次规范化，编译完即丢弃：
  1. 所有模块 res/values*/*.xml 里的 <string> 内容
  2. 本地 aar（app/libs/*.aar 等）内 res/values*/values.xml 里的 <string> 内容

规范化：合法的 \\n / \\t / \\r / \\uXXXX 用私有区占位符保护；
其余反斜杠（引号前、孤立、非法 \\u）一律删除；最后还原占位符。
不改变 %1$s、&ENTITY; 等语义。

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
PH = "\uE000"          # 私有区占位符，避免与正文冲突

STRING_RE = re.compile(
    r'(<string\s+name="[^"]+"[^>]*>)(.*?)(</string>)', re.DOTALL)
GOOD_U_RE = re.compile(r"\\(u[0-9a-fA-F]{4})")
VALID_ESC_RE = re.compile(r"\\+([ntr])")
BAD_U_RE = re.compile(r"\\u(?![0-9a-fA-F]{4})")
ANY_BACKSLASH_RE = re.compile(r"\\+")


def normalize(inner: str) -> str:
    s = GOOD_U_RE.sub(lambda m: PH + m.group(1), inner)      # 合法 \uXXXX
    s = VALID_ESC_RE.sub(lambda m: PH + m.group(1), s)       # 合法 \n \t \r
    s = BAD_U_RE.sub("u", s)                                # 非法 \u -> u
    s = ANY_BACKSLASH_RE.sub("", s)                          # 其余反斜杠删掉
    return s.replace(PH, "\\")                               # 还原合法转义


def fix_text(s: str):
    hits = [m for m in STRING_RE.finditer(s) if "\\" in m.group(2)]
    if not hits:
        return s, 0
    return STRING_RE.sub(
        lambda m: m.group(1) + normalize(m.group(2)) + m.group(3), s), len(hits)


def fix_tree() -> int:
    total = 0
    for dp, dn, fn in os.walk(ROOT):
        parts = dp.split(os.sep)
        if ".git" in parts or "build" in parts:
            continue
        if not any(p.startswith("values") for p in parts):
            continue
        for f in fn:
            if not f.endswith(".xml"):
                continue
            p = os.path.join(dp, f)
            try:
                s = open(p, encoding="utf-8").read()
            except (UnicodeDecodeError, OSError):
                continue
            new, n = fix_text(s)
            if n:
                open(p, "w", encoding="utf-8").write(new)
                print("  res :", os.path.relpath(p, ROOT), "字符串 =", n)
                total += n
    return total


def fix_aar(path: str) -> int:
    """就地重写 aar 内的 values.xml（仅 runner 副本）。"""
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
        print("  aar :", os.path.relpath(path, ROOT), "字符串 =", changed)
    return changed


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
    print("res 修补 =", n1, " aar 修补 =", n2, " 合计 =", n1 + n2)
    if n1 + n2 == 0:
        print("注意：没有找到需要修补的字符串，请复查上游资源")
    sys.exit(0)


if __name__ == "__main__":
    main()
