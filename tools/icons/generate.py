#!/usr/bin/env python3
"""重新生成 `ui-kit/src/main/java/com/branchbase/uikit/icons/BranchbaseIcons.kt`。

## 为什么需要它

versionCode 408 把 `androidx.compose.material:material-icons-extended` 换成了本地的
`BranchbaseIcons`：上游那份「图标全家桶」为 11,105 个图标各生成一个类，debug 包一个都裁不掉
（M1 门禁要求 `androidx.compose.material.icons.*` 的类数 < 100）。本 App 实际用到 119 个
`(档位, 名字)`，所以改成「用到什么就搬什么」：几何数据逐字取自上游的**同一份源码**，
搬进一个文件里的 object 属性（`by lazy` 保留进程级缓存语义）。

## 数据从哪来

上游的 sources jar（Google Maven，随 AAR 一起发布）：

```bash
curl -LO https://dl.google.com/dl/android/maven2/androidx/compose/material/material-icons-extended-android/1.7.8/material-icons-extended-android-1.7.8-sources.jar
curl -LO https://dl.google.com/dl/android/maven2/androidx/compose/material/material-icons-core-android/1.7.8/material-icons-core-android-1.7.8-sources.jar
```

（版本必须与 `gradle/libs.versions.toml` 里 BOM 解析出的 `material-icons-*` 一致；1.7.8 是
当前 Compose 1.10 线的图标库版本。**不要**用 AAR 里的字节码反推 —— 源码是唯一无歧义的真源。）

## 用法

```bash
# 1) 在源码里加/删 BranchbaseIcons.<档位>.<名字> 的引用
# 2) 重新生成（脚本会扫描当前引用，只搬用到的）
python3 tools/icons/generate.py \
    --extended-sources /tmp/material-icons-extended-android-1.7.8-sources.jar \
    --core-sources /tmp/material-icons-core-android-1.7.8-sources.jar

# 3) 同步钉子：把 --print-inventory 的输出贴进
#    app/src/test/java/com/branchbase/ui/icons/BranchbaseIconsInventoryTest.kt
python3 tools/icons/generate.py --print-inventory \
    --extended-sources ... --core-sources ...
```

`BranchbaseIconsInventoryTest` 会拦下「用了名单外的图标」「名单里的图标没人用」
「PathNode 数与冻结值不一致」三种漂移 —— 手改生成文件也会被它抓到。
"""

import argparse
import re
import sys
import zipfile
from collections import OrderedDict

SRC_PREFIX = "commonMain/androidx/compose/material/icons/"
STYLES = ["Filled", "Outlined", "AutoMirrored.Filled"]

HEADER = '''/*
 * 常用图标的本地集中定义（**不要手工编辑**，由 `tools/icons/generate.py` 生成）。
 *
 * ## 为什么有这份文件
 *
 * 上游 `androidx.compose.material:material-icons-extended` 为一份「图标全家桶」把
 * **11,105 个类**塞进 dex：每个图标一个 `XxxKt` 类 + 一个私有的 `_xxx` 缓存字段。
 * App 实际只用到其中一百来个，其余全部是死代码 —— 而且因为每个图标是**独立类**，
 * R8 之外的 debug 包里它们一个都不会被裁掉（M1 门禁：icons 类 < 100）。
 *
 * 这里改为「用到什么就搬什么」：几何数据逐字取自 AndroidX 的同一份源码
 * （material-icons-core / material-icons-extended 1.7.8），只是把「每个图标一个类」
 * 换成「一个文件里的 object 属性」。`by lazy` 保留了上游的进程级缓存语义：
 * 同一个档位重复组合拿到的是**同一个** `ImageVector` 实例，Compose 能按引用跳过。
 *
 * ## 调用方式不变
 *
 * 上游是扩展属性（`Icons.Filled.Check`），这里换成同名成员（`BranchbaseIcons.Filled.Check`），
 * 结构照抄（`Filled` / `Outlined` / `AutoMirrored.Filled` …）：
 * 调用点只改接收者，`AutoMirrored` 的 RTL 镜像开关原样保留（`autoMirror = true`）。
 *
 * ## 许可
 *
 * Material Design icons：Apache License 2.0（Copyright The Android Open Source Project）。
 * 原样保留几何数据、未做子集化或重绘；声明在 `THIRD-PARTY-NOTICES.md`。
 * 图标清单由 `BranchbaseIconsInventoryTest` 钉住：新增/删除图标必须同步那份名单。
 */
package com.branchbase.uikit.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.DefaultFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 本 App 用到的全部 Material 图标（几何取自 AndroidX 1.7.8，见文件头）。
 *
 * 只放**实际被引用**的图标；加图标 = 重新跑生成脚本，并同步
 * `BranchbaseIconsInventoryTest` 的冻结名单。
 */
object BranchbaseIcons {'''

