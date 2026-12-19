#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
ANDROID_JAR="/data/user/0/ai.antigem/files/home/.android-sdk/platforms/android-34/android.jar"
BUILD_DIR="$PROJECT_DIR/build"
GEN_DIR="$BUILD_DIR/gen"
OBJ_DIR="$BUILD_DIR/obj"
DEX_DIR="$BUILD_DIR/dex"
OUT_DIR="$PROJECT_DIR/dist"
KEYSTORE="$PROJECT_DIR/.khetledger.keystore"

rm -rf "$BUILD_DIR"
mkdir -p "$GEN_DIR" "$OBJ_DIR" "$DEX_DIR" "$OUT_DIR"

echo "==> 1. Compiling resources with aapt2..."
mkdir -p "$BUILD_DIR/res_flat"
aapt2 compile --dir "$PROJECT_DIR/res" -o "$BUILD_DIR/res.zip"

echo "==> 2. Linking resources & generating R.java..."
aapt2 link \
    -I "$ANDROID_JAR" \
    --manifest "$PROJECT_DIR/AndroidManifest.xml" \
    --java "$GEN_DIR" \
    -o "$BUILD_DIR/base.apk" \
    --auto-add-overlay \
    "$BUILD_DIR/res.zip"

echo "==> 3. Compiling Java sources..."
find "$PROJECT_DIR/src" "$GEN_DIR" -name "*.java" > "$BUILD_DIR/sources.txt"
javac --release 11 \
    -encoding UTF-8 \
    -classpath "$ANDROID_JAR" \
    -d "$OBJ_DIR" \
    @"$BUILD_DIR/sources.txt"

echo "==> 4. Converting bytecode to DEX with d8..."
find "$OBJ_DIR" -name "*.class" > "$BUILD_DIR/classes.txt"
d8 --lib "$ANDROID_JAR" \
    --min-api 24 \
    --output "$DEX_DIR" \
    $(cat "$BUILD_DIR/classes.txt")

echo "==> 5. Packaging & 4-byte aligning APK..."
python3 - "$BUILD_DIR/base.apk" "$DEX_DIR/classes.dex" "$BUILD_DIR/aligned.apk" << 'PYEOF'
import sys, zipfile, struct, zlib

base_apk, dex_path, out_apk = sys.argv[1], sys.argv[2], sys.argv[3]

with open(dex_path, "rb") as f:
    dex_bytes = f.read()

# Build a clean zip preserving uncompressed & 4-byte aligned entries (resources.arsc, etc.)
with zipfile.ZipFile(base_apk, "r") as zin:
    entries = []
    for info in zin.infolist():
        data = zin.read(info.filename)
        entries.append((info.filename, data, info.compress_type))
    entries.append(("classes.dex", dex_bytes, zipfile.ZIP_DEFLATED))

# Manual zip writer with proper extra-field padding for 4-byte alignment of stored entries
offset = 0
central_dir = bytearray()
out = bytearray()

for name, data, ctype in entries:
    name_bytes = name.encode("utf-8")
    crc = zlib.crc32(data) & 0xffffffff
    uncomp_size = len(data)
    if ctype == zipfile.ZIP_STORED:
        comp_data = data
        method = 0
    else:
        comp_obj = zlib.compressobj(9, zlib.DEFLATED, -15)
        comp_data = comp_obj.compress(data) + comp_obj.flush()
        method = 8
    comp_size = len(comp_data)

    # Local file header is 30 bytes + len(name_bytes) + len(extra)
    extra = b""
    if method == 0:
        data_start = offset + 30 + len(name_bytes)
        pad = (4 - (data_start % 4)) % 4
        if pad:
            extra = b"\x00" * pad

    lfh = struct.pack(
        "<IHHHHHIIIHH",
        0x04034b50, 20, 0x0800, method, 0, 0,
        crc, comp_size, uncomp_size, len(name_bytes), len(extra)
    )
    out.extend(lfh)
    out.extend(name_bytes)
    out.extend(extra)
    out.extend(comp_data)

    cdfh = struct.pack(
        "<IHHHHHHIIIHHHHHII",
        0x02014b50, 20, 20, 0x0800, method, 0, 0,
        crc, comp_size, uncomp_size, len(name_bytes), 0, 0, 0, 0, 0, offset
    )
    central_dir.extend(cdfh)
    central_dir.extend(name_bytes)

    offset = len(out)

cd_offset = len(out)
cd_size = len(central_dir)
out.extend(central_dir)
eocd = struct.pack(
    "<IHHHHIIH",
    0x06054b50, 0, 0, len(entries), len(entries), cd_size, cd_offset, 0
)
out.extend(eocd)

with open(out_apk, "wb") as f:
    f.write(out)
PYEOF

echo "==> 6. Signing APK with apksigner..."
if [ ! -f "$KEYSTORE" ]; then
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -alias khetledger \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -storepass khetledger123 \
        -keypass khetledger123 \
        -dname "CN=KhetLedger, OU=Mobile, O=KhetLedger, L=India, S=India, C=IN"
fi

FINAL_APK="$OUT_DIR/KhetLedger-v1.0.0.apk"
apksigner sign \
    --ks "$KEYSTORE" \
    --ks-key-alias khetledger \
    --ks-pass pass:khetledger123 \
    --key-pass pass:khetledger123 \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$FINAL_APK" \
    "$BUILD_DIR/aligned.apk"

chmod 644 "$FINAL_APK"
echo "==> 7. Verifying signature & alignment..."
apksigner verify --verbose "$FINAL_APK"
ls -lh "$FINAL_APK"
