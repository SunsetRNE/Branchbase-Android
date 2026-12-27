#!/usr/bin/env bash
# check-commit-version-test.sh —— check-commit-version.sh 的行为钉子
#
# 钉这些（任何一条坏了，提交契约的版本号部分就没有执行者）：
#   合规的提交放行；标题缺版本号尾巴 / 标题与 version.properties 不一致（号、版本名）/ 标题不是 type(scope) 开头 → 拦；
#   versionCode 没涨、回退、跳号没写「跳号」→ 拦；跳号写了「跳号」→ 放行；
#   §三 缺那一行 / §三 标题的「当前」没改 / §二 缺条目 / 正文没有 ① → 拦；
#   合并提交不查；--since 之前的旧提交不查；参数错 exit 2；范围起点不在本地时退回 --since。
#
# 用法：tools/build/check-commit-version-test.sh（CI 的 commit-msg job 会跑）

set -euo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT HUP INT TERM

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

# 仓库放在 $TMP/repo：门禁的输出写到 $TMP 根下，别让 `git add -A` 把 out / err 提交进去。
mkdir -p "$TMP/repo/tools/build" "$TMP/repo/docs/specs"
cp "$SCRIPT_DIR/check-commit-version.sh" "$TMP/repo/tools/build/"

cd "$TMP/repo"
git init -q
git symbolic-ref HEAD refs/heads/main
git config user.name "Test User"
git config user.email "test@example.com"

# 写一个 versionCode = $1 的状态：version.properties + VERSION-NOTES（§二 条目 + §三 标题与那一行）。
# 开关：NO_ENTRY=1 不写 §二 条目；NO_LINE=1 不写 §三 那一行；HEADER_N=数字 改 §三 标题的「当前」；LINE_NOTE=文字 改那一行的说明。
state() {
  local n="$1"
  printf 'versionName=2.3.5\nversionCode=%s\n' "$n" > version.properties
  {
    printf "# 版本记录\n\n## 二、\`versionName\` 条目（当前：2.3.5）\n\n### 2.3.5\n\n"
    if [ "${NO_ENTRY:-0}" != 1 ]; then
      printf '%s **第 %s 条**（2026-12-28，versionCode %s）：\n   改了什么。\n\n' "$n" "$n" "$n"
    fi
    printf "## 三、\`versionCode\` 流水（当前：%s → 1）\n\n" "${HEADER_N:-$n}"
    if [ "${NO_LINE:-0}" != 1 ]; then
      printf -- '- **%s**：**第 %s 条** —— %s\n' "$n" "$n" "${LINE_NOTE:-说明}"
    fi
    printf '\n## 四、归档\n'
  } > docs/specs/VERSION-NOTES.md
}

# 提交并打标签；NO_BODY=1 时正文只有 EN 行（没有 ①）。
# 每个提交往 probe.txt 追加一行：「versionCode 没涨」那几条要提交一模一样的版本状态，没有它 git 会说「nothing to commit」。
commit_as() { # $1 = 标题, $2 = 标签
  printf '%s\n' "$2" >> probe.txt
  git add -A
  if [ "${NO_BODY:-0}" = 1 ]; then
    git commit -q -m "$1" -m "EN: probe"
  else
    git commit -q -m "$1" -m "$(printf '① 改了什么。\n② 实测：无。\n\nEN: probe')"
  fi
  git tag "$2"
}

# 只看标签那一个提交：pass 要 exit 0；fail 要 exit 1 且 stderr 里有 $3。
expect() { # $1 = 标签, $2 = pass / fail, $3 = 期望 stderr 里的字样
  local range="$1" want="$2" needle="${3:-}" code
  if git rev-parse -q --verify "$1^" >/dev/null 2>&1; then range="$1^..$1"; fi
  set +e
  bash tools/build/check-commit-version.sh --since 2020-01-01 --range "$range" >"$TMP/out" 2>"$TMP/err"
  code=$?
  set -e
  if [ "$want" = pass ]; then
    [ "$code" -eq 0 ] || fail "$1 应放行，实际 exit $code：$(head -4 "$TMP/err")"
  else
    [ "$code" -eq 1 ] || fail "$1 应拦下，实际 exit $code"
    grep -q -- "$needle" "$TMP/err" || fail "$1 的 stderr 里没有「$needle」：$(head -6 "$TMP/err")"
  fi
}

run() { # 跑门禁，退出码放进 CODE
  set +e
  bash tools/build/check-commit-version.sh "$@" >"$TMP/out" 2>"$TMP/err"
  CODE=$?
  set -e
}

