#!/usr/bin/env python3
"""variant-matrix.py —— 从变体注册表生成 GitHub Actions 矩阵（单一真源）。

背景：发版 workflow 里的 `matrix.include` 现在是手写的。每次加一个安装包（新渠道 / 新版本
/ 带额外模块的 edition）都要同时改 `build-beta.yml`、`build-release.yml`、签名映射与附件清单，
很容易漏一处。本脚本把「有哪些变体、各自的包名 / 签名 / 后缀 / 发布目标」收进
`tools/build/variants.json`，workflow 只消费生成的 JSON。

用法：
  python3 tools/build/variant-matrix.py --check
  python3 tools/build/variant-matrix.py --target compile   # {"include":[...]}
  python3 tools/build/variant-matrix.py --target package
  python3 tools/build/variant-matrix.py --target publish --release beta

字段约定：
  id            Gradle 变体名（也是任务名的词干：compileReleaseKotlin / assembleRelease）
  channel       人读渠道名（stable / beta / dev / test / perf）
  edition       产品版本（standard / lite / enterprise；未来加差异模块时用）
  buildType     debug / release / dev / trial / perfBeta（Gradle build type）
  applicationId 包名；同包名的变体互斥安装
  signing       release / beta（以及未来 enterprise 等；workflow 据此注入 secrets）
  apkSuffix     APK 文件名后缀（"" / -debug / -dev / -test / -perfBeta）
  publish       {"stable": bool, "beta": bool}：是否进正式版 / Beta 发布页
  modules       该变体包含的 Gradle 模块（信息 + 未来的条件依赖清单）
  engine        引擎实现；目前只有 rust-core

退出码：0 成功；2 注册表/参数错误。
"""

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REGISTRY = ROOT / "tools" / "build" / "variants.json"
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


def fail(message):
    print(f"variants: {message}", file=sys.stderr)
    raise SystemExit(2)


def cap(name):
    return name[:1].upper() + name[1:]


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
    return variants


def validate(variants):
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
        workflows = variant["workflows"]
        if not isinstance(workflows, list) or not workflows:
            fail(f"{where} workflows 必须是非空数组")
        for name in workflows:
            if name not in ("stable", "beta"):
                fail(f"{where} workflows 只认 stable / beta：{name}")
        probe = variant["signatureProbe"]
        if probe not in ("", "release", "beta"):
            fail(f"{where} signatureProbe 只认 '' / release / beta：{probe}")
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


def compile_entry(variant):
    return {
        "id": variant["id"],
        "channel": variant["channel"],
        "edition": variant["edition"],
        "signing": variant["signing"],
        "applicationId": variant["applicationId"],
        "apkSuffix": variant["apkSuffix"],
        "signatureProbe": variant["signatureProbe"],
        "tasks": (
            f":app:compile{cap(variant['id'])}Kotlin "
            f":app:merge{cap(variant['id'])}Resources "
            f":app:merge{cap(variant['id'])}JniLibFolders"
        ),
    }


def package_entry(variant):
    return {
        "id": variant["id"],
        "channel": variant["channel"],
        "edition": variant["edition"],
        "signing": variant["signing"],
        "applicationId": variant["applicationId"],
        "apkSuffix": variant["apkSuffix"],
        "signatureProbe": variant["signatureProbe"],
        "task": f"assemble{cap(variant['id'])}",
        "outDir": variant["outputSubdir"],
    }


def emit(entries):
    print(json.dumps({"include": entries}, ensure_ascii=False, separators=(",", ":")))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="只校验注册表")
    parser.add_argument(
        "--target",
        choices=["compile", "package", "publish"],
        default="compile",
        help="生成哪一段矩阵",
    )
    parser.add_argument(
        "--release",
        choices=["stable", "beta"],
        default="stable",
        help="--target publish 时按哪个发布页筛选",
    )
    parser.add_argument(
        "--workflow",
        choices=["stable", "beta"],
        default="stable",
        help="按哪个发版 workflow 筛选 compile/package 变体",
    )
    parser.add_argument("--registry", default=str(REGISTRY))
    args = parser.parse_args()

    variants = load_registry(Path(args.registry))
    validate(variants)

    if args.check:
        print(f"✅ variants.json 合法：{len(variants)} 个变体")
        return 0

    if args.target == "publish":
        enabled = [v for v in variants if v["publish"][args.release]]
    else:
        enabled = [v for v in variants if args.workflow in v["workflows"]]
    if not enabled:
        fail(f"没有匹配的变体（target={args.target} workflow={args.workflow} release={args.release}）")
    if args.target == "compile":
        emit([compile_entry(v) for v in enabled])
    elif args.target == "package":
        emit([package_entry(v) for v in enabled])
    else:
        emit(
            [
                {
                    "id": v["id"],
                    "channel": v["channel"],
                    "edition": v["edition"],
                    "signing": v["signing"],
                    "applicationId": v["applicationId"],
                    "apkSuffix": v["apkSuffix"],
                    "signatureProbe": v["signatureProbe"],
                }
                for v in enabled
            ]
        )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
