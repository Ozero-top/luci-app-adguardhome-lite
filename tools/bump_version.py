#!/usr/bin/env python3
"""统一升版：改一处版本号，其余引用点全部跟着走。

用法：
  python tools/bump_version.py 1.3.13-14            # 升到 1.3.13-14
  python tools/bump_version.py 1.3.18               # 写 1.3.18，构建时发行号按 1 处理（1.3.18-1 / 1.3.18-r1）
  python tools/bump_version.py 1.3.13-14 --check    # 只检查是否还有旧版本残留
  python tools/bump_version.py 1.3.13-14 --dry-run  # 打印将要改的文件，不落盘

处理范围：
  - src/luci-app-adguardhome-lite/VERSION（唯一来源，最先写入）
  - install.sh（默认版本 3 处）
  - README.md（apk 文件名示例）
  - docs/*.md（适用版本、安装命令、构建产物清单）
  - site/index.html（官网本地源码，仅本地存在时处理）
  - website/index.html（版本徽标与安装命令，仅本地存在时处理）
  - website/worker.js：由 website/build_worker.py 从 website/index.html 重新生成
  - docs/*.html 与 dist/ 三份发布文档：由 build_docs.py 从 docs/*.md 重新生成，不在这里替换

刻意不改的行：
  - 版本记录表格行（`| 1.3.13-13 | ... |`）与更新日志标题（`## 1.3.13-13`）
    这两类是历史记录，新增版本应手工补一条，批量替换会把历史版本号一起改掉。
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "src" / "luci-app-adguardhome-lite"
VERSION_FILE = SRC / "VERSION"

# 允许替换的文本文件；docs/*.html 与 dist 发布文档走重新生成，不在此列
TARGET_FILES = [
    ROOT / "install.sh",
    ROOT / "README.md",
    ROOT / "CHANGELOG.md",
    ROOT / "site" / "index.html",
    ROOT / "website" / "index.html",
]

# 历史记录行：批量替换必须跳过
HISTORY_ROW_TMPL = r"^\s*\|\s*%s\s*\|"
CHANGELOG_HEAD_TMPL = r"^#{2,4}\s*%s\s*$"


def read_current_version() -> str:
    return VERSION_FILE.read_text(encoding="utf-8").strip()


def version_forms(version: str) -> tuple[str, str]:
    """返回 (ipk 形式, apk 形式)。

    VERSION 可直接写「主版本」如 1.3.18（发行号按 1 处理），也可写「主版本-发行号」如 1.3.13-13。
    ipk/run 用「主版本-发行号」如 1.3.18-1；apk 文件名用「主版本-r发行号」如 1.3.18-r1。
    """
    if "-" in version:
        base, release = version.rsplit("-", 1)
        if not release.isdigit():
            raise SystemExit("发行号必须是数字，例如 1.3.13-13")
    else:
        base, release = version, "1"
    return "%s-%s" % (base, release), "%s-r%s" % (base, release)


def is_history_line(line: str, version: str) -> bool:
    ipk, _ = version_forms(version)
    forms = {version, ipk}
    for form in forms:
        if re.match(HISTORY_ROW_TMPL % re.escape(form), line):
            return True
        if re.match(CHANGELOG_HEAD_TMPL % re.escape(form), line):
            return True
    return False


def replace_in_text(text: str, old: str, new: str, install_default: bool = False) -> tuple[str, int]:
    """按行替换版本号，跳过版本记录表格与更新日志标题。返回 (新文本, 替换处数)。"""
    old_ipk, old_apk = version_forms(old)
    new_ipk, new_apk = version_forms(new)
    # 包文件名里的发行号形式：1.3.13-22_all.ipk / -legacy_all.ipk / .run
    pkg_re = re.compile(re.escape(old_ipk) + r"(?=(?:_all\.ipk|-legacy_all\.ipk|\.run)\b)")
    # 展示版本（适用版本、VERSION 赋值、升版示例等）：不带发行号后缀；也不能误伤已替换的 apk / ipk 文件名
    raw_re = re.compile(re.escape(old) + r"(?!-r?\d)")
    # install.sh 的默认版本必须是 Release 标签（包版本形式，如 1.3.18-1）
    install_re = re.compile(re.escape(old) + r"(?:-\d+)?(?!-r?\d|[.\d])")
    out = []
    count = 0
    for line in text.splitlines(keepends=True):
        if is_history_line(line.rstrip("\r\n"), old):
            out.append(line)
            continue
        if install_default:
            new_line, n = install_re.subn(new_ipk, line)
            count += n
            out.append(new_line)
            continue
        new_line, n = pkg_re.subn(new_ipk, line)
        count += n
        if old_apk in new_line:
            count += new_line.count(old_apk)
            new_line = new_line.replace(old_apk, new_apk)
        new_line, n = raw_re.subn(new, new_line)
        count += n
        out.append(new_line)
    return "".join(out), count


def collect_targets() -> list[Path]:
    files = [p for p in TARGET_FILES if p.exists()]
    files += sorted((ROOT / "docs").glob("*.md"))
    return files


def run_build_docs() -> int:
    return subprocess.call([sys.executable, str(ROOT / "tools" / "build_docs.py")])


def run_build_worker() -> int:
    script = ROOT / "website" / "build_worker.py"
    if not script.exists():
        return 0
    return subprocess.call([sys.executable, str(script)])


def main() -> int:
    ap = argparse.ArgumentParser(description="统一升版脚本")
    ap.add_argument("version", help="目标版本，例如 1.3.13-14")
    ap.add_argument("--check", action="store_true", help="只检查旧版本残留，不写文件")
    ap.add_argument("--dry-run", action="store_true", help="只打印将修改的文件")
    args = ap.parse_args()

    target = args.version.strip()
    version_forms(target)  # 校验格式
    current = read_current_version()

    if current == target:
        print("[bump] VERSION 已是 %s，无需修改" % target)
        return 0

    print("[bump] %s → %s" % (current, target))
    changed = 0
    leftover: list[tuple[Path, int]] = []

    for path in collect_targets():
        text = path.read_text(encoding="utf-8")
        new_text, count = replace_in_text(
            text, current, target, install_default=(path == ROOT / "install.sh")
        )
        if count:
            changed += count
            print("  %-46s %d 处" % (path.relative_to(ROOT).as_posix(), count))
            if not (args.check or args.dry_run):
                path.write_text(new_text, encoding="utf-8", newline="")
        # check 模式下统计仍然存在的旧版本引用（历史记录行除外）
        if args.check:
            remain = sum(
                1 for ln in text.splitlines()
                if re.search(re.escape(current) + r"(?:-\d+)?(?![.\d])", ln)
                and not is_history_line(ln.strip(), current)
            )
            if remain:
                leftover.append((path, remain))

    if args.check:
        for path, remain in leftover:
            print("  [残留] %s 仍有 %d 处 %s" % (path.relative_to(ROOT).as_posix(), remain, current))
        return 1 if leftover else 0

    if args.dry_run:
        print("[bump] 共 %d 处（dry-run 未写文件）" % changed)
        return 0

    if not args.check:
        VERSION_FILE.write_text(target + "\n", encoding="utf-8", newline="\n")
        print("  %-46s 写入 %s" % (VERSION_FILE.relative_to(ROOT).as_posix(), target))

    print("[bump] 共 %d 处；重新生成 docs/*.html 与 website/worker.js" % changed)
    rc = run_build_docs()
    if rc != 0:
        print("[bump][警告] build_docs 返回 %d，请检查 docs 目录" % rc, file=sys.stderr)
    rc = run_build_worker()
    if rc != 0:
        print("[bump][警告] build_worker 返回 %d，请检查 website 目录" % rc, file=sys.stderr)
    print("[bump] 完成。记得补写版本记录与更新日志，再执行构建脚本。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
