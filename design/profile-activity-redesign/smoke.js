#!/usr/bin/env node
/**
 * 动态页原型的脚本级验收（不需要浏览器）：用最小 DOM 桩跑 index.html 里的真实脚本，
 * 断言数据口径与五条交互链路都能真正切过去。
 *
 *   node design/profile-activity-redesign/smoke.js
 *
 * 和 `design/home-todo-empty/smoke.js` 同一思路：原型的工具栏 id / data-act 一旦和脚本
 * 对不上，浏览器里是**静默无反应**；把这个错误变成非 0 退出码。
 */
'use strict';

const fs = require('fs');
const path = require('path');
const vm = require('vm');

const file = path.join(__dirname, 'index.html');
const src = fs.readFileSync(file, 'utf8');
const m = src.match(/<script>([\s\S]*?)<\/script>/);
if (!m) {
  console.error('找不到 <script> 块');
  process.exit(1);
}

// ───────────────────────────── 最小 DOM 桩 ─────────────────────────────
class El {
  constructor(id) {
    this.id = id;
    this.innerHTML = '';
    this.textContent = '';
    this.hidden = false;
    this.style = {};
    this.dataset = {};
    this.attrs = {};
    this.scrollLeft = 0;
    this.scrollWidth = 640;
    this.clientWidth = 320;
    this.offsetWidth = 120;
    this.offsetHeight = 40;
    this._classes = new Set();
    this.classList = {
      add: (c) => this._classes.add(c),
      remove: (c) => this._classes.delete(c),
      contains: (c) => this._classes.has(c),
      toggle: (c, on) => { if (on === undefined) { this._classes.has(c) ? this._classes.delete(c) : this._classes.add(c); } else if (on) this._classes.add(c); else this._classes.delete(c); },
    };
  }
  setAttribute(k, v) { this.attrs[k] = String(v); }
  getAttribute(k) { return this.attrs[k] || null; }
  addEventListener() { /* 只测委托点击，元素级监听忽略 */ }
  getBoundingClientRect() { return { left: 0, top: 0, right: 20, bottom: 20, width: 10, height: 10 }; }
}

const els = new Map();
const byId = (id) => { if (!els.has(id)) els.set(id, new El(id)); return els.get(id); };

let clickHandler = null;
let keyHandler = null;

const documentStub = {
  getElementById: byId,
  addEventListener(type, fn) {
    if (type === 'click') clickHandler = fn;
    if (type === 'keydown') keyHandler = fn;
  },
  documentElement: { dataset: {} },
  querySelector: () => null,
};

const assertFailures = [];
const consoleStub = {
  info: () => {},
  warn: () => {},
  error: (...a) => console.error(...a),
  assert: (cond, ...a) => { if (!cond) assertFailures.push(a.join(' ')); },
};

const sandbox = {
  document: documentStub,
  window: { matchMedia: () => ({ matches: false }) },
  localStorage: { getItem: () => null, setItem: () => {} },
  requestAnimationFrame: (cb) => cb(),
  setTimeout: (fn) => { fn(); return 0; },
  clearTimeout: () => {},
  console: consoleStub,
};

try {
  vm.runInNewContext(m[1], sandbox, { filename: 'index.html<script>' });
} catch (err) {
  console.error('脚本执行失败：', err && err.stack || err);
  process.exit(1);
}

// ───────────────────────────── 断言助手 ─────────────────────────────
const failures = [];
function check(name, cond, detail) {
  if (!cond) failures.push(name + (detail ? '：' + detail : ''));
}
const html = (id) => (byId(id).innerHTML || byId(id).textContent || '');
const plain = (s) => String(s).replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
const count = (s, re) => (String(s).match(re) || []).length;

function fire(act, value, art) {
  const btn = {
    dataset: { act, value },
    setAttribute() {},
    closest(sel) { return sel === '.evt' ? (art || null) : this; },
  };
  if (!clickHandler) throw new Error('脚本没有注册点击委托');
  clickHandler({ target: btn });
}

