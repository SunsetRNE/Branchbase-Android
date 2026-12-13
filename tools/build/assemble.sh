#!/usr/bin/env bash
# assemble.sh —— 执行编译（gradlew assemble），并「注入关键版本参数」
#
# 职责：读取 version.properties → 计算 standardVersion/gitHash/buildTime →
#       ① 注入环境变量（app/build.gradle.kts 优先读取，保证版本号一致）
#       ② 写入 $GITHUB_OUTPUT（远程 CI 供后续 publish 阶段引用）
#       ③ 打印到 stdout（本地可读）
# 然后执行 ./gradlew <task> [task...]。
#
# 用法：tools/build/assemble.sh <task> [task...]
#   tools/build/assemble.sh assembleStandardDebug
#   tools/build/assemble.sh assembleStandardDebug assembleStandardPerfBeta   # 一次跑多个变体
# （任务名带 edition 段：B1 起 `edition` flavor 维度只有 standard，见 app/build.gradle.kts）

set -e

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
ROOT_DIR=$(cd "$SCRIPT_DIR/../.." && pwd)
cd "$ROOT_DIR"

# 不传任务时退回原来的默认值（既有调用点不受影响）
TASKS=("$@")
if [[ ${#TASKS[@]} -eq 0 ]]; then
  TASKS=("assembleStandardDebug")
fi

# ── 读取工程版本 ──
VERSION_NAME=$(grep '^versionName=' version.properties | cut -d= -f2 | tr -d '[:space:]')
VERSION_CODE=$(grep '^versionCode=' version.properties | cut -d= -f2 | tr -d '[:space:]')

# 时间基准固定 UTC+8。Asia/Shanghai 需要 tzdata；精简容器没有时退回 POSIX 固定偏移
# UTC-8（POSIX 符号相反：UTC-8 就是 UTC+08:00）。其他项目可用 BRANCHBASE_TZ 覆盖。
if [ -n "${BRANCHBASE_TZ:-}" ]; then
  export TZ="${BRANCHBASE_TZ}"
else
  export TZ="Asia/Shanghai"
  if ! date +%z 2>/dev/null | grep -q '^+0800$'; then
    export TZ="UTC-8"
  fi
fi

# workflow 顶层也设了 TZ；本脚本本地跑时同样固定，避免精简容器没有 tzdata 时静默变 UTC。

# ── 计算关键版本参数（固定 Asia/Shanghai，与 app/build.gradle.kts 对齐）──
#
# **允许外部钉住**（2026-11-24：渠道矩阵把四个变体拆成多个 job，各自算一次时间戳就会差一分钟，
# APK 名字对不上、发布页挂不上）。矩阵流水线因此先算一次，再经环境变量下发给每个 leg。
#
# 时间戳取 **HEAD 的提交时间**（versionCode 535 起；此前取运行时刻）：BuildConfig 带它，
# 运行时刻每次都变 → `:app` 编译与 R8 每次必然重跑；提交时间让同一个提交重跑时 BuildConfig 逐字相同。
# 取不到 git（不是仓库 / 没有提交）才退回运行时刻。理由与局限见 tools/build/build-stamp.sh。
GIT_HASH="${BRANCHBASE_GIT_HASH:-$(git rev-parse --short=7 HEAD 2>/dev/null || echo "unknown")}"
BUILD_TIME="${BRANCHBASE_BUILD_TIME:-$(tools/build/build-stamp.sh --time 2>/dev/null || date +%Y%m%d-%H%M)}"
STANDARD_VERSION="${BRANCHBASE_STANDARD_VERSION:-${VERSION_NAME}-${BUILD_TIME}-${GIT_HASH}}"

# ── ① 注入环境变量（build.gradle.kts 优先读取）──
export BRANCHBASE_VERSION_NAME="$VERSION_NAME"
export BRANCHBASE_VERSION_CODE="$VERSION_CODE"
export BRANCHBASE_GIT_HASH="$GIT_HASH"
export BRANCHBASE_BUILD_TIME="$BUILD_TIME"
export BRANCHBASE_STANDARD_VERSION="$STANDARD_VERSION"

# ── ② 写入 GITHUB_OUTPUT（CI）──
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  {
    echo "versionName=$VERSION_NAME"
    echo "versionCode=$VERSION_CODE"
    echo "gitHash=$GIT_HASH"
    echo "buildTime=$BUILD_TIME"
    echo "standardVersion=$STANDARD_VERSION"
  } >> "$GITHUB_OUTPUT"
fi

# ── ③ 打印（本地可读 / 日志）──
echo "[assemble] versionName=$VERSION_NAME versionCode=$VERSION_CODE"
echo "[assemble] standardVersion=$STANDARD_VERSION"

# ── 执行编译 ──
# CI 里启用 AAPT2 daemon（本地 proot 需禁用，见 gradle.properties 的 android.aapt2.process.daemon=false）
GRADLE_ARGS=()
if [[ "${CI:-false}" == "true" || "${GITHUB_ACTIONS:-false}" == "true" ]]; then
  GRADLE_ARGS+=("-Pandroid.aapt2.process.daemon=true")
fi
# 默认字体（2026-11-30；versionCode 408 起语义更新）：system / wenkai。
# CI 由 workflow_dispatch 的 `default_font` 入参经环境变量下发；本地不设就是 system。
# 只影响「用户从没在设置里选过」时的初值，不改用户已保存的选择。
# 408 起字体按需下载：`wenkai` 不再让包体变大，而是首启后台下载（失败/离线回落系统字体）。
GRADLE_ARGS+=("-PdefaultFont=${BRANCHBASE_DEFAULT_FONT:-system}")
./gradlew "${TASKS[@]}" "${GRADLE_ARGS[@]}"

echo "[assemble] 完成 task=${TASKS[*]}"
echo "BRANCHBASE_STANDARD_VERSION=$STANDARD_VERSION"