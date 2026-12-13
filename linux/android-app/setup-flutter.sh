#!/bin/bash
# One-time setup of Flutter + Android SDK for building Flutter APKs on this phone.
# Saves everything under $HOME so it is reused later.
#   setup-flutter.sh
set -euo pipefail
SDK=${ANDROID_HOME:-$HOME/android-sdk}
FLUTTER_HOME=${FLUTTER_HOME:-$HOME/flutter}
export ANDROID_HOME="$SDK"
export ANDROID_SDK_ROOT="$SDK"
export PATH="$FLUTTER_HOME/bin:$SDK/cmdline-tools/latest/bin:$SDK/platform-tools:$SDK/build-tools/36.0.0:$PATH"

# Base tools (idempotent)
if command -v apk >/dev/null; then
  for pkg in git curl unzip xz bash which; do
    command -v "${pkg%% *}" >/dev/null 2>&1 || true
  done
  apk --wait 240 add -q git curl unzip xz bash which openjdk17-jdk python3 >/dev/null 2>&1 || true
fi

# Android cmdline tools / platform / build-tools (reuse if present)
mkdir -p "$SDK/cmdline-tools"
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  echo "Downloading Android cmdline-tools…"
  tmp=$(mktemp -d)
  curl -fsSL -o "$tmp/cmdline-tools.zip" https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
  unzip -q -o "$tmp/cmdline-tools.zip" -d "$tmp"
  rm -rf "$SDK/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm -rf "$tmp"
fi
yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" --licenses >/dev/null 2>&1 || true
"$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" \
  "platform-tools" "platforms;android-36" "build-tools;36.0.0" >/dev/null

# Flutter SDK (saved for later use)
if [ ! -x "$FLUTTER_HOME/bin/flutter" ]; then
  echo "Installing Flutter SDK (saved to $FLUTTER_HOME)…"
  if [ -d "$FLUTTER_HOME/.git" ]; then
    git -C "$FLUTTER_HOME" fetch --depth 1 origin stable && git -C "$FLUTTER_HOME" checkout stable
  else
    rm -rf "$FLUTTER_HOME"
    git clone --depth 1 --branch stable https://github.com/flutter/flutter.git "$FLUTTER_HOME"
  fi
fi

export PATH="$FLUTTER_HOME/bin:$PATH"
git config --global --add safe.directory "$FLUTTER_HOME" >/dev/null 2>&1 || true
flutter config --no-analytics >/dev/null 2>&1 || true
flutter config --android-sdk "$SDK" >/dev/null 2>&1 || true

echo "Downloading Flutter artifacts (first run only)…"
flutter precache --android >/dev/null 2>&1 || flutter precache >/dev/null 2>&1 || true
flutter doctor -v || true
echo "Flutter ready: $(flutter --version 2>&1 | head -1)"
