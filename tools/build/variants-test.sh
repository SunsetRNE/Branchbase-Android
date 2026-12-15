#!/usr/bin/env bash
# variants-test.sh —— 变体注册表 / 矩阵生成器的行为钉子
#
# 钉住「当前 7 个变体」的矩阵形状；以后改变体时如果漏了 workflows / signatureProbe /
# gradleVariant / outputSubdir / buildType，或者生成器把矩阵算错，这里会先红，
# 而不是等到发版才发现附件对不上。

set -euo pipefail

SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
cd "$SCRIPT_DIR/../.."

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

# 临时文件放一个目录里（不用写死 /tmp：容器里的 /tmp 坏过，verify-apks.sh 同一约定）
WORK=$(mktemp -d "${TMPDIR:-/var/tmp}/variants-test.XXXXXX") || fail "建不了临时目录"
trap 'rm -rf "$WORK"' EXIT

count() {
  python3 tools/build/variant-matrix.py "$@" | python3 -c 'import json,sys; print(len(json.load(sys.stdin)["include"]))'
}

python3 tools/build/variant-matrix.py --check

# 腿数：standard × 5 个 build type + onnx × {release, debug}（D6：onnx 只做 stable + Beta）。
# 两条 onnx 都在 `workflows` 里（要编、要打包、要过 `4 verify`；onnxDebug 两个 workflow 都跑，规格 §3.2），
# 但 `publish` 全 false —— 模型权重与清单发布之前不上发布页，所以发布页的条数不变。
[ "$(count --target compile --workflow stable)" -eq 7 ] || fail "stable compile 应为 7"
[ "$(count --target compile --workflow beta)" -eq 5 ] || fail "beta compile 应为 5"
[ "$(count --target package --workflow stable)" -eq 7 ] || fail "stable package 应为 7"
[ "$(count --target package --workflow beta)" -eq 5 ] || fail "beta package 应为 5"
[ "$(count --target publish --release stable)" -eq 5 ] || fail "stable publish 应为 5"
[ "$(count --target publish --release beta)" -eq 4 ] || fail "beta publish 应为 4"

# 签名探针：正式版 workflow 里 release 变体生 release 指纹、debug 变体生 beta 指纹；
# 其余变体不生成，避免同一签名组多腿抢同一个文件名。
python3 tools/build/variant-matrix.py --target package --workflow stable > "$WORK/stable.json"
python3 - "$WORK/stable.json" <<'PY' || fail "签名探针不符合预期"
import json
import sys
jobs = {j["id"]: j for j in json.load(open(sys.argv[1]))["include"]}
assert jobs["release"]["signatureProbe"] == "release"
assert jobs["debug"]["signatureProbe"] == "beta"
for name in ("dev", "trial", "perfBeta", "onnxRelease", "onnxDebug"):
    assert jobs[name]["signatureProbe"] == "", name
PY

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

# 任务词干取注册表的 gradleVariant（B1 起带 edition 段），不是 id；buildType 跟着条目走
# （workflow 按它判断「这条腿开没开 R8」，不手写变体 id）。
python3 tools/build/variant-matrix.py --target compile --workflow stable > "$WORK/compile-stable.json"
python3 - "$WORK/compile-stable.json" <<'PY' || fail "compile 任务词干 / buildType 不符合预期（应取 gradleVariant）"
import json
import sys
jobs = {j["id"]: j for j in json.load(open(sys.argv[1]))["include"]}
want = {
    "release": ("StandardRelease", "release"),
    "debug": ("StandardDebug", "debug"),
    "dev": ("StandardDev", "dev"),
    "trial": ("StandardTrial", "trial"),
    "perfBeta": ("StandardPerfBeta", "perfBeta"),
    "onnxRelease": ("OnnxRelease", "release"),
    "onnxDebug": ("OnnxDebug", "debug"),
}
assert set(jobs) == set(want), sorted(jobs)
for name, (stem, build_type) in want.items():
    expected = f":app:compile{stem}Kotlin :app:merge{stem}Resources :app:merge{stem}JniLibFolders"
    assert jobs[name]["tasks"] == expected, (name, jobs[name]["tasks"])
    assert jobs[name]["buildType"] == build_type, (name, jobs[name]["buildType"])
PY

# 模块层交接物（versionCode 538）：R8 变体走 Release 模块层，其余走 Debug。
python3 tools/build/variant-matrix.py --target compile --workflow stable \
  | python3 -c 'import json,sys; jobs={j["id"]:j for j in json.load(sys.stdin)["include"]}; assert {k: v["modLayer"] for k, v in jobs.items()} == {"release":"rel","perfBeta":"rel","onnxRelease":"rel","debug":"dbg","dev":"dbg","trial":"dbg","onnxDebug":"dbg"}, {k: v.get("modLayer") for k, v in jobs.items()}' \
  || fail "modLayer 不符合预期（R8 变体 rel，其余 dbg）"

