#!/usr/bin/env zsh
set -euo pipefail

PROJECT_DIR="/Users/liubinghong/AndroidStudioProjects/PhotoAlbum"
BACKUP_DIR="/Users/liubinghong/Desktop/PhotoAlbum_KeyStore_Backup/Play"
TOOLS_DIR="$HOME/.local/share/android-tools"
BUNDLETOOL_ALL="$TOOLS_DIR/bundletool-all-1.18.3.jar"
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

RAW_AAB="app/build/outputs/bundle/playRelease/app-play-release.aab"
SYM_SRC="app/build/outputs/native-debug-symbols/playRelease/native-debug-symbols.zip"
WORK_DIR=$(mktemp -d)
trap 'rm -rf "$WORK_DIR"' EXIT

echo "=== 2. 使用官方 bundletool build-bundle 封裝原生偵錯符號並重簽 AAB ==="
if [[ ! -f "$BUNDLETOOL_ALL" ]]; then
  mkdir -p "$TOOLS_DIR"
  curl -fL "https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar" -o "$BUNDLETOOL_ALL"
fi

# 從 AGP 產出的 RAW_AAB 拆分出 base.zip 與 BundleConfig.pb
python3 - "$RAW_AAB" "$WORK_DIR" <<'PY'
import sys, zipfile
from pathlib import Path

raw_aab = Path(sys.argv[1])
work = Path(sys.argv[2])

with zipfile.ZipFile(raw_aab, "r") as zin:
    with zipfile.ZipFile(work / "base.zip", "w", compression=zipfile.ZIP_DEFLATED) as zbase:
        for item in zin.infolist():
            if item.filename.startswith("base/") and not item.is_dir():
                arcname = item.filename[len("base/"):]
                zbase.writestr(arcname, zin.read(item.filename))
PY

# 1. 保留 AGP 原本寫入 RAW_AAB 的所有 BUNDLE-METADATA（包含 R8 proguard.map 去模糊化檔案）
python3 - "$RAW_AAB" "$WORK_DIR/orig_meta" <<'PY_META'
import sys, zipfile
from pathlib import Path

raw_aab = Path(sys.argv[1])
out_dir = Path(sys.argv[2])
with zipfile.ZipFile(raw_aab, "r") as zin:
    for item in zin.infolist():
        if item.filename.startswith("BUNDLE-METADATA/") and not item.is_dir():
            rel = item.filename[len("BUNDLE-METADATA/"):]
            dst = out_dir / rel
            dst.parent.mkdir(parents=True, exist_ok=True)
            dst.write_bytes(zin.read(item.filename))
PY_META

META_ARGS=()
if [[ -d "$WORK_DIR/orig_meta" ]]; then
  while IFS= read -r -d '' meta_file; do
    rel_path="${meta_file#$WORK_DIR/orig_meta/}"
    META_ARGS+=(--metadata-file="${rel_path}:${meta_file}")
  done < <(find "$WORK_DIR/orig_meta" -type f -print0)
fi

