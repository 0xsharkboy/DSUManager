#!/system/bin/sh
# After boot completes: restore CE face data (requires CE storage after user unlock) and refresh template backup.
BK=/data/adb/dsu_bio_guard/backup

[ -f "$BK/.complete" ] || exit 0

# Face CE data
if [ -d "$BK/facedata_ce" ] && [ -n "$(ls -A "$BK/facedata_ce" 2>/dev/null)" ]; then
    if [ ! -d /data/vendor_ce/0/facedata ] || [ -z "$(ls -A /data/vendor_ce/0/facedata 2>/dev/null)" ]; then
        rm -rf /data/vendor_ce/0/facedata
        cp -a "$BK/facedata_ce" /data/vendor_ce/0/facedata
        chown -R system:system /data/vendor_ce/0/facedata 2>/dev/null
        restorecon -R /data/vendor_ce/0/facedata 2>/dev/null
    fi
fi

# Settings files
for f in "$BK"/settings_fingerprint_*.xml "$BK"/settings_face_*.xml; do
    [ -f "$f" ] || continue
    dst="/data/system/users/0/$(basename "$f")"
    [ -f "$dst" ] || cp -a "$f" "$dst" 2>/dev/null
done

# Refresh template backup if user re-enrolled (template newer than backup); keep persist calibration from install time
if [ -f /data/vendor_de/0/fpdata/finger_0_0.so ] && [ /data/vendor_de/0/fpdata/finger_0_0.so -nt "$BK/fpdata/finger_0_0.so" ]; then
    cp -a /data/vendor_de/0/fpdata/. "$BK/fpdata/" 2>/dev/null
fi

exit 0
