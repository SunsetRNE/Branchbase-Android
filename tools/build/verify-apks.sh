#!/usr/bin/env bash
# verify-apks.sh —— 发版流水线 `4 verify` 节点的核对逻辑（versionCode 540 起从每条 pkg 腿挪到这里）
#
# 用法：tools/build/verify-apks.sh <beta|stable> <standardVersion>
#   工作区里要有：dist/Branchbase-<sv><apkSuffix>-<abi>.apk（各变体）、/tmp/node/mapping-<id>.txt（R8 变体）。
#   产出：dist/signature.txt（beta 的 debug 腿 / stable 的 release 腿）、dist/signature-beta.txt（stable 的 debug 腿）。
#
# 做什么：
#   ⓪ 每个变体核对「文件名里的 ABI 段下有核心库 libbranchbase_core.so」（versionCode 544）；
#   ① 每个变体跑 apk-stats.py（体积 / 类数 / baseline）；R8 变体（release / perfBeta）再加硬门禁
#      （baseline.prof 在场、icons 类 < 100、混淆后类数不塌）与 mapping.txt 在场；
#   ② 每个变体都用 apksigner 从**实际产物**现算证书指纹（写死的常量在换钥 / 配错钥时会继续「证明」旧指纹），
#      连同文件 SHA-256、体积、包名、versionCode / versionName 记进一张表；
#   ③ 按注册表的 signatureProbe 写签名文件（versionCode 545 起内容扩充）：头部说明 + 探针变体的
#      key=value + **同一签名组的全部 APK**（逐个核过指纹与探针一致才列）。
# 变体清单 / apkSuffix / abi / signing / channel / signatureProbe 全部经 variant-matrix.py 取自
# tools/build/variants.json，不在脚本里手抄。
#
# 退出码：0 全部通过；1 有变体没过（或缺产物 / 缺 mapping / 读不到指纹 / 同签名组指纹不一致）；2 参数错。
set -uo pipefail

WORKFLOW="${1:-}"
SV="${2:-}"
case "$WORKFLOW" in
  beta | stable) ;;
  *)
    echo "用法：verify-apks.sh <beta|stable> <standardVersion>" >&2
    exit 2
    ;;
esac
[ -n "$SV" ] || { echo "verify-apks: 缺 standardVersion" >&2; exit 2; }
SUMMARY="${GITHUB_STEP_SUMMARY:-/dev/null}"
# mapping 目录默认 /tmp/node（workflow 把 mapping-* 产物下到那里）；本地自测可用 VERIFY_MAPPING_DIR 换掉。
MAPPING_DIR="${VERIFY_MAPPING_DIR:-/tmp/node}"

# 变体清单：id|apkSuffix|signatureProbe|abi|signing|channel|buildType
# 字段分隔符用 `|` 而不是制表符：bash 的 `read` 会把连续的「IFS 空白」（制表符也是）并成一个分隔符，
# 空字段（signatureProbe 为 "" 的变体）会被吞掉、后面的字段整体错位。
variants=$(python3 tools/build/variant-matrix.py --target package --workflow "$WORKFLOW" \
  | python3 -c 'import json, sys; [print("|".join([j["id"], j["apkSuffix"], j["signatureProbe"], j["abi"], j["signing"], j["channel"], j["buildType"]])) for j in json.load(sys.stdin)["include"]]') \
  || { echo "::error title=verify::读不到变体矩阵（variant-matrix.py --target package --workflow $WORKFLOW）"; exit 1; }
[ -n "$variants" ] || { echo "::error title=verify::变体矩阵为空"; exit 1; }

resolve_apksigner() {
  local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
  APKSIGNER=$(command -v apksigner || true)
  [ -n "$APKSIGNER" ] || APKSIGNER=$(ls "$sdk"/build-tools/*/apksigner 2>/dev/null | tail -1 || true)
  if [ -z "$APKSIGNER" ] && command -v sdkmanager >/dev/null 2>&1; then
    # 兜底：镜像没带 build-tools 时现装最新的一份（apksigner 与构建版本无关，验签任何 APK 都行）。
    local ver
    ver=$(sdkmanager --list 2>/dev/null | grep -oE 'build-tools;[0-9.]+' | sort -V | tail -1 | cut -d';' -f2)
    [ -n "$ver" ] && sdkmanager --install "build-tools;$ver" >/dev/null 2>&1
    APKSIGNER=$(ls "$sdk"/build-tools/*/apksigner 2>/dev/null | tail -1 || true)
  fi
  echo "apksigner=${APKSIGNER:-<未找到>}"
}

# 逐变体的记录表（最后写签名文件用）。放 /var/tmp：容器里的 /tmp 坏过（见本地交接单）。
RECORDS=$(mktemp "${TMPDIR:-/var/tmp}/verify-records.XXXXXX") || {
  echo "::error title=verify::建不了临时记录表"
  exit 1
}
trap 'rm -f "$RECORDS"' EXIT

