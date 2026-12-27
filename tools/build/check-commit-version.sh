#!/usr/bin/env bash
# check-commit-version.sh —— 提交契约门禁：versionCode +1、标题带版本号、version.properties 与 VERSION-NOTES 回写
#
# 为什么：`docs/specs/VERSION-NOTES.md` §一.2 的五件事里，第 2（versionCode +1）、第 3（§二 条目 + §三 一行）、
# 第 4（version.properties）与第 5 的标题部分（标题带（<versionName> / versionCode N））此前只有文档、没有执行者 ——
# 2026-12-28 的有效性试验（§12 试验 C9）在隔离副本里造了一个 versionCode 不动 / 标题不合规 / 不回写 / 夹带无关文件的提交，
# 四道检查全绿。用户 2026-12-28 裁决：旧的提交按旧规则走、不动它；已有的规则按已有的规则走；新增的规则按现有的规则新增 ——
# 所以这一支与 check-commit-en.sh / check-commit-signoff.sh 同一套写法：`--since` 之前的提交不查，CI 的 `commit-msg` 门禁跑它。
#
# 逐条查什么（都对着该提交自己的文件，不是当前工作树）：
#   ① 标题以 `type(scope): …（<versionName> / versionCode N）` 的样子结尾，且 versionName 与 N 等于该提交里
#      version.properties 的两个值（§一.5）；
#   ② N 比第一条父提交的 versionCode 大 1（§一.4「只涨不退」；跳号要在 §三 那一行写「跳号」）；
#   ③ 该提交的 `docs/specs/VERSION-NOTES.md` §三 有一行 `- **N**：`，§三 标题里的「当前：N」也是 N（§一.2 第 3 件、§一.6）；
#   ④ 同一份文件 §二 有 versionCode N 的条目（§一.2 第 3 件）；
#   ⑤ 正文有 ①②③ 分点（§一.5）。
# 合并提交不查（它不是「进 main 的一个提交」，不带版本号）。
# 「不夹带无关改动」（AGENTS.md）没法机械判断，仍靠评审。
#
# 用法：
#   tools/build/check-commit-version.sh --since 2026-12-28
#   tools/build/check-commit-version.sh --since 2026-12-28 --range <before>..<after>
#   tools/build/check-commit-version.sh --root <repo-dir> --since 2026-12-28
#
# 不传 --range 时检查当前 HEAD 可达、提交日期不早于 --since 的全部非合并提交。
# 时间基准固定 UTC+8（`RELEASE_TZ` 可覆盖）：`--since` 与提交日期都按 +08:00 截断。
#
# 退出码：0 全部合规；1 有提交不合规；2 参数错误。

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
  echo "用法：check-commit-version.sh --since YYYY-MM-DD [--range A..B] [--root <repo-dir>]" >&2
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
  # 往前多取两天只是保险：git 对「裸日期」会补上当前时刻（`--since=2026-12-28` 是当天此刻，不是当天零点），
  # 提交者本地时区与 Git 的近似日期解析也各差一点。精确过滤在下面按日期字符串做。
  # macOS 没有 `date -d` 时退回全量（只是慢，不会漏）。
  if [ -n "$SINCE" ] && LOG_SINCE=$(date -d "$SINCE - 2 days" +%Y-%m-%d 2>/dev/null); then
    LOG_REV=(--since="$LOG_SINCE" "HEAD")
  else
    LOG_REV=("HEAD")
  fi
fi

NOTES="docs/specs/VERSION-NOTES.md"
TITLE_RE='^[a-z][a-z-]*(\([^)]*\))?: .+'
OFFENDING=()
CHECKED=0

