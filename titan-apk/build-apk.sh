#!/usr/bin/env bash
set -euo pipefail

BASE="/data/user/0/ai.antigem/files/home/.gemini/antigravity-cli/scratch/project-titan/titan-apk"
OUT_DIR="/data/user/0/ai.antigem/files/home/.gemini/antigravity-cli/scratch/project-titan/output/apk"
ANDROID_JAR="$BASE/tools/android-34.jar"
WORK="$TMPDIR/titan_apk_build"

rm -rf "$WORK"
mkdir -p "$WORK/gen" "$WORK/classes" "$WORK/dex" "$OUT_DIR"

echo "=== [1/6] Checking tools ==="
command -v aapt2 javac d8 keytool apksigner python3
test -f "$ANDROID_JAR"

echo "=== [2/6] Compiling resources with aapt2 ==="
aapt2 compile --dir "$BASE/res" -o "$WORK/res.zip"

echo "=== [3/6] Linking manifest, resources & assets with aapt2 ==="
aapt2 link \
  -I "$ANDROID_JAR" \
  --manifest "$BASE/AndroidManifest.xml" \
  -A "$BASE/assets" \
  --java "$WORK/gen" \
  --min-sdk-version 29 \
  --target-sdk-version 34 \
  -o "$WORK/base.apk" \
  "$WORK/res.zip"

echo "=== [4/6] Compiling Java sources with javac ==="
mapfile -t JAVA_FILES < <(find "$BASE/src" "$WORK/gen" -name '*.java' | sort)
javac \
  --release 11 \
  -Xlint:-options \
  -cp "$ANDROID_JAR" \
  -d "$WORK/classes" \
  "${JAVA_FILES[@]}"

echo "=== [5/6] Converting bytecode to classes.dex with d8 ==="
mapfile -t CLASS_FILES < <(find "$WORK/classes" -name '*.class' | sort)
d8 \
  --lib "$ANDROID_JAR" \
  --min-api 29 \
  --output "$WORK/dex" \
  "${CLASS_FILES[@]}"

echo "=== [6/6] Packaging, 4-byte zipaligning & signing APK ==="
python3 - "$WORK/base.apk" "$WORK/dex/classes.dex" "$WORK/aligned.apk" << 'PY'
import sys, zipfile, struct

base_apk, dex_path, out_apk = sys.argv[1], sys.argv[2], sys.argv[3]

with zipfile.ZipFile(base_apk, "r") as zin, zipfile.ZipFile(out_apk, "w") as zout:
    # Copy entries; keep resources.arsc uncompressed and 4-byte aligned
    for info in zin.infolist():
        data = zin.read(info.filename)
        new_info = zipfile.ZipInfo(info.filename, date_time=info.date_time)
        new_info.external_attr = info.external_attr
        if info.filename == "resources.arsc":
            new_info.compress_type = zipfile.ZIP_STORED
            # Compute padding needed so data starts at multiple of 4 bytes
            offset = zout.fp.tell()
            header_len = 30 + len(new_info.filename.encode("utf-8"))
            pad = (4 - ((offset + header_len) % 4)) % 4
            new_info.extra = b"\x00" * pad
        else:
            new_info.compress_type = info.compress_type
        zout.writestr(new_info, data)
    # Add classes.dex
    with open(dex_path, "rb") as f:
        dex_data = f.read()
    di = zipfile.ZipInfo("classes.dex")
    di.compress_type = zipfile.ZIP_DEFLATED
    zout.writestr(di, dex_data)
PY

KEYSTORE="$BASE/tools/titan-debug.jks"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair \
    -keystore "$KEYSTORE" \
    -storepass android \
    -keypass android \
    -alias titandebug \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Project Titan Debug, OU=Open Source, O=Project Titan, L=Local, ST=NA, C=US"
fi

FINAL_APK="$OUT_DIR/ProjectTitan-1.0.0-debug.apk"
apksigner sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias titandebug \
  --out "$FINAL_APK" \
  "$WORK/aligned.apk"

apksigner verify --verbose "$FINAL_APK"
sha256sum "$FINAL_APK" > "$OUT_DIR/SHA256SUMS.txt"
ls -lh "$FINAL_APK"
cat "$OUT_DIR/SHA256SUMS.txt"
rm -rf "$WORK"
