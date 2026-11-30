#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把字体文件打成 Branchbase 分发包（.zip）。

规范：docs/specs/font-formats-and-packages.md
（《Branchbase 支持格式与分发包规范权威性声明》）

用法：
    python3 tools/fonts/pack.py LXGWWenKaiScreen.ttf --version 1.530 \
        --source-repo lxgw/LxgwWenKai-Screen --source-tag v1.530 \
        --source-url https://github.com/lxgw/LxgwWenKai-Screen \
        --preview shot1.png --preview shot2.png \
        -o LXGW-WenKai-Screen.zip

不传 --name / --license-id 时，从字体的 name 表里读（family / license / license URL）。
不传 --license-file 时，若 name 表里有许可文本（ID 13），会写成包内 LICENSE.txt；
否则包里没有许可文件（App 会显示「许可未知」）。

包是**纯数据**：只有 manifest.json、font/、LICENSE.txt、preview/ 四类条目。
工具最后会按规范重新打开产物做一遍静态校验（白名单 / 大小 / sha256）。
"""

import argparse
import hashlib
import json
import os
import struct
import sys
import zipfile

MAX_FONT_BYTES = 60 * 1024 * 1024
MAX_MANIFEST_BYTES = 64 * 1024
MAX_LICENSE_BYTES = 256 * 1024
MAX_PREVIEWS = 6
MAX_PREVIEW_BYTES = 4 * 1024 * 1024
MAX_PREVIEW_TOTAL = 12 * 1024 * 1024
MAX_TOTAL_BYTES = 72 * 1024 * 1024
SCHEMA = 1
KIND = "branchbase.fontpack"


def die(msg):
    print(f"[pack] 错误：{msg}", file=sys.stderr)
    sys.exit(1)


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def read_name_table(path):
    """解析 sfnt 的 name 表：返回 (family, license, license_url)。"""
    with open(path, "rb") as f:
        data = f.read()
    if len(data) < 12:
        die("文件太小，不是字体")
    tag = data[:4]
    if tag in (b"wOFF", b"wOF2"):
        die("这是 WOFF/WOFF2，请先转换成 TTF/OTF")
    if tag == b"ttcf":
        die("这是字体集合（TTC），规范不支持")
    if tag not in (b"\x00\x01\x00\x00", b"true", b"OTTO"):
        die("不是 sfnt 字体（魔数不对）")

    def u16(off):
        return struct.unpack(">H", data[off:off + 2])[0]

    def u32(off):
        return struct.unpack(">I", data[off:off + 4])[0]

    num = u16(4)
    tables = {}
    for i in range(num):
        rec = 12 + i * 16
        tables[data[rec:rec + 4].decode("latin1")] = (u32(rec + 8), u32(rec + 12))
    required = ["cmap", "head", "hhea", "hmtx", "maxp", "name", "OS/2", "post"]
    for t in required:
        if t not in tables:
            die(f"缺必需表：{t}")
    if not (("glyf" in tables and "loca" in tables) or "CFF " in tables or "CFF2" in tables):
        die("既没有 glyf/loca 也没有 CFF 轮廓")
    if "name" not in tables:
        return None, None, None

    off, length = tables["name"]
    if length < 6:
        return None, None, None
    count = u16(off + 2)
    string_off = u16(off + 4)
    best = {1: (0, None), 13: (0, None), 14: (0, None)}
    for i in range(count):
        rec = off + 6 + i * 12
        if rec + 12 > off + length:
            break
        platform, encoding, language = u16(rec), u16(rec + 2), u16(rec + 4)
        name_id, nlen, noff = u16(rec + 6), u16(rec + 8), u16(rec + 10)
        if name_id not in best or nlen == 0:
            continue
        start = off + string_off + noff
        if start + nlen > off + length:
            continue
        raw = data[start:start + nlen]
        try:
            if platform in (0, 3):
                text = raw.decode("utf-16-be").strip()
            elif platform == 1:
                text = raw.decode("latin-1").strip()
            else:
                continue
        except UnicodeDecodeError:
            continue
        if not text:
            continue
        rank = 4 if (platform == 3 and encoding == 1 and language == 0x409) else (
            3 if platform == 3 else 2)
        if rank > best[name_id][0]:
            best[name_id] = (rank, text)
    return best[1][1], best[13][1], best[14][1]


def image_magic(path):
    with open(path, "rb") as f:
        head = f.read(12)
    if head[:8] == b"\x89PNG\r\n\x1a\n":
        return "png"
    if head[:3] == b"\xff\xd8\xff":
        return "jpg"
    if head[:4] == b"RIFF" and head[8:12] == b"WEBP":
        return "webp"
    return None


def add_entry(z, name, payload, compress=True):
    info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
    info.external_attr = 0o644 << 16
    info.compress_type = zipfile.ZIP_DEFLATED if compress else zipfile.ZIP_STORED
    z.writestr(info, payload)


def build(args):
    if not os.path.isfile(args.font):
        die(f"找不到字体文件：{args.font}")
    font_size = os.path.getsize(args.font)
    if font_size > MAX_FONT_BYTES:
        die(f"字体超过 {MAX_FONT_BYTES // 1048576} MiB 上限")
    font_sha = sha256_file(args.font)

    font_name = os.path.basename(args.font)
    ext = os.path.splitext(font_name)[1].lower()
    if ext not in (".ttf", ".otf"):
        die("字体文件后缀必须是 .ttf / .otf")
    family, license_text, license_url = read_name_table(args.font)

    name = args.name or family
    if not name:
        die("拿不到字体名：请用 --name 指定")
    if len(name) > 80:
        die("字体名超过 80 字符")
    version = args.version or ""

    license_id = args.license_id
    license_url = args.license_url or license_url
    license_payload = None
    if args.license_file:
        with open(args.license_file, "rb") as f:
            license_payload = f.read()
        if len(license_payload) > MAX_LICENSE_BYTES:
            die("许可文件超过 256 KiB 上限")
    elif license_text:
        license_payload = license_text.encode("utf-8")

    previews = []
    total_preview = 0
    for idx, path in enumerate(args.preview or []):
        if len(previews) >= MAX_PREVIEWS:
            die(f"预览图最多 {MAX_PREVIEWS} 张")
        kind = image_magic(path)
        if kind is None:
            die(f"预览图不是 PNG/JPEG/WebP：{path}")
        size = os.path.getsize(path)
        if size > MAX_PREVIEW_BYTES:
            die(f"预览图超过 4 MiB：{path}")
        total_preview += size
        if total_preview > MAX_PREVIEW_TOTAL:
            die("预览图总量超过 12 MiB")
        previews.append((f"preview/{idx + 1:02d}.{kind}", path, size, sha256_file(path)))

    manifest = {
        "schema": SCHEMA,
        "kind": KIND,
        "name": name,
        "version": version,
        "font": {
            "path": f"font/{font_name}",
            "bytes": font_size,
            "sha256": font_sha,
        },
        "previews": [
            {"path": p, "bytes": size, "sha256": digest} for (p, _path, size, digest) in previews
        ],
    }
    if license_payload is not None:
        manifest["license"] = {"file": "LICENSE.txt"}
        if license_id:
            manifest["license"]["id"] = license_id
        if license_url:
            manifest["license"]["url"] = license_url
    elif license_id or license_url:
        manifest["license"] = {}
        if license_id:
            manifest["license"]["id"] = license_id
        if license_url:
            manifest["license"]["url"] = license_url

    if args.source_repo or args.source_tag or args.source_url:
        manifest["source"] = {
            k: v for k, v in {
                "repo": args.source_repo,
                "tag": args.source_tag,
                "href": args.source_url,
            }.items() if v
        }

    manifest_bytes = json.dumps(manifest, ensure_ascii=False, indent=2, sort_keys=True).encode("utf-8")
    if len(manifest_bytes) > MAX_MANIFEST_BYTES:
        die("manifest 超过 64 KiB 上限")

    total = len(manifest_bytes) + font_size + (len(license_payload) if license_payload else 0) + total_preview
    if total > MAX_TOTAL_BYTES:
        die("包内总量超过 72 MiB 上限")

    os.makedirs(os.path.dirname(os.path.abspath(args.out)) or ".", exist_ok=True)
    with zipfile.ZipFile(args.out, "w") as z:
        add_entry(z, "manifest.json", manifest_bytes)
        with open(args.font, "rb") as f:
            add_entry(z, f"font/{font_name}", f.read(), compress=False)
        if license_payload is not None:
            add_entry(z, "LICENSE.txt", license_payload)
        for (arc, path, _size, _digest) in previews:
            with open(path, "rb") as f:
                add_entry(z, arc, f.read(), compress=False)

    verify(args.out)
    print(f"[pack] 已生成 {args.out}（{os.path.getsize(args.out)} 字节，{len(previews)} 张预览图）")
    print(f"[pack] 字体 {font_name} · {font_size} 字节 · sha256 {font_sha[:12]}…")
    if license_payload is None:
        print("[pack] 提示：包里没有许可文件（字体 name 表里也没有许可文本）")


def verify(path):
    """按规范重开产物做静态校验（白名单 / 大小 / sha256 / manifest 一致性）。"""
    with zipfile.ZipFile(path) as z:
        names = z.namelist()
        if len(names) > 40:
            die("条目数超过 40")
        for n in names:
            if n in ("manifest.json", "LICENSE.txt"):
                continue
            if n.startswith("font/") and n.endswith((".ttf", ".otf")):
                continue
            if n.startswith("preview/") and n.endswith((".png", ".jpg", ".jpeg", ".webp")):
                continue
            die(f"白名单之外的条目：{n}")
        manifest = json.loads(z.read("manifest.json").decode("utf-8"))
        font = z.read(manifest["font"]["path"])
        if len(font) != manifest["font"]["bytes"]:
            die("字体大小与 manifest 不一致")
        if hashlib.sha256(font).hexdigest() != manifest["font"]["sha256"]:
            die("字体 sha256 与 manifest 不一致")
        for item in manifest.get("previews", []):
            data = z.read(item["path"])
            if len(data) != item["bytes"] or hashlib.sha256(data).hexdigest() != item["sha256"]:
                die(f"预览图与 manifest 不一致：{item['path']}")


def main():
    ap = argparse.ArgumentParser(description="把字体打为 Branchbase 分发包（.zip）")
    ap.add_argument("font", help="字体文件（.ttf / .otf）")
    ap.add_argument("-o", "--out", required=True, help="输出的 .zip")
    ap.add_argument("--name", help="显示名（默认取 name 表 family）")
    ap.add_argument("--version", help="版本号，例如 1.530")
    ap.add_argument("--license-id", help="许可标识，例如 OFL-1.1")
    ap.add_argument("--license-url", help="许可链接")
    ap.add_argument("--license-file", help="许可全文文件（写成包内 LICENSE.txt）")
    ap.add_argument("--source-repo", help="上游仓库，例如 lxgw/LxgwWenKai-Screen")
    ap.add_argument("--source-tag", help="上游 tag")
    ap.add_argument("--source-url", help="上游链接")
    ap.add_argument("--preview", action="append", help="预览图（PNG/JPEG/WebP，可重复，最多 6 张）")
    args = ap.parse_args()
    build(args)


if __name__ == "__main__":
    main()
