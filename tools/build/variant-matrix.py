#!/usr/bin/env python3
"""variant-matrix.py —— 从变体注册表生成 GitHub Actions 矩阵与发布页数据（单一真源）。

背景：发版 workflow 里的 `matrix.include`、发布附件清单、发布页渠道表过去都是手写的。
每次加一个安装包（新渠道 / 新版本 / 带额外模块的 edition）都要同时改 `build-beta.yml`、
`build-release.yml`、签名映射与附件清单，很容易漏一处。本脚本把「有哪些变体、各自的包名 /
签名 / 后缀 / 发布目标」以及「发布页渠道表 / 签名指纹附件名 / 源码包名」收进
`tools/build/variants.json`，workflow 与发布页只消费生成的输出（见 BUILD-NOTES §10.2）。

用法：
  python3 tools/build/variant-matrix.py --check
  python3 tools/build/variant-matrix.py --target compile   # {"include":[...]}
  python3 tools/build/variant-matrix.py --target package
  python3 tools/build/variant-matrix.py --target publish --release beta
  python3 tools/build/variant-matrix.py --target publish --release stable --format files \
    --standard-version 2.0.1-20261204-1503-2861780 --version-name 2.0.1
  python3 tools/build/variant-matrix.py --target publish --release beta --format feed \
    --standard-version 2.0.1-20261204-1503-2861780
  python3 tools/build/variant-matrix.py --target channels --lang zh
  # 两段式发布（Beta）：第一段先发三个渠道，第二段只补 perfBeta
  python3 tools/build/variant-matrix.py --target package --workflow beta --exclude perfBeta
  python3 tools/build/variant-matrix.py --target package --workflow beta --only perfBeta
  python3 tools/build/variant-matrix.py --target publish --release beta --format files \
    --exclude perfBeta --standard-version 2.0.1-20261205-0358-2fae744

字段约定：
  id            注册表主键：发版 workflow 的 `--only` / `--exclude` 与 `matrix.id` 判断都用它。
                **不再是任务名的词干**（B1 起任务词干用 gradleVariant）
  gradleVariant 真实 Gradle 变体名（缺省 = id）：任务词干 —— compile<GradleVariant>Kotlin /
                assemble<GradleVariant>（如 standardRelease / standardDebug）
  channel       人读渠道名（stable / beta / dev / test / perf，对应 channels 注册表）
  edition       产品版本（standard / onnx / mlkit …；必须在顶层 editions 里）
  buildType     debug / release / dev / trial / perfBeta（Gradle build type）
  applicationId 包名；同包名的变体互斥安装
  signing       release / beta（以及未来 enterprise 等；workflow 据此注入 secrets）
  apkSuffix     APK 文件名后缀（"" / -debug / -dev / -test / -perfBeta / -onnx / -onnx-debug）
  publish       {"stable": bool, "beta": bool}：是否进正式版 / Beta 发布页
  modules       该变体包含的 Gradle 模块（信息 + 未来的条件依赖清单）
  engine        引擎实现；目前只有 rust-core
  localMt       可选：端侧翻译引擎（none / onnx-opus / mlkit）

顶层字段：
  abi           APK 的 CPU ABI 段（`arm64-v8a`）：APK 文件名的最后一段、
                `4 verify` 节点的产物定位与 ABI 真实性核对都用它；`app/build.gradle.kts`
                的 `outputFileName` 读的是**同一份注册表**（改了这里，三处一起变）
  editions      edition 目录：双语 label / notes；每条变体的 edition 必须在里面

发布页配置（顶层）：
  channels      渠道目录：标签 / 签名说明 / 备注（双语）+ 是否上发布页渠道表（releaseNotes）
  signatureFiles 各发布页的签名指纹附件名：{发布页: {签名探针: 路径}}
  sourceArchive  源码包名模板（{versionName} 占位；缺省 = 该发布页不带源码包）

退出码：0 成功；2 注册表/参数错误。
"""

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REGISTRY = ROOT / "tools" / "build" / "variants.json"
# gradleVariant：字母开头、只含字母数字（standardDebug / onnxRelease …）；拼错会让任务名悄悄变成另一个变体
GRADLE_VARIANT_RE = re.compile(r"[A-Za-z][A-Za-z0-9]*")
# abi：形如 arm64-v8a / armeabi-v7a / x86_64（小写字母数字与连字符 / 下划线；它会进文件名）
ABI_RE = re.compile(r"[a-z0-9][a-z0-9_-]*")
REQUIRED = [
    "id",
    "channel",
    "edition",
    "buildType",
    "outputSubdir",
    "applicationId",
    "signing",
    "apkSuffix",
    "publish",
    "modules",
    "engine",
    "workflows",
    "signatureProbe",
]
RELEASES = ("stable", "beta")
LANGS = ("en", "zh")
LOCAL_MT = ("none", "onnx-opus", "mlkit")
CHANNEL_TABLE_HEADERS = {
    "en": ("| Channel | Package | Signing | Notes |", "|---|---|---|---|"),
    "zh": ("| 渠道 | 包名 | 签名 | 说明 |", "|---|---|---|---|"),
}


