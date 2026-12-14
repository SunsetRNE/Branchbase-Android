#!/usr/bin/env python3
"""export-opus-mt.py —— 从 Helsinki-NLP 基座导出 opus-mt（en↔zh）的 int8 ONNX，并生成 models.json / NOTICE。

用法（需要 torch + optimum[onnxruntime] + sentencepiece；纯 CPU 即可，不联网发请求之外没有别的副作用）：

    python3 tools/models/export-opus-mt.py --out /path/to/out
    python3 tools/models/export-opus-mt.py --out /path/to/out --only en-zh        # 只导一个方向
    python3 tools/models/export-opus-mt.py --out /path/to/out --revision-en-zh 408d9bc4…

⚠️ **环境里不要装 `accelerate`**。装了它，导出时会把 lm_head 与词嵌入「去重」成
`Transpose(共享权重)`；量化器认不出这是常量，lm_head 就变成**运行时**动态量化（每步把 33 MB 的
权重重新量化一遍），解码器从约 93 MB 变成约 193 MB。脚本导出后会检查这一点并直接失败。
不装时 lm_head 的权重是一份独立的 int8 常量（约 33 MB）：一个方向约 148 MB，
比 Xenova 那份（约 115 MB）大，但换来的好处是解码时**没有**每步转置 33 MB 嵌入的开销
（ORT 不在 `If` 子图里做常量折叠）—— 容器实测每 token 约 5 ms，Xenova 那份约 16 ms。

为什么自己导出（规格 `docs/specs/local-translation-editions-design.md` §5.3 / D10）：
Xenova 的 ONNX 转换仓库元数据里**没有 license 标签**，转发它的文件会把「许可声明缺失」一起带进来；
Helsinki-NLP 基座的 model card 写明了许可，按基座导出并保留署名，许可链才看得清。
⚠️ 两个方向的许可**不一样**（脚本运行时从 model card 读，不写死）：`opus-mt-en-zh` 是 Apache-2.0，
`opus-mt-zh-en` 是 CC-BY-4.0（署名 + 标明改动）。两者都允许再分发与改编，见 NOTICE。

产物（每个方向一个目录；文件名与 `:translate-onnx` 的 `OpusMtModel` 约定逐字一致）：

    <out>/<模型 id>/encoder_model_int8.onnx
    <out>/<模型 id>/decoder_model_merged_int8.onnx
    <out>/<模型 id>/source.spm
    <out>/<模型 id>/vocab.json
    <out>/models.json          清单（应用按它下载、按 SHA-256 校验；`ModelManifest.parse` 认的形状）
    <out>/NOTICE               署名、许可与导出说明（随权重一起发布）
    <out>/export-record.json   基座 commit / 许可 / 工具版本 / 量化配置 / 产物 SHA-256（可复算）

发布时把每个目录里的四个文件按 `<模型 id>-<文件名>` 平铺上传到 GitHub Release `models-onnx-v1`
（Release 资产没有目录层级），连同 `models.json` 与 `NOTICE`；清单里的 URL 就是这些资产地址。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import shutil
import sys
import tempfile
from datetime import datetime, timezone
from importlib import metadata
from pathlib import Path

# 模型 id / 语言码与 `:translate-onnx` 的 `ModelDirection` 逐字一致。
DIRECTIONS = (
    {"key": "en-zh", "id": "opus-mt-en-zh", "base": "Helsinki-NLP/opus-mt-en-zh", "from": "en", "to": "zh-CN"},
    {"key": "zh-en", "id": "opus-mt-zh-en", "base": "Helsinki-NLP/opus-mt-zh-en", "from": "zh-CN", "to": "en"},
)
ONNX_FILES = ("encoder_model_int8.onnx", "decoder_model_merged_int8.onnx")
TOKENIZER_FILES = ("source.spm", "vocab.json")
# 量化哪些算子：与 B0 真机实测过的那份 int8 模型同一口径（MatMul 的权重 int8、嵌入 Gather 的权重 uint8）——
# 换了口径，体积 / 速度 / 质量都要重新实测。
QUANT_OPS = ("MatMul", "Gather")
DEFAULT_RELEASE_BASE = "https://github.com/SunsetRNE/Branchbase-Android/releases/download/models-onnx-v1"
TOOLS = ("torch", "optimum", "optimum-onnx", "transformers", "onnx", "onnxruntime", "sentencepiece", "numpy", "accelerate")


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def tool_versions() -> dict[str, str]:
    versions = {}
    for name in TOOLS:
        try:
            versions[name] = metadata.version(name)
        except metadata.PackageNotFoundError:
            versions[name] = "unknown"
    return versions


def assert_static_quantization(path: Path) -> None:
    """量化后的文件里不许留着没量化的大权重（≥ 3000 万元素的 float 常量）。

    正常情况下唯一的 65001×512 常量已经被量化成 int8 / uint8。还会剩下 float 的只可能是
    「装了 accelerate，lm_head 与词嵌入被去重成 Transpose(共享权重)」那条路 —— 那时量化器把
    lm_head 当成运行时激活来量化。详见文件头。
    """
    import onnx
    from onnx import numpy_helper

    model = onnx.load(path)
    leftovers = [
        t.name
        for t in model.graph.initializer
        if t.data_type == 1 and numpy_helper.to_array(t).size >= 30_000_000
    ]
    if leftovers:
        raise SystemExit(
            f"{path.name} 里还留着未量化的大权重 {leftovers}："
            "环境里装了 accelerate（lm_head 与词嵌入被去重成 Transpose，量化器认不出常量）。"
            "请在没装 accelerate 的环境里重新导出（pip uninstall accelerate）。"
        )


def quantization_config():
    """动态量化（QOperator / IntegerOps）：激活 uint8 非对称、权重 int8 对称、逐张量。"""
    from optimum.onnxruntime.configuration import QuantFormat, QuantizationConfig, QuantizationMode, QuantType

    return QuantizationConfig(
        is_static=False,
        format=QuantFormat.QOperator,
        mode=QuantizationMode.IntegerOps,
        activations_dtype=QuantType.QUInt8,
        activations_symmetric=False,
        weights_dtype=QuantType.QInt8,
        weights_symmetric=True,
        per_channel=False,
        reduce_range=False,
        nodes_to_quantize=[],
        nodes_to_exclude=[],
        operators_to_quantize=list(QUANT_OPS),
    )


def resolve_base(base: str, revision: str | None) -> tuple[str, str]:
    """返回（commit sha，model card 上的许可标签）。不钉 revision 时取 main 当前提交并记下来。"""
    from huggingface_hub import model_info

    info = model_info(base, revision=revision or "main")
    license_tags = [t.split(":", 1)[1] for t in (info.tags or []) if t.startswith("license:")]
    if not license_tags:
        raise SystemExit(f"{base} 的 model card 没有 license 标签 —— 不能在不知道许可的情况下导出再分发")
    return info.sha, license_tags[0]


def export_direction(direction: dict, out_root: Path, revision: str | None, cache_dir: str | None) -> dict:
    from huggingface_hub import hf_hub_download
    from optimum.onnxruntime import ORTModelForSeq2SeqLM, ORTQuantizer

    base = direction["base"]
    sha, license_tag = resolve_base(base, revision)
    print(f"[{direction['id']}] 基座 {base}@{sha[:12]}（license: {license_tag}）", flush=True)

    out_dir = out_root / direction["id"]
    if out_dir.exists():
        shutil.rmtree(out_dir)
    out_dir.mkdir(parents=True)

    with tempfile.TemporaryDirectory(dir=out_root, prefix=f".export-{direction['key']}-") as tmp:
        tmp_path = Path(tmp)
        kwargs = {"revision": sha, "export": True, "cache_dir": cache_dir}
        # use_merged=True ⇒ 解码器导出成**一个** merged 模型（`use_cache_branch` + past/present），
        # 与 App 的推理口径一致；不传它时 optimum 只导出 `decoder_model.onnx` + `decoder_with_past_model.onnx` 两个。
        model = ORTModelForSeq2SeqLM.from_pretrained(base, use_merged=True, use_cache=True, **kwargs)
        model.save_pretrained(tmp_path)
        exported = sorted(p.name for p in tmp_path.glob("*.onnx"))
        for required in ("encoder_model.onnx", "decoder_model_merged.onnx"):
            if required not in exported:
                raise SystemExit(f"导出目录里没有 {required}（实际：{exported}）")
        print(f"[{direction['id']}] 导出完成：{exported}", flush=True)

        # 量化：ORTQuantizer 一次只认一个 ONNX 文件（"does not support multi-file quantization"），
        # 所以两个文件各建一个实例，输出到同一个目录。
        quantized_dir = tmp_path / "quantized"
        for name in ("encoder_model.onnx", "decoder_model_merged.onnx"):
            quantizer = ORTQuantizer.from_pretrained(tmp_path, file_name=name)
            quantizer.quantize(quantization_config(), save_dir=quantized_dir, file_suffix="int8")
            del quantizer
            assert_static_quantization(quantized_dir / f"{name[:-5]}_int8.onnx")
            print(f"[{direction['id']}] 量化完成：{name} → {name[:-5]}_int8.onnx", flush=True)
        for name in ONNX_FILES:
            shutil.copyfile(quantized_dir / name, out_dir / name)
        del model

    for name in TOKENIZER_FILES:
        source = hf_hub_download(base, name, revision=sha, cache_dir=cache_dir)
        shutil.copyfile(source, out_dir / name)

    files = []
    for name in (*ONNX_FILES, *TOKENIZER_FILES):
        path = out_dir / name
        files.append({"name": name, "bytes": path.stat().st_size, "sha256": sha256(path)})
        print(f"[{direction['id']}] {name}: {files[-1]['bytes']:,} B  sha256={files[-1]['sha256']}", flush=True)
    return {
        "id": direction["id"],
        "from": direction["from"],
        "to": direction["to"],
        "base": base,
        "revision": sha,
        "license": license_tag,
        "exported_onnx_files": exported,
        "files": files,
    }


def asset_name(model_id: str, file_name: str) -> str:
    return f"{model_id}-{file_name}"


def write_manifest(records: list[dict], out_root: Path, release_base: str) -> Path:
    models = []
    for record in records:
        models.append(
            {
                "id": record["id"],
                "from": record["from"],
                "to": record["to"],
                "quant": "int8",
                "files": [
                    {
                        "name": f["name"],
                        "bytes": f["bytes"],
                        "sha256": f["sha256"],
                        # 镜像列表：按顺序尝试（首版只有主地址）
                        "urls": [f"{release_base}/{asset_name(record['id'], f['name'])}"],
                    }
                    for f in record["files"]
                ],
            }
        )
    path = out_root / "models.json"
    path.write_text(json.dumps({"schema": 1, "models": models}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return path


def write_notice(records: list[dict], out_root: Path, versions: dict[str, str]) -> Path:
    lines = [
        "opus-mt en<->zh ONNX weights (int8)",
        "===================================",
        "",
        "These files are derivative works of the Helsinki-NLP OPUS-MT models, exported and quantized",
        "to int8 ONNX by the Branchbase-Android project (tools/models/export-opus-mt.py).",
        "",
    ]
    for record in records:
        lines += [
            f"- {record['id']}: derived from {record['base']} (commit {record['revision']})",
            f"  License as declared by the base model card: {record['license'].upper()}",
            f"  Base model: https://huggingface.co/{record['base']}",
        ]
    lines += [
        "",
        "Developed by: Language Technology Research Group at the University of Helsinki.",
        "Training data: OPUS / Tatoeba-Challenge (see the base model cards).",
        "",
        "Changes made by this project: exported to ONNX (encoder + merged decoder with KV cache)",
        "and quantized with dynamic int8 quantization; the tokenizer files (source.spm, vocab.json)",
        "are copied unchanged from the base repositories.",
        "",
        "If the base model card declares CC-BY-4.0, the CC BY 4.0 terms apply to the corresponding",
        "files and this NOTICE is the attribution required by that license:",
        "https://creativecommons.org/licenses/by/4.0/",
        "",
        f"Export tools: torch {versions['torch']}, optimum {versions['optimum']}, optimum-onnx {versions['optimum-onnx']},",
        f"transformers {versions['transformers']}, onnx {versions['onnx']}, onnxruntime {versions['onnxruntime']}.",
        f"Quantization: dynamic (QOperator / IntegerOps), activations uint8, weights int8, operators: {', '.join(QUANT_OPS)}.",
        "",
        "Citation (base models):",
        "  Jörg Tiedemann and Santhosh Thottingal. 2020. OPUS-MT — Building open translation services for",
        "  the World. In Proceedings of the 22nd Annual Conference of the European Association for Machine",
        "  Translation (EAMT). Lisbon, Portugal.",
        "",
        "中文说明：这些文件是 Helsinki-NLP OPUS-MT 基座模型的衍生作品，由本项目导出并量化为 int8 ONNX；",
        "许可以各基座 model card 的声明为准（两个方向不同，见上），署名与改动说明即本文件。",
        "",
    ]
    path = out_root / "NOTICE"
    path.write_text("\n".join(lines), encoding="utf-8")
    return path


def write_record(records: list[dict], out_root: Path, release_base: str, versions: dict[str, str]) -> Path:
    record = {
        "generated_by": "tools/models/export-opus-mt.py",
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "release_base": release_base,
        "tool_versions": versions,
        "quantization": {
            "is_static": False,
            "format": "QOperator",
            "mode": "IntegerOps",
            "activations_dtype": "QUInt8",
            "weights_dtype": "QInt8",
            "per_channel": False,
            "reduce_range": False,
            "operators_to_quantize": list(QUANT_OPS),
        },
        "models": records,
    }
    path = out_root / "export-record.json"
    path.write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return path


def main() -> int:
    parser = argparse.ArgumentParser(description="从 Helsinki-NLP 基座导出 opus-mt int8 ONNX 并生成清单 / NOTICE")
    parser.add_argument("--out", required=True, help="输出目录（模型权重不进仓库，放仓库外）")
    parser.add_argument("--only", choices=[d["key"] for d in DIRECTIONS], help="只导一个方向")
    parser.add_argument("--revision-en-zh", help="钉住 opus-mt-en-zh 的基座 commit（缺省取 main 并记录）")
    parser.add_argument("--revision-zh-en", help="钉住 opus-mt-zh-en 的基座 commit（缺省取 main 并记录）")
    parser.add_argument("--release-base", default=DEFAULT_RELEASE_BASE, help="清单里 URL 的前缀（Release 资产地址）")
    parser.add_argument("--cache-dir", help="Hugging Face 缓存目录（缺省用默认位置）")
    args = parser.parse_args()

    out_root = Path(args.out).resolve()
    out_root.mkdir(parents=True, exist_ok=True)
    pinned = {"en-zh": args.revision_en_zh, "zh-en": args.revision_zh_en}
    selected = [d for d in DIRECTIONS if args.only in (None, d["key"])]

    versions = tool_versions()
    records = [export_direction(d, out_root, pinned[d["key"]], args.cache_dir) for d in selected]

    if args.only:
        print("只导了一个方向：models.json / NOTICE / export-record.json 只写了这一半，发布前要两个方向一起导", file=sys.stderr)
    manifest = write_manifest(records, out_root, args.release_base.rstrip("/"))
    notice = write_notice(records, out_root, versions)
    record_path = write_record(records, out_root, args.release_base.rstrip("/"), versions)
    total = sum(f["bytes"] for r in records for f in r["files"])
    print(f"完成：{len(records)} 个方向，合计 {total:,} B；清单 {manifest}，署名 {notice}，导出记录 {record_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
