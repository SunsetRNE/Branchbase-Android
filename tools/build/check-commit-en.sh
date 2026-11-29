#!/usr/bin/env bash
# check-commit-en.sh —— 提交说明门禁：规则生效日之后的提交必须有 `EN: <英文摘要>` 一行
#
# 为什么单独一支脚本：发布页英文区的逐条提交描述取自提交正文的 `EN:` 行
# （tools/build/release-notes.sh，见 docs/specs/BUILD-NOTES.md §八）。等到发版才发现
# 缺一行就晚了 —— 已推送的提交不能改写，只能在补录表里补；所以 CI 在 push / PR 时就拦。
#
# 用法：
#   tools/build/check-commit-en.sh --since 2026-11-30
#   tools/build/check-commit-en.sh --since 2026-11-30 --range <before>..<after>
#   tools/build/check-commit-en.sh --root <repo-dir> --since 2026-11-30
#
# 不传 --range 时检查当前 HEAD 可达、提交日期不早于 --since 的全部非合并提交。
# 作者名以 `[bot]` 结尾的（如 github-actions[bot]）跳过 —— 它们不上发布页。
# 已推送但漏写的提交不能改写历史：在 tools/build/release-en-summaries.tsv 里按 SHA
# 补录（`--en-map` 可换路径），本脚本与发布页都认这条补录。
# 时间基准固定 UTC+8（`RELEASE_TZ` 可覆盖）：`--since` 与提交日期都按 +08:00 截断。
#
# 退出码：0 全部合规；1 有提交缺 EN；2 参数错误。

set -euo pipefail

# 时间基准固定 UTC+8。Asia/Shanghai 需要 tzdata；精简容器没有时退回 POSIX 固定偏移
# UTC-8（POSIX 符号相反：UTC-8 就是 UTC+08:00）。其他项目可用 RELEASE_TZ 覆盖。
if [ -n "${RELEASE_TZ:-}" ]; then
  export TZ="${RELEASE_TZ}"
else
  export TZ="Asia/Shanghai"
  if ! date +%z 2>/dev/null | grep -q '^+0800$'; then
    export TZ="UTC-8"
  fi
fi

# `--since` 与提交日期都先落到 +08:00，避免「+8 凌晨」在 UTC 上算前一天。

ROOT_ARG=""
SINCE=""
RANGE=""
EN_MAP=""
EN_MAP_EXPLICIT=0

while [ $# -gt 0 ]; do
  case "$1" in
    --root) ROOT_ARG="${2:-}"; shift 2 ;;
    --since) SINCE="${2:-}"; shift 2 ;;
    --range) RANGE="${2:-}"; shift 2 ;;
    --en-map) EN_MAP="${2:-}"; EN_MAP_EXPLICIT=1; shift 2 ;;
    -h|--help) awk 'NR==1{next} /^set -euo pipefail$/{exit} {print}' "$0"; exit 0 ;;
    *) echo "未知参数: $1" >&2; exit 2 ;;
  esac
done

if [ -z "$SINCE" ] && [ -z "$RANGE" ]; then
  echo "用法：check-commit-en.sh --since YYYY-MM-DD [--range A..B] [--root <repo-dir>] [--en-map 补录表]" >&2
  exit 2
fi

# 复用入口：默认在当前目录跑；composite action 传 --root 指向调用方工作区。
if [ -n "$ROOT_ARG" ]; then
  cd "$ROOT_ARG"
fi

