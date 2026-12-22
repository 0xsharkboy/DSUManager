# Changelog

This file is ordered in reverse chronological order. The APK for each version is located in `apk/` and published in GitHub Releases.

## v2.9 (2026-12)
- Added "File Picker Mode" in Settings: System File Picker (SAF) or MT Manager (for full ROMs, just select any `.img` inside the folder); automatically falls back if MT Manager is not installed
- Automatically cleans up installation cache (copied / extracted / converted temporary images) after installation ends, whether it succeeds or fails; also cleans up when canceling or abandoning a retry

## v2.8 (2026-12)
- Prefer Android's built-in file picker (DocumentsUI) when selecting images/folders instead of OEM file managers
- Added "MT Manager" source: select an image, or select any `.img` inside a ROM folder as a full ROM package
- Request persistent read permissions and remember the last selection

## v2.7 (2026-12)
- Added app update checker: checks GitHub Releases for the latest version ("Check for Updates")
- Added custom theme color picker: choose "Custom Color…" in theme colors to enter a hex color code

## v2.6 (2026-12)
- Removed "Rootless Mode" toggle: selecting "Native Install" as the install mode automatically uses rootless mode (Shizuku)

## v2.5.2 (2026-12)
- Removed the "Experimental Features" card and merged "Rootless Mode" into install settings

## v2.5.1 (2026-12)
- Removed the "Reboot Phone" button from the primary OS card

## v2.5 (2026-12)
- Fixed abnormal dialog background and text colors in light mode
- Added instant dark/light theme switching: UI refreshes immediately when the system theme changes without restarting the app or re-scanning DSU slots
- Display the currently running OS based on the active boot slot: shows `<slot> (DSU)` when in DSU instead of falsely showing the primary OS as running
- Use cached primary OS name while in DSU to avoid reading DSU's own system properties

## v2.4 (2026-11)
- Unified DSU status card button to "Reboot": tap to choose rebooting to the primary OS or any installed DSU slot
- Added "DSU Backup" card in Settings (visible in primary OS + Root)
- Tap "Backup Slot" to back up any slot: system images + userdata + metadata saved to `Download/DSUManager/backups/<slot>_<timestamp>/`
- Tightened button spacing on main screen slot cards and status card
- Added progress display and cancellation for backups; sparse images are copied sparsely (written directly to `/data/media/0` to avoid FUSE size inflation)
- Added backup restore: select a backup to overwrite/restore to a slot with the same name, with option to enable and reboot directly
- Automatically fixes `install_dir` / `metadata_encryption_dir` if slot names differ during restore

## v2.3.1 (2026-11)
- Restored the "Reboot to Primary OS" button on the DSU status card while in DSU
- Fixed slot storage usage falsely showing `0B` while in DSU; now indicates primary OS data is unreadable

## v2.3 (2026-11)
- Fixed primary OS being falsely shown as "Running" in DSU environments (supports `true` boolean property)
- Added GitHub repository link in Settings

## v2.2 (2026-11)
- Consolidated v2.1.12 into the official v2.2 release
- Added reboot button to the primary OS card: "Reboot Phone" in primary OS, "Reboot to Primary OS" in DSU
- Removed duplicate "Reboot to Primary OS" from DSU status card, unified under the primary OS card

## v2.1.11 (2026-11)
- Removed built-in fingerprint/face backup feature (verified ineffective in testing)
- Biometric protection is now provided by the standalone KernelSU module `dsu_bio_guard`
- Module zip: `modules/dsu_bio_guard-v1.0.zip`

## v2.1.10 (2026-11)
- Restored "Reboot to DSU" button on the DSU status card: select a slot, enable (one-shot), and reboot directly
- Button disabled when no slots exist; opens selection dialog when multiple slots exist

## v2.1.9 (2026-11)
- Added "Biometric Protection": automatically backs up primary OS fingerprint/face templates and persist calibration when enabling a DSU slot or opening the app
- Offers one-tap restore and reboot if missing fingerprint/face templates are detected upon returning to the primary OS
- Fixed loss of fingerprint/face unlock after returning from HyperOS DSU to the primary OS
- APK: `DSUManager-v2.1.9.apk`

## v2.1.8 (2026-11)
- Fixed zip/tar archives only recognizing the `system` partition: now supports multi-partition images inside archives
  (`system` / `system_ext` / `product` / `vendor` / `odm` / `vendor_dlkm` / `system_dlkm` / `mi_ext`)
- Automatically installs as `super` if archive contains `super.img`; flashes partition-by-partition if multiple partition images are found
- APK: `DSUManager-v2.1.8.apk`

## v2.1.7 (2026-11)
- Fixed bug where all install modes routed through Native Install: Software Install and Native Install now work independently again
- Added "Switch to Native Install" retry button when Software Install fails (single `system.img` only)
- Cleans up leftover failed slot before retrying
- APK: `DSUManager-v2.1.7.apk`

