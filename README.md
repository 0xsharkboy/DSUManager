# DSU Manager

> A Material 3 tool for managing multiple DSU (Dynamic System Updates) slots on Android.
> Supports Root (KernelSU / Magisk / APatch) and **rootless native installation via Shizuku**, no PC required.

![GitHub release](https://img.shields.io/github/v/release/XZY-01/DSUManager)
![Platform](https://img.shields.io/badge/Android-11%20~%2017-3ddc84)
![Language](https://img.shields.io/badge/Java-11-orange)
![UI](https://img.shields.io/badge/Material%203-Monet-6750A4)
![License](https://img.shields.io/badge/License-MIT-blue)

## Overview

**DSU Manager** is an Android app for DSU (Dynamic System Updates): install GSI / ROM images into isolated `dsu` slots, reboot to try them out, and return to your primary OS at any time if anything fails—without modifying read-only partitions.

It was originally created to fix the poor DSU experience on Redmi K70 Pro running HyperOS, where the system only allowed a single slot, the installation entry point was inconvenient, and logs were invisible. Today it supports multi-slot management, comprehensive image/archive detection, install log export, and **rootless** installation by invoking the system DSU installer via Shizuku.

- Tested device: **Redmi K70 Pro (manet / 23117RK66C)**, HyperOS 3.0 (Android 16), KernelSU
- Theoretically supports Android 11 ~ 17 (`minSdk 30` / `targetSdk 36`)
- Pure Java + native Android Views (no AndroidX / Compose), single APK ~360 KB

## Screenshots

| Main Screen (Root) | Main Screen (Shizuku Rootless) |
|---|---|
| <img src="docs/screenshots/main-root.jpg" width="420"> | <img src="docs/screenshots/main-shizuku.jpg" width="420"> |

| Software Install | Native Install |
|---|---|
| <img src="docs/screenshots/install-success.jpg" width="420"> | <img src="docs/screenshots/native-install.jpg" width="420"> |

| Settings | Theme Color Picker |
|---|---|
| <img src="docs/screenshots/settings.jpg" width="420"> | <img src="docs/screenshots/theme-color.jpg" width="420"> |

## Features

### Installation
- **Format detection**: `system.img`, `super.img`, `zip`, `tar`, `gzip`, Android sparse; `zst` / `xz` require system binaries
- **Multi-partition installation**: Automatically splits `super.img` and flashes partition by partition; supports pre-extracted full ROM folders
- **Two installation modes**
  - **Software Install**: Piped segmented writing via `gsi_tool`, high compatibility, **requires Root**
  - **Native Install**: DSU Sideloader method — compresses locally to `.img.gz`, then invokes the system's `com.android.dynsystem` installer; **without Root, only Shizuku authorization is needed**
  - ⚠️ **Native Install can only install a single `system.img` (single DSU slot); multi-slot DSU requires Root + Software Install**
- **Fallback on Software Install failure**: If `gsi_tool` image commit is denied by SELinux under KernelSU, a single `system.img` can be retried in one tap via "Switch to Native Install" in the failure dialog
- **Auto-cleanup for Native Install**: Polls install status after launching system DSU and automatically deletes temporary `.img.gz` files under `Download/DSUManager/` when done
- **Complete logs**: Real-time install logs; success/failure dialogs with detailed reasons; logs are only exported via SAF when tapping "Save Log" and are never written automatically to the app directory
- **Install details toggle**: Option to hide real-time install logs

### Slot Management
- Multi-slot list, space usage / partition count / status, `system ✓` / `userdata ✓` badges
- Boot once (one-shot), Boot always (sticky), Disable, Delete
- Move up/down ordering, rename, resize userdata (recreates userdata)
- Automatic error diagnosis on refresh failure (permissions / SELinux / insufficient space / missing `gsi_tool`, etc.)

### UI & Experience
- Material 3 design; Monet dynamic colors + 8 preset theme colors + custom hex color
- Displays the **OS name** (HyperOS / ColorOS / LineageOS / MikuUI / Android) instead of the device model
- Instant Settings slot management via cache; tap anywhere on a toggle row to switch
- Built-in changelog in the "About" page

### Environment & Permissions
- Root mode: KernelSU / Magisk / APatch
- Rootless mode (experimental): Read-only slot inspection via **Shizuku SDK**; switching install mode to "Native Install" allows invoking the system DSU installer via Shizuku (Shizuku must be running and authorized)
- Automatically detects whether the app is running inside a DSU environment and evaluates the primary OS status separately to avoid false positives

## Installation & Usage

### Download
- Latest version: see [Releases](https://github.com/XZY-01/DSUManager/releases/latest)
- Historical versions: `apk/` contains every APK from v1.0 to the current release (also available on [Releases](https://github.com/XZY-01/DSUManager/releases))
- 123Pan mirror (infrequently updated): https://4000162266.share.123pan.cn/123pan/46pUMh-Mps6v?pwd=9rDr#

### Requirements
- Android 11+ device with DSU (Dynamic Partitions) support
- Root (recommended for full functionality; **multi-DSU slots, super/full ROM, enable/disable/delete slots all require Root**)
  or [Shizuku](https://shizuku.rikka.app/) (rootless: read-only slot inspection + native install of a single `system.img`)
- Unlocked Bootloader (standard DSU requirement)

### Quick Start
1. Open the app and grant Root or Shizuku permission;
2. Tap the `+` button in the bottom-right corner to select an image / archive / folder;
3. Set the slot name and userdata size;
4. Tap "Start Install". Software Install requires Root; Native Install automatically uses Shizuku when Root is unavailable;
5. After installation finishes, choose "Boot Once" or "Boot Always" and reboot into DSU;
6. Export installation logs to any location via SAF by tapping "Save Log" in the result dialog.

### How Native Install (DSU Sideloader Method) Works
```
system.img --gzip--> /sdcard/Download/DSUManager/<name>.img.gz
sh -c 'am start-activity -n com.android.dynsystem/com.android.dynsystem.VerificationActivity \
  -a android.os.image.action.START_INSTALL \
  -d file:///sdcard/Download/DSUManager/<name>.img.gz \
  --el KEY_USERDATA_SIZE <bytes> --el KEY_SYSTEM_SIZE <bytes>'
```
The actual flashing is performed by the system's `com.android.dynsystem`, so shell privileges (Shizuku) are sufficient without Root.
Temporary `.img.gz` archives under `Download/DSUManager/` are automatically deleted once installation completes.
This follows the same approach as [DSU Sideloader](https://github.com/VegaBobo/DSU-Sideloader).

> ⚠️ **Limitation**: Native Install can only install one `system.img` at a time into a single DSU slot, with the slot name fixed to the system-assigned `dsu`.
> If you need to install/manage **multiple DSU slots** (or full ROM packages / multi-partition `super.img`), you must use **Root + Software Install**.

## Supported Formats

| Format | Description |
|---|---|
| `system.img` | Single system image (supported by both Native Install and Software Install) |
| `super.img` | Automatically split by LP metadata for multi-partition install (Software Install only) |
| `.zip` / `.tar` | Automatically locates `system.img` / `super.img` / partition images inside |
| `.gz` | Decompressed and detected using the rules above |
| Android sparse | Automatically converted to raw |
| `.zst` / `.xz` | Requires `zstd` / `xz` binary on the device; otherwise reported as unsupported (Software Install only) |

## Building

This project **does not use Gradle**; it is built manually using Android SDK tools (`aapt2` + `javac` + `d8` + `zipalign` + `apksigner`). See **[docs/BUILDING.md](docs/BUILDING.md)** for full instructions.

```powershell
cd app
powershell -ExecutionPolicy Bypass -File .\build_apk.ps1
```

Outputs to `apk/DSUManager-v<version>.apk`.

## Directory Structure

```
DSUManager/
├── app/                  # Source code (Java + res + Shizuku jars + build script)
│   ├── src/com/dsh/dsumanager/
│   ├── res/
│   ├── libs/             # Shizuku SDK 12.2.0 (api / provider / aidl / shared)
│   ├── AndroidManifest.xml
│   └── build_apk.ps1
├── apk/                  # All historical release APKs
├── docs/                 # Build instructions + screenshots
├── README.md
├── CHANGELOG.md
└── LICENSE
```

## Version

Current version: **v2.9**. See **[CHANGELOG.md](CHANGELOG.md)** for full release history. APKs for every version are available in `apk/` and Releases.

## Credits

- [Shizuku](https://github.com/RikkaApps/Shizuku) (RikkaApps) — Rootless shell execution
- [DSU Sideloader](https://github.com/VegaBobo/DSU-Sideloader) — Native install (`VerificationActivity`) approach
- KernelSU / Magisk / APatch — Root solutions
- Testing & feedback: CoolApk community

## Disclaimer

- DSU installation does not modify read-only partitions; if installation fails or is incompatible, simply reboot to return to the primary OS. However, **userdata and slot data may be lost during operations**—please back up important data yourself.
- This project is provided "as is". The authors are not responsible for bricking, data loss, or device damage; use at your own risk.
- Please only use system images that you are legally authorized to use.

## Developers

- **XZY** — [CoolApk Profile](https://www.coolapk.com/u/28096321)
- **DaFeiYu** — [DeepSeek](https://www.deepseek.com/)

## License

[MIT](LICENSE). Third-party components (Shizuku SDK) are licensed under Apache-2.0; see [THIRD_PARTY.md](THIRD_PARTY.md).
