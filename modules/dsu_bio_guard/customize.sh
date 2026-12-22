#!/system/bin/sh
# Install script: initialize backup directory and immediately back up current primary OS biometric data.
umask 022

ui_print "****************************************"
ui_print "  DSU Biometric Guard  v1.0"
ui_print "  Backs up before DSU, auto-restores on return"
ui_print "****************************************"

chmod 0755 "$MODPATH/backup.sh" "$MODPATH/post-fs-data.sh" \
    "$MODPATH/boot-completed.sh" "$MODPATH/action.sh" 2>/dev/null

mkdir -p /data/adb/dsu_bio_guard/backup
BK=/data/adb/dsu_bio_guard/backup
export BK
sh "$MODPATH/backup.sh"

if [ -f "$BK/.complete" ]; then
    ui_print "- Backed up current primary OS fingerprint / face data"
    ui_print "- Missing data will be auto-restored on boot before fingerprint service starts"
else
    ui_print "! Backup failed: please make sure fingerprint/face data exist on the current OS"
fi

ui_print "- Installation complete; reboot to take effect"
ui_print "- Tap 'Action' on the KernelSU Modules page to refresh backup"
