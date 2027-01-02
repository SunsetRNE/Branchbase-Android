# `:termlib` —— 终端模拟器与 Compose 视图（源码进仓）

来源：<https://github.com/SunsetRNE/termlib> 的 `branchbase/handle-calibration` 分支，提交
`c960a7978a32b7b800a8331c9fb6e7f8e34ac218`（fork 自 [connectbot/termlib](https://github.com/connectbot/termlib)，
基于它的 0.6.0 标签 `03ae9369`）。

## 为什么进仓

2027-01-02：termlib 0.6.0 给内容层加了 `clipToBounds()`，画在网格外的选区手柄圆盘被裁掉
（第 0 行起点手柄看不见、拖动仍有效；最后一行的终点手柄只露上半截）。
用户裁决 fork termlib 校准，并选了「源码当模块」这条消费路线（不走 JitPack / GitHub Packages）。

## 与上游的差别

- `src/main/java/org/connectbot/terminal/Terminal.kt`：选区手柄从被裁剪的内容层挪到外层不裁剪的覆盖层，
  与内容层共用同一套缩放变换；命中判定不动。
- 上游 `lib/build.gradle.kts` 里的发布、文档、覆盖率、测试配置没有搬；这里只留构建这个模块需要的部分，
  并且只编 `arm64-v8a`（上游发布的 AAR 带四个 ABI）。
- 上游的测试、benchmark、示例应用没有搬。

## 许可

- termlib：Apache-2.0（`LICENSE`）。
- libvterm（`src/main/cpp/libvterm/`）：MIT（`src/main/cpp/libvterm/LICENSE`）；版本与本地改动见
  `src/main/cpp/libvterm/README.termlib`。

## 以后怎么跟上游

上游的 `lib/src/main/{java,cpp,res}` 与本目录的 `src/main/{java,cpp,res}` 一一对应（除上面那一处校准）。
升级时按上游的标签重新对齐三棵目录，再把校准那一处重新套上；`consumer-rules.pro` / `proguard-rules.pro` 随上游。
