#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
构建离线安装包（.run）

用法：
    python tools/build_run.py

说明：
    将 dist/ 下的 modern、legacy 安装包与 apk 包连同 install.sh 一起打包为
    自解压脚本，安装时自动识别 apk / opkg 系统，适合通过 SSH 或固件离线
    安装功能直接执行。
"""

import hashlib
import io
import os
import subprocess
import sys
import tarfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(ROOT, "dist")
VERSION_FILE = os.path.join(ROOT, "src", "luci-app-adguardhome-lite", "VERSION")


def read_version():
    """版本唯一来源：src/luci-app-adguardhome-lite/VERSION。

    正式版写「1.3.5」，发行号默认 1；返回 (版本, 发行号)。
    """
    with open(VERSION_FILE, "r", encoding="utf-8") as f:
        text = f.read().strip()
    version, sep, release = text.partition("-")
    if not version:
        raise SystemExit("VERSION 不能为空：%r" % text)
    if not sep or not release:
        release = "1"
    return version, release


VERSION, RELEASE = read_version()
PKG_VERSION = "%s-%s" % (VERSION, RELEASE)
APK_VERSION = "%s-r%s" % (VERSION, RELEASE)
MODERN = "luci-app-adguardhome-lite_%s_all.ipk" % PKG_VERSION
LEGACY = "luci-app-adguardhome-lite_%s-legacy_all.ipk" % PKG_VERSION
APK = "luci-app-adguardhome-lite-%s.apk" % APK_VERSION
OUTPUT = "luci-app-adguardhome-lite_%s.run" % PKG_VERSION

INSTALL_SH = """#!/bin/sh
# AdGuard Home 管理中心 - 离线安装脚本
set -u

DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$DIR" || exit 1

MODERN="{modern}"
LEGACY="{legacy}"
APK="{apk}"

echo "=============================================="
echo " AdGuard Home 管理中心 - 离线安装"
echo "=============================================="

PKG_MGR=""
if command -v apk >/dev/null 2>&1; then
    PKG_MGR="apk"
elif command -v opkg >/dev/null 2>&1; then
    PKG_MGR="opkg"
fi

installed() {{
    case "$PKG_MGR" in
        apk) apk info -e luci-app-adguardhome-lite >/dev/null 2>&1 ;;
        opkg) opkg list-installed 2>/dev/null | grep -q '^luci-app-adguardhome-lite ' ;;
        *) return 1 ;;
    esac
}}

if [ "$PKG_MGR" = "apk" ]; then
    if [ ! -f "$APK" ]; then
        echo "错误：安装包不完整，请重新下载 .run 文件。"
        exit 1
    fi
    echo "检测到 apk 系统（25.12+），安装 apk 包..."
    FIRST_INSTALL=0
    if ! installed; then
        FIRST_INSTALL=1
    fi
    if apk add --allow-untrusted "$APK"; then
        :
    elif installed; then
        :
    else
        echo "本地安装失败，尝试更新软件源后重试..."
        if apk update; then
            apk add --allow-untrusted "$APK" || true
        else
            echo "警告：软件源更新失败，无法自动补齐依赖。"
        fi
    fi
    if ! installed; then
        MISSING=""
        for dep in luci-base luci-compat luci-lib-jsonc curl wget-ssl ca-bundle; do
            apk info -e "$dep" >/dev/null 2>&1 || MISSING="$MISSING $dep"
        done
        if [ -n "$MISSING" ]; then
            echo "缺少依赖：${{MISSING# }}"
            echo "请确认路由器可联网后执行：apk update && apk add$MISSING"
        fi
        echo "安装失败，请检查固件版本、依赖与剩余空间。"
        exit 1
    fi
    rm -f /tmp/luci-indexcache /tmp/luci-indexcache.* 2>/dev/null
    [ -x /etc/init.d/ucitrack ] && /etc/init.d/ucitrack reload >/dev/null 2>&1
    if [ "$FIRST_INSTALL" = "1" ]; then
        OS_ID="$(. /etc/os-release >/dev/null 2>&1; printf '%s' "${{ID:-}}")"
        if [ "$OS_ID" != "istoreos" ]; then
            [ -x /etc/init.d/rpcd ] && /etc/init.d/rpcd restart >/dev/null 2>&1
        fi
    fi
    echo "安装完成。"
elif [ "$PKG_MGR" = "opkg" ]; then
    if [ ! -f "$MODERN" ] || [ ! -f "$LEGACY" ]; then
        echo "错误：安装包不完整，请重新下载 .run 文件。"
        exit 1
    fi
    echo "正在更新软件源（失败不影响本地安装）..."
    opkg update >/dev/null 2>&1 || echo "警告：软件源更新失败，继续尝试本地安装。"
    echo "正在安装（优先新版 LuCI 版本）..."
    if opkg install --force-reinstall "$MODERN"; then
        echo "安装完成。"
    elif opkg list-installed 2>/dev/null | grep -q '^luci-app-adguardhome-lite '; then
        echo "安装完成。"
    else
        echo "新版安装失败，尝试旧版 LuCI 兼容包..."
        if opkg install --force-reinstall "$LEGACY"; then
            echo "安装完成。"
        else
            echo "安装失败，请检查固件版本、依赖与剩余空间。"
            exit 1
        fi
    fi
else
    echo "错误：未找到 apk / opkg，无法安装。"
    exit 1
fi