# APK 输出目录：有 edition flavor 之后 = <edition>/<buildType>（standard/release …、onnx/debug …）。
python3 tools/build/variant-matrix.py --target package --workflow stable \
  | python3 -c 'import json,sys; jobs={j["id"]:j for j in json.load(sys.stdin)["include"]}; assert jobs["release"]["outDir"]=="standard/release"; assert jobs["perfBeta"]["outDir"]=="standard/perfBeta"; assert jobs["onnxRelease"]["outDir"]=="onnx/release"; assert jobs["onnxDebug"]["outDir"]=="onnx/debug"' \
  || fail "outDir 不符合预期"

# 注册表 ↔ Gradle 文本一致性（规格 §3.3）：注册表加了 edition、Gradle 没加（或反之）时当场红，不跑 Gradle。
# 包名按规格 §2 派生：`com.branchbase` + [非 release：`.` + edition] + [build type 现有后缀]。
python3 - <<'PY' || fail "注册表与 app/build.gradle.kts 的 edition 接线对不上"
import json
import re
from pathlib import Path

registry = json.loads(Path("tools/build/variants.json").read_text(encoding="utf-8"))
gradle = Path("app/build.gradle.kts").read_text(encoding="utf-8")
variants = registry["variants"]
standard = {v["buildType"]: v for v in variants if v["edition"] == "standard"}
base = "com.branchbase"

for edition in sorted({v["edition"] for v in variants} - {"standard"}):
    assert f'create("{edition}")' in gradle, f"app/build.gradle.kts 里没有 {edition} flavor"
    assert f'versionNameSuffix = "-{edition}"' in gradle, f"app/build.gradle.kts 里没有 -{edition} 版本后缀"
    assert f'"{edition}Implementation"' in gradle, f"app/build.gradle.kts 里没有 {edition}Implementation 依赖"
    assert f"package{edition.capitalize()}Debug" in gradle, f".so 护栏没有 package{edition.capitalize()}Debug"
    assert f"package{edition.capitalize()}Release" in gradle, f".so 护栏没有 package{edition.capitalize()}Release"
    for v in (x for x in variants if x["edition"] == edition):
        bt_suffix = standard[v["buildType"]]["applicationId"][len(base):]
        expected = base + ("" if v["buildType"] == "release" else f".{edition}") + bt_suffix
        assert v["applicationId"] == expected, (v["id"], v["applicationId"], expected)
        assert v["gradleVariant"] == f"{edition}{v['buildType'][0].upper()}{v['buildType'][1:]}", v["id"]
        assert v["outputSubdir"] == f"{edition}/{v['buildType']}", v["id"]

# 白名单：只留真实存在的组合（standard × 5、onnx × {debug, release}）。
assert "beforeVariants" in gradle and "builder.enable = false" in gradle, "app/build.gradle.kts 没有变体白名单"
for v in variants:
    if v["edition"] != "standard":
        assert v["buildType"] in ("debug", "release"), f"{v['id']}：本地引擎 edition 只做 stable + Beta（D6）"
PY

# 发布附件清单（Phase 2）：由注册表的 publish 矩阵 + signatureFiles + sourceArchive 生成。
# 顺序 / 文件名 / 数量必须与手写时代逐行一致；正式版 8 个、Beta 5 个
# （onnx 两条 publish 全 false，所以清单里还没有它们 —— 模型权重发布之后才开）。
python3 tools/build/variant-matrix.py --target publish --release stable --format files \
  --standard-version 2.0.1-20261204-1450-980ca58 --version-name 2.0.1 > "$WORK/files-stable.txt"
diff -u "$WORK/files-stable.txt" - <<'EOF' || fail "正式版附件清单不对"
Branchbase-2.0.1-20261204-1450-980ca58-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-debug-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-dev-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-test-arm64-v8a.apk
Branchbase-2.0.1-20261204-1450-980ca58-perfBeta-arm64-v8a.apk
signature.txt
signature-beta.txt
source-2.0.1.tar.gz
EOF
[ "$(wc -l < "$WORK/files-stable.txt")" -eq 8 ] || fail "正式版附件应为 8 个"
grep -q -- '-onnx' "$WORK/files-stable.txt" && fail "onnx 还没开 publish，不该出现在正式版附件清单里"

python3 tools/build/variant-matrix.py --target publish --release beta --format files \
  --standard-version 2.0.1-20261204-1503-2861780 > "$WORK/files-beta.txt"
