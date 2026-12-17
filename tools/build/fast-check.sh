#!/usr/bin/env bash
# fast-check.sh —— 本地**迭代**快循环（只走单槽 `android-build`，绝不裸跑 gradle）。
#
# ## 为什么需要它
#
# 本机是 aarch64 proot + 约 1 GB 内存 + 构建单槽。一次完整验收
# （5 个模块单测 + assembleStandardDebug + assembleStandardPerfBeta）实测 30 分钟以上；而迭代时真正需要的只有
# 「我改的代码能不能编过 + 相关单测绿」。**打包交给 CI**（每次 push 都会出 5 个变体），
# 本地只在要装机 / 量性能时才打 APK。
#
# ## 用法
#
#   tools/build/fast-check.sh            # 只编译：:app:compileStandardDebugKotlin（保留配置缓存）
#   tools/build/fast-check.sh --tests    # 再加「本次改动涉及的模块」的单测（按 git 推导）
#   tools/build/fast-check.sh --apk      # 再加 :app:assembleStandardDebug（要装机时才用）
#   tools/build/fast-check.sh --perf     # 再加 :app:assembleStandardPerfBeta（量性能时才用，R8 12–17 分钟）
#   tools/build/fast-check.sh --all      # 完整验收：全部模块单测 + 两个 APK（分开跑）
#   tools/build/fast-check.sh --print    # 只打印将要执行的任务，不跑
#
# ## 口径
#
# - 一律通过 `android-build`（单槽 + aapt2 覆盖），**不要**在脚本里直接调 gradle；
# - 迭代构建**保留配置缓存**（`org.gradle.configuration-cache=true`）；只有打 APK 时才加
#   `--no-configuration-cache`，否则 APK 名字里的时间戳不刷新（见 PLAN.md §三）；
# - `assembleStandardDebug` 与 `assembleStandardPerfBeta` **分开两次调用**（同一个 Gradle 进程里塞两个变体会在
#   Compose 代码生成 / R8 阶段 OOM，2026-11-24 实测）；
# - `--tests` 的模块清单从 `settings.gradle.kts` 的 `include(":x")` 推导，再与本次改动求交；
#   没有单测的模块（`:theme-api`）自动跳过。

set -euo pipefail

repo_root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
cd "$repo_root"

want_tests=0
want_apk=0
want_perf=0
want_all=0
print_only=0
for arg in "$@"; do
  case "$arg" in
    --tests) want_tests=1 ;;
    --apk)   want_apk=1 ;;
    --perf)  want_perf=1 ;;
    --all)   want_all=1 ;;
    --print) print_only=1 ;;
    -h|--help)
      sed -n '2,40p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
      exit 0 ;;
    *)
      echo "[fast-check] 未知参数：$arg（--help 看用法）" >&2
      exit 2 ;;
  esac
done

command -v android-build >/dev/null 2>&1 || {
  echo "[fast-check] 找不到 android-build —— 构建必须走单槽，不要裸跑 gradle" >&2
  exit 1
}

# ── 模块清单（settings.gradle.kts 的 include(":x")）──
modules=$(grep -oE '^[[:space:]]*include\(":[A-Za-z0-9_-]+"\)' settings.gradle.kts \
  | sed -E 's/.*include\(":(.*)"\).*/\1/')
[ -n "$modules" ] || { echo "[fast-check] settings.gradle.kts 里没解析出模块" >&2; exit 1; }

# 模块 → 单测任务（没有单测的模块留空）
test_task_of() {
  case "$1" in
    app)            echo ":app:testStandardDebugUnitTest" ;;
    editor)         echo ":editor:test" ;;
    joblogs)        echo ":joblogs:test" ;;
    downloader)     echo ":downloader:test" ;;
    imageviewer)    echo ":imageviewer:test" ;;
    translate)      echo ":translate:testDebugUnitTest" ;;
    feature-browse) echo ":feature-browse:testDebugUnitTest" ;;
    fonts)          echo ":fonts:testDebugUnitTest" ;;
    ui-kit)         echo ":ui-kit:testDebugUnitTest" ;;
    core-json)      echo ":core-json:testDebugUnitTest" ;;
    *)              echo "" ;;
  esac
}

# ── 本次改动涉及的模块（已跟踪的改动 + 未跟踪的新文件）──
changed_files=$( { git diff --name-only HEAD; git ls-files --others --exclude-standard; } 2>/dev/null | sort -u || true )
touched=()
for m in $modules; do
  if printf '%s\n' "$changed_files" | grep -qE "^${m}/"; then
    touched+=("$m")
  fi
