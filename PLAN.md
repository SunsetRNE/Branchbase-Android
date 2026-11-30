# Branchbase 后续计划（唯一入口）

> **最后更新**：2026-11-30 · `main` 到 **392** · 正式版 [`v2.0.0`](https://github.com/SunsetRNE/Branchbase-Android/releases/tag/v2.0.0)（381）
> **当前状态**：**暂缓**。391（动效档位 + 抖动修复）与 392（预测性返回）已落地，
> 只跑过单测与 `assembleDebug`，**未真机验收、未发版**；下一轮从「发布 / 验收」继续，不要自动开新功能。
> **给后续 Agent**：先读这份文件。计划只写在这里，细节用文末指针跳转，不要在别处再拆一份计划。

---

## 一、现在到哪了

`main` 上 382–389 已实现但**都还没发版**；正式版仍是 381 的 `v2.0.0`（8 个附件、latest）。

| 版本 | 内容 | 状态 |
|---|---|---|
| 382 | 矩阵 job 显示名缩短 + timing 报表兜底 | 已在 main，未发版 |
| 383 | accessible UI profile 第一刀：构建期字体缩放 + `UiProfile` 令牌 | 已在 main，未发版 |
| 384 | accessible 第二刀：高对比色板 + 关动效 | 已在 main，未发版 |
| 385 | 内置字体：霞鹜文楷屏幕阅读版（界面 + 正文 WebView） | 已在 main，未发版 |
| 386 | 默认字体的构建期开关 + 中英声明 | 已在 main，未发版 |
| 387 | 字体导入：SAF + 结构校验 + 预览确认 | 已在 main，未发版 |
| 388 | 字体预览二级页 + `.zip` 分发包 + 格式规范 | 已在 main，未发版 |
| 389 | accessible 第三刀：`iconTap` 48dp 触控目标 | 已在 main，未发版 |
| 391 | 动效可关（标准/减弱/关闭）+ 设置返回/连点不再抖（390 反馈） | 已在 main，未发版 |
| 392 | 预测性返回：层级页侧滑跟手（activity-compose 1.9.3 + `PredictiveBack`） | 已在 main，未发版 |

### accessible profile（`-PuiProfile=accessible`）

- 构建期参数，默认 `standard`；不传时与改动前逐像素一致。
- 已接线：字体 ×1.25（根 `LocalDensity`）、高对比色板（`Light/DarkHighContrastPalette`）、
  关动效（`CoverMotion` 返回 0ms tween / 0 门控 / 0 旧页保持）、`iconTap` 48dp 命中区。
- 已做：`UiProfileTest` 5 + `UiProfileWiringTest` 3 + `CoverMotionProfileTest` 2 +
  `HighContrastPaletteTest` 3；`-PuiProfile=accessible` 的 `:app:testDebugUnitTest` 通过；
  虚拟屏 1008×1792 上走了首页 / 个人页 / 设置页，无裁切；返回键命中区实测 96×96px（48dp）。
- **未做/待验**：真机逐页看触控目标抬高后的间距；深色高对比；超长仓库名/Issue 正文/弹窗标题栏；
  `LocalConfiguration.fontScale` 与 `LocalDensity` 的一致性（部分系统组件可能读前者）。
- 未进 `variants.json`，不参与发布矩阵。

### 动效档位与手感（391）

- 运行时三档：设置 → 主题 → 动效（`MotionLevel` / `MotionRuntime`），跟随系统 `ANIMATOR_DURATION_SCALE`；
  accessible 包恒关（三源取最严）。键 `motion_level`。
- 覆盖弹簧标准档 ζ=0.88 / 480（过冲 0.3%、~320ms），减弱档 ζ=0.95 / 800；旧页保持由解析落定时间给出。
- 连点打断 = 当帧落定；底栏槽位尺寸当帧变、栏只走 graphicsLayer；重页过渡进出都淡化。
- 依据与日志读法：`docs/specs/frame-perf-design.md` §11（390 日志：156 条慢帧，连点期间无长帧）。
- **未做**：悬浮玻璃形态的 `layerBackdrop` 在栏重新出现那一帧仍是整页离屏绘制的第一次挂载
  （未做延迟挂载 / 预热）。

### 预测性返回（392）

- `activity-compose` 1.9.3（`PredictiveBackHandler` 的起点）+ 清单 `enableOnBackInvokedCallback`。
- 手势进度按 0.45 屏宽驱动 `PageSwitcher` 每格的 `graphicsLayer` 位移；提交先补完再 `onBack`，
  取消走 `NonCancellable` 复位；API < 34 / 关闭动效档退回当帧 `BackHandler`。
- 手势后面露出壳子底色而不是上一页（同一时刻只组合当前页的显式取舍）。
- 代码与理由：[`PredictiveBack.kt`](app/src/main/java/com/branchbase/ui/navigation/PredictiveBack.kt)；
  规格：[`NAVIGATION-NOTES.md`](docs/specs/NAVIGATION-NOTES.md) §二.3。

### 字体功能（385–388）

- 内置霞鹜文楷屏幕阅读版（v1.530，+24.9MB），**默认仍是系统字体**；`-PdefaultFont=wenkai` 可编默认文楷包。
- 导入：SAF + sfnt 校验 + 预览确认；上限 5 个 / 60MB / 120MB；云备份排除 `fonts/`。
- 预览二级页 + `.zip` 分发包（含 `manifest.json` / `font.ttf` / `OFL.txt`）。
- **未做**：字体功能的完整真机验收清单；发行版是否默认文楷仍待产品决定。

---

## 二、下一步（按优先级）

### 1. 发布 / 验收（先决策，不写代码）

- [ ] 字体功能真机验收：内置文楷 / 系统字体切换、正文 WebView、导入/删除/坏文件回退、`.zip` 导入。
- [ ] accessible 真机验收：设置页 / 仓库列表 / 搜索 / Issue 正文 / 弹窗 / 深色。
- [ ] **391 动效验收**（真机）：三档各走一遍（切 Tab 连点 4 次 / 进设置 / 退设置 / More 面板）；
      系统「移除动画」下确认页面切换当帧完成；关闭档下确认按压反馈也没有形变。
- [ ] **392 预测性返回验收**（真机 Android 14+，手势导航）：进仓库详情 / 设置二级页后侧滑 ——
      跟手、取消回弹、提交不闪白；关闭动效档下是当帧返回；连按返回键的优先级不回归。
- [ ] 决定是否把 **382–389** 合成一次正式版（`build-release.yml` workflow_dispatch；tag `v2.0.0`；8 附件）。
- 若发版：`version.properties` 已 389，正式版会用 389；**不需要**再改代码。
- 若暂不发：保持 main 389，下一轮从 Phase 2 或轻量版开始。

### 2. Phase 2：发布链路也读变体注册表

- 现状：`compile` / `package` 已由 `variants.json` 生成；`publish` 的附件清单和发布页渠道表仍是手写。
- 目标：`publish` 的 `files:` 由 `publishMatrix` 生成；发布页渠道表读注册表。
- 收益：以后加 edition 只改注册表 + Gradle，不改 workflow。
- 验收：正式版 8 附件、Beta 5 附件不变；发布页双语/作者/类型/贡献者不回归。

### 3. 轻量版（`:appLite`，最大的一刀）

- 目标：以可访问为准，去掉编辑器 / 下载 / Git / 翻译等重功能；保留浏览 / 搜索 / README / Issue 阅读。
- 结构：独立 `:appLite` 壳，共享 `:feature-browse` / `:core`；不塞进 `:app` 的 flavor（否则满屏 `if (lite)`）。
- 注册表需要扩展：`appModule` / `gradleVariant` / `outputSubdir` / `gradleArgs`（`BUILD-NOTES.md` §10.6/§10.3）。
- 验收：可访问性（48dp 触控、对比度、TalkBack 遍历、字体缩放、减少动效）+ APK 体积 + 无账号可用。
- 前置：先把 `:app` 里的浏览/搜索/README 抽成可共享模块；这是主要工作量。

### 4. 主题模块（`:theme-api` + 资源覆盖）

- 目标：主题可替换/可扩展，不在 UI 里写 `if (theme == ...)`。
- 步骤：先把 `Primer` / `ThemePalette` 的令牌抽成 `:theme-api`；edition 提供默认主题；
  仅换色/圆角/字体时用 flavor 资源覆盖，比整套模块替换便宜。
- 只有「需要独立 APK 的品牌」才把 theme 做成变体维度；运行时切换保留。
- 与 accessible 的关系：高对比板已经是「主题按 profile 选」的雏形，可复用同一套接口。

### 5. 自定义功能扩展（customer profile）

- 目标：一个 `custom` edition + `config/customers/<id>.json` + `-Pcustomer=<id>`。
- 客户差异是**参数**（功能开关 / UI 参数 / 品牌），不是「一客户一 flavor」。
- `UiProfile` 生成任务必须放在 Gradle task 里（配置期读 JSON 会破 configuration cache）。
- 注册表：每个客户一条 `id`，共用 `gradleVariant=customRelease`；`apkSuffix` 带客户名。

### 6. 企业版（后置）

- **不是** GitHub Enterprise 订阅；是独立包名 + `:feature-enterprise` 模块。
- 没有真实客户/环境时**不做**；注册表是 allowlist，以后加一条即可，不返工。
- 需要环境才能验收：MDM/AppConfig、SSO（SAML/OIDC）、GHES 适配、客户验收。

---

## 三、必须遵守的规矩

- **每个提交**：`versionName` 不动、`versionCode` +1（`version.properties`）+ `VERSION-NOTES` §二条目 / §三流水；
  提交信息中文 + `①②③` + 真机数字；正文必须有 `EN: <English summary>`（CI `commit-msg` 会拦）。
- **UTC+8 固定**：workflow 顶层 `TZ=Asia/Shanghai`；脚本日期用 `%cd` + `date=format-local`；
  容器无 tzdata 时退回 `UTC-8`。
- **发布页**：完整双语（英文区 + 中文区各自含变更引用/提交引用/类型/贡献者）；
  英文逐条取自提交 `EN:`，不机翻；历史提交用 `release-en-summaries.tsv` 补录。
- **构建**：只能走 MCP `android_build` / `android_test`（单槽，1GB 内存），不要在 bash 里裸跑 gradle。
  - 测 accessible：`-PuiProfile=accessible`；
  - 打 APK：`assembleDebug` 加 `--no-configuration-cache`（否则时间戳不更新）。
- **设备**：物理屏识屏当前 `SCREEN_MODE_OFF`（要自动截图需在 设置 → 设备能力授权 → 识屏 → 实体主屏）；
  虚拟屏可用（`mcp__dsha-vscreen__*`），已能启动 `com.branchbase.beta` 并读控件树。
- **并发**：同一工作区可能有其他 session 的未提交改动；提交前先 `git status`，只 `git add` 自己的文件，
  不要把字体/其他功能的改动卷进来。版本号冲突时先看 VERSION-NOTES 的最新编号。
- **钉子**：改结构要同步源码级测试并说明为什么改；不要把旧断言删掉了事。

---

## 四、指针（细节看这些）

| 内容 | 文件 |
|---|---|
| 文档收纳规则 / 唯一索引 | [`docs/README.md`](docs/README.md) |
| 发版规则 / 双语发布页 / UTC+8 / 变体注册表 / accessible | [`docs/specs/BUILD-NOTES.md`](docs/specs/BUILD-NOTES.md) §8–§10 |
| 逐版变更与 versionCode 流水 | [`docs/specs/VERSION-NOTES.md`](docs/specs/VERSION-NOTES.md) |
| 上一轮性能交接 | [`review/handoff-2026-11-30.md`](review/handoff-2026-11-30.md) |
| 原型草图规则 | [`design/README.md`](design/README.md) |
| 审计/过程材料 | [`review/README.md`](review/README.md) |
| 变体注册表 | [`tools/build/variants.json`](tools/build/variants.json) |
| 矩阵生成器 | [`tools/build/variant-matrix.py`](tools/build/variant-matrix.py) |
| accessible 令牌 | [`app/src/main/java/com/branchbase/ui/theme/UiProfile.kt`](app/src/main/java/com/branchbase/ui/theme/UiProfile.kt) |
| 高对比板 | [`app/src/main/java/com/branchbase/ui/theme/HighContrastPalettes.kt`](app/src/main/java/com/branchbase/ui/theme/HighContrastPalettes.kt) |
| 触控目标 | [`app/src/main/java/com/branchbase/ui/theme/IconTap.kt`](app/src/main/java/com/branchbase/ui/theme/IconTap.kt) |
| 发布页生成 | [`tools/build/release-notes.sh`](tools/build/release-notes.sh) |
| 节点耗时报表 | [`tools/build/ci-timing-report.py`](tools/build/ci-timing-report.py) |

---

## 五、未决问题（下一轮先回答）

1. **发版**：382–389 现在发正式版，还是等字体功能验收后再发？
2. **字体默认**：正式版继续默认系统字体，还是提供 `-PdefaultFont=wenkai` 的官方包？
3. **轻量版范围**：保留哪些（浏览/搜索/README/Issue/PR/通知？），砍掉哪些（编辑器/下载/Git/翻译/图片）？
4. **可访问目标**：文字对比度按 AA 还是 AAA？触控目标 48dp 是否要覆盖所有行内图标？
5. **主题**：先做资源覆盖（便宜），还是直接抽 `:theme-api`（彻底）？
6. **custom**：是否已有第一个真实客户？没有就继续后置。
7. **enterprise**：是否有真实客户/环境？没有就继续后置。

---

## 六、一条命令跑完当前验收（参考）

```bash
# 1) 工具/规则钉子
bash tools/build/variants-test.sh
bash tools/build/release-notes-test.sh
python3 tools/build/ci-timing-report.py --input /tmp/jobs.json   # 有 fixture 时

# 2) accessible 单测（本机已知 9 个 translate locale 失败，与本改动无关）
#    用 MCP android_test，tasks: [":app:testDebugUnitTest"]，
#    args: ["--console=plain", "-PuiProfile=accessible", ...]

# 3) accessible APK + 装机（MCP android_build / android_install）
#    assembleDebug --no-configuration-cache -PuiProfile=accessible
#    packageName=com.branchbase.beta

# 4) 虚拟屏
#    android_vscreen_status → launch(com.branchbase.beta) → see/tree
```
