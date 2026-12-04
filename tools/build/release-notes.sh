#!/usr/bin/env bash
# release-notes.sh —— 生成发布页正文（完整双语：英文区 + 中文区，各自含两类引用）
#
# 规矩（2026-11-30 起，权威说明见 docs/specs/BUILD-NOTES.md §八）：
#   ① 发布页正文必须**完整双语**：英文区与中文区各自独立、都包含
#      「代码变更引用」与「代码提交描述引用」；英文在前，中文是权威正文。
#   ② 英文区的逐条提交描述来自**提交正文里**的 `EN: <English summary>` 一行；
#      **不做机器翻译**（1.2.11 的结论：逐条机翻不可维护且失真）。
#   ③ 自 2026-11-30 起的提交必须带这一行；发布时用 `--require-en-since 2026-11-30`
#      校验，缺了直接失败（exit 3），不允许发出「英文区半截中文」的发布页。
#      历史提交无法改写，可用 `--en-map`（默认 tools/build/release-en-summaries.tsv）
#      按 SHA 补录英文摘要。
#   ④ 每条提交后面带作者 `@login`；区末给「Contributors / 贡献者」。解析优先级见
#      BUILD-NOTES §8.2.1：release-authors.tsv > noreply 邮箱 > GitHub API > 作者名。
#   ⑤ 另给「Changes by type / 按类型分组」：按 conventional commit 前缀统计。
#   ⑥ 时间基准固定 UTC+8（`RELEASE_TZ` 可覆盖，见 BUILD-NOTES §8.6）：日期截止线用
#      `git --date=format-local` + `TZ`，不是提交者本地时区的 `%cs`。
#
# 与 GitHub 官方「自动生成发布说明」的关系：
#   **本页不再拼接官方那段**（它只有英文，会破坏「完整双语」）。两个 workflow 显式
#   关掉 generate_release_notes；PR 分组的价值由这里的提交清单覆盖（本项目多数改动
#   直接推 main，官方那段本来就常常为空）。分类配置 .github/release.yml 保留但当前不启用。
#
# 用法：
#   tools/build/release-notes.sh \
#     [--root <repo-dir>] \
#     --repo owner/name \
#     --tag v1.0.13-20260910-1231-30fcb35-beta \
#     --previous-pattern 'v*-beta' \
#     [--exclude-substring '-beta'] \
#     [--exclude-author 'github-actions[bot]'] \
#     [--require-en-since 2026-11-30] \
#     [--require-en] \
#     [--en-map tools/build/release-en-summaries.tsv] \
#     [--resolve-authors] \
#     [--author-map tools/build/release-authors.tsv] \
#     [--previous-out previous.txt] [--out notes.md] [--max 100] \
#     [--channels-registry tools/build/variants.json]
#
# 退出码：0 成功（即使没有提交也会生成合法正文）；2 参数错误；3 缺少 EN 摘要。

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

# runner 默认是 UTC，提交者又可能在任何时区 —— 所有「某日」判断都先落到 +08:00。

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
ROOT_DIR=$(cd "$SCRIPT_DIR/../.." && pwd)
cd "$ROOT_DIR"

ROOT_ARG=""
REPO=""
TAG=""
PATTERN=""
EXCLUDE=""
EXCLUDE_AUTHOR=""
OUT=""
PREVIOUS_OUT=""
MAX=100
EN_MAP=""
EN_MAP_EXPLICIT=0
AUTHOR_MAP=""
AUTHOR_MAP_EXPLICIT=0
RESOLVE_AUTHORS=0
REQUIRE_EN=0
REQUIRE_EN_SINCE=""
CHANNELS_REGISTRY="tools/build/variants.json"
VARIANT_TOOL="$SCRIPT_DIR/variant-matrix.py"

