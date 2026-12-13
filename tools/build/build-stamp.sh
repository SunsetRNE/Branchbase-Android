#!/usr/bin/env bash
# build-stamp.sh —— 打印「内容派生」的构建戳：HEAD 的提交时间（Asia/Shanghai）与七位短哈希。
#
# 为什么不是「运行时刻」：`BUILD_TIME` / `STANDARD_VERSION` / `GIT_HASH` 会写进 `BuildConfig`，
# 而 BuildConfig 是 `:app` Kotlin 编译与 R8 的输入 —— 时间戳每次运行都变，这三步就每次必然重跑
# （2026-12-14 lab 实测：缓存全在的热跑里，`2 int` 仍执行 generateBuildConfig → ksp → compile，
# `3 pkg perf` 仍执行 275 个任务含 R8）。改成提交时间后，同一个提交重跑时 BuildConfig 逐字相同，
# 这些任务才可能命中缓存。
#
# 局限（有一说一）：`GIT_HASH` 仍是提交哈希，所以**换一个提交**（哪怕只改文档）BuildConfig 照样变；
# 跨提交复用要连哈希一起内容派生，那是另一道决定（会牵动发版 tag / 附件名的唯一性）。
#
# 用法（都走 stdout）：
#   tools/build/build-stamp.sh --time   # 20261214-0350
#   tools/build/build-stamp.sh --hash   # f95d00d
#   tools/build/build-stamp.sh          # "<time> <hash>"
#
# 退出码：0 成功；1 取不到 git（调用方自行决定退回什么）；2 参数错误。
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."

# UTC-8 是 POSIX 对 UTC+8 的写法（符号相反），不依赖机器有没有 tzdata；
# `format-local` 按 TZ 渲染提交时间（`format` 会用提交者当时的时区）。
stamp_time=$(TZ=UTC-8 git log -1 --format=%cd --date=format-local:%Y%m%d-%H%M 2>/dev/null) || stamp_time=""
stamp_hash=$(git rev-parse --short=7 HEAD 2>/dev/null) || stamp_hash=""
if [ -z "$stamp_time" ] || [ -z "$stamp_hash" ]; then
  echo "build-stamp: 取不到 HEAD 的提交时间 / 哈希（不是 git 仓库，或没有提交？）" >&2
  exit 1
fi

case "${1:-}" in
  --time) echo "$stamp_time" ;;
  --hash) echo "$stamp_hash" ;;
  "") echo "$stamp_time $stamp_hash" ;;
  *) echo "用法：$0 [--time|--hash]" >&2; exit 2 ;;
esac