// ───────────────────────────── 一、数据口径 ─────────────────────────────
check('三张概览卡', count(html('stats'), /class="stat /g) === 3);
check('贡献墙 365 个数据格', count(html('wallBody'), /data-act="day"/g) === 365);
check('热力 91 格', count(html('heatGrid'), /data-act="heatday"/g) === 91);
check('类型 Top5', count(html('typeList'), /data-act="type"/g) === 5);
check('时间线首批 12 行', count(html('feed'), /class="evt"/g) === 12);

check('概览 171 / 539 / 1830',
  /171/.test(html('stats')) && /539/.test(html('stats')) && /1830/.test(html('stats')));
check('贡献汇总 1830 / 365 / 83',
  /1830/.test(html('wallMeta')) && /365/.test(html('wallMeta')) && /83/.test(html('wallMeta')));
check('活动汇总 300 / 41',
  /300/.test(html('heatMeta')) && /41/.test(html('heatMeta')));
check('类型计数 219 / 32 / 24 / 7 / 5',
  [219, 32, 24, 7, 5].every((n) => new RegExp('>' + n + '<small>').test(html('typeList'))));
check('sparkline 没有负宽柱', !/width="-/.test(html('stats')));
check('首行 = 截图的 17 次推送',
  /17 次推送/.test(html('feed')) && /4cbdf43/.test(html('feed')));
check('第二行 = 4 次推送', /4 次推送/.test(html('feed')) && /48b3eb6/.test(html('feed')));
check('两条「3 天前」没有被误折叠',
  count(html('feed'), /3 天前/g) >= 3 && /be89e3a/.test(html('feed')));

const initialFeedCount = byId('feedCount').textContent;

// ───────────────────────────── 二、范围开关 ─────────────────────────────
fire('range', '7');
check('范围 7 天：说明含 171', /171/.test(plain(html('rangeNote'))));
check('范围 7 天：墙外 358 格', count(html('wallBody'), / out"/g) === 358);
check('范围 7 天：只有一张卡选中', count(html('stats'), /aria-pressed="true"/g) === 1);
check('范围 7 天：时间线收窄', byId('feedCount').textContent !== initialFeedCount,
  initialFeedCount + ' → ' + byId('feedCount').textContent);
check('范围 7 天：筛选片出现', byId('feedFilters').classList.contains('on') && /近 7 天/.test(plain(html('feedFilters'))));

// ───────────────────────────── 三、类型联动 ─────────────────────────────
fire('type', 'Push');
check('类型 Push：热力只剩 219', /219/.test(plain(html('heatMeta'))));
check('类型 Push：热力范围变成「仅 Push」', /仅 Push/.test(plain(html('heatSub'))));
check('类型 Push：行选中', count(html('typeList'), /aria-pressed="true"/g) === 1);
check('类型 Push：筛选片两枚（范围 + 类型）', count(html('feedFilters'), /class="fchip /g) === 2);

// ───────────────────────────── 四、半年视图 ─────────────────────────────
fire('wallmode', 'half');
check('半年：标题', /近半年 · 26 周/.test(byId('wallCaption').textContent));
check('半年：26 周 × 7 = 182 格', count(html('wallBody'), /class="cell/g) === 182);
check('半年：不横滑（数据格 176，未来 6 格）', count(html('wallBody'), /data-act="day"/g) === 176);
check('半年：区块副标题', byId('wallSub').textContent === '近半年');
fire('wallmode', 'year');

// ───────────────────────────── 五、行展开 / 清除 ─────────────────────────────
const art = {
  dataset: { id: 'ev-test' },
  classList: {
    _s: new Set(),
    toggle(c, on) { on ? this._s.add(c) : this._s.delete(c); },
    contains(c) { return this._s.has(c); },
  },
};
fire('expand', null, art);
check('展开行加 .open', art.classList.contains('open'));

fire('clear-all');
check('清除：说明回到提示', /点任意概览卡/.test(plain(html('rangeNote'))));
check('清除：筛选片收起', !byId('feedFilters').classList.contains('on'));
check('清除：时间线回到全量', byId('feedCount').textContent === initialFeedCount);

// ───────────────────────────── 六、筛选抽屉 ─────────────────────────────
fire('open-sheet');
check('抽屉：8 类', count(html('sheetBody'), /class="sheet-type /g) === 8);
check('抽屉：4 个范围', count(html('sheetBody'), /class="sheet-range(?=[" ])/g) === 4);
fire('close-sheet');

// ───────────────────────────── 汇总 ─────────────────────────────
if (assertFailures.length) {
  console.error('原型内 console.assert 失败：');
  assertFailures.forEach((f) => console.error('  · ' + f));
}
if (failures.length) {
  console.error('✗ ' + failures.length + ' 项失败：');
  failures.forEach((f) => console.error('  · ' + f));
  process.exit(1);
}
console.log('✓ 动态页原型：数据口径 + 范围 / 类型 / 半年 / 展开 / 抽屉 全部通过');
