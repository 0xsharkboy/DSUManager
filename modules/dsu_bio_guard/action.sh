#!/system/bin/sh
# KernelSU module Action button: refresh backup (only overwrites old backup if primary OS has fingerprint templates).
MODDIR=${0%/*}
BK=/data/adb/dsu_bio_guard/backup

echo "== DSU Biometric Guard =="
if [ -f /data/vendor_de/0/fpdata/finger_0_0.so ]; then
    BK="$BK" sh "$MODDIR/backup.sh"
    echo "Primary OS fingerprint/face backup refreshed"
else
    echo "No fingerprint template found on primary OS; keeping existing backup"
    echo "Please enroll a fingerprint in System Settings first, then tap Action again"
fi
echo
echo "Backup directory: $BK"
ls -la "$BK" 2>/dev/null | head -n 20
