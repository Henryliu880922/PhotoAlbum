#!/usr/bin/env zsh
set -euo pipefail

PROJECT_DIR="/Users/liubinghong/AndroidStudioProjects/PhotoAlbum"
BACKUP_DIR="/Users/liubinghong/Desktop/PhotoAlbum_KeyStore_Backup/Play"

cd "$PROJECT_DIR"

PLAY_INFO=$(python3 - <<'PY'
import re
from pathlib import Path

text = Path("app/build.gradle.kts").read_text(encoding="utf-8")
m = re.search(r'create\("play"\)\s*\{(.*?)\n\s*\}', text, flags=re.S)
if not m:
    raise SystemExit("無法從 app/build.gradle.kts 解析 play flavor 設定")
block = m.group(1)
vc = re.search(r'versionCode\s*=\s*(\d+)', block)
vn = re.search(r'versionName\s*=\s*"([^"]+)"', block)
if not vc or not vn:
    raise SystemExit("無法解析 play versionCode 或 versionName")
print(f"{vn.group(1)}|{vc.group(1)}")
PY
)

VERSION_NAME="${PLAY_INFO%%|*}"
VERSION_CODE="${PLAY_INFO##*|}"

echo "=== 1. 開始打包 Google Play Release: v${VERSION_NAME} (versionCode=${VERSION_CODE}) ==="
./gradlew bundlePlayRelease

AAB_SRC="app/build/outputs/bundle/playRelease/app-play-release.aab"
SYM_SRC="app/build/outputs/native-debug-symbols/playRelease/native-debug-symbols.zip"

if [[ ! -f "$AAB_SRC" ]]; then
  echo "❌ 錯誤：找不到產出的 AAB 檔案 ($AAB_SRC)"
  exit 1
fi

if [[ ! -f "$SYM_SRC" ]]; then
  echo "❌ 錯誤：找不到產出的偵錯符號壓縮檔 ($SYM_SRC)"
  exit 1
fi

echo "=== 2. 驗證原生偵錯符號 (.sym) 內容 ==="
SYM_COUNT=$(unzip -l "$SYM_SRC" | grep -c '\.sym$' || true)
if [[ "$SYM_COUNT" -eq 0 ]]; then
  echo "❌ 錯誤：native-debug-symbols.zip 內未包含任何 .sym 檔案"
  exit 1
fi
echo "✅ 外部偵錯符號 ZIP 驗證通過（共包含 ${SYM_COUNT} 個架構符號檔）"

AAB_SYM_COUNT=$(unzip -l "$AAB_SRC" | grep -c 'BUNDLE-METADATA/com\.android\.tools\.build\.debugsymbols/.*\.sym$' || true)
if [[ "$AAB_SYM_COUNT" -lt 4 ]]; then
  echo "❌ 錯誤：AAB 內部缺少完整的 BUNDLE-METADATA/com.android.tools.build.debugsymbols/ 路徑（僅找到 ${AAB_SYM_COUNT} 個 .sym 檔）"
  exit 1
fi
echo "✅ AAB 內部偵錯符號驗證通過（已內嵌 ${AAB_SYM_COUNT} 個架構符號檔）"

echo "=== 3. 備份產物至 $BACKUP_DIR ==="
mkdir -p "$BACKUP_DIR"
AAB_DEST="$BACKUP_DIR/app-play-release-v${VERSION_NAME}.aab"
SYM_DEST="$BACKUP_DIR/native-debug-symbols-v${VERSION_NAME}.zip"

cp -f "$AAB_SRC" "$AAB_DEST"
cp -f "$SYM_SRC" "$SYM_DEST"

echo "=== 4. 備份完成與檔案資訊 ==="
ls -lh "$AAB_DEST" "$SYM_DEST"
echo "AAB SHA256: $(shasum -a 256 "$AAB_DEST" | awk '{print $1}')"
echo "SYM SHA256: $(shasum -a 256 "$SYM_DEST" | awk '{print $1}')"

echo ""
echo "=== 3. 最終產出 AAB 內部偵錯符號實體驗證 ==="
FINAL_AAB="${BACKUP_DIR}/app-play-release-v${VERSION_NAME}.aab"
if [[ ! -f "$FINAL_AAB" ]]; then
  echo "\033[1;31m❌ 錯誤：找不到最終備份 AAB：$FINAL_AAB\033[0m"
  exit 1
fi

EMBEDDED_LIST=$(unzip -l "$FINAL_AAB" | grep 'BUNDLE-METADATA/com\.android\.tools\.build\.debugsymbols/.*\.sym$' || true)
EMBEDDED_COUNT=$(printf "%s\n" "$EMBEDDED_LIST" | grep -c '\.sym$' || true)

if [[ "$EMBEDDED_COUNT" -lt 4 ]]; then
  echo "\033[1;31m❌ 驗證失敗：最終 AAB 內僅找到 ${EMBEDDED_COUNT} 個 .sym 檔（預期 4 個）\033[0m"
  exit 1
fi

echo "\033[1;32m✅ 驗證成功：最終 AAB 已包含以下 ${EMBEDDED_COUNT} 個原生偵錯符號檔：\033[0m"
printf "\033[0;32m%s\033[0m\n" "$EMBEDDED_LIST"
