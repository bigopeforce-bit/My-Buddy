---
name: android-app
description: Create, build, install and update a small Android app (APK) directly on this phone, without Gradle or a computer. Use when the user asks to make, build, change or install an Android app.
---

# Building Android apps on this phone

Everything runs in Buddy's built-in Linux (Alpine) on the phone. There is no Gradle and no Android Studio. Use plain Java and the Android framework only (no AndroidX, no Kotlin, no external libraries).

The scripts live next to this file. `SKILL_DIR` below means this skill's folder:
`$HOME/.buddy/work/.claude/skills/android-app`.

## 1. Toolchain (first time only)

Run `bash $SKILL_DIR/setup-toolchain.sh` (downloads about 400 MB the first time; allow up to 10 minutes). It installs OpenJDK 17, `aapt2`, `d8`, `apksigner` and `apktool`, and puts the Android platform at `~/android-sdk/android-36/android.jar`. Installed tools are saved under `~/android-sdk` / `~/.buddy` and reused on later runs, so just run it before the first build in a conversation (it skips what is already installed).

## 2. Project layout

Create one folder per app in `~/.buddy/work/<appname>/`:

```
AndroidManifest.xml      <manifest package="com.buddyapps.<name>"> … one launcher <activity>
java/com/buddyapps/<name>/MainActivity.java
res/values/strings.xml   (optional; you can also build the UI in code)
app.properties           versionCode=1  versionName=1.0  minSdk=26
```

Rules that avoid the usual failures:
- Package names start with `com.buddyapps.` so they never clash with real apps.
- Put `package="…"` on `<manifest>`, and `android:exported="true"` on the launcher activity.
- Use `android:theme="@android:style/Theme.DeviceDefault"` (no AppCompat).
- Build the UI in Java code (LinearLayout, Button, TextView…) unless the user asks otherwise: it avoids XML layout errors.
- Java 8 syntax is fine (lambdas OK). Don't use `R.layout` unless you created that layout.
- For an icon, reuse `@android:drawable/sym_def_app_icon` or add `res/drawable/ic_launcher.xml` (a vector).

## 3. Build

`bash $SKILL_DIR/build-apk.sh ~/.buddy/work/<appname>` produces `~/.buddy/work/<appname>/build/app.apk`.
If compilation fails, read the error, fix the Java, and build again. Each update must bump `versionCode` in `app.properties`.

## 4. Install (the user taps the final button)

Android's installer and Play Protect dialogs ignore taps from accessibility apps, so you can open
the installer but **the user has to tap Install/Update and confirm (often with a fingerprint)**.

1. Call the phone tool `install_apk` with the APK's full path, e.g. `/root/.buddy/work/<appname>/build/app.apk`.
   Buddy opens Android's installer for it.
2. If it says Buddy isn't allowed to install apps yet, Android's settings page is open: ask the user to turn on
   **Allow from this source** for Buddy, wait for them to say so, then call `install_apk` again. Don't change that
   setting yourself.
3. Call `wait_for_install` with the package name (and `min_version_code` for an update). It tells the user
   "Tap Install/Update, then confirm", vibrates, and returns as soon as the app is installed. Do not tap
   Install yourself, never claim you did, and never write your own shell loop to wait.
4. If it says the installer is no longer on screen, call `install_apk` once more and then `wait_for_install`.
   If it times out, ask the user whether they want to install it.
5. Open the new app with `open_app` and `read_screen` to check it works, then report what you built,
   including that the user confirmed the install.

## 5. Decompile / recompile an APK

Use this when the user wants to inspect or modify an existing APK.

- Decompile: `bash $SKILL_DIR/decompile-apk.sh /path/to/app.apk [/path/to/outdir]`
  Produces a folder with `AndroidManifest.xml`, `res/`, `smali*/`, `assets/`, etc.
- Edit the decompiled files (resources, smali, manifest, assets).
- Recompile + sign: `bash $SKILL_DIR/recompile-apk.sh /path/to/outdir [/path/to/rebuilt.apk]`
  Produces a signed APK ready to install (step 4).

Both scripts download `apktool` automatically on first use (needs Java from step 1) and save it to
`~/android-sdk/apktool/apktool.jar` for later use. Recompiling uses the same signing key as
`build-apk.sh` (`~/.buddy/keys/apps.jks`), so updates to an app you built here keep the same
signature. An APK signed by someone else cannot be updated in place without uninstalling the
original first (which removes its data).

## 6. Build a Flutter app

Use this when the user asks to create/build a Flutter app.

- First time only: `bash $SKILL_DIR/setup-flutter.sh` (installs Flutter SDK to `~/flutter` and the
  Android SDK pieces it needs; saved for later use, skips what is already installed).
- Build: `bash $SKILL_DIR/build-flutter-apk.sh ~/.buddy/work/<appname> [--release|--debug]`
  Runs `flutter pub get` and `flutter build apk`, and prints the APK path
  (`build/app/outputs/flutter-apk/*.apk`).
- Install the built APK with the same `install_apk` / `wait_for_install` flow as step 4.

The Flutter project lives in `~/.buddy/work/<appname>/` (a normal Flutter project with
`pubspec.yaml`). Bump the version in `pubspec.yaml` (`version: x.y.z+code`) for updates.
