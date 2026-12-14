#!/usr/bin/env bash
# variants-test.sh —— 变体注册表 / 矩阵生成器的行为钉子
#
# 钉住「当前 5 个变体」的矩阵形状；以后改变体时如果漏了 workflows / signatureProbe /
# gradleVariant / outputSubdir，或者生成器把矩阵算错，这里会先红，而不是等到发版才发现附件对不上。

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

# ABI 段（versionCode 544）：APK 名 = Branchbase-<标准版本号><apkSuffix>-<abi>.apk，abi 是注册表顶层字段。
# 矩阵条目带着它（verify 节点按它找产物并核对 APK 里 lib/<abi>/ 的实际内容），
# `app/build.gradle.kts` 的 outputFileName 读的也是同一份注册表 —— 三处对不上时这里先红。
python3 tools/build/variant-matrix.py --target package --workflow stable \
  | python3 -c 'import json,sys; j=json.load(sys.stdin)["include"]; assert [x["abi"] for x in j]==["arm64-v8a"]*len(j), j' \
  || fail "矩阵条目的 abi 不对（应为注册表顶层的 arm64-v8a）"
grep -q 'tools/build/variants.json' app/build.gradle.kts && grep -q 'apkAbi' app/build.gradle.kts \
  || fail "app/build.gradle.kts 没读注册表的 abi（产物名会与 CI 的附件清单对不上）"
grep -q 'suffix}-${abi}.apk' tools/build/verify-apks.sh \
  || fail "verify-apks.sh 没按 abi 定位产物"

# 任务词干取注册表的 gradleVariant（B1 起带 edition 段），不是 id。
python3 tools/build/variant-matrix.py --target compile --workflow stable > /tmp/variants-compile-stable.json
python3 - <<'PY' || fail "compile 任务词干不符合预期（应取 gradleVariant）"
import json
jobs = {j["id"]: j for j in json.load(open("/tmp/variants-compile-stable.json"))["include"]}
want = {
    "release": "StandardRelease",
    "debug": "StandardDebug",
    "dev": "StandardDev",
    "trial": "StandardTrial",
    "perfBeta": "StandardPerfBeta",
}
for name, stem in want.items():
    expected = f":app:compile{stem}Kotlin :app:merge{stem}Resources :app:merge{stem}JniLibFolders"
    assert jobs[name]["tasks"] == expected, (name, jobs[name]["tasks"])
PY
rm -f /tmp/variants-compile-stable.json

# 模块层交接物（versionCode 538）：R8 变体走 Release 模块层，其余走 Debug。
python3 tools/build/variant-matrix.py --target compile --workflow stable \
  | python3 -c 'import json,sys; jobs={j["id"]:j for j in json.load(sys.stdin)["include"]}; assert {k: v["modLayer"] for k, v in jobs.items()} == {"release":"rel","perfBeta":"rel","debug":"dbg","dev":"dbg","trial":"dbg"}, {k: v.get("modLayer") for k, v in jobs.items()}' \
  || fail "modLayer 不符合预期（R8 变体 rel，其余 dbg）"

# APK 输出目录：有 edition flavor 之后 = <edition>/<buildType>（standard/release …）。
python3 tools/build/variant-matrix.py --target package --workflow stable \
  | python3 -c 'import json,sys; jobs={j["id"]:j for j in json.load(sys.stdin)["include"]}; assert jobs["release"]["outDir"]=="standard/release"; assert jobs["perfBeta"]["outDir"]=="standard/perfBeta"' \
  || fail "outDir 不符合预期"

# 发布附件清单（Phase 2）：由注册表的 publish 矩阵 + signatureFiles + sourceArchive 生成。
# 顺序 / 文件名 / 数量必须与手写时代逐行一致；正式版 8 个、Beta 5 个。
python3 tools/build/variant-matrix.py --target publish --release stable --format files \
  --standard-version 2.0.1-20261204-1450-980ca58 --version-name 2.0.1 > /tmp/variants-files-stable.txt
