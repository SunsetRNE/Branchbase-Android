<!-- 设计底线 · 卡片阴影。规则的可执行版本在 ui/theme/CardShadow.kt，测试在 CardShadowSpecTest / CardShadowSourceTest。
     正文只此一份：ui-design.md §1 与 CardSurface.kt 的注释都指到这里，不重复抄规则。 -->
# 卡片阴影底线（四参数 + 层数）

> 一句话：**一条阴影只由「偏移 / 模糊 / 扩散 / 颜色 + 层数」五个数决定，其中偏移只有 y、扩散只能 ≤ 0、每层不透明度 ≤ 20%。**
> 页面能选的只有档位（`CardShadowLevel`），选不到角度、方向、颜色。

## 1. 为什么有这份底线

改造前全 App 的卡片阴影是 `Modifier.shadow(elevation, shape)`：Compose 只暴露一个 `elevation`，
偏移、模糊、扩散、颜色被 Skia 按 Material 配方糊成一个数。后果是三条，都在真机上出现过：

| 现象 | 根因 |
|---|---|
| 同一个 `4.dp` 在 10dp 圆角与 12dp 圆角的卡上「脏」得不一样 | 模糊与偏移的相对比例不可控 |
| 想把阴影往下压一点，结果边缘一起变糊、卡片看起来飘起来 | 四个自由度绑在一个数上 |
| 深浅两套主题里阴影的「存在感」不成比例 | 颜色（含 alpha）没有主题语义 |

这四条自由度在设计稿（Figma / 原型 HTML 的 `box-shadow`）里本来是分开的，实现时被压成了一个，
再想调就只能改数值碰运气。底线的作用是**把这四个数还给设计，同时把「选错」变成编译错误或测试红**。

## 2. 四参数（硬约束）

| # | 参数 | 约束 | 违反后的观感 |
|---|---|---|---|
| 1 | 偏移 | **只有 y，x 恒为 0**；`offsetY > 0`（只向下投） | 四周均匀一圈 = 没有光源 = 「脏手印」 |
| 2 | 模糊 | `blur ≥ 1.5 × offsetY` | 模糊小于偏移，阴影会「糊在卡边」，读作描边不像阴影 |
| 3 | 扩散 | `spread ≤ 0`（只许收，不许撑） | 往外撑会让阴影盖住卡角，边缘起毛 |
| 4 | 颜色 | 画布色调深（浅色 `#0D1117`、深色纯黑），**每层 `alpha ≤ 20%`** | 纯黑 50% 在浅底上就是一块灰 |
| 5 | 层数 | 2 层：近层小而实、远层大而虚；`Flat` 为 0 层 | 单层做不出「接触阴影 + 环境光」的分离 |

「近的清楚、远的柔和」不是形容词，是三条可比较关系（`CardShadowLevel.violations()` 逐条检查）：

```
近层.blur   < 远层.blur      近层更小
近层.alpha  ≥ 远层.alpha     近层更实
近层.offsetY < 远层.offsetY   近层贴得更近
```

## 3. 档位表（全 App 唯一的一张）

| 档位 | 旧写法 | 近层（偏移/模糊/扩散/alpha） | 远层（偏移/模糊/扩散/alpha） | 用在哪 |
|---|---|---|---|---|
| `Flat` | `shadow(0.dp)` | — | — | 选中态、卡片内嵌次级面 |
| `Subtle` | `2.dp`（含 `1.dp`、`3.dp`） | 2 / 3 / −1 / 10% | 5 / 10 / −2 / 5% | 内嵌小卡、状态行（10dp 圆角那批） |
| `Card` | `4.dp` = `CardElevation` | 4 / 6 / −1 / 12% | 10 / 20 / −2 / 7% | 列表卡、卡片面（12dp 圆角） |
| `Float` | `6.dp` / `8.dp` / `12.dp` | 6 / 10 / −1 / 14% | 16 / 32 / −3 / 8% | 浮层卡、气泡、贴底胶囊 |
| `Sheet` | `16.dp` | 10 / 18 / −2 / 16% | 28 / 56 / −4 / 10% | 抽屉、贴底手板、弹窗 |