while IFS=$'\t' read -r sha date subject; do
  [ -z "${sha:-}" ] && continue
  if [ -n "$SINCE" ] && [[ "$date" < "$SINCE" ]]; then
    continue
  fi
  CHECKED=$((CHECKED + 1))
  reasons=()

  # ───────── ① 标题 ─────────
  title_vn=""
  title_vc=""
  if [[ "$subject" != *（* || "$subject" != *） ]]; then
    reasons+=("标题没有以「（<versionName> / versionCode N）」结尾")
  else
    # 取最后一个「（」之后的部分：多字节括号按字节匹配，不进方括号表达式，避开 locale 差异。
    tail="${subject##*（}"
    if [[ "$tail" =~ ^(.+)\ /\ versionCode\ ([0-9]+)）$ ]]; then
      title_vn="${BASH_REMATCH[1]}"
      title_vc="${BASH_REMATCH[2]}"
    else
      reasons+=("标题没有以「（<versionName> / versionCode N）」结尾")
    fi
  fi
  if [[ ! "$subject" =~ $TITLE_RE ]]; then
    reasons+=("标题不是 \`type(scope): …\` 开头")
  fi

  props=$(git show "$sha:version.properties" 2>/dev/null || true)
  file_vn=$(grep -m1 '^versionName=' <<< "$props" || true)
  file_vn="${file_vn#versionName=}"
  file_vc=$(grep -m1 '^versionCode=' <<< "$props" || true)
  file_vc="${file_vc#versionCode=}"

  if [ -z "$file_vc" ] || [[ ! "$file_vc" =~ ^[0-9]+$ ]]; then
    reasons+=("该提交里读不到 version.properties 的 versionCode")
  else
    if [ -n "$title_vc" ] && [ "$title_vc" != "$file_vc" ]; then
      reasons+=("标题的 versionCode $title_vc 与 version.properties 的 $file_vc 不一致")
    fi
    if [ -n "$title_vn" ] && [ "$title_vn" != "$file_vn" ]; then
      reasons+=("标题的 versionName $title_vn 与 version.properties 的 $file_vn 不一致")
    fi

    # ───────── ② 比第一条父提交 +1 ─────────
    parent_props=$(git show "$sha^:version.properties" 2>/dev/null || true)
    parent_vc=$(grep -m1 '^versionCode=' <<< "$parent_props" || true)
    parent_vc="${parent_vc#versionCode=}"
    if [[ "$parent_vc" =~ ^[0-9]+$ ]]; then
      if [ "$file_vc" -le "$parent_vc" ]; then
        reasons+=("versionCode 没有涨（上一条 $parent_vc，这一条 $file_vc）")
      elif [ "$file_vc" -ne $((parent_vc + 1)) ]; then
        line=$(git grep -h -E -e "^- \*\*${file_vc}\*\*：" "$sha" -- "$NOTES" 2>/dev/null || true)
        if [[ "$line" != *跳号* ]]; then
          reasons+=("versionCode 跳号（上一条 $parent_vc，这一条 $file_vc），§三 那一行没写「跳号」")
        fi
      fi
    fi

    # ───────── ③④ VERSION-NOTES 回写 ─────────
    if ! git grep -q -E -e "^- \*\*${file_vc}\*\*：" "$sha" -- "$NOTES" 2>/dev/null; then
      reasons+=("VERSION-NOTES §三 没有 \`- **${file_vc}**：\` 这一行")
    fi
    if ! git grep -q -E -e "^## 三、.*（当前：${file_vc} → [0-9]+）" "$sha" -- "$NOTES" 2>/dev/null; then
      reasons+=("VERSION-NOTES §三 标题里的「当前」不是 ${file_vc}")
    fi
    # §二 条目的圆括号里 versionCode 后面可能还有「，用户裁决…」之类，所以两种收尾都认。
    if ! git grep -q -E -e "^[^ ]+ \*\*.*\*\*（.*versionCode ${file_vc}，" "$sha" -- "$NOTES" 2>/dev/null &&
      ! git grep -q -E -e "^[^ ]+ \*\*.*\*\*（.*versionCode ${file_vc}）" "$sha" -- "$NOTES" 2>/dev/null; then
      reasons+=("VERSION-NOTES §二 没有 versionCode ${file_vc} 的条目")
    fi
  fi

  # ───────── ⑤ 正文分点 ─────────
  body=$(git show -s --format=%b "$sha" 2>/dev/null || true)
  if ! grep -q '^①' <<< "$body"; then
    reasons+=("正文没有 ①②③ 分点")
  fi

  if [ "${#reasons[@]}" -gt 0 ]; then
    entry="  - $sha $subject"
    for r in "${reasons[@]}"; do
      entry="$entry"$'\n'"      - $r"
    done
    OFFENDING+=("$entry")
  fi
done < <(git log "${LOG_REV[@]}" --no-merges --date=format-local:%Y-%m-%d --format='%H%x09%cd%x09%s' 2>/dev/null || true)

if [ "${#OFFENDING[@]}" -gt 0 ]; then
  {
    echo "以下提交不合提交契约的版本号部分（规则自 ${SINCE:-范围起点} 生效）："
    for m in "${OFFENDING[@]}"; do echo "$m"; done
    echo ""
    echo "怎么改：标题写成 \`type(scope): …（<versionName> / versionCode N）\`；version.properties 的 versionCode 比上一条 +1；"
    echo "§二 加一条（…，versionCode N）、§三 顶部加一行 \`- **N**：…\` 并把 §三 标题的「当前」改成 N；正文用 ①②③ 分点。"
    echo "规则见 docs/specs/VERSION-NOTES.md §一.2 / §一.4 / §一.5。已经推送的提交不改写历史 —— 门禁只管 --since 之后的。"
  } >&2

  if [ "${GITHUB_ACTIONS:-}" = "true" ]; then
    echo "::error title=提交契约的版本号部分不合规::${#OFFENDING[@]} 个提交没按契约走 versionCode / 标题 / VERSION-NOTES 回写（规则见 docs/specs/VERSION-NOTES.md §一）"
  fi
  exit 1
fi

echo "✅ 提交契约的版本号部分均合规（检查 $CHECKED 个提交${SINCE:+，起点 $SINCE}）"
