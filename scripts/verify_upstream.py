#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""核验「上游功能没被删、改动全部落在受控白名单」。

UPSTREAM_INTEGRITY.txt 记录上游 2066 个文件的原始 SHA-256。
v1.0.3 起按需求允许改上游，但只改元数据与一个提示 View 的视觉：
scripts/allowed_upstream_patches.txt 逐条记录「原始 hash → 允许后 hash」。

本脚本判定规则（对每个上游文件）：
  1. sha == 原始 hash                  -> 逐字未改 ✅
  2. sha == 该文件的「允许后 hash」    -> 受控改动 ✅（且原始 hash 必须也对得上）
  3. 其它                              -> FAIL ❌
另外扫描全仓，除白名单前缀外不允许出现任何新增文件。

用法：python3 scripts/verify_upstream.py
"""
import hashlib
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
IDX = "UPSTREAM_INTEGRITY.txt"
PATCHES = "scripts/allowed_upstream_patches.txt"
ALLOW_ADDED = (
    "app/src/main/java/com/termux/aurora/",
    "app/src/main/res/values/aurora_theme.xml",
    "app/src/main/res/drawable/aurora_icon",
    "app/src/main/res/drawable/zt_hint_bg.xml",
    "scripts/",
    "AURORA_",
    "SECURITY_AUDIT.md",
    "UPSTREAM_INTEGRITY.txt",
    ".github/workflows/aurora-build.yml",
    ".github/workflows/deliver-apk.yml",
    "app/src/main/res/mipmap",
)


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    idx = os.path.join(ROOT, IDX)
    if not os.path.isfile(idx):
        sys.exit("缺少 " + IDX)
    expected = {}
    for line in open(idx, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line or line.startswith("#"):
            continue
        digest, rel = line.split("  ", 1)
        expected[rel] = digest

    # 允许清单：orig  allowed_after  rel  desc
    allowed = {}
    pf = os.path.join(ROOT, PATCHES)
    if os.path.isfile(pf):
        for line in open(pf, encoding="utf-8"):
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            parts = line.split("  ", 3)
            if len(parts) < 3:
                continue
            orig, after, rel = parts[0], parts[1], parts[2]
            desc = parts[3] if len(parts) > 3 else ""
            if rel in expected and expected[rel] != orig:
                sys.exit("允许清单的原始 hash 与基线不符：" + rel)
            allowed[rel] = (orig, after, desc)

    unchanged, controlled, changed = 0, [], []
    for rel, digest in expected.items():
        p = os.path.join(ROOT, rel)
        if not os.path.isfile(p):
            changed.append("缺失 " + rel)
            continue
        cur = sha(p)
        if cur == digest:
            unchanged += 1
        elif rel in allowed and cur == allowed[rel][1]:
            controlled.append(rel)
        else:
            changed.append("非受控改动 " + rel
                           + ("（清单里有但 hash 不符）" if rel in allowed else ""))

    added = []
    for dp, dn, fn in os.walk(ROOT):
        parts = dp.split(os.sep)
        if ".git" in parts or "build" in parts:
            continue
        for f in fn:
            rel = os.path.relpath(os.path.join(dp, f), ROOT).replace(os.sep, "/")
            if rel not in expected and not rel.startswith(ALLOW_ADDED):
                added.append(rel)

    print("上游文件数        =", len(expected))
    print("逐字未改          =", unchanged)
    print("受控改动(白名单)  =", len(controlled))
    for rel in controlled:
        print("   ·", rel, "|", allowed[rel][2])
    print("新增文件(白名单)  =", sum(
        1 for dp, dn, fn in os.walk(ROOT)
        for f in fn
        if os.path.relpath(os.path.join(dp, f), ROOT).replace(os.sep, "/") not in expected
        and os.path.relpath(os.path.join(dp, f), ROOT).replace(os.sep, "/")
        .startswith(ALLOW_ADDED)
    ))
    print("意外新增          =", len(added), added[:10])
    print("被改/缺失         =", len(changed), changed[:10])
    if changed or added:
        sys.exit("完整性校验失败")
    print("OK：%d 个上游文件逐字未改，%d 个受控改动全部在白名单内，功能入口零删除"
          % (unchanged, len(controlled)))


if __name__ == "__main__":
    main()
