#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CI 构建时临时修补上游资源字符串（**不写入仓库**）。

背景：上游 main 分支（含 app/libs 下 aar）大量 <string> 用了双反斜杠转义，
AGP 8.13.2 的 aapt2 报 "Invalid unicode escape sequence in string"；
另有部分字符串内嵌 <a href="..."> 等 HTML，旧修补会把属性引号删掉，
导致 "Open quote is expected for attribute href"。上游自带 CI.yml 同样全挂。

本派生承诺「上游源码逐字未改」，因此仓库内文件保持原样；
只在 GitHub Actions runner 的工作副本上做一次规范化，编译完即丢弃。

规范化规则（保真）：
  A. 含内嵌 XML/HTML 标签的字符串 -> 统一包 <![CDATA[ ... ]]>
     并把 \\n / \\t 还原成真实空白、\\' / \\" 还原成裸引号。
     CDATA 内标签不参与 XML 解析，href="..." 原样保留，Android 侧仍可
     交给 Html.fromHtml 渲染。
  B. 普通字符串 -> 合法 \\uXXXX 还原成字符；\\n/\\t/\\r 归一为空格；
     删除其余反斜杠；剥掉 Android quoted-string 外层引号；
     裸 ' / " 按官方规则转义成 \\' / \\"；@ / ? 开头补转义。
  C. 已是 CDATA 的字符串原样保留，绝不二次处理。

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
INNER_TAG_RE = re.compile(r"<[a-zA-Z/!?]")
VALID_ESC_RE = re.compile(r"\\(?:u[0-9a-fA-F]{4}|[ntr\\'\"@?])")


def clean_slashes(s: str) -> str:
    s = GOOD_U_RE.sub(lambda m: chr(int(m.group(1)[1:], 16)), s)
    s = NEWLINE_ESC_RE.sub(" ", s)
    s = BAD_U_RE.sub("u", s)
    return ANY_BACKSLASH_RE.sub("", s)


def normalize_html(inner: str) -> str:
    """含内嵌标签 -> CDATA 包裹。返回完整的新 inner。"""
    if "<![CDATA[" in inner:
        return inner                      # 已经是 CDATA，别动
    body = clean_slashes(inner)
    # CDATA 结束符在正文里极罕见，保险拆分
    body = body.replace("]]>", "]]]]><![CDATA[>")
    return "<![CDATA[" + body + "]]>"


def normalize(inner: str) -> str:
    s = clean_slashes(inner)
    if len(s) >= 2 and s.startswith('"') and s.endswith('"'):
        s = s[1:-1]                      # Android quoted-string 外层引号不显示
    s = s.replace("'", "\\'").replace('"', '\\"')
    if s[:1] in ("@", "?"):
        s = "\\" + s
    return s


def needs_fix(inner: str) -> bool:
    if "<![CDATA[" in inner:
        return False                      # 已 CDATA，原样保留
    if INNER_TAG_RE.search(inner):
        return True                       # 需要转 CDATA
    return ("\\" in inner) or ("'" in inner) or ('"' in inner)


def fix_text(s: str):
    hits = [m for m in STRING_RE.finditer(s) if needs_fix(m.group(2))]
    if not hits:
        return s, 0

    def repl(mm):
        v = mm.group(2)
        if "<![CDATA[" in v:
            return mm.group(0)
        if INNER_TAG_RE.search(v):
            return mm.group(1) + normalize_html(v) + mm.group(3)
        return mm.group(1) + normalize(v) + mm.group(3)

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
        if ".git" in parts or not any(p.startswith("values") for p in parts):
            continue
        for f in fn:
            if f.endswith(".xml"):
                total += fix_xml_file(os.path.join(dp, f), "res")
    cache = os.path.join(os.path.expanduser("~"), ".gradle", "caches")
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
                v = m.group(2)
                if "<![CDATA[" in v or INNER_TAG_RE.search(v):
                    continue
                clean = VALID_ESC_RE.sub("", v)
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
    print("OK：资源字符串已全部规范化（含 HTML 的已 CDATA）")


if __name__ == "__main__":
    main()