FOOT = '''
// ── 与上游 material-icon 生成器等价的构建工具（行为照抄，字面量已核对） ──
//
// 上游这两个内联函数在 `material-icons-core` 的源码里没有随 sources jar 发布，
// 但它们的字节码在 AAR 中可见（`ImageVector.Builder(name, 24dp, 24dp, 24f, 24f, autoMirror)` +
// `path(fill = SolidColor(Color.Black), stroke = null, strokeLineWidth = 0f,
// strokeLineCap = Butt, strokeLineJoin = Bevel, strokeLineMiter = 1f)`）。
//
// 2026-12-02 的搬迁做了逐字段对照：119 个图标与上游 `Icons.*` 的 name / viewport /
// autoMirror / 每个 PathNode 全部相等（一次性 parity 测试，用完即删）。

private fun materialIcon(
    name: String,
    autoMirror: Boolean = false,
    block: ImageVector.Builder.() -> ImageVector.Builder,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = autoMirror,
).block().build()

private fun ImageVector.Builder.materialPath(
    fillAlpha: Float = 1.0f,
    strokeAlpha: Float = 1.0f,
    pathFillType: PathFillType = DefaultFillType,
    pathBuilder: PathBuilder.() -> Unit,
): ImageVector.Builder = path(
    fill = SolidColor(Color.Black),
    fillAlpha = fillAlpha,
    stroke = null,
    strokeAlpha = strokeAlpha,
    strokeLineWidth = 0f,
    strokeLineCap = StrokeCap.Butt,
    strokeLineJoin = StrokeJoin.Bevel,
    strokeLineMiter = 1f,
    pathFillType = pathFillType,
    pathBuilder = pathBuilder,
)
'''

USAGE = re.compile(
    r"BranchbaseIcons\.((?:AutoMirrored\.)?(?:Filled|Outlined|Rounded|Sharp|TwoTone))\.([A-Za-z0-9_]+)"
)
DSL_CALL = re.compile(
    r"^\s*(moveTo|moveToRelative|lineTo|lineToRelative|horizontalLineTo|horizontalLineToRelative|"
    r"verticalLineTo|verticalLineToRelative|curveTo|curveToRelative|reflectiveCurveTo|"
    r"reflectiveCurveToRelative|quadTo|quadToRelative|reflectiveQuadTo|reflectiveQuadToRelative|"
    r"arcTo|arcToRelative|close)\s*\("
)


def usage_in(root):
    """扫描源码里的 `BranchbaseIcons.<档位>.<名字>`，返回有序的 (档位, 名字) 列表。"""
    import os

    found = OrderedDict()
    for dirpath, _dirs, files in os.walk(root):
        for name in files:
            if not name.endswith(".kt"):
                continue
            text = open(os.path.join(dirpath, name), encoding="utf-8").read()
            for match in USAGE.finditer(text):
                found[(match.group(1), match.group(2))] = True
    return sorted(found)


def read_source(jars, style, name):
    if style.startswith("AutoMirrored."):
        inner = style.split(".", 1)[1].lower()
        path = f"{SRC_PREFIX}automirrored/{inner}/{name}.kt"
    else:
        path = f"{SRC_PREFIX}{style.lower()}/{name}.kt"
    for jar in jars:
        try:
            return jar.read(path).decode("utf-8")
        except KeyError:
            continue
    raise SystemExit(f"上游源码里没有 {style}.{name}（{path}）")


def extract_blocks(src):
    """取出所有 `materialPath[(...)] { ... }`，返回 [(参数串, 体文本)]。"""
    blocks = []
    index = 0
    pattern = re.compile(r"materialPath\s*(\([^)]*\))?\s*\{")
    while True:
        match = pattern.search(src, index)
        if not match:
            break
        start = match.start()
        brace = src.index("{", start)
        args = src[start + len("materialPath"): brace].strip()
        if args.startswith("(") and args.endswith(")"):
            args = args[1:-1].strip()
        depth = 0
        i = brace
        while i < len(src):
            if src[i] == "{":
                depth += 1
            elif src[i] == "}":
                depth -= 1
                if depth == 0:
                    break
            i += 1
        lines = src[brace + 1: i].splitlines()
        while lines and not lines[0].strip():
            lines.pop(0)
        while lines and not lines[-1].strip():
            lines.pop()
        indent = min((len(line) - len(line.lstrip()) for line in lines if line.strip()), default=0)
        blocks.append((args, [line[indent:] if line.strip() else "" for line in lines]))
        index = i + 1
    return blocks