# ───────── 合规 ─────────
state 1
commit_as "chore: 初始（2.3.5 / versionCode 1）" t0
expect t0 pass
state 2
commit_as "feat(x): 第二条（2.3.5 / versionCode 2）" t1
expect t1 pass

# ───────── ① 标题 ─────────
state 3
commit_as "fix: 少写了版本号" t2
expect t2 fail "标题没有以"
state 4
commit_as "fix: 标题与文件不一致（2.3.5 / versionCode 5）" t3
expect t3 fail "versionCode 5 与 version.properties 的 4"
state 5
commit_as "fix: 版本名不一致（9.9.9 / versionCode 5）" t4
expect t4 fail "versionName 9.9.9"
state 6
commit_as "顺手改一下（2.3.5 / versionCode 6）" t5
expect t5 fail "type(scope)"

# ───────── ② versionCode ─────────
state 6
commit_as "fix: 没有加一（2.3.5 / versionCode 6）" t6
expect t6 fail "没有涨"
state 5
commit_as "fix: 回退（2.3.5 / versionCode 5）" t7
expect t7 fail "没有涨"
state 9
commit_as "fix: 跳号没写原因（2.3.5 / versionCode 9）" t8
expect t8 fail "跳号"
LINE_NOTE="跳号：两个会话撞号，取更大的"
state 12
unset LINE_NOTE
commit_as "fix: 跳号写了原因（2.3.5 / versionCode 12）" t9
expect t9 pass

# ───────── ③④⑤ 回写与正文 ─────────
NO_LINE=1
state 13
unset NO_LINE
commit_as "fix: 缺 §三 那一行（2.3.5 / versionCode 13）" t10
expect t10 fail "§三 没有"
NO_ENTRY=1
state 14
unset NO_ENTRY
commit_as "fix: 缺 §二 条目（2.3.5 / versionCode 14）" t11
expect t11 fail "§二 没有"
HEADER_N=14
state 15
unset HEADER_N
commit_as "fix: §三 标题没改（2.3.5 / versionCode 15）" t12
expect t12 fail "「当前」不是 15"
NO_BODY=1
state 16
commit_as "fix: 正文没有分点（2.3.5 / versionCode 16）" t13
unset NO_BODY
expect t13 fail "①②③"

# ───────── 合并提交不查（侧支那条是合规的） ─────────
git checkout -q -b side t13
state 17
commit_as "feat: 侧支（2.3.5 / versionCode 17）" side1
git checkout -q main
git merge --no-ff -m "Merge branch 'side'" side >/dev/null
git tag t14
run --since 2020-01-01 --range t13..t14
[ "$CODE" -eq 0 ] || fail "合并提交不该查（侧支那条合规）：exit $CODE，$(head -4 "$TMP/err")"

# ───────── --since 之前的旧提交不查 ─────────
git checkout -q -b old t1
state 3
git add -A
GIT_COMMITTER_DATE="2019-12-31T12:00:00+08:00" git commit -q -m "fix: 旧提交，标题没版本号" -m "EN: probe"
run --since 2026-12-28
[ "$CODE" -eq 0 ] || fail "规则生效日之前的提交不该查：exit $CODE"
run --since 2019-01-01 --range t1..HEAD
[ "$CODE" -eq 1 ] || fail "把起点提前到规则之前，这条应该被查出来：exit $CODE"
git checkout -q main

# ───────── 参数错 / 范围起点不在本地 ─────────
run
[ "$CODE" -eq 2 ] || fail "没传范围时应 exit 2，实际 $CODE"
run --since 2026-13-45
[ "$CODE" -eq 2 ] || fail "--since 不是日期时应 exit 2，实际 $CODE"
run --bogus
[ "$CODE" -eq 2 ] || fail "未知参数应 exit 2，实际 $CODE"

git checkout -q -b clean t1
state 3
commit_as "fix: 干净（2.3.5 / versionCode 3）" t15
run --since 2020-01-01 --range deadbeefdeadbeefdeadbeefdeadbeefdeadbeef..HEAD
[ "$CODE" -eq 0 ] || fail "范围起点不在本地时应退回 --since 并 exit 0，实际 $CODE"
grep -q '退回 --since' "$TMP/err" || fail "范围起点不在本地时没有说明退回 --since"

echo "✅ check-commit-version.sh：合规 / 标题四种 / 没涨 / 回退 / 跳号（有理由与没理由）/ §三 / §二 / 正文 / 合并提交 / 旧提交 / 参数错 / 范围起点缺失 均通过"
