#!/usr/bin/env python3
"""版本号单一来源校验：VERSION / Makefile / install.sh / 构建脚本必须一致。"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "src" / "luci-app-adguardhome-lite"


def version_text() -> str:
    return (SRC / "VERSION").read_text(encoding="utf-8").strip()


class VersionSourceTest(unittest.TestCase):
    def test_version_format(self):
        text = version_text()
        self.assertRegex(text, r"^\d+\.\d+\.\d+(-[A-Za-z0-9.]+)?$", "VERSION 格式应为「版本」或「版本-发行号」")

    def test_makefile_reads_version_file(self):
        makefile = (SRC / "Makefile").read_text(encoding="utf-8")
        self.assertIn("VERSION_FILE", makefile)
        self.assertNotRegex(makefile, r"(?m)^PKG_VERSION:=\d", "Makefile 不应再硬编码版本号")
        self.assertNotRegex(makefile, r"(?m)^PKG_RELEASE:=B", "Makefile 不应再硬编码发行号")

    def test_build_script_reads_version_file(self):
        script = (ROOT / "tools" / "build_ipk.py").read_text(encoding="utf-8")
        self.assertIn("read_version", script)
        self.assertNotRegex(script, r'(?m)^PKG_VERSION\s*=\s*"', "build_ipk.py 不应硬编码版本号")

    def test_install_sh_matches_version(self):
        script = (ROOT / "install.sh").read_text(encoding="utf-8")
        match = re.search(r'(?m)^VERSION="([^"]+)"', script)
        self.assertIsNotNone(match, "install.sh 缺少 VERSION 定义")
        self.assertEqual(match.group(1), version_text(), "install.sh 的版本与 VERSION 不一致")

    def test_build_ipk_parser(self):
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import build_ipk

        version, release = build_ipk.read_version(str(SRC))
        expected = version_text() if "-" in version_text() else version_text() + "-1"
        self.assertEqual("%s-%s" % (version, release), expected)

    def test_readme_mentions_current_version(self):
        readme = (ROOT / "README.md").read_text(encoding="utf-8")
        # README 允许只写版本号，不强制写发行号；至少主版本要能对上
        self.assertIn(version_text().split("-", 1)[0], readme)

    def test_build_run_uses_version(self):
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import build_run

        # VERSION 可带发行号（1.3.5-2）也可不带（1.3.6），不带时发行号按惯例为 1
        expected = version_text() if "-" in version_text() else version_text() + "-1"
        self.assertEqual(build_run.PKG_VERSION, expected)
        self.assertIn(expected, build_run.MODERN)
        self.assertIn(expected, build_run.OUTPUT)

    def test_docs_mention_current_version(self):
        """文档里的「适用版本」与构建产物清单必须跟着 VERSION 走。"""
        doc = (ROOT / "docs" / "安装与使用说明.md").read_text(encoding="utf-8")
        self.assertIn("适用版本：`%s`" % version_text(), doc, "docs 适用版本与 VERSION 不一致")

        base, release = version_text().rsplit("-", 1)
        apk = "%s-r%s" % (base, release)
        self.assertIn("luci-app-adguardhome-lite_%s_all.ipk" % version_text(), doc)
        self.assertIn("luci-app-adguardhome-lite-%s.apk" % apk, doc)
        self.assertIn("manifest-%s.txt" % version_text(), doc)

    def test_readme_apk_example_matches_version(self):
        """README 的 apk 安装示例不能落后于 VERSION。"""
        base, release = version_text().rsplit("-", 1)
        apk = "%s-r%s" % (base, release)
        readme = (ROOT / "README.md").read_text(encoding="utf-8")
        self.assertIn("luci-app-adguardhome-lite-%s.apk" % apk, readme)

    def test_install_sh_help_mentions_version(self):
        script = (ROOT / "install.sh").read_text(encoding="utf-8")
        self.assertGreaterEqual(
            script.count(version_text()), 2, "install.sh 的默认版本提示应与 VERSION 一致"
        )

    def test_bump_version_skips_history(self):
        """升版脚本不能改动版本记录表格与更新日志标题。"""
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import bump_version

        text = (
            "### 1.3.13-13\n"
            "| 1.3.13-13 | 说明 |\n"
            "apk add /tmp/luci-app-adguardhome-lite-1.3.13-r13.apk\n"
            "VERSION=\"1.3.13-13\"\n"
        )
        new_text, count = bump_version.replace_in_text(text, "1.3.13-13", "1.3.13-14")
        self.assertEqual(count, 2, "只应替换安装命令与 VERSION 赋值两行")
        self.assertIn("### 1.3.13-13", new_text)
        self.assertIn("| 1.3.13-13 |", new_text)
        self.assertIn("luci-app-adguardhome-lite-1.3.13-r14.apk", new_text)
        self.assertIn('VERSION="1.3.13-14"', new_text)

    def test_bump_version_apk_form(self):
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import bump_version

        self.assertEqual(bump_version.version_forms("1.3.13-14"), ("1.3.13-14", "1.3.13-r14"))


if __name__ == "__main__":
    unittest.main()