while [ $# -gt 0 ]; do
  case "$1" in
    --root) ROOT_ARG="${2:-}"; shift 2 ;;
    --repo) REPO="${2:-}"; shift 2 ;;
    --tag) TAG="${2:-}"; shift 2 ;;
    --previous-pattern) PATTERN="${2:-}"; shift 2 ;;
    --exclude-substring) EXCLUDE="${2:-}"; shift 2 ;;
    --exclude-author) EXCLUDE_AUTHOR="${2:-}"; shift 2 ;;
    --out) OUT="${2:-}"; shift 2 ;;
    --previous-out) PREVIOUS_OUT="${2:-}"; shift 2 ;;
    --max) MAX="${2:-}"; shift 2 ;;
    --en-map) EN_MAP="${2:-}"; EN_MAP_EXPLICIT=1; shift 2 ;;
    --author-map) AUTHOR_MAP="${2:-}"; AUTHOR_MAP_EXPLICIT=1; shift 2 ;;
    --resolve-authors) RESOLVE_AUTHORS=1; shift ;;
    --require-en) REQUIRE_EN=1; shift ;;
    --require-en-since) REQUIRE_EN_SINCE="${2:-}"; shift 2 ;;
    --channels-registry) CHANNELS_REGISTRY="${2:-}"; shift 2 ;;
    -h|--help) awk 'NR==1{next} /^set -euo pipefail$/{exit} {print}' "$0"; exit 0 ;;
    *) echo "未知参数: $1" >&2; exit 2 ;;
  esac
done

if [ -z "$REPO" ] || [ -z "$TAG" ]; then
  echo "用法：release-notes.sh --repo owner/name --tag <tag> [--previous-pattern 'v*-beta'] [--require-en-since YYYY-MM-DD] [--out file] [--previous-out file]" >&2
  exit 2
fi