def fail(message):
    print(f"variants: {message}", file=sys.stderr)
    raise SystemExit(2)


def cap(name):
    return name[:1].upper() + name[1:]


def gradle_variant(variant):
    """任务词干用的真实 Gradle 变体名（缺省 = id）。"""
    return variant.get("gradleVariant") or variant["id"]


def load_registry(path):
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        fail(f"读取 {path} 失败：{exc}")
    if data.get("schema") != 1:
        fail(f"不支持的 schema={data.get('schema')}（当前只认 1）")
    variants = data.get("variants")
    if not isinstance(variants, list) or not variants:
        fail("variants 必须是非空数组")
    return data


def validate_bilingual_block(where, block, field):
    if not isinstance(block, dict):
        fail(f"{where}.{field} 必须是对象")
    for lang in LANGS:
        text = block.get(lang)
        if not isinstance(text, str) or not text.strip():
            fail(f"{where}.{field}.{lang} 必须是非空字符串")


def validate_channels(channels, variants):
    if not isinstance(channels, dict) or not channels:
        fail("channels 必须是非空对象（发布页渠道表）")
    used = {}
    for variant in variants:
        channel = variant["channel"]
        if channel not in channels:
            fail(f"变体 {variant['id']} 的 channel「{channel}」不在 channels 注册表")
        # 渠道表一行只写一个包名 / 一个签名说明：**同一渠道的同一 edition** 必须一致，否则表会撒谎。
        # 键里带 edition（规格 §3.3）：onnx 的 Beta 包名是 `com.branchbase.onnx.beta`，
        # 与标准版的 `com.branchbase.beta` 本来就该不同 —— 它们是两个能并排安装的包。
        key = (channel, variant["edition"])
        value = (variant["applicationId"], variant["signing"])
        if key in used and used[key] != value:
            fail(
                f"channel「{channel}」的 edition「{variant['edition']}」applicationId / signing 不一致："
                f"{used[key]} vs {value}"
            )
        used[key] = value
    for channel in channels:
        where = f"channels.{channel}"
        entry = channels[channel]
        if not isinstance(entry, dict):
            fail(f"{where} 必须是对象")
        for field in ("label", "signing", "notes"):
            validate_bilingual_block(where, entry.get(field), field)
        if not isinstance(entry.get("releaseNotes"), bool):
            fail(f"{where}.releaseNotes 必须是布尔")
        if not any(key[0] == channel for key in used):
            fail(f"{where} 没有对应变体（删掉渠道或补一个变体）")


def validate_editions(editions, variants):
    """顶层 editions 目录 + 每条变体的 edition 必须在里面（规格 §3.2 / §3.3）。"""
    if not isinstance(editions, dict) or not editions:
        fail("editions 必须是非空对象（edition 目录：双语 label / notes）")
    for name, entry in editions.items():
        where = f"editions.{name}"
        if not isinstance(entry, dict):
            fail(f"{where} 必须是对象")
        for field in ("label", "notes"):
            validate_bilingual_block(where, entry.get(field), field)
    for variant in variants:
        if variant["edition"] not in editions:
            fail(
                f"变体 {variant['id']} 的 edition「{variant['edition']}」不在顶层 editions 里"
                f"（现有：{sorted(editions)}）"
            )