diff -u "$WORK/files-beta.txt" - <<'EOF' || fail "Beta 附件清单不对"
Branchbase-2.0.1-20261204-1503-2861780-debug-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-dev-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-test-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-perfBeta-arm64-v8a.apk
verify/signature.txt
EOF
[ "$(wc -l < "$WORK/files-beta.txt")" -eq 5 ] || fail "Beta 附件应为 5 个"
grep -q -- '-onnx' "$WORK/files-beta.txt" && fail "onnx 还没开 publish，不该出现在 Beta 附件清单里"

# 更新清单条目（feed，规格 docs/specs/update-feed-design.md §3.2）：每个上发布页的包一条，
# 文件名与附件清单里的 APK 一一对应；轨道由发布页决定（正式 = stable，Beta = prerelease）。
python3 tools/build/variant-matrix.py --target publish --release stable --format feed \
  --standard-version 2.0.1-20261204-1450-980ca58 > "$WORK/feed-stable.json"
python3 - "$WORK/feed-stable.json" "$WORK/files-stable.txt" <<'PY' || fail "正式版更新清单条目不对"
import json
import sys

entries = json.load(open(sys.argv[1], encoding="utf-8"))
apks = [f for f in open(sys.argv[2], encoding="utf-8").read().split() if f.endswith(".apk")]
assert [e["file"] for e in entries] == apks, entries
assert [e["applicationId"] for e in entries] == [
    "com.branchbase",
    "com.branchbase.beta",
    "com.branchbase.dev",
    "com.branchbase.test",
    "com.branchbase.perf",
], entries
assert [e["signing"] for e in entries] == ["release", "beta", "beta", "beta", "beta"], entries
assert {e["track"] for e in entries} == {"stable"}, entries
PY
python3 tools/build/variant-matrix.py --target publish --release beta --format feed \
  --standard-version 2.0.1-20261204-1503-2861780 > "$WORK/feed-beta.json"
python3 - "$WORK/feed-beta.json" "$WORK/files-beta.txt" <<'PY' || fail "Beta 更新清单条目不对"
import json
import sys

entries = json.load(open(sys.argv[1], encoding="utf-8"))
apks = [f for f in open(sys.argv[2], encoding="utf-8").read().split() if f.endswith(".apk")]
assert [e["file"] for e in entries] == apks, entries
assert [e["applicationId"] for e in entries] == [
    "com.branchbase.beta",
    "com.branchbase.dev",
    "com.branchbase.test",
    "com.branchbase.perf",
], entries
assert {e["track"] for e in entries} == {"prerelease"}, entries
PY
set +e
python3 tools/build/variant-matrix.py --target publish --release stable --format feed >/dev/null 2>&1
CODE_FEED=$?
set -e
[ "$CODE_FEED" -eq 2 ] || fail "--format feed 缺 --standard-version 应 exit 2，实际 $CODE_FEED"

# 两段式发布（Beta，versionCode 439）的 `--only` / `--exclude`：两条腿都必须由注册表推导
# （不在 YAML 里手写矩阵），拼错 id 要当场失败 —— 否则会悄悄少发一个渠道。
[ "$(count --target package --workflow beta --exclude perfBeta)" -eq 4 ] || fail "Beta 第一段 package 应为 4"
[ "$(count --target package --workflow beta --only perfBeta)" -eq 1 ] || fail "Beta 第二段 package 应为 1"
python3 tools/build/variant-matrix.py --target package --workflow beta --only perfBeta \
  | python3 -c 'import json,sys; j=json.load(sys.stdin)["include"]; assert len(j)==1 and j[0]["id"]=="perfBeta" and j[0]["task"]=="assembleStandardPerfBeta" and j[0]["outDir"]=="standard/perfBeta" and j[0]["gradleVariant"]=="standardPerfBeta"' \
  || fail "Beta 第二段 package 矩阵不对"

python3 tools/build/variant-matrix.py --target publish --release beta --format files \
  --exclude perfBeta --standard-version 2.0.1-20261204-1503-2861780 > "$WORK/files-beta-p1.txt"
diff -u "$WORK/files-beta-p1.txt" - <<'EOF' || fail "Beta 第一段附件清单不对"
Branchbase-2.0.1-20261204-1503-2861780-debug-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-dev-arm64-v8a.apk
Branchbase-2.0.1-20261204-1503-2861780-test-arm64-v8a.apk
verify/signature.txt
EOF

python3 tools/build/variant-matrix.py --target publish --release beta --format files \
  --only perfBeta --standard-version 2.0.1-20261204-1503-2861780 > "$WORK/files-beta-p2.txt"
diff -u "$WORK/files-beta-p2.txt" - <<'EOF' || fail "Beta 第二段附件清单不对"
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

