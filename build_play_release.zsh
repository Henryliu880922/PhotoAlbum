#!/usr/bin/env zsh
set -euo pipefail

PROJECT_DIR="/Users/liubinghong/AndroidStudioProjects/PhotoAlbum"
BACKUP_DIR="/Users/liubinghong/Desktop/PhotoAlbum_KeyStore_Backup/Play"
TOOLS_DIR="$HOME/.local/share/android-tools"
BUNDLETOOL_ALL="$TOOLS_DIR/bundletool-all-1.18.3.jar"

# bundletool 1.18.3（目前官方最新版）內含的 protobuf 仍使用 sun.misc.Unsafe，新版 Java 每次執行都會警告。
# 這個 Java 選項只允許該用法，其他警告與錯誤照常顯示；舊版 Java 不認得這個選項時就不加。
# 等 bundletool 官方更新後即可移除。
BUNDLETOOL=(java)
if java --sun-misc-unsafe-memory-access=allow -version >/dev/null 2>&1; then
  BUNDLETOOL+=(--sun-misc-unsafe-memory-access=allow)
fi
BUNDLETOOL+=(-jar "$BUNDLETOOL_ALL")
cd "$PROJECT_DIR"

# 版號統一記在專案根目錄的 version.toml（README 標章也讀這裡）
VERSION_NAME=$(python3 -c '
import re
t = open("version.toml", encoding="utf-8").read()
m = re.search(r"^appVersionName\s*=\s*\"([^\"]+)\"", t, re.M)
print(m.group(1))
')

VERSION_CODE=$(python3 -c '
import re
t = open("version.toml", encoding="utf-8").read()
m = re.search(r"^appVersionCode\s*=\s*\"(\d+)\"", t, re.M)
print(m.group(1))
')

MIN_SDK=$(python3 -c '
import re
t = open("app/build.gradle.kts", encoding="utf-8").read()
m = re.search(r"\bminSdk\s*=\s*(\d+)", t)
print(m.group(1) if m else "0")
')

echo "=== 0. 執行單元測試 (:app:testDebugUnitTest) ==="
./gradlew :app:testDebugUnitTest
echo "\033[1;32m✅ 單元測試全數通過\033[0m"

echo "=== 1. 開始打包 Google Play Release: v${VERSION_NAME} (versionCode=${VERSION_CODE}, minSdk=${MIN_SDK}) ==="
./gradlew :app:bundleRelease --rerun-tasks

RAW_AAB="app/build/outputs/bundle/release/app-release.aab"
SYM_SRC="app/build/outputs/native-debug-symbols/release/native-debug-symbols.zip"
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

"${BUNDLETOOL[@]}" dump config --bundle="$RAW_AAB" > "$WORK_DIR/BundleConfig.json"
BUILD_CMD=("${BUNDLETOOL[@]}" build-bundle --modules="$WORK_DIR/base.zip" --output="$WORK_DIR/unsigned.aab" --config="$WORK_DIR/BundleConfig.json")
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
"${BUNDLETOOL[@]}" validate --bundle="$FINAL_AAB" >/dev/null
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

echo "=== 4. 執行 dexdump 無邊框 API 抽離檢查 (minSdk=${MIN_SDK}) ==="
python3 - "$FINAL_AAB" "$WORK_DIR/dex_check" "$MIN_SDK" <<'PY_DEX'
import glob, os, re, subprocess, sys, zipfile
from pathlib import Path

aab_path = sys.argv[1]
out_dir = Path(sys.argv[2])
min_sdk = int(sys.argv[3])

dexdumps = sorted(glob.glob(os.path.expanduser("~/Library/Android/sdk/build-tools/*/dexdump")))
assert dexdumps, "找不到 Android SDK build-tools 中的 dexdump"
dexdump = dexdumps[-1]

out_dir.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(aab_path, "r") as zf:
    dex_files = sorted(n for n in zf.namelist() if n.startswith("base/dex/") and n.endswith(".dex"))
    for n in dex_files:
        zf.extract(n, out_dir)

OFFICIAL_ENABLE = "Landroidx/activity/EdgeToEdge;.enable:(Landroidx/activity/ComponentActivity;Landroidx/activity/SystemBarStyle;Landroidx/activity/SystemBarStyle;)V"
hits = []
enable_calls = []
for n in dex_files:
    dex_file = out_dir / n
    dis = subprocess.check_output([dexdump, "-d", str(dex_file)], text=True, errors="replace")
    lines = dis.splitlines()
    cur_cls = cur_method = ""
    for idx, line in enumerate(lines):
        if "Class descriptor  :" in line:
            cur_cls = line.split(":", 1)[1].strip().strip("'")
        elif "      name          :" in line:
            cur_method = line.split(":", 1)[1].strip().strip("'")
        elif "invoke" in line and "Landroidx/activity/EdgeToEdge;.enable" in line and cur_cls.startswith("Lcom/henryliu/photoalbum/"):
            enable_calls.append((cur_cls, cur_method, line.split("//")[0].split(",")[-1].strip()))
        elif "layoutInDisplayCutoutMode" in line:
            prev = lines[idx - 1].strip() if idx > 0 else ""
            hits.append((n, cur_cls, cur_method, prev, line.strip()))

for n, cls, method, prev, insn in hits:
    print(f"  [{n}] {cls} -> {method} | {prev}")

bad_reasons = []
for n, cls, method, prev, insn in hits:
    is_official_api28 = cls == "Landroidx/activity/EdgeToEdgeApi28;"
    is_official_api30 = cls == "Landroidx/activity/EdgeToEdgeApi30;"
    has_short_edges = "#int 1" in prev

    if min_sdk < 28:
        bad_reasons.append(f"minSdk={min_sdk} < 28，可能觸發 R8 API 抽離 ({cls}->{method})")
    elif min_sdk < 30:
        if not (is_official_api28 or is_official_api30):
            bad_reasons.append(f"偵測到非預期/疑似 R8 抽離類別寫入 layoutInDisplayCutoutMode: {cls}->{method}")
    else:
        if not is_official_api30 or has_short_edges or is_official_api28:
            bad_reasons.append(f"minSdk={min_sdk} 仍殘留 Api28 或 #int 1 (SHORT_EDGES): {cls}->{method} | {prev}")

print("  App 呼叫 EdgeToEdge.enable 的位置：")
for cls, method, callee in enable_calls:
    print(f"  {cls} -> {method} | {callee}")
if not enable_calls:
    bad_reasons.append("App 程式碼中找不到 EdgeToEdge.enable 呼叫")
for cls, method, callee in enable_calls:
    if callee != OFFICIAL_ENABLE:
        bad_reasons.append(f"EdgeToEdge.enable 簽名被 R8 混淆，Play 會比對不到官方 API：{callee}")

if bad_reasons:
    print("\n❌ 無邊框檢查未通過：")
    for r in bad_reasons:
        print(f"  - {r}")
    sys.exit(1)

print("✅ dexdump 無邊框檢查通過（無 R8 抽離合成類別，EdgeToEdge.enable 為官方簽名）")
PY_DEX

echo "=== 5. 備份產物至 ${BACKUP_DIR} ==="
mkdir -p "$BACKUP_DIR"
AAB_DST="${BACKUP_DIR}/app-play-release-v${VERSION_NAME}.aab"

# 原生偵錯符號已在步驟 2 內嵌進 AAB，這裡只輸出 .aab
cp -f "$FINAL_AAB" "$AAB_DST"

echo "=== 6. 備份完成與檔案資訊 ==="
ls -lh "$AAB_DST"
echo "AAB SHA256: $(shasum -a 256 "$AAB_DST" | awk '{print $1}')"
