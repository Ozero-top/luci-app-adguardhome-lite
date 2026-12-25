#!/usr/bin/env python3
"""版本号单一来源校验：VERSION / Makefile / install.sh / 构建脚本必须一致。"""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "src" / "luci-app-adguardhome-lite"


def version_text() -> str:
    return (SRC / "VERSION").read_text(encoding="utf-8").strip()


def package_forms(text: str | None = None) -> tuple[str, str]:
    """返回 (ipk 包版本, apk 包版本)；VERSION 不带发行号时按发行号 1 处理。"""
    text = text or version_text()
    base, release = text.rsplit("-", 1) if "-" in text else (text, "1")
    return "%s-%s" % (base, release), "%s-r%s" % (base, release)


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
        # install.sh 用默认版本按 Release 标签下载：VERSION=1.3.18 对应的标签是 v1.3.18-1
        self.assertEqual(match.group(1), package_forms()[0], "install.sh 的默认版本应与 VERSION 对应的发布标签一致")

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

        ipk, apk = package_forms()
        self.assertIn("luci-app-adguardhome-lite_%s_all.ipk" % ipk, doc)
        self.assertIn("luci-app-adguardhome-lite-%s.apk" % apk, doc)
        self.assertIn("manifest-%s.txt" % version_text(), doc)

    def test_readme_apk_example_matches_version(self):
        """README 的 apk 安装示例不能落后于 VERSION。"""
        _, apk = package_forms()
        readme = (ROOT / "README.md").read_text(encoding="utf-8")
        self.assertIn("luci-app-adguardhome-lite-%s.apk" % apk, readme)

    def test_site_mentions_current_version(self):
        """本地官网源文件（site/，不入库）存在时也应跟着 VERSION 走。"""
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import bump_version

        self.assertIn(ROOT / "site" / "index.html", bump_version.TARGET_FILES)
        site = ROOT / "site" / "index.html"
        if not site.exists():
            self.skipTest("site/index.html 仅本地存在")
        html = site.read_text(encoding="utf-8")
        ipk, apk = package_forms()
        self.assertIn("v%s" % version_text(), html)
        self.assertIn("luci-app-adguardhome-lite_%s_all.ipk" % ipk, html)
        self.assertIn("luci-app-adguardhome-lite-%s.apk" % apk, html)

    def test_website_worker_mentions_current_version(self):
        """website/index.html、site/index.html 与生成的 worker.js 都应与 VERSION 同步。"""
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import bump_version

        self.assertIn(ROOT / "website" / "index.html", bump_version.TARGET_FILES)
        self.assertIn(ROOT / "site" / "index.html", bump_version.TARGET_FILES)
        worker = ROOT / "website" / "worker.js"
        if not worker.exists():
            self.skipTest("website/worker.js 仅本地存在")
        ipk, apk = package_forms()
        expected = [
            "v%s" % version_text(),
            "luci-app-adguardhome-lite_%s_all.ipk" % ipk,
            "luci-app-adguardhome-lite-%s.apk" % apk,
        ]
        for path in (ROOT / "website" / "index.html", ROOT / "site" / "index.html", worker):
            if not path.exists():
                continue
            text = path.read_text(encoding="utf-8")
            for item in expected:
                self.assertIn(item, text, "%s 未同步 %s" % (path.name, item))

    def test_install_sh_help_mentions_version(self):
        script = (ROOT / "install.sh").read_text(encoding="utf-8")
        self.assertGreaterEqual(
            script.count(package_forms()[0]), 3, "install.sh 的默认版本注释、赋值与帮助应全部与发布标签一致"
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
        self.assertEqual(bump_version.version_forms("1.3.18"), ("1.3.18-1", "1.3.18-r1"))

    def test_bump_version_plain_target(self):
        """目标版本不带发行号时：产物清单写出发行号，展示版本与清单名不带发行号。"""
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import bump_version

        text = (
            "适用版本：`1.3.13-22`\n"
            "- `dist/luci-app-adguardhome-lite_1.3.13-22_all.ipk`\n"
            "- `legacy/luci-app-adguardhome-lite_1.3.13-22-legacy_all.ipk`\n"
            "- `luci-app-adguardhome-lite_1.3.13-22.run`\n"
            "- `dist/luci-app-adguardhome-lite-1.3.13-r22.apk`\n"
            "- `dist/manifest-1.3.13-22.txt`\n"
            "python tools/bump_version.py 1.3.13-22\n"
            "| 1.3.13-22 | 历史版本 |\n"
        )
        new_text, _ = bump_version.replace_in_text(text, "1.3.13-22", "1.3.18")
        self.assertIn("适用版本：`1.3.18`", new_text)
        self.assertIn("luci-app-adguardhome-lite_1.3.18-1_all.ipk", new_text)
        self.assertIn("luci-app-adguardhome-lite_1.3.18-1-legacy_all.ipk", new_text)
        self.assertIn("luci-app-adguardhome-lite_1.3.18-1.run", new_text)
        self.assertIn("luci-app-adguardhome-lite-1.3.18-r1.apk", new_text)
        self.assertIn("manifest-1.3.18.txt", new_text)
        self.assertIn("bump_version.py 1.3.18", new_text)
        self.assertIn("| 1.3.13-22 | 历史版本 |", new_text)

    def test_bump_version_same_base_release_keeps_apk_name(self):
        """同一主版本增加发行号时，apk 文件名不能二次替换成 1.3.18-2-r2。"""
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import bump_version

        text = (
            "- `luci-app-adguardhome-lite_1.3.18-1_all.ipk`\n"
            "- `luci-app-adguardhome-lite-1.3.18-r1.apk`\n"
            "- `luci-app-adguardhome-lite_1.3.18-1.run`\n"
        )
        new_text, _ = bump_version.replace_in_text(text, "1.3.18", "1.3.18-2")
        self.assertIn("luci-app-adguardhome-lite_1.3.18-2_all.ipk", new_text)
        self.assertIn("luci-app-adguardhome-lite-1.3.18-r2.apk", new_text)
        self.assertNotIn("1.3.18-2-r2", new_text)
        self.assertIn("luci-app-adguardhome-lite_1.3.18-2.run", new_text)

    def test_bump_version_install_default_uses_package_form(self):
        """install.sh 的默认版本按 Release 标签（包版本形式）替换。"""
        import sys

        sys.path.insert(0, str(ROOT / "tools"))
        import bump_version

        text = (
            "#   -v VERSION   指定版本（默认 1.3.18-1）\n"
            'VERSION="1.3.18-1"\n'
            "  -v VERSION   指定版本号（默认 1.3.18-1）\n"
        )
        new_text, count = bump_version.replace_in_text(
            text, "1.3.18", "1.3.19", install_default=True
        )
        self.assertEqual(count, 3)
        self.assertIn("默认 1.3.19-1", new_text)
        self.assertIn('VERSION="1.3.19-1"', new_text)


if __name__ == "__main__":
    unittest.main()
