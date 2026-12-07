#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""CI 构建时临时修补上游资源转义（**不写入仓库**）。

背景：上游 main 分支 app/src/main/res/values-pt-rBR/strings.xml 的
`item_containers_dialog_msg` 含 `\\"Precisa\\"` 这类转义，AGP 8.13 自带的 aapt2
会报 "Invalid unicode escape sequence in string"，导致 :app:mergeDebugResources 失败。
上游自带的 .github/workflows/CI.yml 在同一工具链下也同样失败，不是本派生引入的。

本派生承诺「上游源码逐字未改」，因此**仓库内的文件保持原样**；
只在 GitHub Actions 的 runner 工作副本上做一次规范化，编译完即丢弃。
脚本本身是新增文件，属于增量层的一部分，可复现、可审查。

用法：python3 scripts/fix_build_resources.py
"""
from __future__ import annotations

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")

STRING_RE = re.compile(
    r'(<string\s+name="[^"]+"[^>]*>)(.*?)(</string>)', re.DOTALL)


def normalize(inner: str) -> str:
    # aapt2 对 \" / \' 的处理在部分语言资源里会触发非法转义；
    # 换成普通单引号即可，语义不变，且不需要转义。
    out = inner.replace('\\"', "'").replace("\\'", "'")
    # 保险：去掉任何残留的 \u 非法序列（保留合法的 \uXXXX）
    out = re.sub(r"\\u(?![0-9a-fA-F]{4})", "u", out)
    return out


def main() -> None:
    changed = []
    for dp, dn, fn in os.walk(RES):
        for f in fn:
            if f != "strings.xml":
                continue
            p = os.path.join(dp, f)
            try:
                s = open(p, encoding="utf-8").read()
            except UnicodeDecodeError:
                continue
            hits = [m for m in STRING_RE.finditer(s)
                    if '\\"' in m.group(2) or "\\'" in m.group(2)
                    or re.search(r"\\u(?![0-9a-fA-F]{4})", m.group(2))]
            if not hits:
                continue
            new = STRING_RE.sub(
                lambda m: m.group(1) + normalize(m.group(2)) + m.group(3), s)
            open(p, "w", encoding="utf-8").write(new)
            changed.append((os.path.relpath(p, ROOT), len(hits)))

    for rel, n in changed:
        print("构建时修补（仅 runner 副本）:", rel, "字符串数 =", n)
    print("共修补文件 =", len(changed))
    if not changed:
        print("注意：没有找到需要修补的字符串，请复查上游资源")
        sys.exit(0)


if __name__ == "__main__":
    main()
