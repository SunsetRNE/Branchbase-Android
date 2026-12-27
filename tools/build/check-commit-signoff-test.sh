#!/usr/bin/env bash
# check-commit-signoff-test.sh —— check-commit-signoff.sh 的行为钉子
#
# 钉六件事（任何一条坏了，「不许带 Claude 共同作者署名」这条规则就没有执行者）：
#   ① 干净的提交全过（退出码 0）；
#   ② 正文带 `Co-Authored-By: Claude Code <noreply@anthropic.com>` → 退出码 1，并点名那条提交；
#   ③ 变体都算：小写 `co-authored-by:`、行首带缩进、只写 `claude` 单词；
#   ④ 别的共同作者（`Co-Authored-By: Someone Else <…>`）不算违规；
#   ⑤ 规则生效日之前的旧提交不查；合并提交的信息也查；
#   ⑥ 参数错（没传范围 / `--since` 不是日期 / 未知参数）→ 退出码 2；范围起点不在本地时退回 `--since`。
#
# 用法：tools/build/check-commit-signoff-test.sh（CI 的 commit-msg job 会跑）

set -euo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT HUP INT TERM

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

mkdir -p "$TMP/tools/build"
cp "$SCRIPT_DIR/check-commit-signoff.sh" "$TMP/tools/build/"

cd "$TMP"
git init -q
git symbolic-ref HEAD refs/heads/main
git config user.name "Test User"
git config user.email "test@example.com"

commit() { # $1 = 提交说明
  printf 'x\n' >> a.txt
  git add a.txt
  git commit -q -m "$1"
}

# 跑门禁：退出码放进 CODE，stderr 留在 $TMP/err
run() {
  set +e
  bash tools/build/check-commit-signoff.sh "$@" >"$TMP/out" 2>"$TMP/err"
  CODE=$?
  set -e
}

named() { # $1 = sha；stderr 里有没有点名它
  grep -q "^  - $1 " "$TMP/err"
}

# ───────── 搭一个临时仓库 ─────────

# ① 干净
commit "feat: 初始版本"
git tag v1.0.0
commit "fix: 干净的第二条"
CLEAN_SHA=$(git rev-parse HEAD)

# ② 正文带署名
commit "$(printf 'feat: 带署名\n\n正文一段\n\nCo-Authored-By: Claude Code <noreply@anthropic.com>')"
SIGNED_SHA=$(git rev-parse HEAD)

# ③ 变体
commit "$(printf 'feat: 小写\n\nco-authored-by: Claude Code <noreply@anthropic.com>')"
LOWER_SHA=$(git rev-parse HEAD)
commit "$(printf 'feat: 缩进\n\n  Co-Authored-By: claude-code <noreply@anthropic.com>')"
INDENT_SHA=$(git rev-parse HEAD)
commit "$(printf 'feat: 只写单词\n\nCo-Authored-By: claude')"
BARE_SHA=$(git rev-parse HEAD)

# ④ 别的共同作者
commit "$(printf 'feat: 别人\n\nCo-Authored-By: Someone Else <someone@example.com>')"
OTHER_SHA=$(git rev-parse HEAD)

# ⑤ 合并提交（侧支改另一个文件，合并不冲突）
git checkout -q -b side v1.0.0
printf 'y\n' > b.txt
git add b.txt
git commit -q -m "feat: 侧支"
git checkout -q main
git merge --no-ff -m "$(printf 'Merge branch side\n\nCo-Authored-By: Claude Code <noreply@anthropic.com>')" side >/dev/null
MERGE_SHA=$(git rev-parse HEAD)

# ───────── ②③④⑤：带署名的五条都点名，干净的两条不点名 ─────────

run --since 2026-12-14
[ "$CODE" -eq 1 ] || fail "带署名时应 exit 1，实际 $CODE"
for sha in "$SIGNED_SHA" "$LOWER_SHA" "$INDENT_SHA" "$BARE_SHA" "$MERGE_SHA"; do
  named "$sha" || fail "stderr 没点名 $sha"
done
for sha in "$CLEAN_SHA" "$OTHER_SHA"; do
  if named "$sha"; then fail "不该点名 $sha"; fi
done
[ "$(grep -c '^  - ' "$TMP/err")" -eq 5 ] || fail "点名的条数不是 5"

run --since 2026-12-14 --range v1.0.0..HEAD
[ "$CODE" -eq 1 ] || fail "带 --range 时应 exit 1，实际 $CODE"
named "$SIGNED_SHA" || fail "--range 下没点名带署名的那条"

# ───────── ①：干净的分支全过 ─────────

git checkout -q -b clean v1.0.0
commit "feat: 干净"
run --since 2026-12-14
[ "$CODE" -eq 0 ] || fail "干净的分支应 exit 0，实际 $CODE（$(cat "$TMP/err")）"
grep -q '✅' "$TMP/out" || fail "通过时没有输出 ✅"

# ⑥ 范围起点不在本地：退回 --since，不报假红
run --since 2026-12-14 --range deadbeefdeadbeefdeadbeefdeadbeefdeadbeef..HEAD
[ "$CODE" -eq 0 ] || fail "范围起点不在本地时应退回 --since 并 exit 0，实际 $CODE"
grep -q '退回 --since' "$TMP/err" || fail "范围起点不在本地时没有说明退回 --since"

# ───────── ⑤：规则生效日之前的旧提交不查 ─────────

git checkout -q -b old v1.0.0
printf 'x\n' >> a.txt
git add a.txt
GIT_COMMITTER_DATE="2026-12-01T12:00:00+08:00" \
  git commit -q -m "$(printf 'feat: 规则之前\n\nCo-Authored-By: Claude Code <noreply@anthropic.com>')"
run --since 2026-12-14
[ "$CODE" -eq 0 ] || fail "规则生效日之前的提交不该查，实际 exit $CODE"
run --since 2026-11-01
[ "$CODE" -eq 1 ] || fail "把起点提前到规则之前，这条应该被查出来，实际 exit $CODE"

# ───────── ⑥：参数错 ─────────

run
[ "$CODE" -eq 2 ] || fail "没传范围时应 exit 2，实际 $CODE"
run --since 2026-13-45
[ "$CODE" -eq 2 ] || fail "--since 不是日期时应 exit 2，实际 $CODE"
run --bogus
[ "$CODE" -eq 2 ] || fail "未知参数应 exit 2，实际 $CODE"

echo "✅ check-commit-signoff.sh：干净 / 带署名 / 三种变体 / 别的共同作者 / 旧提交 / 合并提交 / 参数错 / 范围起点缺失 均通过"
