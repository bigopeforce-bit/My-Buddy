#!/bin/bash
# Build a Flutter app APK on this phone.
#   build-flutter-apk.sh <flutter-project-dir> [--release|--debug]
# Output: <project>/build/app/outputs/flutter-apk/app-*.apk
set -euo pipefail
P=$(cd "${1:?usage: build-flutter-apk.sh <flutter-project-dir> [--release|--debug]}" && pwd)
MODE=${2:---release}
SDK=${ANDROID_HOME:-$HOME/android-sdk}
FLUTTER_HOME=${FLUTTER_HOME:-$HOME/flutter}
export ANDROID_HOME="$SDK"
export ANDROID_SDK_ROOT="$SDK"
export PATH="$FLUTTER_HOME/bin:$SDK/cmdline-tools/latest/bin:$SDK/platform-tools:$SDK/build-tools/36.0.0:$PATH"

[ -f "$P/pubspec.yaml" ] || { echo "No pubspec.yaml in $P (not a Flutter project)" >&2; exit 1; }
command -v flutter >/dev/null || { echo "Flutter missing. Run setup-flutter.sh first." >&2; exit 1; }

cd "$P"
echo "1/3 Dependencies"
flutter pub get

echo "2/3 Build ($MODE)"
case "$MODE" in
  --debug) flutter build apk --debug ;;
  --release|*) flutter build apk --release ;;
esac

echo "3/3 APK"
APK=$(ls -t build/app/outputs/flutter-apk/*.apk 2>/dev/null | head -1)
[ -n "$APK" ] || { echo "Build finished but no APK found under build/app/outputs/flutter-apk/" >&2; exit 1; }
echo "Built $P/$APK"
