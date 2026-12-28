#!/system/bin/sh
MODDIR="${0%/*}"
LAYER="$MODDIR/overlay"
APK="$LAYER/FoldNavInnerBarOverlay.apk"
[ -f "$APK" ] || exit 0
[ -d /product/overlay ] || exit 0
grep -q "$LAYER" /proc/mounts && exit 0
chown 0:0 "$LAYER" "$APK" 2>/dev/null
chmod 755 "$LAYER" 2>/dev/null
chmod 644 "$APK" 2>/dev/null
chcon u:object_r:system_file:s0 "$LAYER" "$APK" 2>/dev/null
mount -t overlay overlay -o "ro,lowerdir=$LAYER:/product/overlay" /product/overlay 2>/dev/null || true
exit 0
