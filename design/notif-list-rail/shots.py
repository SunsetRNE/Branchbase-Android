#!/usr/bin/env python3
"""给设计原型拍状态截图：python3 design/notif-list-rail/shots.py

每个状态通过 window.proto.set(...) 摆好，再对 #device 元素截图；控制台有报错就非零退出。
"""
import pathlib
import sys

from playwright.sync_api import sync_playwright

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "shots"
OUT.mkdir(exist_ok=True)

STATES = {
    "01-phone-idle": dict(),
    "02-phone-rail-open": dict(listCount=6, railOpen=True),
    "03-phone-rail-overflow": dict(listCount=9, railOpen=True),
    "04-phone-list-applied": dict(listCount=9, applied="pr"),
    "05-phone-drawer": dict(listCount=9, applied="subscribed", drawerOpen=True),
    "06-phone-drawer-manual": dict(listCount=3, category="ALL", focus={"ACTION": True}, range="WEEK", drawerOpen=True),
    "07-tablet-rail": dict(size="tablet", listCount=9, railOpen=True),
    "08-tri-applied": dict(size="tri", listCount=9, applied="assigned"),
    "09-fold-dark-drawer": dict(size="fold", theme="dark", listCount=6, drawerOpen=True),
    "10-small-rail": dict(size="small", listCount=9, railOpen=True),
    "11-small-drawer": dict(size="small", drawerOpen=True, fakeCatCounts={"UNREAD": "12", "ALL": "128", "PARTICIPATING": "45", "DONE": "0"}),
    "12-phone-drawer-worst": dict(size="phone", drawerOpen=True, fakeCatCounts={"UNREAD": "99+", "ALL": "99+", "PARTICIPATING": "99+", "DONE": "99+"}),
}

errors = []
with sync_playwright() as p:
    browser = p.chromium.launch()
    page = browser.new_page(viewport={"width": 1500, "height": 1000}, device_scale_factor=2)
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
    page.goto((HERE / "index.html").as_uri())
    page.wait_for_timeout(300)
    for name, st in STATES.items():
        page.evaluate(
            "([st]) => { const base = {theme:'light', size:'phone', listCount:3, category:'UNREAD', focus:{}, types:{}, "
            "labels:{}, milestone:null, range:'ALL', sort:'NEWEST', layout:'FLAT', query:'', applied:null, "
            "railOpen:false, drawerOpen:false}; window.proto.set(Object.assign(base, st)); }",
            [st],
        )
        page.wait_for_timeout(420)
        page.locator("#device").screenshot(path=str(OUT / f"{name}.png"))
        print("shot", name)

    # ── 交互自检：轨道 / 抽屉的状态机真的能走通 ──
    def st():
        return page.evaluate("() => Object.assign({}, window.proto.state)")

    def visible_slots():
        return page.locator("#icons .slot:not(.hidden)").count()

    page.evaluate("() => window.proto.set({listCount: 9, drawerOpen: false, railOpen: false, applied: null, theme: 'light', size: 'phone'})")
    assert visible_slots() == 0, "闲置时轨道上只剩按钮"
    page.click("#trigger")
    page.wait_for_timeout(350)  # 等图标槽位展开完（200ms）
    assert visible_slots() == 9, "点轨道按钮展开全部图标"
    assert page.evaluate("() => document.getElementById('strip').scrollLeft > 0"), "展开后停在最右（靠轨道按钮一侧）"
    assert "gradient" in page.evaluate("() => getComputedStyle(document.getElementById('strip')).maskImage") or \
        "gradient" in page.evaluate("() => getComputedStyle(document.getElementById('strip')).webkitMaskImage"), "溢出时左缘渐隐"
    page.click('#icons .slot[data-list="pr"]')
    assert st()["applied"] == "pr" and st()["railOpen"] is False and visible_slots() == 1, "点图标 = 应用并收起其余"
    page.click("#trigger")
    assert visible_slots() == 9 and page.get_attribute('#icons .slot[data-list="pr"]', "aria-pressed") == "true", "再点按钮：全部展开，已应用的高亮"
    page.click('#icons .slot[data-list="pr"]')
    assert st()["applied"] is None and visible_slots() == 0, "再点已应用的图标 = 取消"
    page.click('#actions .act[data-act="drawer"]')
    assert page.get_attribute("#device", "data-drawer") == "open", "筛选图标打开抽屉"
    page.click('#dbody [data-act="cat"][data-v="ALL"]')
    page.click('#dbody [data-act="focus"][data-v="REVIEW"]')
    assert st()["category"] == "ALL" and st()["focus"]["REVIEW"] is True, "抽屉里改分类 / 关注点"
    page.click("#dReset")
    assert st()["category"] == "UNREAD" and st()["focus"] == {}, "重置只清手动参数"
    # 时间范围：近 7 天 ≤ 全部，且两者都非空（防止比较方向写反）
    rows = lambda: page.locator("#list .row").count()
    page.click('#dbody [data-act="cat"][data-v="ALL"]')
    all_rows = rows()
    page.click('#dbody [data-act="range"][data-v="WEEK"]')
    week_rows = rows()
    assert 0 < week_rows < all_rows, f"近 7 天应少于全部且非空（{week_rows} / {all_rows}）"
    page.click("#dReset")
    page.click("#dDone")
    assert page.get_attribute("#device", "data-drawer") == "closed", "完成关闭抽屉"
    print("interaction ok")
    browser.close()

if errors:
    print("console errors:", *errors, sep="\n  ")
    sys.exit(1)
