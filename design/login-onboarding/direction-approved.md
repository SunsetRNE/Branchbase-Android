# 方向已选定

## 展示了哪几版

| 版 | 文件 | 关键帧条 | 终态 / 介绍页原图 |
|---|---|---|---|
| dir-1 · 一笔分叉 | `design-demos/dir-1.html` | `shots/dir-1/sheet.jpg` | `shots/dir-1/t3200.png`、`shots/dir-1/intro.png` |
| dir-2 · 图标展开 | `design-demos/dir-2.html` | `shots/dir-2/sheet.jpg` | `shots/dir-2/t3200.png`、`shots/dir-2/intro.png` |
| dir-3 · 暗场点亮 | `design-demos/dir-3.html` | `shots/dir-3/sheet.jpg` | `shots/dir-3/t3200.png`、`shots/dir-3/intro.png` |

三版对照板：`shots/board.jpg`。方向卡与共同 spec：`directions.md`、`spec.md`。打磨记录：`polish-log.md`。

## 用户的选择（原话）

> 3 · 暗场点亮

（2026-12-05，通过方向选择问题选定。）

## 接下来

- 以 dir-3 为准做完整版：把登录引导流程的其余状态（设备码等待 / 密钥介绍 / 密钥填写 / 失败页）用同一套语言补齐成完整原型；
- 完整原型定稿后移植为 Jetpack Compose，接入 `LoginScreens.kt` / `LoginFlow.kt`，并按 `docs/specs/ui-design.md` §3 的动效规格与既有钉子测试对齐。
- 交付形态按用户此前的选择：**先原型后代码**。

## 没有记进品味档案的话

用户没有对品味做额外表态（只选了方向），因此 `learn.py` 没有新增偏好条目。
