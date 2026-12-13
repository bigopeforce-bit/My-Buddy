#!/bin/bash
# Rebuild a decompiled APK folder back into a signed APK.
#   recompile-apk.sh <decompiled-dir> [out.apk]
# Output: <out.apk> (default: <decompiled-dir>/dist/rebuilt.apk, then copied to <out.apk>)
set -euo pipefail
DIR=$(cd "${1:?usage: recompile-apk.sh <decompiled-dir> [out.apk]}" && pwd)
OUT_APK=${2:-$DIR/dist/rebuilt.apk}
SDK=${SDK:-$HOME/android-sdk}
JAR=${APKTOOL_JAR:-$SDK/apktool/apktool.jar}
KEYDIR=$HOME/.buddy/keys

[ -d "$DIR" ] || { echo "Folder not found: $DIR" >&2; exit 1; }
command -v java >/dev/null || { echo "java missing. Run setup-toolchain.sh first." >&2; exit 1; }
command -v apksigner >/dev/null || { echo "apksigner missing. Run setup-toolchain.sh first." >&2; exit 1; }

if [ ! -f "$JAR" ]; then
  echo "Downloading apktool…"
  mkdir -p "$(dirname "$JAR")"
  URL=${APKTOOL_URL:-https://github.com/iBotPeaches/Apktool/releases/download/v2.9.3/apktool_2.9.3.jar}
  curl -fsSL -o "$JAR.tmp" "$URL"
  mv "$JAR.tmp" "$JAR"
fi

mkdir -p "$(dirname "$OUT_APK")"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

echo "1/3 Rebuild"
AAPT2=""
if command -v aapt2 >/dev/null; then AAPT2="$(command -v aapt2)"; fi
if [ -n "$AAPT2" ]; then
  java -Xmx1024m -jar "$JAR" b --use-aapt2 -a "$AAPT2" -o "$TMP/unsigned.apk" "$DIR"
else
  java -Xmx1024m -jar "$JAR" b -o "$TMP/unsigned.apk" "$DIR"
fi

echo "2/3 Align"
if command -v zipalign >/dev/null; then
  zipalign -f -p 4 "$TMP/unsigned.apk" "$TMP/aligned.apk"
else
  # fallback: python align (stored entries) like build-apk.sh
  python3 - "$TMP/unsigned.apk" "$TMP/aligned.apk" <<'PY'
import sys, zipfile
src, dst = sys.argv[1:]
with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, 'w') as zout:
    for info in zin.infolist():
        data = zin.read(info.filename)
        out = zipfile.ZipInfo(info.filename, date_time=info.date_time)
        out.compress_type = info.compress_type
        out.external_attr = info.external_attr
        if out.compress_type == zipfile.ZIP_STORED:
            start = zout.fp.tell() + 30 + len(out.filename.encode())
            out.extra = b"\0" * ((-start) % 4)
        zout.writestr(out, data)
PY
fi

echo "3/3 Sign"
if [ ! -f "$KEYDIR/apps.jks" ]; then
  mkdir -p "$KEYDIR"; chmod 700 "$KEYDIR"
  head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24 > "$KEYDIR/password"
  chmod 600 "$KEYDIR/password"
  keytool -genkeypair -keystore "$KEYDIR/apps.jks" -alias apps -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$(cat "$KEYDIR/password")" -keypass "$(cat "$KEYDIR/password")" -dname "CN=Buddy apps" >/dev/null 2>&1
fi
apksigner sign --ks "$KEYDIR/apps.jks" --ks-key-alias apps --ks-pass "file:$KEYDIR/password" \
  --out "$OUT_APK" "$TMP/aligned.apk"
apksigner verify "$OUT_APK" >/dev/null
echo "Built $OUT_APK"