def validate_publish_config(data, variants):
    signature_files = data.get("signatureFiles")
    if not isinstance(signature_files, dict) or not signature_files:
        fail("signatureFiles 必须是非空对象（各发布页的签名指纹附件名）")
    for release in RELEASES:
        mapping = signature_files.get(release)
        if not isinstance(mapping, dict) or not mapping:
            fail(f"signatureFiles.{release} 必须是非空对象")
        published = [v for v in variants if v["publish"][release]]
        if not published:
            fail(f"发布页 {release} 没有变体（publish.{release} 全为 false）")
        # 同一发布页内 apkSuffix 必须唯一：附件名 = Branchbase-<标准版本号><apkSuffix>-<abi>.apk，
        # 撞了后缀就是两个变体抢同一个文件名（规格 §3.3）。
        seen = {}
        for variant in published:
            suffix = variant["apkSuffix"]
            if suffix in seen:
                fail(
                    f"发布页 {release} 的 apkSuffix「{suffix}」重复："
                    f"{seen[suffix]} 与 {variant['id']}（附件会抢同一个文件名）"
                )
            seen[suffix] = variant["id"]
        probes = []
        for variant in published:
            probe = variant["signatureProbe"]
            if probe and probe not in probes:
                probes.append(probe)
        for probe in probes:
            path = mapping.get(probe)
            if not isinstance(path, str) or not path.strip():
                fail(
                    f"signatureFiles.{release}.{probe} 缺失："
                    f"发布页 {release} 有变体（{', '.join(v['id'] for v in published if v['signatureProbe'] == probe)}）"
                    f"会生成 {probe} 签名指纹"
                )
    source_archive = data.get("sourceArchive", {})
    if not isinstance(source_archive, dict):
        fail("sourceArchive 必须是对象")
    for release, pattern in source_archive.items():
        if release not in RELEASES:
            fail(f"sourceArchive 只认 {' / '.join(RELEASES)}：{release}")
        if not isinstance(pattern, str) or "{versionName}" not in pattern:
            fail(f"sourceArchive.{release} 必须含 {{versionName}} 占位：{pattern}")


def validate(data):
    abi = data.get("abi")
    if not isinstance(abi, str) or not ABI_RE.fullmatch(abi):
        fail(f"顶层 abi 非法：{abi!r}（形如 arm64-v8a / x86_64；APK 文件名与核对节点都用它）")
    variants = data["variants"]
    ids = set()
    app_ids = {}
    for index, variant in enumerate(variants):
        where = f"variants[{index}]"
        for key in REQUIRED:
            if key not in variant:
                fail(f"{where} 缺少字段 {key}")
        if variant["id"] in ids:
            fail(f"{where} id 重复：{variant['id']}")
        ids.add(variant["id"])
        publish = variant["publish"]
        if not isinstance(publish, dict) or not publish:
            fail(f"{where} publish 必须是非空对象")
        for key in ("stable", "beta"):
            if key not in publish:
                fail(f"{where} publish 缺少 {key}")
            if not isinstance(publish[key], bool):
                fail(f"{where} publish.{key} 必须是布尔")
        if not variant["modules"]:
            fail(f"{where} modules 不能为空")
        subdir = variant["outputSubdir"]
        if not isinstance(subdir, str) or not subdir or ".." in subdir:
            fail(f"{where} outputSubdir 非法：{subdir}")
        gradle_name = variant.get("gradleVariant")
        if gradle_name is not None and (
            not isinstance(gradle_name, str) or not GRADLE_VARIANT_RE.fullmatch(gradle_name)
        ):
            fail(f"{where} gradleVariant 非法：{gradle_name}（只认字母开头的字母数字，如 standardDebug）")
        workflows = variant["workflows"]
        if not isinstance(workflows, list) or not workflows:
            fail(f"{where} workflows 必须是非空数组")
        for name in workflows:
            if name not in ("stable", "beta"):
                fail(f"{where} workflows 只认 stable / beta：{name}")
        probe = variant["signatureProbe"]
        if probe not in ("", "release", "beta"):
            fail(f"{where} signatureProbe 只认 '' / release / beta：{probe}")
        local_mt = variant.get("localMt")
        if local_mt is not None and local_mt not in LOCAL_MT:
            fail(f"{where} localMt 只认 {' / '.join(LOCAL_MT)}：{local_mt}")
        app_id = variant["applicationId"]
        if app_id in app_ids:
            # 同包名可以并存（正式版 / Beta 共用一个包名是历史约定），但必须同签名；
            # 不同签名同包名会导致必须卸载才能切换（见 BUILD-NOTES §二）。
            if app_ids[app_id] != variant["signing"]:
                fail(
                    f"{where} 包名 {app_id} 的签名 {variant['signing']} "
                    f"与已有变体 {app_ids[app_id]} 不一致"
                )
        else:
            app_ids[app_id] = variant["signing"]
    validate_channels(data.get("channels"), variants)
    validate_editions(data.get("editions"), variants)
    validate_publish_config(data, variants)