def build(entries, node_counts):
    lines = [HEADER.rstrip("\n")]
    for chain in [("Filled",), ("Outlined",), ("AutoMirrored", "Filled")]:
        for depth, part in enumerate(chain):
            lines.append(" " * (4 + 4 * depth) + f"object {part} {{")
        pad = " " * (4 + 4 * len(chain))
        for name, auto, blocks in entries[chain]:
            full = ".".join(chain) + "." + name
            lines.append(f"{pad}val {name}: ImageVector by lazy {{")
            args = f'name = "{full}"'
            if auto:
                args += ", autoMirror = true"
            lines.append(f"{pad}    materialIcon({args}) {{")
            for block_args, body in blocks:
                # 上游对 `PathFillType.EvenOdd` 是逐个导入的（`Companion.EvenOdd`），
                # 这里统一写成限定名，生成文件只需要一个 `PathFillType` 导入
                block_args = block_args.replace("EvenOdd", "PathFillType.EvenOdd").replace(
                    "NonZero", "PathFillType.NonZero"
                )
                call = "materialPath" if not block_args else f"materialPath({block_args})"
                lines.append(f"{pad}        {call} {{")
                for line in body:
                    lines.append(f"{pad}            {line}")
                lines.append(f"{pad}        }}")
            lines.append(f"{pad}    }}")
            lines.append(f"{pad}}}")
        for depth in range(len(chain) - 1, -1, -1):
            lines.append(" " * (4 + 4 * depth) + "}")
    lines.append("}")
    lines.append(FOOT.rstrip("\n"))
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description="生成 BranchbaseIcons.kt（见文件头）")
    parser.add_argument("--extended-sources", required=True, help="material-icons-extended sources jar")
    parser.add_argument("--core-sources", required=True, help="material-icons-core sources jar")
    parser.add_argument("--scan", default="app/src/main", help="扫描 BranchbaseIcons.* 引用的根目录（引用变多时要把新模块一起传进来）")
    parser.add_argument(
        "--out",
        default="ui-kit/src/main/java/com/branchbase/uikit/icons/BranchbaseIcons.kt",
        help="输出路径（versionCode 436 起图标清单在 :ui-kit 模块）",
    )
    parser.add_argument(
        "--print-inventory",
        action="store_true",
        help="打印 BranchbaseIconsInventoryTest 需要的两条清单（不写文件）",
    )
    args = parser.parse_args()

    jars = [zipfile.ZipFile(args.extended_sources), zipfile.ZipFile(args.core_sources)]
    pairs = usage_in(args.scan)
    if not pairs:
        raise SystemExit(f"{args.scan} 里没有 BranchbaseIcons.* 引用")

    groups = {("Filled",): [], ("Outlined",): [], ("AutoMirrored", "Filled"): []}
    node_counts = {}
    for style, name in pairs:
        if "." in style:
            chain = tuple(style.split("."))
        else:
            chain = (style,)
        if chain not in groups:
            raise SystemExit(f"不支持的档位：{style}（生成脚本只搬 Filled / Outlined / AutoMirrored.Filled）")
        src = read_source(jars, style, name)
        flat = re.sub(r"\s+", " ", src)
        auto = bool(re.search(r"autoMirror\s*=\s*true", flat))
        blocks = extract_blocks(src)
        if not blocks:
            raise SystemExit(f"{style}.{name} 没有 materialPath 块")
        groups[chain].append((name, auto, blocks))
        node_counts[f"{style}.{name}"] = sum(
            1 for _args, body in blocks for line in body if DSL_CALL.match(line)
        )

    total = sum(len(v) for v in groups.values())
    if args.print_inventory:
        print("    private val inventory: List<Pair<String, ImageVector>> = listOf(")
        for style, name in pairs:
            print(f'        "{style}.{name}" to BranchbaseIcons.{style}.{name},')
        print("    )")
        print()
        print("    private val expectedNodes: Map<String, Int> = mapOf(")
        for style, name in pairs:
            print(f'        "{style}.{name}" to {node_counts[f"{style}.{name}"]},')
        print("    )")
        print(f"\n// {total} 个图标", file=sys.stderr)
        return

    open(args.out, "w", encoding="utf-8").write(build(groups, node_counts))
    print(f"写入 {args.out}：{total} 个图标")


if __name__ == "__main__":
    main()
