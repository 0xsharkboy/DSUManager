# DSU Biometric Guard (KernelSU Module)

Fixes the issue where primary OS fingerprint and face unlock data are lost after rebooting back from HyperOS / other DSU slots.

## How It Works

Booting a DSU may overwrite shared `persist` fingerprint calibration data. This module runs early during primary OS boot (`post-fs-data`, before the fingerprint service starts) to check and restore:

- Fingerprint templates: `/data/vendor_de/0/fpdata`
- Face templates: `/data/vendor_ce/0/facedata`, `/data/vendor_de/0/facedata`
- Settings: `/data/system/users/0/settings_fingerprint_*.xml`, `settings_face_*.xml`
- Persist calibration: `/mnt/vendor/persist/{fingerprint,fpc,goodix,mi_fp}`

Backups are stored in `/data/adb/dsu_bio_guard/backup` (on the primary OS `/data`, which DSU's separate `userdata` will not overwrite).

## Installation

1. KernelSU / SukiSU Modules page → Install from local → select `dsu_bio_guard-v1.0.zip`
2. Reboot your phone
3. Current fingerprint / face data are automatically backed up during installation; returning from DSU to the primary OS will restore them automatically

## Refresh Backup

Tap the "Action" button for this module on the KernelSU Modules page to re-back up the current primary OS data.
Recommended after re-enrolling fingerprints or face unlock.

## Notes

- Only restores "missing or empty" templates; it will not overwrite newly enrolled fingerprints.
- If your fingerprints are already lost and you have no prior backup, re-enroll them first, then tap "Action" to refresh the backup.
- Uninstalling the module deletes the backup directory.