if [ -n "$REQUIRE_EN_SINCE" ] && [[ ! "$REQUIRE_EN_SINCE" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
  echo "--require-en-since 需要 YYYY-MM-DD：$REQUIRE_EN_SINCE" >&2
  exit 2
fi

# 复用入口：默认在脚本所在仓库跑；其他项目（如 composite action）传 --root 指向调用方工作区。
if [ -n "$ROOT_ARG" ]; then
  ROOT_DIR=$(cd "$ROOT_ARG" && pwd)
  cd "$ROOT_DIR"
fi

# 渠道表由变体注册表生成（不再手写）：生成器随脚本走，注册表按 --root 指向的仓库找。
if [ ! -f "$VARIANT_TOOL" ]; then
  echo "缺少变体生成器：$VARIANT_TOOL（发布页渠道表由它生成）" >&2
  exit 2
fi
if [ -z "$CHANNELS_REGISTRY" ] || [ ! -f "$CHANNELS_REGISTRY" ]; then
  echo "缺少渠道表注册表：${CHANNELS_REGISTRY:-<空>}（--channels-registry 可指定）" >&2
  exit 2
fi

BASE_URL="https://github.com/$REPO"

# ── ⓪ 英文摘要补录表（只给历史提交用；不改变「提交正文是唯一真源」） ──
#
# 表格式：每行 `完整 SHA<TAB>English summary`；`#` 开头为注释。没有这张表也能跑，
# 只是规则生效日之前的提交只能标 `[zh]` 并引用中文标题。
if [ -z "$EN_MAP" ] && [ -f "tools/build/release-en-summaries.tsv" ]; then
  EN_MAP="tools/build/release-en-summaries.tsv"
fi

declare -A EN_SUMMARY=()
if [ -n "$EN_MAP" ]; then
  if [ ! -f "$EN_MAP" ]; then
    if [ "$EN_MAP_EXPLICIT" -eq 1 ]; then
      echo "--en-map 指向的文件不存在：$EN_MAP" >&2
      exit 2
    fi
  else
    while IFS=$'\t' read -r map_sha map_en; do
      map_sha="${map_sha%$'\r'}"
      map_en="${map_en%$'\r'}"
      [ -z "$map_sha" ] && continue
      [[ "$map_sha" == \#* ]] && continue
      [ -z "${map_en:-}" ] && continue
      EN_SUMMARY["$map_sha"]="$map_en"
    done < "$EN_MAP"
  fi
fi

# ── ⓪' 作者映射表：邮箱 → @login（覆盖 noreply / API 的解析结果） ──
#
# 表格式：每行 `email<TAB>@login`；`#` 开头为注释，邮箱不区分大小写。
# 解析优先级：本表 > `*@users.noreply.github.com` 里的用户名 > GitHub API
# （`--resolve-authors`，需要 GITHUB_TOKEN / GH_TOKEN）> 提交里的作者名（不带 @）。
if [ -z "$AUTHOR_MAP" ] && [ -f "tools/build/release-authors.tsv" ]; then
  AUTHOR_MAP="tools/build/release-authors.tsv"
fi

declare -A AUTHOR_LOGIN=()
if [ -n "$AUTHOR_MAP" ]; then
  if [ ! -f "$AUTHOR_MAP" ]; then
    if [ "$AUTHOR_MAP_EXPLICIT" -eq 1 ]; then
      echo "--author-map 指向的文件不存在：$AUTHOR_MAP" >&2
      exit 2
    fi
  else
    while IFS=$'\t' read -r map_email map_login; do
      map_email="${map_email%$'\r'}"
      map_login="${map_login%$'\r'}"
      [ -z "$map_email" ] && continue
      [[ "$map_email" == \#* ]] && continue
      [ -z "${map_login:-}" ] && continue
      case "$map_login" in
        @*) ;;
        *) map_login="@$map_login" ;;
      esac
      AUTHOR_LOGIN["$(printf '%s' "$map_email" | tr '[:upper:]' '[:lower:]')"]="$map_login"
    done < "$AUTHOR_MAP"
  fi
fi

if [ "$RESOLVE_AUTHORS" -eq 1 ] && [ -z "${GITHUB_TOKEN:-}" ] && [ -z "${GH_TOKEN:-}" ]; then
  echo "提示：--resolve-authors 没拿到 GITHUB_TOKEN/GH_TOKEN，回退到映射表 / noreply / 作者名" >&2
fi

# ── ① 找上一个同类标签：按创建时间倒序，取第一个「是 HEAD 祖先且不是本次标签」的 ──
PREVIOUS=""
if [ -n "$PATTERN" ]; then
  while IFS= read -r t; do
    [ -z "$t" ] && continue
    [ "$t" = "$TAG" ] && continue
    # 正式版锚定时要排除 beta 标签（同一版本的 beta 往往比正式版更新）
    if [ -n "$EXCLUDE" ] && [[ "$t" == *"$EXCLUDE"* ]]; then continue; fi
    if git merge-base --is-ancestor "$t" HEAD 2>/dev/null; then
      PREVIOUS="$t"
      break
    fi
  done < <(git tag --list "$PATTERN" --sort=-creatordate 2>/dev/null || true)
fi

# ── ② 收集提交 ──
#
# 注意必须用 `tformat` 而不是 `format`：`--pretty=format:` 输出**不带结尾换行**，
# 而 `while read` 读到「无换行的最后一行」时返回非零 → 循环体会被跳过，
# 表现为「只有一个提交时列表为空」这种诡异现象（本地实测踩到）。
#
# 同时按作者过滤：CI 自己提交的 `.so` / 校验文件（github-actions[bot]）不该出现在
# 用户看到的「改动记录」里。
collect_commits() {
  local range="$1"
  # shellcheck disable=SC2086
  git log $range --no-merges --pretty=tformat:"%H%x09%s%x09%an" 2>/dev/null \
    | { if [ -n "$EXCLUDE_AUTHOR" ]; then grep -v -F "$EXCLUDE_AUTHOR" || true; else cat; fi; } \
    | cut -f1,2
}

if [ -n "$PREVIOUS" ]; then
  RANGE="$PREVIOUS..HEAD"
else
  RANGE="-n $MAX"
fi

mapfile -t ALL_COMMITS < <(collect_commits "$RANGE")
TOTAL=${#ALL_COMMITS[@]}
COMMITS=()
for line in "${ALL_COMMITS[@]}"; do
  [ -z "$line" ] && continue
  [ "${#COMMITS[@]}" -ge "$MAX" ] && break
  COMMITS+=("$line")
done

# 提交正文里的 `EN: ...`（大小写不敏感；取第一行）。没有就返回空。
extract_en() {
  printf '%s\n' "$1" | awk '
    {
      line=$0
      if (tolower(line) ~ /^[[:space:]]*en:[[:space:]]*/) {
        sub(/^[[:space:]]*[Ee][Nn]:[[:space:]]*/, "", line)
        print line
        exit
      }
    }'
}

# GitHub API 反查提交作者（`--resolve-authors`）。返回 login，不带 @；失败返回空。
# 只对「映射表 / noreply 都解析不了」的邮箱调用，并且按邮箱缓存，一个发布通常只有几次。
api_login() {
  local sha="$1" token="${GITHUB_TOKEN:-${GH_TOKEN:-}}" api json login
  [ -n "$token" ] || return 0
  command -v curl >/dev/null 2>&1 || return 0
  command -v python3 >/dev/null 2>&1 || return 0
  api="${GITHUB_API_URL:-https://api.github.com}"
  json=$(curl -fsS --max-time 8 \
    -H "Authorization: Bearer $token" \
    -H "Accept: application/vnd.github+json" \
    -H "X-GitHub-Api-Version: 2022-11-28" \
    "$api/repos/$REPO/commits/$sha" 2>/dev/null) || return 0
  login=$(printf '%s' "$json" | python3 -c '
import sys, json
try:
    d = json.load(sys.stdin)
except Exception:
    raise SystemExit
a = d.get("author") or {}
print(a.get("login") or "")' 2>/dev/null) || return 0
  printf '%s' "$login"
}

declare -A AUTHOR_CACHE=()

# 邮箱 → 发布页上的署名。优先级：映射表 > noreply 邮箱 > GitHub API > 提交作者名。
resolve_author() {
  local email="$1" name="$2" sha="$3" key login
  key=$(printf '%s' "$email" | tr '[:upper:]' '[:lower:]')

  if [ -n "${AUTHOR_CACHE[$key]:-}" ]; then
    printf '%s' "${AUTHOR_CACHE[$key]}"
    return
  fi

  if [ -n "${AUTHOR_LOGIN[$key]:-}" ]; then
    login="${AUTHOR_LOGIN[$key]}"
  elif [[ "$email" =~ ^([0-9]+\+)?([A-Za-z0-9-]+)@users\.noreply\.github\.com$ ]]; then
    login="@${BASH_REMATCH[2]}"
  elif [ "$RESOLVE_AUTHORS" -eq 1 ]; then
    login=$(api_login "$sha")
    [ -n "$login" ] && login="@$login"
  fi

  [ -z "${login:-}" ] && login="${name:-unknown}"
  AUTHOR_CACHE["$key"]="$login"
  printf '%s' "$login"
}

# conventional commit 的类型（`feat(ui): ...` → feat）；不在封闭集合里就归 other。
type_of_subject() {
  local subject="$1" type
  type="${subject%%:*}"
  if [ "$type" = "$subject" ]; then
    printf 'other'
    return
  fi
  type="${type%%(*}"
  type=$(printf '%s' "$type" | tr '[:upper:]' '[:lower:]')
  case "$type" in
    feat|fix|perf|refactor|docs|test|build|ci|chore|style|merge|revert) printf '%s' "$type" ;;
    *) printf 'other' ;;
  esac
}

type_label() {
  local lang="$1" type="$2"
  if [ "$lang" = "en" ]; then
    case "$type" in
      feat) echo "New features" ;;
      fix) echo "Bug fixes" ;;
      perf) echo "Performance" ;;
      refactor) echo "Refactoring" ;;
      docs) echo "Documentation" ;;
      test) echo "Tests" ;;
      build) echo "Build" ;;
      ci) echo "CI" ;;
      chore) echo "Chores" ;;
      style) echo "Style" ;;
      merge) echo "Merges" ;;
      revert) echo "Reverts" ;;
      *) echo "Other" ;;
    esac
  else
    case "$type" in
      feat) echo "新功能" ;;
      fix) echo "缺陷修复" ;;
      perf) echo "性能与体验" ;;
      refactor) echo "重构" ;;
      docs) echo "文档" ;;
      test) echo "测试" ;;
      build) echo "构建" ;;
      ci) echo "持续集成" ;;
      chore) echo "杂项" ;;
      style) echo "样式" ;;
      merge) echo "合并" ;;
      revert) echo "回滚" ;;
      *) echo "其他" ;;
    esac
  fi
}