def compile_entry(variant, abi):
    stem = cap(gradle_variant(variant))
    return {
        "id": variant["id"],
        "abi": abi,
        "channel": variant["channel"],
        "edition": variant["edition"],
        "buildType": variant["buildType"],
        "signing": variant["signing"],
        "applicationId": variant["applicationId"],
        "apkSuffix": variant["apkSuffix"],
        "signatureProbe": variant["signatureProbe"],
        "tasks": (
            f":app:compile{stem}Kotlin "
            f":app:merge{stem}Resources "
            f":app:merge{stem}JniLibFolders"
        ),
        # 模块层交接物（versionCode 538）：R8 变体（release / perfBeta）用 Release 模块层，其余用 Debug。
        # 集成腿按它下载 `mod-<modLayer>.tgz`，不在 YAML 里手写变体名。
        "modLayer": "rel" if variant["buildType"] in ("release", "perfBeta") else "dbg",
    }


def package_entry(variant, abi):
    return {
        "id": variant["id"],
        "abi": abi,
        "channel": variant["channel"],
        "edition": variant["edition"],
        "buildType": variant["buildType"],
        "signing": variant["signing"],
        "applicationId": variant["applicationId"],
        "apkSuffix": variant["apkSuffix"],
        "signatureProbe": variant["signatureProbe"],
        "task": f"assemble{cap(gradle_variant(variant))}",
        "outDir": variant["outputSubdir"],
        # R8 mapping 的输出目录名 = Gradle 变体名（`outputs/mapping/<gradleVariant>/mapping.txt`），
        # 与 APK 的 `<edition>/<buildType>` 子目录不是同一个口径，package 腿按它取 mapping.txt。
        "gradleVariant": gradle_variant(variant),
    }


def publish_entry(variant, abi):
    return {
        "id": variant["id"],
        "abi": abi,
        "channel": variant["channel"],
        "edition": variant["edition"],
        "signing": variant["signing"],
        "applicationId": variant["applicationId"],
        "apkSuffix": variant["apkSuffix"],
        "signatureProbe": variant["signatureProbe"],
    }


def select(variants, all_ids, only, exclude):
    """按变体 id 过滤（两段式发布用）。未知 id 直接失败，避免拼错时悄悄少发一个渠道。"""
    if only:
        wanted = [x.strip() for x in only.split(",") if x.strip()]
        unknown = [w for w in wanted if w not in all_ids]
        if unknown:
            fail(f"--only 里有注册表里没有的变体：{unknown}（现有：{sorted(all_ids)}）")
        variants = [v for v in variants if v["id"] in wanted]
    if exclude:
        drop = [x.strip() for x in exclude.split(",") if x.strip()]
        unknown = [d for d in drop if d not in all_ids]
        if unknown:
            fail(f"--exclude 里有注册表里没有的变体：{unknown}（现有：{sorted(all_ids)}）")
        variants = [v for v in variants if v["id"] not in drop]
    return variants


def publish_files(data, release, standard_version, version_name, only=None, exclude=None):
    """发布附件清单（顺序即发布页顺序）：APK → 签名指纹 → 源码包。"""
    published = [v for v in data["variants"] if v["publish"][release]]
    published = select(
        published, {v["id"] for v in data["variants"]}, only, exclude
    )
    files = [
        f"Branchbase-{standard_version}{v['apkSuffix']}-{data['abi']}.apk"
        for v in published
    ]
    probes = []
    for variant in published:
        probe = variant["signatureProbe"]
        if probe and probe not in probes:
            probes.append(probe)
    for probe in probes:
        files.append(data["signatureFiles"][release][probe])
    pattern = data.get("sourceArchive", {}).get(release)
    if pattern:
        if not version_name:
            fail(f"--version-name 必填：发布页 {release} 的源码包名含 {pattern}")
        files.append(pattern.replace("{versionName}", version_name))
    return files


def feed_entries(data, release, standard_version, only=None, exclude=None):
    """更新清单（feed）的条目：每个上发布页的包一行（JSON 数组）。

    轨道由发布页决定：正式发布 = stable，Beta 预发布 = prerelease
    （规格 docs/specs/update-feed-design.md §3.3）。包名 / 渠道 / 签名 / APK 文件名都取自
    注册表，写清单的脚本（tools/build/feed-update.py）不自己拼名字。
    """
    published = [v for v in data["variants"] if v["publish"][release]]
    published = select(
        published, {v["id"] for v in data["variants"]}, only, exclude
    )
    track = "stable" if release == "stable" else "prerelease"
    return [
        {
            "applicationId": v["applicationId"],
            "channel": v["channel"],
            "edition": v["edition"],
            "signing": v["signing"],
            "track": track,
            "file": f"Branchbase-{standard_version}{v['apkSuffix']}-{data['abi']}.apk",
        }
        for v in published
    ]


