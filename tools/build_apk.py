#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 modern ipk 生成 apk v3 包（OpenWrt / iStoreOS 25.12+）。

25.12 的 apk-tools 3 只认 v3（ADB 二进制）格式，v2 tar.gz 结构无法签名也无法
安装，因此改为在容器内用 `apk mkpkg` 打包（与 OpenWrt 官方构建方式一致）。
流程：解出 ipk 的 control/data → 容器内 mkpkg 重组为 v3 → 可选 `--sign-key`
打包时签名 → `apk verify` 验证。

需要本机 docker 可用；镜像用 `APK_IMAGE` 环境变量或 `--image` 覆盖
（默认 alpine:3.23，容器内必须是 apk-tools 3，过旧可换 alpine:edge）。
"""

import argparse
import io
import os
import shutil
import subprocess
import sys
import tarfile
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(ROOT, "dist")
VERSION_FILE = os.path.join(ROOT, "src", "luci-app-adguardhome-lite", "VERSION")
PKG_NAME = "luci-app-adguardhome-lite"
REPO_URL = "https://github.com/Ozero-top/luci-app-adguardhome-lite"
DEFAULT_IMAGE = os.environ.get("APK_IMAGE", "alpine:3.23")
SCRIPT_NAMES = ("preinst", "postinst", "prerm", "postrm")

# 在容器内执行：解出 data → mkpkg 组装 v3 →（可选）签名并 verify。
# 元数据经 docker -e 注入，避免 shell 转义问题。
BUILD_SH = """\
#!/bin/sh
set -e

mkdir -p /tmp/pkgroot /tmp/scripts
tar -xzf /work/data.tar.gz -C /tmp/pkgroot

SCRIPTS=""
add_script() {
    chmod 755 "$1"
    SCRIPTS="$SCRIPTS --script $2:$1"
}
mk_upgrade() {
    # preinst/postinst 的升级变体：注入 PKG_UPGRADE=1（与 OpenWrt 构建一致）
    { echo "#!/bin/sh"; echo "export PKG_UPGRADE=1"; sed '/^[[:space:]]*#!/d' "$1"; } > "$2"
    chmod 755 "$2"
    SCRIPTS="$SCRIPTS --script $3:$2"
}

if [ -f /work/scripts/preinst ]; then add_script /work/scripts/preinst pre-install; fi
if [ -f /work/scripts/postinst ]; then add_script /work/scripts/postinst post-install; fi
if [ -f /work/scripts/prerm ]; then add_script /work/scripts/prerm pre-deinstall; fi
if [ -f /work/scripts/postrm ]; then add_script /work/scripts/postrm post-deinstall; fi
if [ -f /work/scripts/preinst ]; then mk_upgrade /work/scripts/preinst /tmp/scripts/pre-upgrade pre-upgrade; fi
if [ -f /work/scripts/postinst ]; then mk_upgrade /work/scripts/postinst /tmp/scripts/post-upgrade post-upgrade; fi

DEP_ARGS=""
if [ -n "$DEPENDS" ]; then
    DEP_ARGS="--info depends:$DEPENDS"
fi

SIGN_ARGS=""
if [ -f /work/keys/agh-apk.key ]; then
    SIGN_ARGS="--sign /work/keys/agh-apk.key"
fi

set --
set -- "$@" --info "name:$PKG_NAME"
set -- "$@" --info "version:$PKGVER"
set -- "$@" --info "description:$DESC"
set -- "$@" --info "arch:noarch"
set -- "$@" --info "license:$LICENSE"
set -- "$@" --info "origin:$ORIGIN"
set -- "$@" --info "url:$URL"
set -- "$@" --info "maintainer:$MAINTAINER"
set -- "$@" $DEP_ARGS
set -- "$@" $SCRIPTS
set -- "$@" $SIGN_ARGS
apk mkpkg "$@" --files /tmp/pkgroot --output /work/out/$OUT_NAME

if [ -f /work/pubkeys/agh-apk.pem ]; then
    apk --keys-dir /work/pubkeys verify /work/out/$OUT_NAME