diff -u /tmp/variants-files-stable.txt - <<'EOF' || fail "正式版附件清单不对"
Branchbase-2.0.1-20261204-1450-980ca58-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-debug-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-dev-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-test-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-perfBeta-arm64-v8a.apk
signature.txt
signature-beta.txt
source-2.0.1.tar.gz
EOF
[ "$(wc -l < /tmp/variants-files-stable.txt)" -eq 8 ] || fail "正式版附件应为 8 个"

python3 tools/build/variant-matrix.py --target publish --release beta --format files \
  --standard-version 2.0.1-20261204-1503-2861780 > /tmp/variants-files-beta.txt
diff -u /tmp/variants-files-beta.txt - <<'EOF' || fail "Beta 附件清单不对"
Branchbase-2.0.1-20261204-1503-2861780-debug-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-dev-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-test-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-perfBeta-arm64-v8a.apk
verify/signature.txt
EOF
[ "$(wc -l < /tmp/variants-files-beta.txt)" -eq 5 ] || fail "Beta 附件应为 5 个"

# 两段式发布（Beta，versionCode 439）：第一段先发 debug / dev / trial + 签名，第二段只补 perfBeta。
# 两条腿都必须由注册表推导（不在 YAML 里手写矩阵），拼错 id 要当场失败 —— 否则会悄悄少发一个渠道。
[ "$(count --target package --workflow beta --exclude perfBeta)" -eq 3 ] || fail "Beta 第一段 package 应为 3"
[ "$(count --target package --workflow beta --only perfBeta)" -eq 1 ] || fail "Beta 第二段 package 应为 1"
python3 tools/build/variant-matrix.py --target package --workflow beta --only perfBeta \
  | python3 -c 'import json,sys; j=json.load(sys.stdin)["include"]; assert len(j)==1 and j[0]["id"]=="perfBeta" and j[0]["task"]=="assembleStandardPerfBeta" and j[0]["outDir"]=="standard/perfBeta" and j[0]["gradleVariant"]=="standardPerfBeta"' \
  || fail "Beta 第二段 package 矩阵不对"

python3 tools/build/variant-matrix.py --target publish --release beta --format files \
  --exclude perfBeta --standard-version 2.0.1-20261204-1503-2861780 > /tmp/variants-files-beta-p1.txt
diff -u /tmp/variants-files-beta-p1.txt - <<'EOF' || fail "Beta 第一段附件清单不对"
Branchbase-2.0.1-20261204-1503-2861780-debug-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-dev-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-test-arm64-v8a.apk
verify/signature.txt
EOF

python3 tools/build/variant-matrix.py --target publish --release beta --format files \
  --only perfBeta --standard-version 2.0.1-20261204-1503-2861780 > /tmp/variants-files-beta-p2.txt
diff -u /tmp/variants-files-beta-p2.txt - <<'EOF' || fail "Beta 第二段附件清单不对"
Branchbase-2.0.1-20261204-1503-2861780-perfBeta-arm64-v8a.apk
EOF

set +e
python3 tools/build/variant-matrix.py --target package --workflow beta --only nope >/dev/null 2>&1
CODE_ONLY=$?
python3 tools/build/variant-matrix.py --target package --workflow beta --exclude nope >/dev/null 2>&1
CODE_EXCLUDE=$?
set -e
[ "$CODE_ONLY" -ne 0 ] || fail "--only 未知 id 应该失败"
[ "$CODE_EXCLUDE" -ne 0 ] || fail "--exclude 未知 id 应该失败"

rm -f /tmp/variants-files-stable.txt /tmp/variants-files-beta.txt \
  /tmp/variants-files-beta-p1.txt /tmp/variants-files-beta-p2.txt