echo ""
echo "下一步："
echo "  1. 打开 LuCI：服务 → AdGuard Home 管理中心"
echo "  2. 安装内核 → 一键启用 → 打开 AGH 面板"
echo "  3. 默认账号 admin / 密码 admin123（请及时修改）"
echo ""
"""

HEADER = """#!/bin/sh
# AdGuard Home 管理中心 - 离线安装包（自解压）
# 用法：sh {output}
# 说明：解压到临时目录后执行 install.sh，不会修改固件其他文件。
set -u

PAYLOAD_OFFSET={offset}
TMPDIR="$(mktemp -d /tmp/agh-run.XXXXXX 2>/dev/null || echo /tmp/agh-run.$$)"
mkdir -p "$TMPDIR" || exit 1
cleanup() {{ rm -rf "$TMPDIR"; }}
trap cleanup EXIT INT TERM

tail -c +$PAYLOAD_OFFSET "$0" | tar -xz -C "$TMPDIR" || {{ echo "解压失败"; exit 1; }}
[ -f "$TMPDIR/install.sh" ] || {{ echo "安装包不完整"; exit 1; }}
sh "$TMPDIR/install.sh"
rc=$?
exit $rc
"""


def ensure_packages():
    modern = os.path.join(DIST, MODERN)
    legacy = os.path.join(DIST, "legacy", LEGACY)
    apk = os.path.join(DIST, APK)

    if not os.path.isfile(modern) or not os.path.isfile(legacy):
        print("未找到安装包，先执行 tools/build_ipk.py ...")
        subprocess.check_call([sys.executable, os.path.join(ROOT, "tools", "build_ipk.py")], cwd=ROOT)

    if not os.path.isfile(apk):
        raise SystemExit("缺少 %s，先执行 tools/build_apk.py --sign-key <agh-apk.key>" % apk)

    return modern, legacy, apk


def build_payload(modern, legacy, apk):
    buffer = io.BytesIO()
    with tarfile.open(fileobj=buffer, mode="w:gz", format=tarfile.GNU_FORMAT) as tar:
        def add(path, name, mode):
            info = tarfile.TarInfo(name)
            info.size = os.path.getsize(path)
            info.mode = mode
            info.mtime = 0
            info.uid = 0
            info.gid = 0
            info.uname = "root"
            info.gname = "root"
            with open(path, "rb") as f:
                tar.addfile(info, f)

        add(modern, MODERN, 0o644)
        add(legacy, LEGACY, 0o644)
        add(apk, APK, 0o644)

        script = INSTALL_SH.format(modern=MODERN, legacy=LEGACY, apk=APK).encode("utf-8")
        info = tarfile.TarInfo("install.sh")
        info.size = len(script)
        info.mode = 0o755
        info.mtime = 0
        info.uid = 0
        info.gid = 0
        info.uname = "root"
        info.gname = "root"
        tar.addfile(info, io.BytesIO(script))

    return buffer.getvalue()


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def write_manifest(modern, legacy, run_path, out_dir=None):
    """生成在线更新清单：文件名与校验值集中在这里维护。"""
    out_dir = out_dir or DIST
    with open(VERSION_FILE, "r", encoding="utf-8") as f:
        tag_version = f.read().strip()
    pkgver = "%s-%s" % (VERSION, RELEASE)
    apk_name = APK
    apk_path = os.path.join(out_dir, apk_name)
    manifest_name = "manifest-%s.txt" % tag_version
    manifest_path = os.path.join(out_dir, manifest_name)

    lines = [
        "version=%s" % tag_version,
        "pkgver=%s" % pkgver,
        "modern=%s" % MODERN,
        "modern_sha256=%s" % sha256_file(modern),
        "legacy=%s" % LEGACY,
        "legacy_sha256=%s" % sha256_file(legacy),
        "run=%s" % OUTPUT,
        "run_sha256=%s" % sha256_file(run_path),
        "source=v%s" % tag_version,
    ]
    if os.path.isfile(apk_path):
        lines += [
            "apk=%s" % apk_name,
            "apk_sha256=%s" % sha256_file(apk_path),
        ]
    with open(manifest_path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    return manifest_path, manifest_name


def main():
    modern, legacy, apk = ensure_packages()
    payload = build_payload(modern, legacy, apk)

    header_template = HEADER.format(output=OUTPUT, offset="0000000000")
    header_bytes = header_template.encode("utf-8")
    offset = len(header_bytes) + 1
    header = HEADER.format(output=OUTPUT, offset="%010d" % offset).encode("utf-8")

    if len(header) != len(header_bytes):
        raise RuntimeError("安装包头部长度计算异常")

    data = header + payload
    out_path = os.path.join(DIST, OUTPUT)
    with open(out_path, "wb") as f:
        f.write(data)

    digest = hashlib.sha256(data).hexdigest()

    sums_path = os.path.join(DIST, "SHA256SUMS")
    lines = []
    if os.path.isfile(sums_path):
        with open(sums_path, "r", encoding="utf-8") as f:
            lines = [line for line in f.read().splitlines()
                     if OUTPUT not in line and "manifest-" not in line
                     and not line.endswith(".apk")]
    lines.append("%s  %s" % (digest, OUTPUT))

    manifest_path, manifest_name = write_manifest(modern, legacy, out_path)
    lines.append("%s  %s" % (sha256_file(manifest_path), manifest_name))

    apk_name = APK
    apk_path = os.path.join(DIST, apk_name)
    if os.path.isfile(apk_path):
        lines.append("%s  %s" % (sha256_file(apk_path), apk_name))

    with open(sums_path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")

    print("构建完成：")
    print("  %s" % out_path)
    print("  大小: %.1f KB" % (len(data) / 1024.0))
    print("  SHA256: %s" % digest)
    print("更新清单：%s" % manifest_path)
    print("校验文件：%s" % sums_path)


if __name__ == "__main__":
    main()