failed=0
while IFS='|' read -r id suffix probe abi signing channel build_type; do
  [ -n "$id" ] || continue
  apk="dist/Branchbase-${SV}${suffix}-${abi}.apk"
  echo "## ${id}" >> "$SUMMARY"
  if [ ! -s "$apk" ]; then
    echo "::error title=verify::${id} 没有产物：${apk}"
    failed=1
    continue
  fi

  # ABI 真实性（versionCode 544）：文件名里的 ABI 段不能只是「写上去的」——
  # 名字里的那个 ABI 下必须有**核心库** libbranchbase_core.so（它决定 App 能不能在这颗 CPU 上启动）。
  # 其它 ABI 目录里只有第三方的小助手库（如 libandroidx.graphics.path.so，每个 7–10 KB），不代表 App 支持它们，
  # 所以只列出来、不拦。
  if ! ABI_NOTE=$(python3 - "$apk" "$abi" <<'PY'
import sys, zipfile
apk, abi = sys.argv[1], sys.argv[2]
core = f"lib/{abi}/libbranchbase_core.so"
with zipfile.ZipFile(apk) as z:
    names = z.namelist()
found = sorted({n.split("/")[1] for n in names if n.startswith("lib/") and n.count("/") >= 2})
if core not in names:
    print(f"lib/{abi}/ 下没有 libbranchbase_core.so（实际有核心库的 ABI：{[a for a in found if f'lib/{a}/libbranchbase_core.so' in names]}）")
    sys.exit(1)
others = [a for a in found if a != abi]
print(f"abi={abi}（核心库在场）" + (f"；lib/ 下另有 {', '.join(others)}（仅第三方助手库）" if others else ""))
PY
  ); then
    echo "::error title=abi::${id} ${ABI_NOTE}"
    failed=1
  else
    echo "$ABI_NOTE" >> "$SUMMARY"
  fi

  args=(python3 tools/build/apk-stats.py "$apk")
  # R8 变体按 **build type** 判（release / perfBeta 开 R8），不按变体 id 写死 ——
  # 加一个开 R8 的 edition 变体（onnxRelease）时这里不用跟着改。
  case "$build_type" in
    release | perfBeta)
      # R8 变体的硬门禁：icons 类 < 100（406 之后应为 0）、baseline.prof 在场、混淆后类数不能塌到「App 被删空」。
      args+=(--require-baseline-profile --max-icons-classes 100 --min-total-classes 3000 --min-app-classes 8)
      if [ ! -s "${MAPPING_DIR}/mapping-${id}.txt" ]; then
        echo "::error title=verify::${id} 缺 mapping.txt"
        failed=1
      fi
      ;;
  esac
  "${args[@]}" | tee -a "$SUMMARY" || failed=1

  # 证书指纹：每个变体都现算（签名文件要列出同签名组的全部 APK；只给探针算的话，同组其它包配错钥也发现不了）。
  if [ -z "${APKSIGNER:-}" ]; then
    resolve_apksigner
  fi
  if [ -z "${APKSIGNER:-}" ]; then
    echo "::error title=signature::找不到 apksigner（PATH、ANDROID_HOME/build-tools、sdkmanager 都没有）"
    failed=1
    continue
  fi
  # 不启用 -e：先把 apksigner 的实际输出打出来，再决定；否则失败时只剩下我们自己的一句话。
  RAW=$("$APKSIGNER" verify --print-certs "$apk" 2>&1 || true)
  echo "--- apksigner output（前 8 行）---"
  printf '%s\n' "$RAW" | head -8
  FPRINT=$(printf '%s\n' "$RAW" | grep -oE '[0-9a-fA-F]{64}' | head -1 \
    | tr '[:lower:]' '[:upper:]' | sed -E 's/(..)/\1:/g; s/:$//')
  if [ -z "$FPRINT" ]; then
    echo "::error title=signature::无法从 $apk 读出签名指纹（见上面的 apksigner 输出）"
    failed=1
    continue
  fi
  # 签名者 DN（给人核对「这把钥匙是谁的」）；取不到就留空，不影响门禁。
  # apksigner 的输出有两种写法：旧版 `Signer #1 certificate DN: …`，build-tools 37 起是
  # `V2 Signer: certificate DN: …`（CI 实测，545 的 Beta 里 signer= 因此是空的）。两种都认，取第一条。
  DN=$(printf '%s\n' "$RAW" | sed -n -E 's/^(Signer #1 certificate DN|V[0-9]+ Signer: certificate DN):[[:space:]]*//p' | head -1 | tr '\t|' '  /')

  # 文件 SHA-256 / 体积（给人核对「下载到的文件就是发布的那个」）。
  read -r APK_SHA APK_BYTES <<<"$(python3 - "$apk" <<'PY'
import hashlib, os, sys
h = hashlib.sha256()
with open(sys.argv[1], "rb") as f:
    for chunk in iter(lambda: f.read(1 << 20), b""):
        h.update(chunk)
