#!/usr/bin/env python3
"""apk-stats.py —— 量 APK 的体积 / DEX 类数 / baseline profile，并可按阈值断言。

为什么需要它（2026-12-02 / 工单 407）：本机没有 `apkanalyzer` / `dexdump`（build-tools 是
x86_64，跑不了），上一单统计 `androidx.compose.material.icons.*` 是临时在会话里写 Python
直接解析 DEX 字符串池。那套统计口径现在固定在脚本里，CI 与本地共用同一份，避免
「不同人测出不同类数」。

DEX 只读三处（格式见 https://source.android.com/docs/core/runtime/dex-format）：
  - 0x38 string_ids_size / 0x3c string_ids_off
  - 0x40 type_ids_size   / 0x44 type_ids_off
  - 0x60 class_defs_size
type_ids 指向字符串池里的类型描述符（`Lcom/foo/Bar;`），按前缀计数即可；class_defs_size
是「这个 dex 定义了多少个类」，两者口径不同，输出里分开写。

用法：
  python3 tools/build/apk-stats.py app/build/outputs/apk/standard/perfBeta/*.apk
  python3 tools/build/apk-stats.py <apk> --json
  python3 tools/build/apk-stats.py <apk> --require-baseline-profile \\
      --max-icons-classes 100 --min-total-classes 3000 --min-app-classes 8

退出码：0 = 正常且断言全过；1 = 断言失败或文件不可读；2 = 参数错误。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import struct
import sys
import zipfile
from dataclasses import dataclass, field


ICONS_PREFIX = "Landroidx/compose/material/icons/"
APP_PREFIX = "Lcom/branchbase/"


def _u4(buf: bytes, off: int) -> int:
    return struct.unpack_from("<I", buf, off)[0]


def _uleb128(buf: bytes, off: int) -> tuple[int, int]:
    result = 0
    shift = 0
    while True:
        if off >= len(buf):
            raise ValueError("uleb128 越界")
        byte = buf[off]
        off += 1
        result |= (byte & 0x7F) << shift
        if not byte & 0x80:
            return result, off
        shift += 7
        if shift > 35:
            raise ValueError("uleb128 过长")


def _string_at(buf: bytes, string_ids_off: int, index: int) -> str:
    data_off = _u4(buf, string_ids_off + index * 4)
    _, payload = _uleb128(buf, data_off)  # utf16 长度，描述符是 ASCII，用不上
    end = buf.index(b"\x00", payload)
    return buf[payload:end].decode("utf-8", "replace")


@dataclass
class DexStats:
    name: str
    class_defs: int = 0
    type_count: int = 0
    icons_classes: int = 0
    app_classes: int = 0
    app_classes_sample: list[str] = field(default_factory=list)


def parse_dex(buf: bytes, name: str) -> DexStats:
    if not buf.startswith(b"dex\n"):
        raise ValueError(f"{name}: 不是 DEX（magic={buf[:4]!r}）")
    string_ids_size = _u4(buf, 0x38)
    string_ids_off = _u4(buf, 0x3C)
    type_ids_size = _u4(buf, 0x40)
    type_ids_off = _u4(buf, 0x44)
    class_defs_size = _u4(buf, 0x60)

    stats = DexStats(name=name, class_defs=class_defs_size, type_count=type_ids_size)
    cache: dict[int, str] = {}
    for i in range(type_ids_size):
        string_idx = _u4(buf, type_ids_off + i * 4)
        desc = cache.get(string_idx)
        if desc is None:
            desc = _string_at(buf, string_ids_off, string_idx)
            cache[string_idx] = desc
        if desc.startswith(ICONS_PREFIX):
            stats.icons_classes += 1
        elif desc.startswith(APP_PREFIX):
            stats.app_classes += 1
            if len(stats.app_classes_sample) < 12:
                stats.app_classes_sample.append(desc)
    return stats


def analyze(path: str) -> dict:
    with open(path, "rb") as fh:
        raw = fh.read()
    size = len(raw)
    sha256 = hashlib.sha256(raw).hexdigest()

    dex_stats: list[DexStats] = []
    baseline_prof = None
    baseline_profm = None
    with zipfile.ZipFile(path) as apk:
        names = apk.namelist()
        dex_names = sorted(n for n in names if n.endswith(".dex") and "/" not in n)
        if not dex_names:
            raise ValueError(f"{path}: 没有 classes*.dex")
        for dex_name in dex_names:
            dex_stats.append(parse_dex(apk.read(dex_name), dex_name))
        for key in ("assets/dexopt/baseline.prof", "assets/dexopt/baseline.profm"):
            if key in names:
                value = apk.getinfo(key).file_size
                if key.endswith(".prof"):
                    baseline_prof = value
                else:
                    baseline_profm = value

    total_class_defs = sum(s.class_defs for s in dex_stats)
    total_icons = sum(s.icons_classes for s in dex_stats)
    total_app = sum(s.app_classes for s in dex_stats)
    return {
        "path": os.path.abspath(path),
        "bytes": size,
        "sha256": sha256,
        "dex_files": [s.name for s in dex_stats],
        "class_defs_total": total_class_defs,
        "type_descriptors_total": sum(s.type_count for s in dex_stats),
        "icons_classes": total_icons,
        "app_classes": total_app,
        "app_classes_sample": [d for s in dex_stats for d in s.app_classes_sample][:12],
        "baseline_prof_bytes": baseline_prof,
        "baseline_profm_bytes": baseline_profm,
    }


def _fmt_bytes(n: int) -> str:
    return f"{n:,} B ({n / 1024 / 1024:.2f} MiB)"


def print_human(stats: dict) -> None:
    print(f"APK: {stats['path']}")
    print(f"  体积: {_fmt_bytes(stats['bytes'])}")
    print(f"  sha256: {stats['sha256']}")
    print(f"  dex: {', '.join(stats['dex_files'])}")
    print(f"  class_defs: {stats['class_defs_total']:,}（type descriptors {stats['type_descriptors_total']:,}）")
    print(f"  {ICONS_PREFIX}*: {stats['icons_classes']:,}")
    print(f"  {APP_PREFIX}*: {stats['app_classes']:,}")
    if stats["app_classes_sample"]:
        print(f"    sample: {', '.join(stats['app_classes_sample'])}")
    prof = stats["baseline_prof_bytes"]
    print(f"  assets/dexopt/baseline.prof: {_fmt_bytes(prof) if prof is not None else '缺失'}")
    if stats["baseline_profm_bytes"] is not None:
        print(f"  assets/dexopt/baseline.profm: {_fmt_bytes(stats['baseline_profm_bytes'])}")


def as_artifact_name(path: str) -> str:
    """CI 里给 mapping 用的稳定名字（默认输出到 GITHUB_STEP_SUMMARY 之外）。"""
    return os.path.basename(path).replace(".apk", "") + ".json"


def self_test() -> int:
    """不需要 Android 的最小 DEX：一个类 + 一个图标类型 + 一个 app 类型。

    只为钉住 `parse_dex` 的三个偏移（字符串池 / type_ids / class_defs）与前缀口径；
    真实 APK 的解析由 CI 每条腿跑。
    """
    strings = [b"Lcom/branchbase/Probe;", b"Landroidx/compose/material/icons/Icons$Filled;"]
    header_size = 0x70
    string_ids_off = header_size
    data_off = string_ids_off + 4 * len(strings)
    # 字符串数据：uleb128(长度) + UTF-8 + NUL
    string_data = b""
    string_offsets = []
    for s in strings:
        string_offsets.append(data_off + len(string_data))
        string_data += bytes([len(s)]) + s + b"\x00"
    type_ids_off = data_off + len(string_data)
    type_ids = struct.pack("<2I", 0, 1)
    class_defs_off = type_ids_off + len(type_ids)
    # 只写 class_defs_size，内容不需要（解析器不读 class_defs 数组）
    total = class_defs_off
    buf = bytearray(total)
    buf[0:8] = b"dex\n035\x00"
    struct.pack_into("<I", buf, 0x20, total)  # file_size
    struct.pack_into("<I", buf, 0x38, len(strings))
    struct.pack_into("<I", buf, 0x3C, string_ids_off)
    struct.pack_into("<I", buf, 0x40, len(strings))
    struct.pack_into("<I", buf, 0x44, type_ids_off)
    struct.pack_into("<I", buf, 0x60, 1)
    for i, off in enumerate(string_offsets):
        struct.pack_into("<I", buf, string_ids_off + i * 4, off)
    buf[data_off : data_off + len(string_data)] = string_data
    buf[type_ids_off : type_ids_off + len(type_ids)] = type_ids

    stats = parse_dex(bytes(buf), "selftest.dex")
    ok = (
        stats.icons_classes == 1
        and stats.app_classes == 1
        and stats.class_defs == 1
    )
    print(f"selftest: icons={stats.icons_classes} app={stats.app_classes} class_defs={stats.class_defs}")
    return 0 if ok else 1


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="APK 体积 / DEX 类数 / baseline profile 统计")
    parser.add_argument("apk", nargs="?", help="APK 路径")
    parser.add_argument("--json", action="store_true", help="输出 JSON（CI 用）")
    parser.add_argument("--require-baseline-profile", action="store_true",
                        help="assets/dexopt/baseline.prof 必须存在（release/perfBeta）")
    parser.add_argument("--max-icons-classes", type=int, default=None,
                        help="androidx.compose.material.icons.* 类型上限（M1 门禁 100）")
    parser.add_argument("--min-total-classes", type=int, default=None,
                        help="class_defs 下限（防 R8 把 App 删空）")
    parser.add_argument("--min-app-classes", type=int, default=None,
                        help="Lcom/branchbase/* 类型下限（混淆后仍会保留 manifest 组件等）")
    parser.add_argument("--self-test", action="store_true", help="不读 APK，只跑 DEX 解析自检")
    args = parser.parse_args(argv)

    if args.self_test:
        return self_test()
    if not args.apk:
        parser.error("需要 APK 路径（或用 --self-test）")

    try:
        stats = analyze(args.apk)
    except (OSError, ValueError, zipfile.BadZipFile) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    if args.json:
        print(json.dumps(stats, ensure_ascii=False, indent=2))
    else:
        print_human(stats)

    failures = []
    if args.require_baseline_profile and stats["baseline_prof_bytes"] is None:
        failures.append("缺少 assets/dexopt/baseline.prof")
    if args.max_icons_classes is not None and stats["icons_classes"] > args.max_icons_classes:
        failures.append(
            f"icons 类数 {stats['icons_classes']} > 上限 {args.max_icons_classes}"
        )
    if args.min_total_classes is not None and stats["class_defs_total"] < args.min_total_classes:
        failures.append(
            f"class_defs {stats['class_defs_total']} < 下限 {args.min_total_classes}"
        )
    if args.min_app_classes is not None and stats["app_classes"] < args.min_app_classes:
        failures.append(
            f"Lcom/branchbase/* {stats['app_classes']} < 下限 {args.min_app_classes}"
        )
    for failure in failures:
        print(f"FAIL: {failure}", file=sys.stderr)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
