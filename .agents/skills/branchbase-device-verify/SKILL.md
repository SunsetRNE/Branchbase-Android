---
name: branchbase-device-verify
description: 在 Branchbase 里做真机验收、取证或排查现场问题时使用。给出可用的设备通道与工具、装什么包、帧率与日志的唯一取数口径，以及环境限制。
whenToUse: 要装 APK 到手机、读屏 / 截图、导出日志、量帧率、或判断「这一单能不能算真机验过」时。
---

# 真机验收与取证（Branchbase）

## 先认清三个限制

1. **改过 Rust 之后 `.so` 只能由 CI 重建**（本地编 `.so` 要 NDK）：本地 `assembleDebug` 的包是**旧 `.so`**，
   点新 JNI 符号会 `UnsatisfiedLinkError` → **真机验收一律装 CI 的 beta 包**（`tools/build/fetch-core.sh` 只用于本地编译通过）。
2. **构建只走单槽**：用所在环境的构建包装，不要在 bash 里裸跑 gradle。
3. **设备通道由环境决定，能力各不相同**：有的拒绝复合命令，有的拦 `dumpsys gfxinfo` / `SurfaceFlinger` / `perfetto`
   （logcat 里就没有帧数据），有的读不到应用私有目录、设备侧 `pm` 只允许查询 —— 以该环境的本地说明为准。

## 通道与工具

| 做什么 | 用什么 |
|---|---|
| 装包 | 环境的装包通道（装 `com.branchbase.beta` 这类目标包，用户在系统界面确认） |
| 实体主屏读屏 / 触控 | 环境的识屏 / 触控工具：先读屏拿到节点，再做语义动作；坐标触控只用最新一次截图的标识 |
| 设备 shell / 读文件 | 环境的设备 shell（单条命令；先 `id` 核验身份） |
| 日志导出 | App 内「设置 → 日志 → 导出」= 脱敏 zip（`report.md` + `branchbase.log`）走系统分享，落 `cacheDir/log-export/`（不写公共 Download） |

识屏 / 触控的授权方式因环境而异。授权关掉时工具会照原话报错 —— 照做，别换另一块屏兜底。

## 帧率（唯一口径）

- **唯一取数通道**：`FrameWatch` 日志
  `Android/data/com.branchbase/files/logs/<北京时间日期>/branchbase.log`，只读，一条设备 shell `cat`
  （读不到应用私有目录的环境走 App 内导出）。
- 口径：预算 = `floor(1000 / 刷新率)`，慢帧 = 2×预算，8 分段，每 60s 一条小结；**只留当天**。
  开关 `BuildConfig.FRAME_WATCH_DEFAULT`（debug / perfBeta 开、release 关；设置里可覆盖）。
- 脚本：`tools/perf/frame-baseline.py`（`capture` / `watch` / `analyze` / `run` / `compare`），产物 `tools/perf/reports/` 不入库。
  **坑**：`DEVICE_LOG_ROOT` 写死 `com.branchbase`，beta / perf / dev / test 包名带后缀要改常量。
- 验收：用 **perfBeta** 包（release 性能特征 + beta 签名，可覆盖安装）→ 同设备同刷新率
  （设备 shell 读 `settings get system peak_refresh_rate`）→ 跑 S1–S5 场景 → `compare`：
  ≥100ms 条数降、超 16ms 比例降、慢帧均值不回升 → 结论回写 `docs/specs/frame-perf-design.md` §5 与 `VERSION-NOTES.md`。
- 不要跨天对比日志；不要把 debug 包的性能当结论；LTPO 刷新率横跳会给慢帧判据带来噪声。

## 怎么算「验过」

- 写清楚**验了什么**：渠道 / 包版本 / 设备与刷新率 / 场景 / 看到的现象。
- 验不了的写清**为什么**（识屏不可用、本地编不了 `.so`、等 CI 包、需用户手动操作），别写成「已验」。
- 过程材料放 `review/`；结论回写 `docs/specs/` 与 `VERSION-NOTES.md`（旧版本条目在 `docs/archive/`）。

## 已知环境噪声

- `:translate` 模块单测在增量编译后可能出 `NoClassDefFoundError ... wrong name`（中文测试方法名的增量编译产物串名），
  CI 干净构建不受影响 —— 别算到当单头上。
- 同一工作区可能有别的会话在改文件：提交前 `git status`，只 `git add` 自己的文件。