# 2. 補入 4 架構原生偵錯符號 (.sym)
unzip -q "$SYM_SRC" -d "$WORK_DIR/syms"
for sym_file in "$WORK_DIR"/syms/*/*.sym; do
  abi=$(basename "$(dirname "$sym_file")")
  fname=$(basename "$sym_file")
  META_ARGS+=(--metadata-file="com.android.tools.build.debugsymbols/${abi}/${fname}:${sym_file}")
done

java -jar "$BUNDLETOOL_ALL" dump config --bundle="$RAW_AAB" > "$WORK_DIR/BundleConfig.json"
BUILD_CMD=(java -jar "$BUNDLETOOL_ALL" build-bundle --modules="$WORK_DIR/base.zip" --output="$WORK_DIR/unsigned.aab" --config="$WORK_DIR/BundleConfig.json")
BUILD_CMD+=("${META_ARGS[@]}")
"${BUILD_CMD[@]}"

FINAL_AAB="$WORK_DIR/app-play-release-signed.aab"
cp -f "$WORK_DIR/unsigned.aab" "$FINAL_AAB"

python3 - "$PROJECT_DIR" "$FINAL_AAB" <<'PY'
import re, subprocess, sys
from pathlib import Path

proj = Path(sys.argv[1])
aab = sys.argv[2]

props = {}
for p_name in ["keystore.properties", "local.properties"]:
    p = proj / p_name
    if p.exists():
        for line in p.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.strip().startswith("#"):
                k, v = line.split("=", 1)
                props[k.strip()] = v.strip()

g = (proj / "app/build.gradle.kts").read_text(encoding="utf-8")

def find_val(keys, regexes):
    for k in keys:
        if k in props and props[k]:
            return props[k]
    for rx in regexes:
        m = re.search(rx, g)
        if m:
            return m.group(1)
    return None

store_file = find_val(["storeFile", "RELEASE_STORE_FILE", "PLAY_STORE_FILE"], [r'storeFile\s*=\s*file\("([^"]+)"\)'])
store_pass = find_val(["storePassword", "RELEASE_STORE_PASSWORD", "PLAY_STORE_PASSWORD"], [r'storePassword\s*=\s*"([^"]+)"'])
key_alias  = find_val(["keyAlias", "RELEASE_KEY_ALIAS", "PLAY_KEY_ALIAS"], [r'keyAlias\s*=\s*"([^"]+)"'])
key_pass   = find_val(["keyPassword", "RELEASE_KEY_PASSWORD", "PLAY_KEY_PASSWORD"], [r'keyPassword\s*=\s*"([^"]+)"'])

assert store_file and store_pass and key_alias and key_pass, f"缺少簽章參數: store={store_file}, alias={key_alias}"
sf_path = Path(store_file)
if not sf_path.is_absolute():
    sf_path = (proj / "app" / sf_path).resolve() if (proj / "app" / sf_path).exists() else (proj / sf_path).resolve()

subprocess.run([
    "jarsigner",
    "-keystore", str(sf_path),
    "-storepass", store_pass,
    "-keypass", key_pass,
    "-digestalg", "SHA-256",
    "-sigalg", "SHA256withRSA",
    aab,
    key_alias
], check=True, stdout=subprocess.DEVNULL)
PY

echo "=== 3. 執行 bundletool validate、正式簽章與內嵌符號三重驗證 ==="
java -jar "$BUNDLETOOL_ALL" validate --bundle="$FINAL_AAB" >/dev/null
echo "\033[1;32m✅ bundletool validate 結構與元資料驗證通過\033[0m"

if ! jarsigner -verify "$FINAL_AAB" >/dev/null 2>&1; then
  echo "\033[1;31m❌ 錯誤：最終 AAB 簽章驗證失敗\033[0m"
  exit 1
fi
echo "\033[1;32m✅ AAB 正式簽章驗證通過\033[0m"

EMBEDDED_LIST=$(unzip -l "$FINAL_AAB" | grep 'BUNDLE-METADATA/com\.android\.tools\.build\.debugsymbols/.*\.sym$' || true)
EMBEDDED_COUNT=$(printf "%s\n" "$EMBEDDED_LIST" | grep -c '\.sym$' || true)
if [[ "$EMBEDDED_COUNT" -lt 4 ]]; then
  echo "\033[1;31m❌ 錯誤：AAB 內部僅找到 ${EMBEDDED_COUNT} 個 .sym 檔\033[0m"
  exit 1
fi
echo "\033[1;32m✅ AAB 內部原生偵錯符號驗證通過（已官方規範內嵌 ${EMBEDDED_COUNT} 個架構符號檔）：\033[0m"
printf "\033[0;32m%s\033[0m\n" "$EMBEDDED_LIST"

echo "=== 4. 備份產物至 ${BACKUP_DIR} ==="
mkdir -p "$BACKUP_DIR"
AAB_DST="${BACKUP_DIR}/app-play-release-v${VERSION_NAME}.aab"
SYM_DST="${BACKUP_DIR}/native-debug-symbols-v${VERSION_NAME}.zip"

cp -f "$FINAL_AAB" "$AAB_DST"
cp -f "$SYM_SRC" "$SYM_DST"

echo "=== 5. 備份完成與檔案資訊 ==="
ls -lh "$AAB_DST"
echo "AAB SHA256: $(shasum -a 256 "$AAB_DST" | awk '{print $1}')"
