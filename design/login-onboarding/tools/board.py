#!/usr/bin/env python3
"""把三个方向的终态欢迎页 + 介绍页拼成一张对照板（给人看，不是产品 UI）。

用法（在 design/login-onboarding/ 下）：
    python3 tools/board.py            # 读 shots/dir-{1,2,3}/{t3200,intro}.png → shots/board.jpg
"""
import pathlib

from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
SHOTS = ROOT / "shots"
FONT = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
FONT_B = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
DIRS = [
    ("dir-1", "一笔分叉", "线：路径 trim + 节点弹出"),
    ("dir-2", "图标展开", "面：容器变形 + 弹簧发牌"),
    ("dir-3", "暗场点亮", "光：遮罩揭示 + 沿路径的光"),
]
BG, INK, INK2 = (233, 235, 240), (5, 5, 5), (106, 109, 124)


def main() -> None:
    scale = 0.5  # 720×1584 → 360×792
    cols = len(DIRS)
    cw, ch = 360, 792
    pad, head, gap, cap = 28, 128, 20, 44
    W = pad * 2 + cols * cw + (cols - 1) * gap
    H = head + 2 * (ch + cap) + pad + gap
    board = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(board)
    f_title = ImageFont.truetype(FONT_B, 26)
    f_name = ImageFont.truetype(FONT_B, 20)
    f_sub = ImageFont.truetype(FONT, 14)
    f_cap = ImageFont.truetype(FONT, 15)

    d.text((pad, 22), "Branchbase 登录引导重构 · 三个方向", font=f_title, fill=INK)
    d.text((pad + d.textlength("Branchbase 登录引导重构 · 三个方向", font=f_title) + 16, 34),
           "上排 = 欢迎页终态　下排 = 授权登录介绍页", font=f_sub, fill=INK2)
    for i, (key, name, lang) in enumerate(DIRS):
        x = pad + i * (cw + gap)
        d.text((x, head - 40), f"{key[-1]} · {name}", font=f_name, fill=INK)
        d.text((x, head - 16), lang, font=f_sub, fill=INK2)
        for row, (file, label) in enumerate((("t3200.png", "欢迎页终态"), ("intro.png", "介绍页"))):
            p = SHOTS / key / file
            if not p.exists():
                continue
            im = Image.open(p).convert("RGB").resize((cw, ch), Image.LANCZOS)
            y = head + row * (ch + cap + gap)
            board.paste(im, (x, y))
            d.rectangle([x, y, x + cw - 1, y + ch - 1], outline=(191, 193, 201))
            d.text((x, y + ch + 10), label, font=f_cap, fill=INK2)
    out = SHOTS / "board.jpg"
    board.save(out, quality=92)
    print(out)


if __name__ == "__main__":
    main()
