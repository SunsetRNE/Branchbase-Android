#!/usr/bin/env bash
# verify-apks.sh —— 发版流水线 `4 verify` 节点的核对逻辑（versionCode 540 起从每条 pkg 腿挪到这里）
#
# 用法：tools/build/verify-apks.sh <beta|stable> <standardVersion>
#   工作区里要有：dist/Branchbase-<sv><apkSuffix>.apk（各变体）、/tmp/node/mapping-<id>.txt（R8 变体）。
#   产出：dist/signature.txt（beta 的 debug 腿 / stable 的 release 腿）、dist/signature-beta.txt（stable 的 debug 腿）。
#
# 做什么（口径与挪走之前逐字相同，只是不再每条腿各跑一遍）：
#   ① 每个变体跑 apk-stats.py（体积 / 类数 / baseline）；R8 变体（release / perfBeta）再加硬门禁
#      （baseline.prof 在场、icons 类 < 100、混淆后类数不塌）与 mapping.txt 在场；
#   ② 签名探针变体（注册表的 signatureProbe）用 apksigner 从**实际产物**现算指纹，写签名文件 ——
#      写死的常量在换钥 / 配错钥时会继续「证明」旧指纹。
# 变体清单 / apkSuffix / signatureProbe 全部经 variant-matrix.py 取自 tools/build/variants.json，不在脚本里手抄。
#
# 退出码：0 全部通过；1 有变体没过（或缺产物 / 缺 mapping / 读不到指纹）；2 参数错。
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

# 变体清单：id<TAB>apkSuffix<TAB>signatureProbe
variants=$(python3 tools/build/variant-matrix.py --target package --workflow "$WORKFLOW" \
  | python3 -c 'import json, sys; [print(j["id"] + "\t" + j["apkSuffix"] + "\t" + j["signatureProbe"]) for j in json.load(sys.stdin)["include"]]') \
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

failed=0
while IFS=$'\t' read -r id suffix probe; do
  [ -n "$id" ] || continue
  apk="dist/Branchbase-${SV}${suffix}.apk"
  echo "## ${id}" >> "$SUMMARY"
  if [ ! -s "$apk" ]; then
    echo "::error title=verify::${id} 没有产物：${apk}"
    failed=1
    continue
  fi

  args=(python3 tools/build/apk-stats.py "$apk")
  case "$id" in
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

  case "$probe" in
    release | beta) ;;
    *) continue ;;
  esac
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
  # 文件名沿用发版契约：beta 的 debug 腿写 signature.txt；正式版里 release 腿写 signature.txt、debug 腿写 signature-beta.txt。
  if [ "$probe" = "beta" ] && [ "$WORKFLOW" = "stable" ]; then
    out="dist/signature-beta.txt"
  else
    out="dist/signature.txt"
  fi
  {
    echo "variant=$probe"
    echo "version=$SV"
    echo "fingerprint=$FPRINT"
  } > "$out"
  cat "$out"
done <<< "$variants"

exit "$failed"
