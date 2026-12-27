#!/usr/bin/env bash
# check-commit-signoff.sh —— 提交说明门禁：提交信息里不许带 `Co-Authored-By: …claude`
#
# 为什么：GitHub 按 `Co-Authored-By:` 行把提交算给对应账号，`noreply@anthropic.com` 对应 `claude`，
# 仓库的贡献者列表里就多出一个第三方账号（552 踩过，已强推去掉；用户 2026-12-14 裁决）。
# 规则正文：AGENTS.md「提交署名」/ docs/specs/VERSION-NOTES.md §一.5。
#
# 本机有 commit-msg 钩子拦（`.git/hooks/commit-msg`，不入库）；这一支是入库的那一份，
# CI 的 `commit-msg` 门禁跑它。两边同一条正则：`^[[:space:]]*Co-Authored-By:.*claude`（不分大小写）。
#
# 用法：
#   tools/build/check-commit-signoff.sh --since 2026-12-14
#   tools/build/check-commit-signoff.sh --since 2026-12-14 --range <before>..<after>
#   tools/build/check-commit-signoff.sh --root <repo-dir> --since 2026-12-14
#
# 不传 --range 时检查当前 HEAD 可达、提交日期不早于 --since 的全部提交。**含合并提交** ——
# 合并提交的信息同样会被 GitHub 算进贡献者（check-commit-en.sh 跳过合并，是因为合并提交不上发布页）。
# 时间基准固定 UTC+8（`RELEASE_TZ` 可覆盖）：`--since` 与提交日期都按 +08:00 截断。
#
# 退出码：0 全部合规；1 有提交带署名；2 参数错误。

set -euo pipefail

# 时间基准固定 UTC+8。Asia/Shanghai 需要 tzdata；精简容器没有时退回 POSIX 固定偏移
# UTC-8（POSIX 符号相反：UTC-8 就是 UTC+08:00）。其他项目可用 RELEASE_TZ 覆盖。
if [ -n "${RELEASE_TZ:-}" ]; then
  export TZ="${RELEASE_TZ}"
else
  export TZ="Asia/Shanghai"
  # 探一下时区数据在不在（`date +%z` 落在 +0800 就算认得）；认不得就退回固定偏移。
  # 不用 `date … | grep -q`：pipefail 下 grep -q 提前退出会让上游拿到 SIGPIPE、退出码变成 141（shellcheck SC2337）。
  if [ "$(date +%z 2>/dev/null || true)" != "+0800" ]; then
    export TZ="UTC-8"
  fi
fi

ROOT_ARG=""
SINCE=""
RANGE=""

while [ $# -gt 0 ]; do
  case "$1" in
    --root) ROOT_ARG="${2:-}"; shift 2 ;;
    --since) SINCE="${2:-}"; shift 2 ;;
    --range) RANGE="${2:-}"; shift 2 ;;
    -h|--help) awk 'NR==1{next} /^set -euo pipefail$/{exit} {print}' "$0"; exit 0 ;;
    *) echo "未知参数: $1" >&2; exit 2 ;;
  esac
done

if [ -z "$SINCE" ] && [ -z "$RANGE" ]; then
  echo "用法：check-commit-signoff.sh --since YYYY-MM-DD [--range A..B] [--root <repo-dir>]" >&2
  exit 2
fi

# 复用入口：默认在当前目录跑；传 --root 时指向调用方工作区。
if [ -n "$ROOT_ARG" ]; then
  cd "$ROOT_ARG"
fi

if [ -n "$SINCE" ] && [[ ! "$SINCE" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
  echo "--since 需要 YYYY-MM-DD：$SINCE" >&2
  exit 2
fi

# 格式对但日历上不存在（2026-13-45）：GNU date 认得出来就拦；没有 GNU date 的系统只做格式检查。
# 不拦的话，一个写错的起点会「检查 0 个提交 ✅」—— 门禁看着是绿的，其实什么都没查。
if [ -n "$SINCE" ] && date -d "2000-01-01" >/dev/null 2>&1; then
  if [ "$(date -d "$SINCE" +%Y-%m-%d 2>/dev/null || true)" != "$SINCE" ]; then
    echo "--since 不是有效日期：$SINCE" >&2
    exit 2
  fi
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

OFFENDING=()
CHECKED=0

while IFS=$'\t' read -r sha date subject; do
  [ -z "${sha:-}" ] && continue
  if [ -n "$SINCE" ] && [[ "$date" < "$SINCE" ]]; then
    continue
  fi
  CHECKED=$((CHECKED + 1))
  # 整条提交说明（标题 + 正文）逐行看；here-string 不走管道，grep -q 提前退出不会连累上游。
  body=$(git show -s --format=%B "$sha" 2>/dev/null || true)
  if grep -qiE '^[[:space:]]*Co-Authored-By:.*claude' <<< "$body"; then
    OFFENDING+=("$sha $subject")
  fi
done < <(git log "${LOG_REV[@]}" --date=format-local:%Y-%m-%d --format='%H%x09%cd%x09%s' 2>/dev/null || true)

if [ "${#OFFENDING[@]}" -gt 0 ]; then
  {
    echo "以下提交的说明里带了 Co-Authored-By: …claude（规则自 ${SINCE:-范围起点} 生效）："
    for m in "${OFFENDING[@]}"; do echo "  - $m"; done
    echo ""
    echo "提交信息里不要写这一行（提交时本机钩子会拒；CI 的 commit-msg 门禁也查）。"
    echo "已经推送的提交不改写历史 —— 署名行只能靠重写去掉，强推前先问用户。"
    echo "规则见 AGENTS.md「提交署名」/ docs/specs/VERSION-NOTES.md §一.5。"
  } >&2

  if [ "${GITHUB_ACTIONS:-}" = "true" ]; then
    echo "::error title=提交说明带 Claude 共同作者署名::${#OFFENDING[@]} 个提交带 Co-Authored-By: …claude（规则见 docs/specs/VERSION-NOTES.md §一.5）"
  fi
  exit 1
fi

echo "✅ 提交说明均无 Claude 共同作者署名（检查 $CHECKED 个提交${SINCE:+，起点 $SINCE}）"
