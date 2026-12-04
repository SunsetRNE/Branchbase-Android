#!/usr/bin/env bash
# release-notes-test.sh —— release-notes.sh 的行为钉子
#
# 钉六件事（任何一条坏了，发布页就不再是「完整双语 + 两类引用 + 作者 / 类型」）：
#   ① 正文有英文区与中文区，且各自都有代码变更引用 / 提交描述引用；
#   ② 英文区的逐条提交描述来自提交正文的 `EN:` 行；
#   ③ 规则生效日之后缺 `EN:` → 退出码 3，不产出正文；
#   ④ 旧提交可用 release-en-summaries.tsv 按 SHA 补录；
#   ⑤ 作者：noreply 邮箱自动解析、普通邮箱走 release-authors.tsv，提交行带 @；
#   ⑥ 类型分组与贡献者按人/类型聚合。
#
# 用法：tools/build/release-notes-test.sh（CI 的 commit-msg job 会跑）

set -euo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT HUP INT TERM

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

mkdir -p "$TMP/tools/build"
cp "$SCRIPT_DIR/release-notes.sh" "$TMP/tools/build/"
cp "$SCRIPT_DIR/check-commit-en.sh" "$TMP/tools/build/"
# 渠道表由变体注册表生成（BUILD-NOTES §10.2 Phase 2）：生成器与注册表一起带进夹具。
cp "$SCRIPT_DIR/variant-matrix.py" "$TMP/tools/build/"
cp "$SCRIPT_DIR/variants.json" "$TMP/tools/build/"

cd "$TMP"
git init -q
git config user.name "Test User"
git config user.email "12345+testuser@users.noreply.github.com"

printf 'a\n' > a.txt
git add a.txt && git commit -q -m "feat: 初始版本"
git tag v1.0.0

printf 'b\n' >> a.txt
git add a.txt && git commit -q \
  -m "feat(ui): 加弹簧覆盖（1.0.1）" \
  -m "① 中文正文。
EN: Add spring cover transitions"

printf 'c\n' >> a.txt
git config user.name "Mapped User"
git config user.email "mapped@example.com"
git add a.txt && git commit -q \
  -m "fix: 修返回键（1.0.2）" \
  -m "① 中文正文。"

SHA_C=$(git rev-parse HEAD)

# 作者映射：noreply 邮箱自动解析，普通邮箱走表
printf 'mapped@example.com\t@mapped-user\n' > tools/build/release-authors.tsv

# ③a 提交门禁：缺 EN 的提交被点名（与发布脚本同一套判定）
set +e
bash tools/build/check-commit-en.sh --since 2020-01-01 --range v1.0.0..HEAD >/dev/null 2>"$TMP/en.err"
CODE=$?
set -e
[ "$CODE" -eq 1 ] || fail "门禁应 exit 1，实际 $CODE"
grep -q "修返回键" "$TMP/en.err" || fail "门禁没有点名缺 EN 的提交"

# ③b 规则生效日之后缺 EN → exit 3，且 stderr 点名那条提交
set +e
bash tools/build/release-notes.sh \
  --repo o/r --tag v1.0.2 --previous-pattern 'v*' \
  --require-en-since 2020-01-01 >/dev/null 2>"$TMP/err.txt"
CODE=$?
set -e
[ "$CODE" -eq 3 ] || fail "缺 EN 时应 exit 3，实际 $CODE"
grep -q "缺少 EN" "$TMP/err.txt" || fail "缺 EN 时没有说明"
grep -q "修返回键" "$TMP/err.txt" || fail "缺 EN 时没有点名提交"

# ④ 不要求 EN 时旧提交标 [zh]，不伪造英文
bash tools/build/release-notes.sh \
  --repo o/r --tag v1.0.2 --previous-pattern 'v*' \
  --out "$TMP/fallback.md"
grep -q '\[zh\] fix: 修返回键' "$TMP/fallback.md" || fail "旧提交应标 [zh]"

# ④ 补录表按 SHA 生效
printf '%s\tFix the back key\n' "$SHA_C" > tools/build/release-en-summaries.tsv

# ③c 补录之后，门禁也放行（否则「发布页能过、CI 永久红」）
bash tools/build/check-commit-en.sh --since 2020-01-01 --range v1.0.0..HEAD >/dev/null
bash tools/build/release-notes.sh \
  --repo o/r --tag v1.0.2 --previous-pattern 'v*' \
  --require-en-since 2020-01-01 \
  --out "$TMP/notes.md"
grep -q 'Fix the back key' "$TMP/notes.md" || fail "补录表没有生效"

# ①② 双区结构：两个区、各两个引用小节
grep -q '^## English$' "$TMP/notes.md" || fail "缺英文区"
grep -q '^## 中文（权威）$' "$TMP/notes.md" || fail "缺中文区"
[ "$(grep -c '^### Code change references$' "$TMP/notes.md")" -eq 1 ] || fail "英文区缺代码变更引用"
[ "$(grep -c '^### 代码变更引用$' "$TMP/notes.md")" -eq 1 ] || fail "中文区缺代码变更引用"
[ "$(grep -c '^### Commit description references$' "$TMP/notes.md")" -eq 1 ] || fail "英文区缺提交描述引用"
[ "$(grep -c '^### 代码提交描述引用$' "$TMP/notes.md")" -eq 1 ] || fail "中文区缺提交描述引用"