done

runs=()          # 每次单槽调用一组参数
pins=()          # 该次调用是否钉住构建时间戳（1 = 钉住，0 = 取当前时间）
compile_run=(":app:compileStandardDebugKotlin")
runs+=("${compile_run[*]}"); pins+=(1)

if [ "$want_all" = 1 ]; then
  all_tests=()
  for m in $modules; do
    t=$(test_task_of "$m")
    [ -n "$t" ] && all_tests+=("$t")
  done
  runs+=("${all_tests[*]}"); pins+=(1)
  runs+=(":app:assembleStandardDebug --no-configuration-cache"); pins+=(0)
  runs+=(":app:assembleStandardPerfBeta --no-configuration-cache"); pins+=(0)
else
  if [ "$want_tests" = 1 ]; then
    tests=()
    for m in "${touched[@]:-}"; do
      [ -n "$m" ] || continue
      t=$(test_task_of "$m")
      [ -n "$t" ] && tests+=("$t")
    done
    if [ "${#tests[@]}" -gt 0 ]; then
      runs+=("${tests[*]}"); pins+=(1)
    else
      echo "[fast-check] --tests：本次改动没涉及带单测的模块（改动模块：${touched[*]:-无}），跳过单测"
    fi
  fi
  if [ "$want_apk" = 1 ]; then
    runs+=(":app:assembleStandardDebug --no-configuration-cache"); pins+=(0)
  fi
  if [ "$want_perf" = 1 ]; then
    runs+=(":app:assembleStandardPerfBeta --no-configuration-cache"); pins+=(0)
  fi
fi

# ── 钉住构建时间戳（只给「编译 / 单测」用）──
#
# `BuildConfig.STANDARD_VERSION` 带构建时间戳，而 BuildConfig 是 Kotlin 编译的输入 —— 时间戳一变，
# `:app:generateStandardDebugBuildConfig` → `:app:kspStandardDebugKotlin` → `:app:compileStandardDebugKotlin`
# 就全重跑（实测：源码零改动也要 4m44s–5m31s）。把时间戳钉在 HEAD 的提交时间上，BuildConfig 不再变，
# 增量 / UP-TO-DATE 才有机会生效。
# versionCode 535 起 `assemble.sh` 默认就取提交时间（`tools/build/build-stamp.sh`），这里的钉住成了
# 「显式重申」；`pins=0` 的那几次只是不导出变量，交给 `assemble.sh` 自己取同一个提交时间。
pin_build_time() {
  BRANCHBASE_GIT_HASH="${BRANCHBASE_GIT_HASH:-$(git rev-parse --short=7 HEAD 2>/dev/null || echo unknown)}"
  BRANCHBASE_BUILD_TIME="${BRANCHBASE_BUILD_TIME:-$(TZ=UTC-8 git log -1 --format=%cd --date=format-local:%Y%m%d-%H%M 2>/dev/null || echo 00000000-0000)}"
  export BRANCHBASE_GIT_HASH BRANCHBASE_BUILD_TIME
  echo "[fast-check] 钉住构建参数：BRANCHBASE_BUILD_TIME=$BRANCHBASE_BUILD_TIME BRANCHBASE_GIT_HASH=$BRANCHBASE_GIT_HASH"
}

echo "[fast-check] 改动涉及的模块：${touched[*]:-无}"
echo "[fast-check] 将按顺序执行 ${#runs[@]} 次单槽构建："
i=0
for r in "${runs[@]}"; do
  if [ "${pins[$i]}" = 1 ]; then
    echo "  · $r（钉住时间戳）"
  else
    echo "  · $r（时间戳由 assemble.sh 取提交时间）"
  fi
  i=$((i+1))
done

if [ "$print_only" = 1 ]; then
  exit 0
fi

i=0
for r in "${runs[@]}"; do
  echo ""
  echo "[fast-check] ▶ android-build $r"
  if [ "${pins[$i]}" = 1 ]; then
    pin_build_time
  else
    unset BRANCHBASE_BUILD_TIME BRANCHBASE_GIT_HASH || true
  fi
  # shellcheck disable=SC2086
  android-build $r --cwd "$repo_root"
  i=$((i+1))
done

echo ""
echo "[fast-check] 完成。提醒：真机验收要装 APK（--apk），性能结论只在 perfBeta 上取（--perf）；"
echo "             发布口径的体积 / 类数一律以 CI 为准。"
