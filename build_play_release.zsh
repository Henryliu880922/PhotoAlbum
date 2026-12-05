#!/usr/bin/env zsh
set -euo pipefail

PROJECT_DIR="/Users/liubinghong/AndroidStudioProjects/PhotoAlbum"
BACKUP_DIR="/Users/liubinghong/Desktop/PhotoAlbum_KeyStore_Backup/Play"
cd "$PROJECT_DIR"

VERSION_NAME=$(python3 -c '
import re
t = open("app/build.gradle.kts", encoding="utf-8").read()
m = re.search(r"create\(\"play\"\)\s*\{[^}]*?versionName\s*=\s*\"([^\"]+)\"", t, re.S)
print(m.group(1))
')

VERSION_CODE=$(python3 -c '
import re
t = open("app/build.gradle.kts", encoding="utf-8").read()
m = re.search(r"create\(\"play\"\)\s*\{[^}]*?versionCode\s*=\s*(\d+)", t, re.S)
print(m.group(1))
')

echo "=== 1. 開始打包 Google Play Release: v${VERSION_NAME} (versionCode=${VERSION_CODE}) ==="
./gradlew :app:bundlePlayRelease --rerun-tasks

AAB_SRC="app/build/outputs/bundle/playRelease/app-play-release.aab"
SYM_SRC="app/build/outputs/native-debug-symbols/playRelease/native-debug-symbols.zip"

echo "=== 2. 驗證 AGP 原生簽章與偵錯符號 (.sym) 內容 ==="
if [[ ! -f "$AAB_SRC" ]]; then
  echo "\033[1;31m❌ 錯誤：找不到產出的 AAB：$AAB_SRC\033[0m"
  exit 1
fi

if ! jarsigner -verify "$AAB_SRC" >/dev/null 2>&1; then
  echo "\033[1;31m❌ 錯誤：AAB 原生簽章驗證失敗（jarsigner -verify 未通過）\033[0m"
  exit 1
fi
echo "\033[1;32m✅ AGP 原生 AAB 簽章驗證通過\033[0m"

if [[ ! -f "$SYM_SRC" ]]; then
  echo "\033[1;31m❌ 錯誤：找不到外部偵錯符號檔：$SYM_SRC\033[0m"
  exit 1
fi

SYM_COUNT=$(unzip -l "$SYM_SRC" | grep -c '\.sym$' || true)
if [[ "$SYM_COUNT" -lt 4 ]]; then
  echo "\033[1;31m❌ 錯誤：native-debug-symbols.zip 內僅找到 ${SYM_COUNT} 個 .sym 檔（預期至少 4 個）\033[0m"
  exit 1
fi
echo "\033[1;32m✅ 外部偵錯符號 ZIP 驗證通過（共包含 ${SYM_COUNT} 個架構符號檔）\033[0m"

echo "=== 3. 備份產物至 ${BACKUP_DIR} ==="
mkdir -p "$BACKUP_DIR"
AAB_DST="${BACKUP_DIR}/app-play-release-v${VERSION_NAME}.aab"
SYM_DST="${BACKUP_DIR}/native-debug-symbols-v${VERSION_NAME}.zip"

cp -f "$AAB_SRC" "$AAB_DST"
cp -f "$SYM_SRC" "$SYM_DST"

echo "=== 4. 備份完成與檔案資訊 ==="
ls -lh "$AAB_DST" "$SYM_DST"
echo "AAB SHA256: $(shasum -a 256 "$AAB_DST" | awk '{print $1}')"
echo "SYM SHA256: $(shasum -a 256 "$SYM_DST" | awk '{print $1}')"