# ② 英文区用 EN 摘要，中文区用中文标题
grep -q 'Add spring cover transitions' "$TMP/notes.md" || fail "英文区没有 EN 摘要"
grep -q 'fix: 修返回键（1.0.2）' "$TMP/notes.md" || fail "中文区没有中文标题"

# ⑤ 作者：noreply 自动解析 + 映射表；提交行带 @，贡献者按人聚合
grep -q '@testuser' "$TMP/notes.md" || fail "noreply 邮箱没有解析出 @testuser"
grep -q '@mapped-user' "$TMP/notes.md" || fail "作者映射表没有生效"
grep -q '^### Contributors$' "$TMP/notes.md" || fail "缺英文贡献者"
grep -q '^### 贡献者$' "$TMP/notes.md" || fail "缺中文贡献者"
grep -q '@testuser — 1 commits' "$TMP/notes.md" || fail "贡献者没有按人聚合"
grep -q '@mapped-user — 1 commits' "$TMP/notes.md" || fail "映射作者没有进贡献者"

# ⑥ 按 conventional type 分组（feat ×2 / fix ×1）
grep -q '^### Changes by type$' "$TMP/notes.md" || fail "缺英文类型分组"
grep -q '^### 按类型分组$' "$TMP/notes.md" || fail "缺中文类型分组"
grep -q '| New features | 1 |' "$TMP/notes.md" || fail "英文类型计数不对"
grep -q '| 缺陷修复 | 1 |' "$TMP/notes.md" || fail "中文类型计数不对"

# ⑥' 渠道表读变体注册表（不是脚本里手写的表）：改注册表标签，发布页跟着变
grep -q '^| Stable | `com.branchbase` | release key | non-prerelease releases |$' "$TMP/notes.md" \
  || fail "渠道表没有从注册表生成（Stable 行不对）"
if grep -q '^| Perf |' "$TMP/notes.md"; then
  fail "releaseNotes=false 的渠道不应上表"
fi
python3 - <<'PY'
import json
from pathlib import Path
path = Path("tools/build/variants.json")
data = json.loads(path.read_text(encoding="utf-8"))
data["channels"]["dev"]["label"]["en"] = "DevChannel"
data["channels"]["dev"]["label"]["zh"] = "开发渠道"
path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
PY
bash tools/build/release-notes.sh \
  --repo o/r --tag v1.0.2 --previous-pattern 'v*' \
  --out "$TMP/notes-registry.md"
grep -q '^| DevChannel | `com.branchbase.dev` | shared beta key | installs side by side |$' \
  "$TMP/notes-registry.md" || fail "英文渠道表没有跟着注册表变"
grep -q '^| 开发渠道 | `com.branchbase.dev` | 共用 beta 签名 | 可与正式版并排安装 |$' \
  "$TMP/notes-registry.md" || fail "中文渠道表没有跟着注册表变"

# ⑦ 时间基准：按 UTC+8 判日期，不跟随提交者本地时区
#    2026-11-29T20:00:00-05:00 == 2026-11-30 09:00 +08:00；没有 EN，必须被 2026-11-30 的截止线拦住。
TZ_REPO="$TMP/tz-repo"
mkdir -p "$TZ_REPO/tools/build"
cp "$SCRIPT_DIR/release-notes.sh" "$TZ_REPO/tools/build/"
cp "$SCRIPT_DIR/check-commit-en.sh" "$TZ_REPO/tools/build/"
cp "$SCRIPT_DIR/variant-matrix.py" "$TZ_REPO/tools/build/"
cp "$SCRIPT_DIR/variants.json" "$TZ_REPO/tools/build/"
(
  cd "$TZ_REPO"
  git init -q
  git config user.name "TZ Test"
  git config user.email "tz@example.com"
  echo a > a.txt
  git add a.txt && git commit -q -m "feat: 初始版本"
  git tag v1.0.0
  echo b >> a.txt
  git add a.txt
  GIT_AUTHOR_DATE="2026-11-29T20:00:00-05:00" \
    GIT_COMMITTER_DATE="2026-11-29T20:00:00-05:00" \
    git commit -q -m "fix: 跨时区凌晨提交"

  set +e
  bash tools/build/release-notes.sh \
    --repo o/r --tag v1.0.1 --previous-pattern 'v*' \
    --require-en-since 2026-11-30 >/dev/null 2>"$TZ_REPO/err.txt"
  CODE=$?
  set -e
  [ "$CODE" -eq 3 ] || fail "UTC+8 基准失效：跨时区提交应 exit 3，实际 $CODE"
  grep -q "跨时区凌晨" "$TZ_REPO/err.txt" || fail "UTC+8 基准没有点名提交"

  set +e
  bash tools/build/check-commit-en.sh --since 2026-11-30 --range v1.0.0..HEAD >/dev/null 2>&1
  CODE=$?
  set -e
  [ "$CODE" -eq 1 ] || fail "UTC+8 基准失效：门禁应 exit 1，实际 $CODE"
)

echo "✅ release-notes.sh / check-commit-en.sh：双区 / EN / 作者 / 类型 / 贡献者 / 补录表 / UTC+8 均通过"