fi
echo "apk 构建完成：/work/out/$OUT_NAME"
"""


def read_version():
    with open(VERSION_FILE, "r", encoding="utf-8") as f:
        text = f.read().strip()
    base, _, release = text.partition("-")
    return base, release or "1"


def parse_control(text):
    fields = {}
    for line in text.splitlines():
        if line.startswith(" ") or ":" not in line:
            continue
        key, _, value = line.partition(":")
        fields[key.strip()] = value.strip()
    return fields


def normalize(name):
    while name.startswith("./"):
        name = name[2:]
    return name.lstrip("/")


def sanitize(value):
    # mkpkg 的 --info 以 "字段:值" 传入，清理会破坏 shell 引号的字符
    return value.replace('"', "'").replace("\n", " ").strip()


def apk_pkgver(version):
    # ipk 的 1.3.13-7 -> apk 的 1.3.13-r7
    if "-" in version:
        base, release = version.rsplit("-", 1)
        return "%s-r%s" % (base, release)
    return version


def unpack_ipk(ipk_path, work):
    """解出 control 元数据、control 内脚本与 data.tar.gz 原始字节。"""
    with tarfile.open(ipk_path, "r:gz") as outer:
        members = {}
        for member in outer.getmembers():
            if member.isfile():
                members[normalize(member.name)] = outer.extractfile(member).read()
        control_data = members.get("control.tar.gz")
        data_data = members.get("data.tar.gz")
        if control_data is None or data_data is None:
            raise SystemExit("ipk 结构不完整：%s" % ipk_path)

    control_bytes = None
    scripts = {}
    with tarfile.open(fileobj=io.BytesIO(control_data), mode="r:gz") as control_tar:
        for member in control_tar.getmembers():
            if not member.isfile():
                continue
            name = normalize(member.name)
            if name == "control":
                control_bytes = control_tar.extractfile(member).read()
            elif name in SCRIPT_NAMES:
                scripts[name] = control_tar.extractfile(member).read()
    if control_bytes is None:
        raise SystemExit("ipk 缺少 control 文件：%s" % ipk_path)

    control = parse_control(control_bytes.decode("utf-8", "replace"))

    os.makedirs(os.path.join(work, "scripts"), exist_ok=True)
    os.makedirs(os.path.join(work, "keys"), exist_ok=True)
    os.makedirs(os.path.join(work, "pubkeys"), exist_ok=True)
    os.makedirs(os.path.join(work, "out"), exist_ok=True)
    with open(os.path.join(work, "data.tar.gz"), "wb") as f:
        f.write(data_data)
    for name, data in scripts.items():
        with open(os.path.join(work, "scripts", name), "wb") as f:
            f.write(data)
    with open(os.path.join(work, "build.sh"), "w", encoding="utf-8", newline="\n") as f:
        f.write(BUILD_SH)
    return control


def run_docker(work, image, env):
    cmd = ["docker", "run", "--rm", "-v", "%s:/work" % work.replace("\\", "/")]
    for key, value in env.items():
        cmd += ["-e", "%s=%s" % (key, value)]
    cmd += [image, "sh", "/work/build.sh"]
    subprocess.run(cmd, check=True)


def main():
    parser = argparse.ArgumentParser(description="从 modern ipk 生成 apk v3 包（apk-tools 3）")
    parser.add_argument("--ipk", default=None, help="modern ipk 路径")
    parser.add_argument("--out-dir", default=DIST, help="输出目录")
    parser.add_argument("--sign-key", default=os.environ.get("APK_SIGN_KEY", ""),
                        help="签名私钥路径（agh-apk.key），打包时签名；不传则产出未签名包")
    parser.add_argument("--pub-key", default=None,
                        help="对应公钥（agh-apk.pem），构建后用 apk verify 自检；"
                             "默认取私钥同目录同名 .pem，找不到则跳过自检")
    parser.add_argument("--image", default=DEFAULT_IMAGE,
                        help="构建容器镜像（默认 %(default)s）")
    args = parser.parse_args()

    ipk = args.ipk
    if not ipk:
        base, release = read_version()
        ipk = os.path.join(DIST, "%s_%s-%s_all.ipk" % (PKG_NAME, base, release))
    if not os.path.isfile(ipk):
        raise SystemExit("找不到 ipk：%s（先运行 tools/build_ipk.py）" % ipk)

    if not shutil.which("docker"):
        raise SystemExit("未找到 docker，apk v3 构建需要在容器内用 apk mkpkg 完成")

    sign_key = args.sign_key
    if sign_key:
        sign_key = os.path.abspath(os.path.expanduser(sign_key))
        if not os.path.isfile(sign_key):
            raise SystemExit("签名私钥不存在：%s" % sign_key)

    work = tempfile.mkdtemp(prefix="agh-apk-")
    try:
        control = unpack_ipk(ipk, work)

        pkgver = apk_pkgver(control.get("Version", "unknown"))
        # apk v3 索引不记录文件名，客户端按 <name>-<version>.apk 拼 URL，
        # 所以包名必须是 apk 规范（1.3.13-r7），不能用 ipk 的 _1.3.13-7_all
        out_name = "%s-%s.apk" % (PKG_NAME, pkgver)
        depends = " ".join(
            dep.strip() for dep in control.get("Depends", "").split(",") if dep.strip()
        )
        env = {
            "PKG_NAME": PKG_NAME,
            "PKGVER": pkgver,
            "DESC": sanitize(control.get("Description", "")),
            "LICENSE": sanitize(control.get("License", "") or "GPL-3.0-or-later"),
            "ORIGIN": PKG_NAME,
            "URL": REPO_URL,
            "MAINTAINER": sanitize(control.get("Maintainer", "")),
            "DEPENDS": depends,
            "OUT_NAME": out_name,
        }
        if sign_key:
            shutil.copyfile(sign_key, os.path.join(work, "keys", "agh-apk.key"))
            pub_key = args.pub_key
            if not pub_key:
                stem, _ = os.path.splitext(sign_key)
                candidate = stem + ".pem"
                pub_key = candidate if os.path.isfile(candidate) else None
            if pub_key and os.path.isfile(os.path.abspath(os.path.expanduser(pub_key))):
                shutil.copyfile(os.path.abspath(os.path.expanduser(pub_key)),
                                os.path.join(work, "pubkeys", "agh-apk.pem"))

        run_docker(work, args.image, env)

        produced = os.path.join(work, "out", out_name)
        if not os.path.isfile(produced):
            sys.exit("容器未产出 %s" % produced)

        os.makedirs(args.out_dir, exist_ok=True)
        final = os.path.join(args.out_dir, out_name)
        shutil.move(produced, final)

        if sign_key:
            print("apk v3 已生成并签名：%s" % final)
        else:
            print("apk v3 已生成（未签名，CI 会补签）：%s" % final)
    except subprocess.CalledProcessError:
        sys.exit("apk mkpkg 构建失败：若容器内 apk-tools 过旧，可设 "
                 "APK_IMAGE=alpine:edge（或 --image）后重试")
    finally:
        shutil.rmtree(work, ignore_errors=True)


if __name__ == "__main__":
    main()