# 发布页渠道表：注册表里的 4 个渠道（releaseNotes=true）→ 双语表，顺序固定；perf 不上表。
python3 tools/build/variant-matrix.py --target channels --lang en > /tmp/variants-channels-en.txt
diff -u /tmp/variants-channels-en.txt - <<'EOF' || fail "英文渠道表不对"
| Channel | Package | Signing | Notes |
|---|---|---|---|
| Stable | `com.branchbase` | release key | non-prerelease releases |
| Beta | `com.branchbase.beta` | shared beta key | pre-releases |
| Dev | `com.branchbase.dev` | shared beta key | installs side by side |
| Test | `com.branchbase.test` | shared beta key | installs side by side |
EOF
python3 tools/build/variant-matrix.py --target channels --lang zh > /tmp/variants-channels-zh.txt
diff -u /tmp/variants-channels-zh.txt - <<'EOF' || fail "中文渠道表不对"
| 渠道 | 包名 | 签名 | 说明 |
|---|---|---|---|
| 正式版 | `com.branchbase` | Release 签名 | 非预发布 |
| Beta | `com.branchbase.beta` | 共用 beta 签名 | 预发布 |
| Dev | `com.branchbase.dev` | 共用 beta 签名 | 可与正式版并排安装 |
| Test | `com.branchbase.test` | 共用 beta 签名 | 可与正式版并排安装 |
EOF
rm -f /tmp/variants-channels-en.txt /tmp/variants-channels-zh.txt

# 参数护栏：--format files 缺 --standard-version、渠道表用错 --format 都要 exit 2。
set +e
python3 tools/build/variant-matrix.py --target publish --release stable --format files >/dev/null 2>&1
CODE=$?
python3 tools/build/variant-matrix.py --target channels --format files >/dev/null 2>&1
CODE2=$?
set -e
[ "$CODE" -eq 2 ] || fail "--format files 缺 --standard-version 应 exit 2，实际 $CODE"
[ "$CODE2" -eq 2 ] || fail "--target channels 带 --format files 应 exit 2，实际 $CODE2"

# --check 的负向钉子：渠道不在目录、签名附件缺失、gradleVariant 形态不对，都必须当场红（exit 2）。
TMP_REG=$(mktemp -d)
trap 'rm -rf "$TMP_REG"' EXIT
python3 - "$TMP_REG" <<'PY'
import json
import sys
from pathlib import Path
root = Path(sys.argv[1])
data = json.loads(Path("tools/build/variants.json").read_text(encoding="utf-8"))
bad_channel = json.loads(json.dumps(data))
bad_channel["variants"][0]["channel"] = "nope"
(root / "bad-channel.json").write_text(json.dumps(bad_channel, ensure_ascii=False), encoding="utf-8")
bad_signature = json.loads(json.dumps(data))
del bad_signature["signatureFiles"]["beta"]["beta"]
(root / "bad-signature.json").write_text(json.dumps(bad_signature, ensure_ascii=False), encoding="utf-8")
bad_gradle_variant = json.loads(json.dumps(data))
bad_gradle_variant["variants"][0]["gradleVariant"] = "standard-release"
(root / "bad-gradle-variant.json").write_text(json.dumps(bad_gradle_variant, ensure_ascii=False), encoding="utf-8")
bad_abi = json.loads(json.dumps(data))
bad_abi["abi"] = "arm64/v8a"
(root / "bad-abi.json").write_text(json.dumps(bad_abi, ensure_ascii=False), encoding="utf-8")
PY
set +e
python3 tools/build/variant-matrix.py --check --registry "$TMP_REG/bad-channel.json" >/dev/null 2>&1
CODE=$?
python3 tools/build/variant-matrix.py --check --registry "$TMP_REG/bad-signature.json" >/dev/null 2>&1
CODE2=$?
python3 tools/build/variant-matrix.py --check --registry "$TMP_REG/bad-gradle-variant.json" >/dev/null 2>&1
CODE3=$?
python3 tools/build/variant-matrix.py --check --registry "$TMP_REG/bad-abi.json" >/dev/null 2>&1
CODE4=$?
set -e
[ "$CODE" -eq 2 ] || fail "未知渠道应 exit 2，实际 $CODE"
[ "$CODE2" -eq 2 ] || fail "缺签名附件映射应 exit 2，实际 $CODE2"
[ "$CODE3" -eq 2 ] || fail "非法 gradleVariant 应 exit 2，实际 $CODE3"
[ "$CODE4" -eq 2 ] || fail "非法 abi 应 exit 2，实际 $CODE4"

echo "✅ variants.json / 矩阵生成器：5 个变体 / 4 个 Beta / ABI 段 / 签名探针 / 输出目录 / 发布附件 / 渠道表 均通过"
