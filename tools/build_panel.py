#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 panel/ 分片拼装成 panel.js 与 panel.css。

两者都是构建产物，唯一来源是插件根目录下的分片（分片本身不会安装到设备）：
- panel/*.js      -> htdocs/luci-static/resources/adguardhome-lite/panel.js
- panel/css/*.css -> htdocs/luci-static/resources/adguardhome-lite/panel.css

用法：
    python tools/build_panel.py            # 重新生成 panel.js 与 panel.css
    python tools/build_panel.py --check    # 只校验产物与分片是否一致
    python tools/build_panel.py --no-minify  # 生成未压缩产物（排查线上问题时用）
"""

import argparse
import os
import re
import sys

ROOT = "htdocs/luci-static/resources/adguardhome-lite"

# (分片目录, 后缀, 产物路径)
TARGETS = [
    (os.path.join("panel"), ".js", os.path.join(ROOT, "panel.js")),
    (os.path.join("panel", "css"), ".css", os.path.join(ROOT, "panel.css")),
]


def parts_dir(src_root: str, rel_parts: str) -> str:
    return os.path.join(src_root, rel_parts)


def out_path(src_root: str, rel_out: str) -> str:
    return os.path.join(src_root, rel_out)


def assemble_dir(src_root: str, rel_parts: str, suffix: str) -> str:
    folder = parts_dir(src_root, rel_parts)
    if not os.path.isdir(folder):
        raise SystemExit("缺少分片目录：%s" % folder)

    names = sorted(n for n in os.listdir(folder) if n.endswith(suffix))
    if not names:
        raise SystemExit("分片目录为空：%s" % folder)

    chunks = []
    for name in names:
        with open(os.path.join(folder, name), "r", encoding="utf-8", newline="") as f:
            chunks.append(f.read())
    return "".join(chunks)


def assemble(src_root: str) -> str:
    """panel.js 内容。"""
    return assemble_dir(src_root, "panel", ".js")


def assemble_css(src_root: str) -> str:
    """panel.css 内容。"""
    return assemble_dir(src_root, os.path.join("panel", "css"), ".css")


# ---------- 压缩 ----------
# 只做「去掉整行注释 + 去掉行首缩进 + 合并空行」这类无损处理，不重写代码：
# 分片是同一 IIFE 的片段，正则层面的删除都可能改变语义（字符串里的 //、正则字面量等）。
# 收益主要在传输体积（约 12%），可读性交给 panel/ 下的分片源码。

def _strip_js_line(line: str) -> str:
    """去掉行首缩进；整行注释直接丢弃。"""
    stripped = line.strip()
    if not stripped:
        return ""
    if stripped.startswith("//"):
        return ""
    return stripped


def minify_js(text: str) -> str:
    out = []
    for line in text.splitlines():
        line = _strip_js_line(line)
        if line:
            out.append(line)
    # 相邻行之间补换行：保留行号线索，压缩后仍能定位到大致位置
    return "\n".join(out) + "\n"


def minify_css(text: str) -> str:
    out = []
    in_comment = False
    for line in text.splitlines():
        stripped = line.strip()
        if in_comment:
            if "*/" in stripped:
                in_comment = False
                stripped = stripped.split("*/", 1)[1].strip()
            else:
                continue
        if stripped.startswith("/*"):
            if "*/" not in stripped:
                in_comment = True
                continue
            stripped = stripped.split("*/", 1)[1].strip()
        if stripped:
            out.append(stripped)
    return "\n".join(out) + "\n"


def built_js(src_root: str) -> str:
    """panel.js 的最终产物内容（拼装 + 压缩）；打包与校验统一走这里。"""
    return minify_js(assemble(src_root))


def built_css(src_root: str) -> str:
    """panel.css 的最终产物内容（拼装 + 压缩）。"""
    return minify_css(assemble_css(src_root))


def build(src_root: str, minify: bool = True) -> list:
    written = []
    for rel_parts, suffix, rel_out in TARGETS:
        text = assemble_dir(src_root, rel_parts, suffix)
        if minify:
            text = minify_js(text) if suffix == ".js" else minify_css(text)
        path = out_path(src_root, rel_out)
        with open(path, "w", encoding="utf-8", newline="") as f:
            f.write(text)
        written.append(path)
    return written


def check(src_root: str) -> bool:
    for rel_parts, suffix, rel_out in TARGETS:
        path = out_path(src_root, rel_out)
        if not os.path.isfile(path):
            return False
        text = assemble_dir(src_root, rel_parts, suffix)
        text = minify_js(text) if suffix == ".js" else minify_css(text)
        with open(path, "r", encoding="utf-8", newline="") as f:
            if f.read() != text:
                return False
    return True


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", default=None, help="插件源码目录")
    ap.add_argument("--check", action="store_true", help="只校验，不写文件")
    ap.add_argument("--no-minify", action="store_true", help="生成未压缩产物")
    args = ap.parse_args()

    base = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    src_root = args.src or os.path.join(base, "src", "luci-app-adguardhome-lite")

    if args.check:
        ok = check(src_root)
        print("panel.js / panel.css %s" % ("与分片一致" if ok else "已过期，请运行 tools/build_panel.py"))
        sys.exit(0 if ok else 1)

    for path in build(src_root, minify=not args.no_minify):
        print("已生成：%s（%d 字节）" % (path, os.path.getsize(path)))


def assemble_htm(src_root: str) -> str:
    """把 panel.htm 骨架里的 <%+adguardhome_lite/panel/x%> 原地展开成完整模板。

    设备上由 LuCI 运行时做同样的 include，这里只是为了让测试能校验完整页面。
    """
    view = os.path.join(src_root, "luasrc", "view", "adguardhome_lite")
    with open(os.path.join(view, "panel.htm"), "r", encoding="utf-8", newline="") as f:
        text = f.read()

    def expand(match):
        path = os.path.join(view, "panel", match.group(1) + ".htm")
        with open(path, "r", encoding="utf-8", newline="") as f:
            return f.read()

    return re.sub(r"<%\+adguardhome_lite/panel/([\w-]+)%>", expand, text)


if __name__ == "__main__":
    main()
