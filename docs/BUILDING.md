# Build Instructions

This project does not use Gradle; it packages the APK manually using Android SDK build tools, producing an output of ~360 KB.

## Requirements

| Component | Version / Notes |
|---|---|
| JDK | 17+ (`javac --release 11`) |
| Android SDK Build-Tools | 36.0.0 (`aapt2`, `d8`, `zipalign`, `apksigner`) |
| Android Platform | android-37 (`android.jar`) |
| Python | 3.x (used only to inject `classes.dex` into the APK) |
| PowerShell | Windows PowerShell 5.1+ / PowerShell 7 |

The Shizuku SDK is bundled in `app/libs/` (12.2.0 `api` / `provider` / `aidl` / `shared` JARs), so building works completely offline.

## One-Click Build

```powershell
cd app
powershell -ExecutionPolicy Bypass -File .\build_apk.ps1
```

The script executes the following steps in order:

1. `aapt2 compile` to compile `res/`
2. `aapt2 link` to generate `build/base.apk` and `R.java`
3. `javac` to compile Java sources + `R.java`
4. `d8` to generate `classes.dex` (`--min-api 30`)
5. Inject `classes.dex` into the APK using Python
6. `zipalign` to align the APK
7. Generate `debug.keystore` if missing and sign with `apksigner`
8. Output `apk/DSUManager-v<version>.apk`

> Paths: The script infers the project directory from its own location, and defaults to `%LOCALAPPDATA%\Android\Sdk` when `ANDROID_HOME` / `ANDROID_SDK_ROOT` are not set.

## Updating the Version Number

- `--version-code` / `--version-name` and `$outApk` in `app/build_apk.ps1`
- Footer version in `app/src/com/dsh/dsumanager/MainActivity.java`
- About page version and changelog in `app/src/com/dsh/dsumanager/SettingsActivity.java`

## Directory Overview

- `app/src/com/dsh/dsumanager/`: All Java source files
  - `MainActivity`: Main screen / installation workflow
  - `SettingsActivity`: Settings screen
  - `DsuManager`: Wrapper around `gsi_tool` (status, install, enable/disable, rename, resize)
  - `DsuSideloadInstaller`: Native install (DSU Sideloader method)
  - `ImageFormatDetector` / `SuperImage`: Image format detection, LP metadata parsing, sparse conversion
  - `ShizukuHelper` / `RootShell`: Shell execution
  - `EnvDetector`: OS name and DSU environment detection
  - `ThemeUtil`: MD3 color palette / Monet
- `app/res/`: Resources and icons
- `apk/`: Historical release APKs

## Notes

- Keep `authorities` unique when editing the Shizuku provider in `AndroidManifest.xml`
- Requires the `moe.shizuku.manager.permission.API_V23` permission declaration and `ShizukuProvider`
- If you change the signing key, installing over an older version will fail; uninstall the previous version first
