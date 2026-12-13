#!/bin/bash
# Decompile an APK (resources + smali) so it can be edited and rebuilt.
#   decompile-apk.sh <app.apk> [out-dir]
# Output: <out-dir> (default: <apk-basename>.apktool next to the APK)
set -euo pipefail
APK=$(cd "$(dirname "${1:?usage: decompile-apk.sh <app.apk> [out-dir]}")" && pwd)/$(basename "$1")
OUT=${2:-${APK%.apk}.apktool}
SDK=${SDK:-$HOME/android-sdk}
JAR=${APKTOOL_JAR:-$SDK/apktool/apktool.jar}

if [ ! -f "$APK" ]; then echo "APK not found: $APK" >&2; exit 1; fi
command -v java >/dev/null || { echo "java missing. Run setup-toolchain.sh first." >&2; exit 1; }

if [ ! -f "$JAR" ]; then
  echo "Downloading apktool…"
  mkdir -p "$(dirname "$JAR")"
  URL=${APKTOOL_URL:-https://github.com/iBotPeaches/Apktool/releases/download/v2.9.3/apktool_2.9.3.jar}
  curl -fsSL -o "$JAR.tmp" "$URL"
  mv "$JAR.tmp" "$JAR"
fi

rm -rf "$OUT"
java -Xmx1024m -jar "$JAR" d -f -o "$OUT" "$APK"
echo "Decompiled to $OUT"