if [ -n "$SINCE" ] && [[ ! "$SINCE" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
  echo "--since 需要 YYYY-MM-DD：$SINCE" >&2
  exit 2
fi

# 补录表：与 release-notes.sh 用同一份（默认路径相同），否则「补录后发布页能过、
# CI 仍红」会变成永久红。表格式：`SHA<TAB>English summary`，`#` 开头为注释。
if [ -z "$EN_MAP" ] && [ -f "tools/build/release-en-summaries.tsv" ]; then
  EN_MAP="tools/build/release-en-summaries.tsv"
fi
if [ -n "$EN_MAP" ] && [ ! -f "$EN_MAP" ] && [ "$EN_MAP_EXPLICIT" -eq 1 ]; then
  echo "--en-map 指向的文件不存在：$EN_MAP" >&2
  exit 2
fi

declare -A EN_MAP_SHA=()
if [ -n "$EN_MAP" ] && [ -f "$EN_MAP" ]; then
  while IFS=$'\t' read -r map_sha map_en; do
    map_sha="${map_sha%$'\r'}"
    [ -z "$map_sha" ] && continue
    [[ "$map_sha" == \#* ]] && continue
    [ -z "${map_en:-}" ] && continue
    EN_MAP_SHA["$map_sha"]=1
  done < "$EN_MAP"
fi

# 强制推送会把范围起点冲掉；取不到就退回 --since，避免拿一个不存在的对象报假红。
if [ -n "$RANGE" ]; then
  RANGE_START="${RANGE%%..*}"
  if ! git rev-parse --verify --quiet "$RANGE_START^{commit}" >/dev/null 2>&1; then
    echo "范围起点 $RANGE_START 不在本地，退回 --since ${SINCE:-（未设）}" >&2
    RANGE=""
  fi
fi

if [ -n "$RANGE" ]; then
  LOG_REV=("$RANGE")
else
  # `TZ` 已在文件头固定为 UTC+8；`--since` 与下面的 `%cd` 都按 +08:00 截断。
  # 往前多取两天只是保险（提交者本地时区 / Git 的近似日期解析）。
  # macOS 没有 `date -d` 时退回全量（只是慢，不会漏）。
  if [ -n "$SINCE" ] && LOG_SINCE=$(date -d "$SINCE - 2 days" +%Y-%m-%d 2>/dev/null); then
    LOG_REV=(--since="$LOG_SINCE" "HEAD")
  else
    LOG_REV=("HEAD")
  fi
fi

MISSING=()
CHECKED=0

while IFS=$'\t' read -r sha date author subject; do
  [ -z "${sha:-}" ] && continue
  [[ "$author" == *'[bot]' ]] && continue
  if [ -n "$SINCE" ] && [[ "$date" < "$SINCE" ]]; then
    continue
  fi
  CHECKED=$((CHECKED + 1))
  # 已补录的提交不再要求正文里有 EN 行（补录是审计过的例外，不是绕过）
  [ -n "${EN_MAP_SHA[$sha]:-}" ] && continue
  body=$(git show -s --format=%b "$sha" 2>/dev/null || true)
  if ! printf '%s\n' "$body" | grep -qiE '^[[:space:]]*EN:[[:space:]]*[^[:space:]]'; then
    MISSING+=("$sha $subject")
  fi
done < <(git log "${LOG_REV[@]}" --no-merges --date=format-local:%Y-%m-%d --format='%H%x09%cd%x09%an%x09%s' 2>/dev/null || true)

if [ "${#MISSING[@]}" -gt 0 ]; then
  {
    echo "以下提交缺少 EN: 英文摘要（规则自 ${SINCE:-范围起点} 生效）："
    for m in "${MISSING[@]}"; do echo "  - $m"; done
    echo ""
    echo "在提交正文加一行：EN: <English summary>"
    echo "已推送的提交不要改写历史；在 ${EN_MAP:-tools/build/release-en-summaries.tsv} 里按 SHA 补录。"
    echo "规则与版式见 docs/specs/BUILD-NOTES.md §八。"
  } >&2

  if [ "${GITHUB_ACTIONS:-}" = "true" ]; then
    echo "::error title=提交说明缺少 EN 摘要::${#MISSING[@]} 个提交没有 EN: 行（规则见 docs/specs/BUILD-NOTES.md §八）"
  fi
  exit 1
fi

echo "✅ 提交说明均带 EN 摘要（检查 $CHECKED 个提交${SINCE:+，起点 $SINCE}）"