sanitize() {
  printf '%s' "$1" | tr -d '\r\n' | tr '|' '/' | sed 's/  */ /g'
}

# 先对**区间内全部提交**做 EN 校验（不止正文列出的前 MAX 条）——
# 否则第 101 条漏写 EN 时，发布页与 --require-en-since 都看不见它。
declare -A EN_ALL=()
declare -A SUBJECT_ALL=()
declare -A AUTHOR_ALL=()
declare -A AUTHOR_COUNTS=()
declare -A TYPE_COUNTS=()
MISSING=()

for line in "${ALL_COMMITS[@]}"; do
  [ -z "$line" ] && continue
  sha="${line%%$'\t'*}"
  subject="${line#*$'\t'}"

  # 一次 git show 取齐日期 / 作者邮箱 / 作者名 / 正文（正文用于抽 EN: 行）。
  meta=$(git show -s --date=format-local:%Y-%m-%d --format='%cd%x09%ae%x09%an%n%b' "$sha" 2>/dev/null || true)
  first="${meta%%$'\n'*}"
  body=""
  [ "$first" != "$meta" ] && body="${meta#*$'\n'}"
  if [[ "$first" == *$'\t'* ]]; then
    date="${first%%$'\t'*}"
    rest="${first#*$'\t'}"
    email="${rest%%$'\t'*}"
    name="${rest#*$'\t'}"
  else
    date=""
    email=""
    name=""
  fi

  en="${EN_SUMMARY[$sha]:-}"
  if [ -z "$en" ]; then
    en=$(extract_en "$body")
  fi

  if [ -z "$en" ]; then
    if [ "$REQUIRE_EN" -eq 1 ] || { [ -n "$REQUIRE_EN_SINCE" ] && { [[ "$date" > "$REQUIRE_EN_SINCE" ]] || [ "$date" = "$REQUIRE_EN_SINCE" ]; }; }; then
      MISSING+=("$sha $subject")
    fi
    # 规则生效前的历史提交：英文区如实标 [zh]，不伪造英文
    en="[zh] $subject"
  fi

  author=$(sanitize "$(resolve_author "$email" "$name" "$sha")")
  AUTHOR_ALL["$sha"]="$author"
  prev_author_count=${AUTHOR_COUNTS[$author]:-0}
  AUTHOR_COUNTS["$author"]=$((prev_author_count + 1))

  type=$(type_of_subject "$subject")
  prev_type_count=${TYPE_COUNTS[$type]:-0}
  TYPE_COUNTS["$type"]=$((prev_type_count + 1))

  EN_ALL["$sha"]="$(sanitize "$en")"
  SUBJECT_ALL["$sha"]="$(sanitize "$subject")"