def channels_table(data, lang):
    """发布页渠道表：按注册表顺序，只出 releaseNotes=true 的渠道。"""
    header, separator = CHANNEL_TABLE_HEADERS[lang]
    print(header)
    print(separator)
    variants = data["variants"]
    for channel, entry in data["channels"].items():
        if not entry["releaseNotes"]:
            continue
        package = next(v["applicationId"] for v in variants if v["channel"] == channel)
        print(
            f"| {entry['label'][lang]} | `{package}` | "
            f"{entry['signing'][lang]} | {entry['notes'][lang]} |"
        )


def emit(entries):
    print(json.dumps({"include": entries}, ensure_ascii=False, separators=(",", ":")))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="只校验注册表")
    parser.add_argument(
        "--target",
        choices=["compile", "package", "publish", "channels"],
        default="compile",
        help="生成哪一段（channels = 发布页渠道表）",
    )
    parser.add_argument(
        "--format",
        choices=["matrix", "files", "feed"],
        default="matrix",
        help=(
            "publish 的产物：matrix（默认，JSON 矩阵）/ files（附件清单，一行一个）/ "
            "feed（更新清单条目，JSON 数组）"
        ),
    )
    parser.add_argument(
        "--release",
        choices=RELEASES,
        default="stable",
        help="--target publish 时按哪个发布页筛选",
    )
    parser.add_argument(
        "--workflow",
        choices=["stable", "beta"],
        default="stable",
        help="按哪个发版 workflow 筛选 compile/package 变体",
    )
    parser.add_argument(
        "--lang",
        choices=LANGS,
        default="en",
        help="--target channels 的表头语言",
    )
    parser.add_argument(
        "--standard-version",
        default="",
        help="--format files 必填：Branchbase-<标准版本号><apkSuffix>.apk",
    )
    parser.add_argument(
        "--version-name",
        default="",
        help="--format files：源码包名里的 versionName",
    )
    parser.add_argument("--registry", default=str(REGISTRY))
    parser.add_argument(
        "--only",
        default="",
        help="只保留这些变体 id（逗号分隔）；未知 id 直接失败",
    )
    parser.add_argument(
        "--exclude",
        default="",
        help="排除这些变体 id（逗号分隔）；未知 id 直接失败",
    )
    args = parser.parse_args()

    data = load_registry(Path(args.registry))
    validate(data)

    if args.check:
        print(
            f"✅ variants.json 合法：{len(data['variants'])} 个变体 / "
            f"{len(data['channels'])} 个渠道 / {len(RELEASES)} 个发布页"
        )
        return 0

    if args.target == "channels":
        if args.format != "matrix":
            fail("--target channels 不支持 --format（渠道表固定输出 markdown）")
        channels_table(data, args.lang)
        return 0

    if args.format == "files":
        if args.target != "publish":
            fail("--format files 只用于 --target publish")
        if not args.standard_version:
            fail("--format files 必填 --standard-version")
        for line in publish_files(
            data,
            args.release,
            args.standard_version,
            args.version_name,
            args.only,
            args.exclude,
        ):
            print(line)
        return 0

    if args.format == "feed":
        if args.target != "publish":
            fail("--format feed 只用于 --target publish")
        if not args.standard_version:
            fail("--format feed 必填 --standard-version")
        print(
            json.dumps(
                feed_entries(
                    data,
                    args.release,
                    args.standard_version,
                    args.only,
                    args.exclude,
                ),
                ensure_ascii=False,
                separators=(",", ":"),
            )
        )
        return 0

    if args.target == "publish":
        enabled = [v for v in data["variants"] if v["publish"][args.release]]
    else:
        enabled = [v for v in data["variants"] if args.workflow in v["workflows"]]
    enabled = select(
        enabled, {v["id"] for v in data["variants"]}, args.only, args.exclude
    )
    if not enabled:
        fail(
            f"没有匹配的变体（target={args.target} "
            f"workflow={args.workflow} release={args.release}）"
        )
    if args.target == "compile":
        emit([compile_entry(v, data["abi"]) for v in enabled])
    elif args.target == "package":
        emit([package_entry(v, data["abi"]) for v in enabled])
    else:
        emit([publish_entry(v, data["abi"]) for v in enabled])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