## v2.1.6 (2026-11)
- Fixed single `system.img` Software Install failure (`gsi_tool` image commit returning `EPERM` under KernelSU)
- Single `system` images automatically use the system DSU installer; Software Install is used only for `super.img` / multi-partition full ROMs
- Rootless + Shizuku can also install a single `system.img`
- APK: `DSUManager-v2.1.6.apk`

## v2.1.5 (2026-11)
- Automatically cleans up installation cache after successful install (applies to both Native and Software Install)
- APK: `DSUManager-v2.1.5.apk`

## v2.1.4 (2026-11)
- Fixed test image auto-installing after changing theme color (removed hidden test entry point)
- APK: `DSUManager-v2.1.4.apk`

## v2.1.3 (2026-11)
- Removed "No Root / Shizuku authorization required" helper text from the Native Install dialog
- APK: `DSUManager-v2.1.3.apk`

## v2.1.2 (2026-11)
- Stopped displaying the archive save path in the Native Install success dialog
- APK: `DSUManager-v2.1.2.apk`

## v2.1.1 (2026-11)
- Automatically deletes temporary `.img.gz` archives under `Download/DSUManager/` after Native Install completes
- APK: `DSUManager-v2.1.1.apk`

## v2.1.0 (2026-11)
- **Switched Native Install to the DSU Sideloader method**: compresses image to `.img.gz` and invokes system `com.android.dynsystem` to install
- Native Install **requires no Root**: enable rootless mode and authorize Shizuku to install a single `system.img`
- Software Install continues using `gsi_tool` segmented piping (requires Root, supports `super` / full ROMs)
- Main screen displays "Shizuku Rootless" and keeps the install button visible without Root
- APK: `DSUManager-v2.1.0.apk`

## v2.0.4 (2026-11)
- Fixed Settings switches requiring multiple taps (switches no longer intercept touch events; single tap on the row works)
- Tightened spacing of the four main screen DSU slot buttons (Boot Once / Boot Always / Disable / Delete)
- APK: `DSUManager-v2.0.4.apk`

## v2.0.3 (2026-11)
- Simplified install success dialog to show only slot name and partition count
- Removed "Log not saved" notice from the install failure dialog
- APK: `DSUManager-v2.0.3.apk`

## v2.0.2 (2026-11)
- Install logs are no longer automatically written to the app directory; kept in memory only and exported manually via SAF
- Moved changelog entry point into the "About" section
- APK: `DSUManager-v2.0.2.apk`

## v2.0.1 (2026-11)
- Integrated Shizuku SDK: view slots in read-only mode via Shizuku without Root
- Restored developer avatars
- Display OS name (HyperOS / ColorOS / Android) instead of device name for the current OS
- Instant cached loading for Settings slot management
- Export install logs via SAF after installation completes
- Fixed environment detection and primary OS status misdetection
- APK: `DSUManager-v2.0.1.apk`

## v2.0 (2026-11)
- Renamed to **DSU Manager**
- Material 3 design with Monet dynamic colors and custom theme colors
- Format detection: `system` / `super` / `zip` / `tar` / `gzip` / `sparse` (`zst`/`xz` require system binaries)
- Merged `super` and `system` install entry points; kept full ROM folder install
- Complete install logs + success/failure dialogs + failure reasons
- Install details toggle, install mode (Software / Native)
- Rootless read-only mode (experimental)
- Android 11~17 compatibility
- Fixed environment detection and primary OS status misdetection
- APK: `DSUManager-v2.0.apk`

## v1.9.2 / v1.9.1 / v1.9 (2026-11)
- Instant cached loading for Settings and main screen; sorting takes effect immediately
- Top-right overflow menu; developer avatars
- APK: `DSUManager-v1.9.2.apk`, `DSUManager-v1.9.1.apk`, `DSUManager-v1.9.apk`

## v1.8 (2026-11)
- App Settings page; developer credits; dynamic colors
- APK: `DSUManager-v1.8.apk`

## v1.7.2 / v1.7.1 / v1.7 (2026-11)
- Dedicated Settings page; fixed rename interaction
- APK: `DSUManager-v1.7.2.apk`, `DSUManager-v1.7.1.apk`, `DSUManager-v1.7.apk`

## v1.6 (2026-11)
- Slot ordering
- APK: `DSUManager-v1.6.apk`

## v1.5 (2026-11)
- Resize userdata
- APK: `DSUManager-v1.5.apk`

## v1.4 (2026-11)
- Automatic `super.img` splitting
- APK: `DSUManager-v1.4.apk`

## v1.3.2 / v1.3.1 / v1.3 (2026-11)
- Multi-partition full ROM installation
- APK: `DSUManager-v1.3.2.apk`, `DSUManager-v1.3.1.apk`, `DSUManager-v1.3.apk`

## v1.2.3 / v1.2 (2026-11)
- Installation stability fixes, app icon
- APK: `DSUManager-v1.2.3.apk`, `DSUManager-v1.2.apk`

## v1.1 (2026-11)
- Early improvements
- APK: `DSUManager-v1.1.apk`

## v1.0 (2026-11)
- Initial multi-DSU slot manager release
- APK: `DSUManager-v1.0.apk`