done

if [ "${#MISSING[@]}" -gt 0 ]; then
  {
    echo "以下提交缺少 EN: 英文摘要（规则自 ${REQUIRE_EN_SINCE:-提交起} 生效）："
    for m in "${MISSING[@]}"; do echo "  - $m"; done
    echo ""
    echo "在提交正文加一行：EN: <English summary>"
    echo "历史提交无法改写，可在 ${EN_MAP:-tools/build/release-en-summaries.tsv} 里按 SHA 补录；规则与版式见 docs/specs/BUILD-NOTES.md §八。"
  } >&2
  exit 3
fi

# 正文只列前 MAX 条；EN / 中文标题都从上面按 SHA 取，避免重复 git show。
SHAS=()
SUBJECTS=()
ENS=()
HAS_ZH_FALLBACK=0
for line in "${COMMITS[@]}"; do
  [ -z "$line" ] && continue
  sha="${line%%$'\t'*}"
  SHAS+=("$sha")
  SUBJECTS+=("${SUBJECT_ALL[$sha]}")
  ENS+=("${EN_ALL[$sha]}")
  [[ "${EN_ALL[$sha]}" == \[zh\]* ]] && HAS_ZH_FALLBACK=1
done

# ── ③ 变更统计（供「代码变更引用」用） ──
#
# 注意：文件 diff 用 `git diff --numstat`，二进制文件输出 `-\t-\tpath`，需要单独处理。
FILES_LIST=()
FILE_ADD=0
FILE_DEL=0
if [ -n "$PREVIOUS" ]; then
  while IFS=$'\t' read -r added deleted path; do
    [ -z "${path:-}" ] && continue
    FILES_LIST+=("$added"$'\t'"$deleted"$'\t'"$path")
    [[ "$added" =~ ^[0-9]+$ ]] && FILE_ADD=$((FILE_ADD + added))
    [[ "$deleted" =~ ^[0-9]+$ ]] && FILE_DEL=$((FILE_DEL + deleted))
  done < <(git diff --numstat "$PREVIOUS..HEAD" 2>/dev/null || true)
