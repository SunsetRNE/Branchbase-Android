#!/usr/bin/env python3
"""给三个方向的原型截图 + 拼关键帧条 + 量几何。

用法（在 design/login-onboarding/ 下）：

    python3 tools/shots.py design-demos/dir-1.html --out shots/dir-1
    python3 tools/shots.py design-demos/dir-1.html --out shots/dir-1 --times 0,300,600,900,1400,2400
    python3 tools/shots.py design-demos/dir-1.html --out shots/dir-1 --intro      # 额外截介绍页

约定（原型必须遵守）：
  - `?t=<ms>` 打开即冻结在该时刻；`?shot=1` 时手机屏放在视口 (0,0)、scale=1、不画外壳与工具按钮。
  - 授权登录入口带 `data-entry="oauth"`，密钥登录入口带 `data-entry="key"`，返回控件带 `data-back`。
  - 手机屏根元素 id 为 `phone`，尺寸 360×792。
"""
import argparse
import json
import pathlib
import sys

from PIL import Image, ImageDraw
from playwright.sync_api import sync_playwright

DEFAULT_TIMES = [0, 200, 420, 640, 860, 1100, 1400, 1800, 2400, 3200]
W, H = 360, 792


def label(img: Image.Image, text: str) -> Image.Image:
    out = Image.new("RGB", (img.width, img.height + 22), (233, 235, 240))
    out.paste(img, (0, 22))
    d = ImageDraw.Draw(out)
    d.text((6, 5), text, fill=(40, 42, 50))
    return out


def sheet(frames, path: pathlib.Path, cols: int = 5) -> None:
    if not frames:
        return
    fw, fh = frames[0].size
    rows = (len(frames) + cols - 1) // cols
    gap = 10
    canvas = Image.new("RGB", (cols * fw + (cols + 1) * gap, rows * fh + (rows + 1) * gap), (233, 235, 240))
    for i, f in enumerate(frames):
        x = gap + (i % cols) * (fw + gap)
        y = gap + (i // cols) * (fh + gap)
        canvas.paste(f, (x, y))
    canvas.save(path, quality=90)


def measure(page) -> dict:
    """量屏内几何：越界、溢出、字号、可见文字。"""
    return page.evaluate(
        """() => {
      const phone = document.getElementById('phone');
      const pr = phone.getBoundingClientRect();
      const out = { phone: {w: pr.width, h: pr.height}, outside: [], overflow: [], tiny: [], texts: [] };
      const vis = (el) => {
        const cs = getComputedStyle(el);
        if (cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity) === 0) return false;
        const r = el.getBoundingClientRect();
        return r.width > 0 && r.height > 0;
      };
      for (const el of phone.querySelectorAll('*')) {
        if (!vis(el)) continue;
        const r = el.getBoundingClientRect();
        const x = r.left - pr.left, y = r.top - pr.top;
        const cs = getComputedStyle(el);
        const tag = el.tagName.toLowerCase() + (el.dataset && el.dataset.role ? '[' + el.dataset.role + ']' : '');
        const clip = cs.clipPath && cs.clipPath !== 'none';
        if (!clip && (x < -0.6 || y < -0.6 || x + r.width > pr.width + 0.6 || y + r.height > pr.height + 0.6)) {
          out.outside.push({tag, text: (el.textContent || '').trim().slice(0, 24), x: +x.toFixed(1), y: +y.toFixed(1), w: +r.width.toFixed(1), h: +r.height.toFixed(1)});
        }
        if (el.scrollWidth > el.clientWidth + 1 && cs.overflow !== 'visible') {
          out.overflow.push({tag, text: (el.textContent || '').trim().slice(0, 24), sw: el.scrollWidth, cw: el.clientWidth});
        }
        const hasText = [...el.childNodes].some(n => n.nodeType === 3 && n.textContent.trim());
        if (hasText) {
          const fs = parseFloat(cs.fontSize);
          if (fs < 12) out.tiny.push({text: el.textContent.trim().slice(0, 24), fs});
          out.texts.push({text: el.textContent.trim().slice(0, 40), fs, x: +x.toFixed(1), y: +y.toFixed(1), w: +r.width.toFixed(1), h: +r.height.toFixed(1), color: cs.color, lines: Math.round(el.getBoundingClientRect().height / parseFloat(cs.lineHeight || fs))});
        }
      }
      return out;
    }"""
    )


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("html")
    ap.add_argument("--out", required=True)
    ap.add_argument("--times", default=",".join(str(t) for t in DEFAULT_TIMES))
    ap.add_argument("--intro", action="store_true")
    ap.add_argument("--scale", type=float, default=2.0)
    ap.add_argument("--cols", type=int, default=5)
    args = ap.parse_args()

    html = pathlib.Path(args.html).resolve()
    out = pathlib.Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    times = [int(t) for t in args.times.split(",") if t.strip()]
    frames, report = [], {"html": str(html), "frames": {}, "intro": None}

    with sync_playwright() as p:
        browser = p.chromium.launch()
        ctx = browser.new_context(viewport={"width": W, "height": H}, device_scale_factor=args.scale)
        page = ctx.new_page()
        errors = []
        page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
        page.on("pageerror", lambda e: errors.append(str(e)))

        for t in times:
            page.goto(f"file://{html}?shot=1&t={t}")
            page.wait_for_timeout(120)
            name = f"t{t:04d}.png"
            page.screenshot(path=str(out / name))
            frames.append(label(Image.open(out / name).convert("RGB"), f"t={t}ms"))
            report["frames"][str(t)] = measure(page)

        if args.intro:
            page.goto(f"file://{html}?shot=1&t=99999")
            page.wait_for_timeout(150)
            page.click('[data-entry="oauth"]')
            page.wait_for_timeout(900)
            page.screenshot(path=str(out / "intro.png"))
            frames.append(label(Image.open(out / "intro.png").convert("RGB"), "intro"))
            report["intro"] = measure(page)

        report["consoleErrors"] = errors
        browser.close()

    sheet(frames, out / "sheet.jpg", cols=args.cols)
    (out / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=1))

    # 终端摘要
    last = report["frames"][str(times[-1])]
    print(f"frames: {len(frames)}  -> {out}/sheet.jpg")
    print(f"console errors: {len(errors)}")
    for key in ("outside", "overflow", "tiny"):
        n = sum(len(f[key]) for f in report["frames"].values())
        print(f"{key}: {n}")
        if n:
            for t, f in report["frames"].items():
                for item in f[key][:4]:
                    print(f"   t={t} {item}")
    if report["intro"]:
        for key in ("outside", "overflow", "tiny"):
            if report["intro"][key]:
                print(f"intro {key}: {report['intro'][key][:4]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
