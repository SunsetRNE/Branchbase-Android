#!/usr/bin/env bash
# variants-test.sh —— 变体注册表 / 矩阵生成器的行为钉子
#
# 钉住「当前 5 个变体」的矩阵形状；以后改变体时如果漏了 workflows / signatureProbe /
# outputSubdir，或者生成器把矩阵算错，这里会先红，而不是等到发版才发现附件对不上。

set -euo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
cd "$SCRIPT_DIR/../.."

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

count() {
  python3 tools/build/variant-matrix.py "$@" | python3 -c 'import json,sys; print(len(json.load(sys.stdin)["include"]))'
}

python3 tools/build/variant-matrix.py --check

[ "$(count --target compile --workflow stable)" -eq 5 ] || fail "stable compile 应为 5"
[ "$(count --target compile --workflow beta)" -eq 4 ] || fail "beta compile 应为 4"
[ "$(count --target package --workflow stable)" -eq 5 ] || fail "stable package 应为 5"
[ "$(count --target package --workflow beta)" -eq 4 ] || fail "beta package 应为 4"
[ "$(count --target publish --release stable)" -eq 5 ] || fail "stable publish 应为 5"
[ "$(count --target publish --release beta)" -eq 4 ] || fail "beta publish 应为 4"

# 签名探针：正式版 workflow 里 release 变体生 release 指纹、debug 变体生 beta 指纹；
# 其余变体不生成，避免同一签名组多腿抢同一个文件名。
python3 tools/build/variant-matrix.py --target package --workflow stable > /tmp/variants-stable.json
python3 - <<'PY' || fail "签名探针不符合预期"
import json
jobs = {j["id"]: j for j in json.load(open("/tmp/variants-stable.json"))["include"]}
assert jobs["release"]["signatureProbe"] == "release"
assert jobs["debug"]["signatureProbe"] == "beta"
for name in ("dev", "trial", "perfBeta"):
    assert jobs[name]["signatureProbe"] == "", name
PY
rm -f /tmp/variants-stable.json

# APK 输出目录：当前无 flavor 时 = buildType；未来 flavor 用 enterprise/release 这种子目录。
python3 tools/build/variant-matrix.py --target package --workflow stable \
  | python3 -c 'import json,sys; jobs={j["id"]:j for j in json.load(sys.stdin)["include"]}; assert jobs["release"]["outDir"]=="release"; assert jobs["perfBeta"]["outDir"]=="perfBeta"' \
  || fail "outDir 不符合预期"

echo "✅ variants.json / 矩阵生成器：5 个变体 / 4 个 Beta / 签名探针 / 输出目录 均通过"