fi
FILE_COUNT=${#FILES_LIST[@]}

# ── ④ 生成 markdown ──
#
# 版式：英文区与中文区各自完整，顺序都是「渠道表 → 代码变更引用 → 代码提交描述引用」。
# 版本信息不在这里 —— 由工作流在发布后用 gh release edit 追加到整页末尾（双语表）。

# 渠道表（单一真源）：`tools/build/variants.json` 的 channels 段 → 双语 markdown 表。
# 表头 / 行序 / 包名 / 签名说明 / 备注全部由注册表决定，本脚本里不再手写行；
# 加渠道只改变体注册表（BUILD-NOTES §10.2 Phase 2 / §8.7）。
print_channels_table() {
  local lang="$1"
  python3 "$VARIANT_TOOL" --target channels --lang "$lang" --registry "$CHANNELS_REGISTRY"
}

print_channels_en() {
  cat <<EOF

**Branchbase** — a third-party GitHub client for Android (Jetpack Compose UI over a Rust core).

EOF
  print_channels_table en
  cat <<EOF

- Docs: [README]($BASE_URL#readme) · [specs, Chinese, authoritative]($BASE_URL/blob/main/docs/specs/)
- License: MIT.
EOF
}

print_channels_zh() {
  cat <<EOF

**Branchbase** — Android 上的第三方 GitHub 客户端（Jetpack Compose 界面 + Rust 内核）。

EOF
  print_channels_table zh
  cat <<EOF

- 文档：[README]($BASE_URL#readme) · [设计规格（中文权威）]($BASE_URL/blob/main/docs/specs/)
- 许可证：MIT。
EOF
}

print_file_list() {
  local lang="$1" max=25 i=0 added deleted path label summary note binary
  [ "$FILE_COUNT" -le 0 ] && return 0

  if [ "$lang" = "en" ]; then
    summary="Changed files ($FILE_COUNT, expand)"
    binary="binary"
    note="> Only the $max largest files are listed; see the full diff above."
  else
    summary="变更文件（$FILE_COUNT 个，点击展开）"
    binary="二进制"
    note="> 仅列出变更最大的 $max 个文件，其余见上方「完整对比」。"
  fi

  echo "<details>"
  echo "<summary>$summary</summary>"
  echo ""
  while IFS=$'\t' read -r added deleted path; do
    [ -z "${path:-}" ] && continue
    i=$((i + 1))
    [ "$i" -gt "$max" ] && break
    if [[ "$added" =~ ^[0-9]+$ ]]; then
      label="+$added −$deleted"
    else
      label="$binary"
    fi
    printf -- '- `%s` — %s\n' "$path" "$label"
  done < <(printf '%s\n' "${FILES_LIST[@]}" \
    | awk -F'\t' '{a=($1=="-"||$1=="")?0:$1; d=($2=="-"||$2=="")?0:$2; print a+d"\t"$0}' \
    | sort -rn -k1,1 | cut -f2-)
  echo ""
  if [ "$FILE_COUNT" -gt "$max" ]; then
    echo "$note"
    echo ""
  fi
  echo "</details>"
  echo ""
}

print_change_refs() {
  local lang="$1" stats

  if [ "$lang" = "en" ]; then
    echo "### Code change references"
  else
    echo "### 代码变更引用"
  fi
  echo ""

  if [ -n "$PREVIOUS" ]; then
    if [ "$lang" = "en" ]; then
      echo "- **Full diff**: [\`$PREVIOUS\` → \`$TAG\`]($BASE_URL/compare/$PREVIOUS...$TAG)"
      stats="**$TOTAL** commits"
      if [ "$FILE_COUNT" -gt 0 ]; then
        stats="$stats · **$FILE_COUNT** files · +$FILE_ADD −$FILE_DEL"
      fi
      echo "- **Scope**: $stats"
      echo "- **Previous release**: [\`$PREVIOUS\`]($BASE_URL/releases/tag/$PREVIOUS)"
    else
      echo "- **完整对比**：[\`$PREVIOUS\` → \`$TAG\`]($BASE_URL/compare/$PREVIOUS...$TAG)"
      stats="**$TOTAL** 个提交"
      if [ "$FILE_COUNT" -gt 0 ]; then
        stats="$stats · **$FILE_COUNT** 个文件 · +$FILE_ADD −$FILE_DEL"
      fi
      echo "- **变更范围**：$stats"
      echo "- **上一发布**：[\`$PREVIOUS\`]($BASE_URL/releases/tag/$PREVIOUS)"
    fi
  else
    if [ "$lang" = "en" ]; then
      echo "- **Full diff**: first release (no previous tag), no comparison base yet"
      echo "- **Scope**: latest **$TOTAL** commits"
    else
      echo "- **完整对比**：首次发布（无上一个标签），暂无对比基准"
      echo "- **变更范围**：最近 **$TOTAL** 个提交"
    fi
  fi
  echo ""

  print_file_list "$lang"
}

print_commit_refs() {
  local lang="$1" i sha short text author

  if [ "$lang" = "en" ]; then
    echo "### Commit description references"
  else
    echo "### 代码提交描述引用"
  fi
  echo ""

  if [ "$TOTAL" -eq 0 ]; then
    if [ "$lang" = "en" ]; then
      echo "> No new commits in this range (likely a rebuild of the same commit)."
    else
      echo "> 本次没有新增提交（可能是同一次构建的重跑）。"
    fi
    echo ""
    return 0
  fi

  if [ "$lang" = "en" ]; then
    echo "> Each entry links to the full commit message; only the subject is quoted here."
  else
    echo "> 每条都链接到完整提交正文；这里只引用标题，便于扫读。"
  fi
  echo ""

  for i in "${!SHAS[@]}"; do
    sha="${SHAS[$i]}"
    short="${sha:0:7}"
    if [ "$lang" = "en" ]; then
      text="${ENS[$i]}"
    else
      text="${SUBJECTS[$i]}"
    fi
    author="${AUTHOR_ALL[$sha]}"
    printf -- '- [`%s`](%s/commit/%s) %s — %s\n' "$short" "$BASE_URL" "$sha" "$text" "$author"
  done

  if [ -n "$PREVIOUS" ] && [ "$TOTAL" -gt "$MAX" ]; then
    echo ""
    if [ "$lang" = "en" ]; then
      echo "> Only the first $MAX commits are listed; the remaining $((TOTAL - MAX)) are in the full diff above."
    else
      echo "> 仅列出前 $MAX 个提交，其余 $((TOTAL - MAX)) 个见上方「完整对比」。"
    fi
  fi
  echo ""
}

print_type_summary() {
  local lang="$1" type label count
  [ "$TOTAL" -eq 0 ] && return 0

  if [ "$lang" = "en" ]; then
    echo "### Changes by type"
    echo ""
    echo "| Type | Commits |"
    echo "|---|---:|"
  else
    echo "### 按类型分组"
    echo ""
    echo "| 类型 | 提交数 |"
    echo "|---|---:|"
  fi

  for type in feat fix perf refactor docs test build ci chore style merge revert other; do
    count="${TYPE_COUNTS[$type]:-0}"
    [ "$count" -eq 0 ] && continue
    label=$(type_label "$lang" "$type")
    printf '| %s | %s |\n' "$label" "$count"
  done
  echo ""
}

print_contributors() {
  local lang="$1" ident count
  [ "$TOTAL" -eq 0 ] && return 0

  if [ "$lang" = "en" ]; then
    echo "### Contributors"
  else
    echo "### 贡献者"
  fi
  echo ""

  while IFS=$'\t' read -r count ident; do
    [ -z "${ident:-}" ] && continue
    if [ "$lang" = "en" ]; then
      printf -- '- %s — %s commits\n' "$ident" "$count"
    else
      printf -- '- %s —— %s 个提交\n' "$ident" "$count"
    fi
  done < <(
    for ident in "${!AUTHOR_COUNTS[@]}"; do
      printf '%s\t%s\n' "${AUTHOR_COUNTS[$ident]}" "$ident"
    done | sort -rn -k1,1 -k2,2
  )
  echo ""
}

generate() {
  echo "<!-- 由 tools/build/release-notes.sh 生成：英文区与中文区各自完整；中文为权威。 -->"
  echo ""
  echo "## English"
  echo ""
  echo "> This English section and the Chinese section below are both complete; the Chinese section is authoritative."
  if [ "$HAS_ZH_FALLBACK" -eq 1 ]; then
    echo ">"
    echo "> Commits from before the \`EN:\` rule are quoted in their original Chinese and marked \`[zh]\`."
  fi
  print_channels_en
  echo ""
  print_change_refs en
  print_type_summary en
  print_commit_refs en
  print_contributors en
  echo "---"
  echo ""
  echo "## 中文（权威）"
  echo ""
  echo "> 上面的英文区与这里的中文区各自完整；中文是权威正文，两边由同一份数据生成。"
  print_channels_zh
  echo ""
  print_change_refs zh
  print_type_summary zh
  print_commit_refs zh
  print_contributors zh
}

if [ -n "$OUT" ]; then
  generate > "$OUT"
else
  generate
fi

if [ -n "$PREVIOUS_OUT" ]; then
  printf '%s' "$PREVIOUS" > "$PREVIOUS_OUT"
fi
