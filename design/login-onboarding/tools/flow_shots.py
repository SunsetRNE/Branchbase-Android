#!/usr/bin/env python3
"""走一遍完整登录流程的每个状态，截图 + 量几何 + 拼状态条。

用法（在 design/login-onboarding/ 下）：

    python3 tools/flow_shots.py design-demos/branchbase-login-onboarding.html --out shots/full

约定（完整原型必须遵守）：
  - `window.__goto(state)` 直接跳到某个状态（跳过动画），`#phone` 上带 `data-state="<state>"`；
  - `?shot=1` 纯净模式：手机屏在视口 (0,0)、scale=1、不画外壳与工具按钮；
  - 状态名见 STATES；`?t=<ms>` 仍可冻结品牌时刻。
"""
import argparse
import json
import pathlib
import sys

from PIL import Image, ImageDraw
from playwright.sync_api import sync_playwright

W, H = 360, 792
STATES = [
    ("welcome", "欢迎页"),
    ("oauth-intro", "授权登录介绍"),
    ("device", "设备码等待"),
    ("exchanging", "换取令牌"),
    ("done", "登录完成"),
    ("key-intro", "密钥登录介绍"),
    ("key-input", "密钥填写"),
    ("key-error", "密钥校验失败"),
    ("key-busy", "密钥校验中"),
    ("error", "登录失败"),
    ("doc-sheet", "GitHub 文档弹层"),
    ("scope-gate", "权限拦截页"),
    ("scope-account", "账号 · 已授予的权限"),
    ("scope-account-ok", "账号 · 全部授予"),
    ("scope-account-unknown", "账号 · 无法核对"),
]


def label(img: Image.Image, text: str) -> Image.Image:
    out = Image.new("RGB", (img.width, img.height + 24), (233, 235, 240))
    out.paste(img, (0, 24))
    ImageDraw.Draw(out).text((6, 6), text, fill=(40, 42, 50))
    return out


def sheet(frames, path: pathlib.Path, cols: int = 6) -> None:
    if not frames:
        return
    fw, fh = frames[0].size
    rows = (len(frames) + cols - 1) // cols
    gap = 10
    canvas = Image.new("RGB", (cols * fw + (cols + 1) * gap, rows * fh + (rows + 1) * gap), (233, 235, 240))
    for i, f in enumerate(frames):
        canvas.paste(f, (gap + (i % cols) * (fw + gap), gap + (i // cols) * (fh + gap)))
    canvas.save(path, quality=90)


def measure(page) -> dict:
    return page.evaluate(
        """() => {
      const phone = document.getElementById('phone');
      const pr = phone.getBoundingClientRect();
      const out = { state: phone.dataset.state || null, outside: [], overflow: [], tiny: [], clipped: [] };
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
          if (fs < 11.5) out.tiny.push({text: el.textContent.trim().slice(0, 24), fs});
          const lh = parseFloat(cs.lineHeight) || fs * 1.2;
          const lines = Math.round(r.height / lh);
          if (lines > 4 && el.children.length === 0) out.clipped.push({text: el.textContent.trim().slice(0, 24), lines});
        }
      }
      return out;
    }"""
    )


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("html")
    ap.add_argument("--out", required=True)
    ap.add_argument("--states", default=",".join(s for s, _ in STATES))
    ap.add_argument("--scale", type=float, default=2.0)
    ap.add_argument("--cols", type=int, default=6)
    ap.add_argument("--settle", type=int, default=1000)
    args = ap.parse_args()

    html = pathlib.Path(args.html).resolve()
    out = pathlib.Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    want = [s for s in args.states.split(",") if s.strip()]
    names = dict(STATES)
    frames, report = [], {"html": str(html), "states": {}}

    with sync_playwright() as p:
        browser = p.chromium.launch()
        ctx = browser.new_context(viewport={"width": W, "height": H}, device_scale_factor=args.scale)
        page = ctx.new_page()
        errors = []
        page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
        page.on("pageerror", lambda e: errors.append(str(e)))

        page.goto(f"file://{html}?shot=1&t=99999")
        page.wait_for_timeout(200)
        for state in want:
            ok = page.evaluate("(s) => typeof window.__goto === 'function' ? window.__goto(s) : false", state)
            if ok is False:
                report["states"][state] = {"error": "__goto 不可用或返回 false"}
                continue
            page.wait_for_timeout(args.settle)
            name = f"{state}.png"
            page.screenshot(path=str(out / name))
            frames.append(label(Image.open(out / name).convert("RGB"), f"{state} · {names.get(state, '')}"))
            report["states"][state] = measure(page)

        report["consoleErrors"] = errors
        browser.close()

    sheet(frames, out / "states.jpg", cols=args.cols)
    (out / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=1))

    print(f"states: {len(frames)} -> {out}/states.jpg")
    print(f"console errors: {len(errors)}")
    for state, m in report["states"].items():
        if "error" in m:
            print(f"  {state}: {m['error']}")
            continue
        bad = {k: len(m[k]) for k in ("outside", "overflow", "tiny", "clipped") if m[k]}
        print(f"  {state}: data-state={m['state']} " + (json.dumps(bad, ensure_ascii=False) if bad else "ok"))
        for k in ("outside", "overflow", "tiny", "clipped"):
            for item in m[k][:3]:
                print(f"      {k}: {item}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
