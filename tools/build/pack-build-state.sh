#!/usr/bin/env bash
# pack-build-state.sh —— 把「Gradle 增量状态 + 各模块 build/」打成一个交接 tar。
#
# 拆节点的流水线（实验工作流 `.github/workflows/compile-lab.yml`）里，上一段节点靠它把构建状态
# 交给下一段：模块层 → 集成 → 打包。两件事必须成立，下游才会「直接接着跑」而不是从头再编：
#
#   ① `.gradle`（项目级 executionHistory / fileHashes）必须一起带走 —— `UP-TO-DATE` 记在这里，
#      只传 build/ 的话下游仍按 out-of-date 重编（1.4.7 实测：墙钟 6m55s → 12m02s，见 BUILD-NOTES §七）；
#   ② 模块清单从 `settings.gradle.kts` 的 `include(":x")` 推导 —— 写死一份清单的话每加一个模块就会漏掉
#      （`:theme-api` / `:ui-kit` 就是这么漏的）。
#
# 用法：
#   tools/build/pack-build-state.sh <输出.tgz>   # 打包
#   tools/build/pack-build-state.sh --print      # 只列出将要打包的路径（本地核对用，不写文件）
#
# 退出码：0 成功；1 没有可交接的产物 / 解析不出模块；2 参数错误。
set -euo pipefail

repo_root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
cd "$repo_root"

modules=$(grep -oE '^[[:space:]]*include\(":[A-Za-z0-9_-]+"\)' settings.gradle.kts \
  | sed -E 's/.*include\(":(.*)"\).*/\1/')
[ -n "$modules" ] || { echo "::error::settings.gradle.kts 里没解析出任何 include(\":x\")" >&2; exit 1; }

paths=(.gradle build)
for m in $modules; do paths+=("$m/build"); done
existing=()
for p in "${paths[@]}"; do
  [ -e "$p" ] && existing+=("$p")
done
[ "${#existing[@]}" -gt 0 ] || { echo "::error::没有可交接的构建产物" >&2; exit 1; }

if [ "${1:-}" = "--print" ]; then
  printf '%s\n' "${existing[@]}"
  exit 0
fi
[ $# -eq 1 ] || { echo "用法：$0 <输出.tgz> | --print" >&2; exit 2; }

# 输出目录不一定存在（没有上一段交接物的节点不会经过下载那一步去建 /tmp/node）
mkdir -p "$(dirname "$1")"
echo "[handoff] ${existing[*]}"
tar -czf "$1" "${existing[@]}"
du -h "$1"
