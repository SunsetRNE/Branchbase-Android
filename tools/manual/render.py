#!/usr/bin/env python3
"""把 docs/manual/terminal/*.md 渲染成 site/terminal/*.html（GitHub Pages 发布时用）。

用法：
  python3 tools/manual/render.py            渲染三份网页到 site/terminal/
  python3 tools/manual/render.py --check    只检查 pandoc 在不在、三份 Markdown 在不在，不写文件

渲染产物（site/terminal/*.html）**不提交**：pages.yml 每次发布前跑这个脚本，
所以网页永远与 docs/manual/terminal/ 里的 Markdown 一致。样式是 site/terminal/manual.css（提交）。
依赖 pandoc（GitHub runner 与本机都有）。
"""
import argparse
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "docs" / "manual" / "terminal"
OUT = ROOT / "site" / "terminal"
TEMPLATE = ROOT / "tools" / "manual" / "template.html"

# (Markdown, 网页, 导航里高亮哪一项, 标题)
PAGES = [
    ("commands.md", "commands.html", "commands", "指令手册"),
    ("environment.md", "environment.html", "environment", "环境手册"),
    ("comparison.md", "comparison.html", "comparison", "对照手册"),
]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true", help="只做检查，不写文件")
    args = parser.parse_args()

    if shutil.which("pandoc") is None:
        print("找不到 pandoc（渲染手册网页需要它）", file=sys.stderr)
        return 2
    missing = [str(SRC / src) for src, _, _, _ in PAGES if not (SRC / src).is_file()]
    if missing:
        print("缺少 Markdown：" + "、".join(missing), file=sys.stderr)
        return 2
    if args.check:
        print("pandoc 与三份 Markdown 都在")
        return 0

    OUT.mkdir(parents=True, exist_ok=True)
    for src, dst, key, title in PAGES:
        command = [
            "pandoc",
            str(SRC / src),
            "--from=gfm",
            "--to=html5",
            f"--template={TEMPLATE}",
            "--toc",
            "--toc-depth=2",
            "--metadata",
            f"title=终端 · {title}（实验性）",
            "--variable",
            "lang=zh-Hans",
            "--variable",
            f"nav_{key}=on",
            "-o",
            str(OUT / dst),
        ]
        subprocess.run(command, check=True)
        print(f"{SRC.relative_to(ROOT) / src} → {(OUT / dst).relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