print(h.hexdigest(), os.path.getsize(sys.argv[1]))
PY
  )"

  # 包名 / versionCode / versionName：aapt2 与 apksigner 同目录（build-tools 里）；取不到就留空。
  PKG=""; VC=""; VN=""
  # （正则都锚在 `^package: ` 上：这一行里还有 versionName / platformBuildVersionName，
  #   写成 `.*name='…'` 的贪婪匹配会把 versionName 的值当成包名。）
  AAPT2="$(dirname "$APKSIGNER")/aapt2"
  [ -x "$AAPT2" ] || AAPT2=$(command -v aapt2 || true)
  if [ -n "$AAPT2" ] && [ -x "$AAPT2" ]; then
    BADGING=$("$AAPT2" dump badging "$apk" 2>/dev/null | grep -m1 '^package:' || true)
    PKG=$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
    VC=$(printf '%s\n' "$BADGING" | sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p")
    VN=$(printf '%s\n' "$BADGING" | sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p")
  fi

  # 记录表同样用 `|` 分隔（空字段不许被吞）；字段里的 `|` 在写入前已经清掉。
  printf '%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s\n' \
    "$id" "$probe" "$signing" "$channel" "$abi" "$(basename "$apk")" "$APK_SHA" "$APK_BYTES" \
    "$FPRINT" "$DN" "$PKG" "$VC" "$VN" >> "$RECORDS"
done <<< "$variants"

# ── 写签名文件：每个探针变体一份（versionCode 545 起内容扩充）──
# 保留原有的三个键（variant / version / fingerprint），新增头部说明与可核对的字段；
# 每一行都是 key=value（'#' 开头的是说明），方便机器解析也方便人读。
GENERATED_AT=$(TZ=Asia/Shanghai date '+%Y-%m-%d %H:%M:%S +08:00')
COMMIT=$(printf '%s' "${GITHUB_SHA:-$(git rev-parse --short=7 HEAD 2>/dev/null || echo unknown)}" | cut -c1-7)

while IFS='|' read -r id probe signing channel abi name sha bytes fprint dn pkg vc vn; do
  [ -n "${probe:-}" ] || continue
  case "$probe" in
    release | beta) ;;
    *) continue ;;
  esac
  # 文件名沿用发版契约：beta 的 debug 腿写 signature.txt；正式版里 release 腿写 signature.txt、debug 腿写 signature-beta.txt。
  if [ "$probe" = "beta" ] && [ "$WORKFLOW" = "stable" ]; then
    out="dist/signature-beta.txt"
  else
    out="dist/signature.txt"
  fi

  # 同一签名组的其它 APK：指纹必须与探针一致（配错钥 / 用了别的钥匙时当场红，而不是列进签名文件里说谎）。
  SAME_GROUP=""
  GROUP_LINES=""
  while IFS='|' read -r gid gprobe gsigning gchannel gabi gname gsha gbytes gfprint gdn gpkg gvc gvn; do
    [ "$gsigning" = "$signing" ] || continue
    if [ "$gfprint" != "$fprint" ]; then
      echo "::error title=signature::${gid} 的指纹 ${gfprint} 与同签名组（${signing}）的 ${id} 不一致"
      failed=1
      continue
    fi
    SAME_GROUP="${SAME_GROUP}${SAME_GROUP:+, }${gid}"
    # 包名 / versionCode 取不到（镜像里没有 aapt2）时就不写这两个键，不留空值。
    GROUP_LINES="${GROUP_LINES}signed_apk=${gname} sha256=${gsha} bytes=${gbytes}"
    [ -n "$gpkg" ] && GROUP_LINES="${GROUP_LINES} package=${gpkg}"
    [ -n "$gvc" ] && GROUP_LINES="${GROUP_LINES} versionCode=${gvc}"
    GROUP_LINES="${GROUP_LINES}
"
  done < "$RECORDS"

  {
    echo "# Branchbase 发布签名核对（signature.txt）"
    echo "# Release signing verification file — generated by tools/build/verify-apks.sh（\`4 verify\` 节点），请勿手改。"
    echo "#"
    echo "# 用途：确认下载到的 APK 出自本项目、没有被重打包。每一行是 key=value；'#' 开头的是说明。"
    echo "# How to verify:"
    echo "#   1) 证书指纹：apksigner verify --print-certs <apk>  → \"Signer #1 certificate SHA-256 digest\" 应等于 fingerprint"
    echo "#   2) 文件指纹：sha256sum <apk>                      → 应等于 apk_sha256"
    echo "#"
    echo "# 本文件覆盖同一签名组（${signing}）的全部 APK：${SAME_GROUP}"
    echo "# 逐个核过：它们的证书指纹与探针变体 ${id} 一致。"
    echo "#"
    echo "variant=${probe}"
    echo "version=${SV}"
    echo "fingerprint=${fprint}"
    echo "signer=${dn}"
    echo "signing=${signing}"
    echo "channel=${channel}"
    echo "variant_id=${id}"
    echo "package=${pkg}"
    echo "version_code=${vc}"
    echo "version_name=${vn}"
    echo "abi=${abi}"
    echo "apk=${name}"
    echo "apk_bytes=${bytes}"
    echo "apk_sha256=${sha}"
    printf '%s' "$GROUP_LINES"
    echo "generated_at=${GENERATED_AT}"
    echo "commit=${COMMIT}"
  } > "$out"
  cat "$out"
done < "$RECORDS"

exit "$failed"