# 发布页渠道表：注册表里的 4 个渠道（releaseNotes=true）→ 双语表，顺序固定；perf 不上表。
# Edition 列是 B5 收口的事：那时同一渠道会有多行（standard / onnx / mlkit）。
python3 tools/build/variant-matrix.py --target channels --lang en > "$WORK/channels-en.txt"
diff -u "$WORK/channels-en.txt" - <<'EOF' || fail "英文渠道表不对"
| Channel | Package | Signing | Notes |
|---|---|---|---|
| Stable | `com.branchbase` | release key | non-prerelease releases |
| Beta | `com.branchbase.beta` | shared beta key | pre-releases |
| Dev | `com.branchbase.dev` | shared beta key | installs side by side |
| Test | `com.branchbase.test` | shared beta key | installs side by side |
EOF
python3 tools/build/variant-matrix.py --target channels --lang zh > "$WORK/channels-zh.txt"
diff -u "$WORK/channels-zh.txt" - <<'EOF' || fail "中文渠道表不对"
| 渠道 | 包名 | 签名 | 说明 |
|---|---|---|---|
| 正式版 | `com.branchbase` | Release 签名 | 非预发布 |
| Beta | `com.branchbase.beta` | 共用 beta 签名 | 预发布 |
| Dev | `com.branchbase.dev` | 共用 beta 签名 | 可与正式版并排安装 |
| Test | `com.branchbase.test` | 共用 beta 签名 | 可与正式版并排安装 |
EOF

# 参数护栏：--format files 缺 --standard-version、渠道表用错 --format 都要 exit 2。
set +e
python3 tools/build/variant-matrix.py --target publish --release stable --format files >/dev/null 2>&1
CODE=$?
python3 tools/build/variant-matrix.py --target channels --format files >/dev/null 2>&1
CODE2=$?
set -e
[ "$CODE" -eq 2 ] || fail "--format files 缺 --standard-version 应 exit 2，实际 $CODE"
[ "$CODE2" -eq 2 ] || fail "--target channels 带 --format files 应 exit 2，实际 $CODE2"

# --check 的负向钉子：渠道不在目录、签名附件缺失、gradleVariant 形态不对、abi 非法、
# edition 不在顶层目录、同一发布页 apkSuffix 撞了、localMt 认不出来 —— 都必须当场红（exit 2）。
python3 - "$WORK" <<'PY'
import json
import sys
from pathlib import Path
root = Path(sys.argv[1])
data = json.loads(Path("tools/build/variants.json").read_text(encoding="utf-8"))


def dump(name, mutate):
    bad = json.loads(json.dumps(data))
    mutate(bad)
    (root / name).write_text(json.dumps(bad, ensure_ascii=False), encoding="utf-8")


def set_channel(d):
    d["variants"][0]["channel"] = "nope"


def drop_signature(d):
    del d["signatureFiles"]["beta"]["beta"]


def bad_gradle_variant(d):
    d["variants"][0]["gradleVariant"] = "standard-release"


def bad_abi(d):
    d["abi"] = "arm64/v8a"


def bad_edition(d):
    d["variants"][-1]["edition"] = "nope"


def missing_editions(d):
    del d["editions"]


def duplicate_suffix(d):
    d["variants"][-1]["publish"]["beta"] = True  # onnxDebug 的 -onnx-debug 与 debug 的 -debug 不撞；
    d["variants"][-1]["apkSuffix"] = "-debug"     # 改成与 debug 相同的后缀 → 抢同一个文件名


def bad_local_mt(d):
    d["variants"][-1]["localMt"] = "bergamot"


dump("bad-channel.json", set_channel)
dump("bad-signature.json", drop_signature)
dump("bad-gradle-variant.json", bad_gradle_variant)
dump("bad-abi.json", bad_abi)
dump("bad-edition.json", bad_edition)
dump("missing-editions.json", missing_editions)
dump("duplicate-suffix.json", duplicate_suffix)
dump("bad-local-mt.json", bad_local_mt)
PY
set +e
NEG=0
for bad in bad-channel bad-signature bad-gradle-variant bad-abi bad-edition missing-editions duplicate-suffix bad-local-mt; do
  python3 tools/build/variant-matrix.py --check --registry "$WORK/$bad.json" >/dev/null 2>&1
  CODE=$?
  [ "$CODE" -eq 2 ] || { echo "FAIL: $bad 应 exit 2，实际 $CODE" >&2; NEG=1; }
done
set -e
[ "$NEG" -eq 0 ] || fail "注册表负向钉子有没红的"

echo "✅ variants.json / 矩阵生成器：7 个变体（standard ×5 + onnx ×2）/ 5 个发布 / 4 个 Beta / ABI 段 / 签名探针 / 输出目录 / 发布附件 / 渠道表 / edition 接线 均通过"