> 数值单位 dp，alpha 是**每一层**的不透明度。
>
> **alpha 是标定出来的**：目标是「卡底边缘比卡面暗 2%–4%（浅色纯白底）」，用
> `design/card-shadow-baseline/levels-preview.png` 的同一套渲染逐档量到，
> 每层落在 Material 的 12%–20% 区间**下沿** —— 比旧的单层 `4.dp` 明显一点，
> 但不至于让 23 个页面里的卡片整体变沉。改数值前先重跑那张对照图。

### 3.1 旧数值 → 档位

| 旧 | 新 |
|---|---|
| `shadow(1.dp)` / `2.dp` / `3.dp` | `CardShadowLevel.Subtle` |
| `shadow(4.dp)` / `CardElevation` | `CardShadowLevel.Card` |
| `shadow(6.dp)` / `8.dp` / `12.dp` | `CardShadowLevel.Float` |
| `shadow(16.dp)` | `CardShadowLevel.Sheet` |
| `shadow(0.dp)` | `CardShadowLevel.Flat` |

## 4. 一页一个光源（页面级规矩）

1. **一页只当有一个光源**：同一屏里所有卡片的阴影方向一致（都向下），不许这张往下、那张往右；
2. 方向由**类型**保证：`ShadowLayer` 没有 x 参数，写不出斜向阴影；
3. 光线强弱只允许通过**档位**表达（越「高」的层用越高档位），不允许在某张卡上单独调 alpha；
4. 需要「有色阴影」（卡面本身带色）时，用 `cardShadow(level, shape, tint = …)` 传**该底色调深一档**，
   alpha 上限不变 —— 这是从"纯黑半透明"升级到"背景色调深"的唯一入口。

## 5. 深色主题

深色画布是 `#0D1117`，在上面投黑阴影几乎不可见，且会读成脏斑。所以引擎在深色下：

- 阴影色换成纯黑，**每层 alpha × `DARK_ALPHA_SCALE`（0.55）**；
- 只保留接触阴影，分层继续靠卡面（`#161B22`）与画布的明度差 —— 与 `CardSurface` 既有结论一致；
- 不要在深色下调高 alpha「让阴影看得见」：那是拿灰斑换层次，`ThemeContrastTest` 那类意图会被破坏。

## 6. 怎么执行

| 机制 | 位置 | 拦什么 |
|---|---|---|
| 类型 | `ShadowLayer` 没有 x / color | 斜向阴影、纯黑 50% —— **写不出来** |
| 编译 | `cardSurface(shape, level)` 没有 `elevation: Dp` | 传 dp 的后门 |
| JVM 测试 | `CardShadowSpecTest` | 档位数值违规（比例/上限/层关系），并反向验证判定函数能报错 |
| 源码测试 | `CardShadowSourceTest` | 全仓 `Modifier.shadow(` 归零；`BlurMaskFilter` 只有引擎一处；档位与本文档同步 |
| 原型 | `design/card-shadow-baseline/index.html` | 观感对照（浅/深、旧/新、四参数滑杆） |

放行通道：源码里写 `shadow-bypass: 理由`（当前全仓 0 处）。

## 7. 新增档位 / 调数值的流程

1. 先问「现有档位为什么不够」——90% 的情况是**选错了档位**，不是缺一档；
2. 在 `CardShadowLevel` 里加一档，数值必须满足 §2 的四条；
3. `CardShadowSpecTest` 全绿（含档位单调性），`CardShadowSourceTest` 的文档同步断言也要绿
   —— 即**本文件 §3 的表格必须补一行**，否则测试红；
4. 在 `design/card-shadow-baseline/index.html` 里加上这一档，真机截图对照；
5. 迁移调用点，同一 PR 内删掉旧的 dp 写法。

## 8. 已知取舍

- **`Outline.Generic` 的扩散是近似**：自由路径没有「膨胀」概念，按最小边等比缩放；
  圆角矩形 / 矩形走精确的 `inflate`（覆盖了本仓库全部卡片）。
- **阴影画进 `ImageBitmap` 缓存**（`ShadowCache`）：模糊只算一次；但超过 1.6MP 的大面
  （抽屉、全屏面板）不进缓存，每次现画 —— 这是性能与内存的折中，不是遗漏。
- **不用 `Modifier.shadow` 也不等于不用 elevation 语义**：`Surface(elevation = …)` 那类
  M3 组件仍然存在，但**卡片面的分层一律走本底线**；出现新的 `Modifier.shadow(` 会被测试拦下。
