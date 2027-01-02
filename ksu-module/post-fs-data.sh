#!/system/bin/sh
MODDIR="${0%/*}"
SRC="$MODDIR/overlay"
STAGE="/data/resource-cache/.ovl_rro"
[ -f "$SRC/FoldNavInnerBarOverlay.apk" ] || exit 0
[ -d /product/overlay ] || exit 0
[ -d /data/resource-cache ] || exit 0
grep -q "\.ovl_rro" /proc/mounts && exit 0
rm -rf /data/resource-cache/.ovl_rro* /data/local/tmp/foldnav_rro_* 2>/dev/null || true
mkdir "$STAGE" 2>/dev/null || exit 0
cp -f "$SRC/"*.apk "$STAGE/" 2>/dev/null || exit 0
chown 0:0 "$STAGE" "$STAGE/"*.apk 2>/dev/null
chmod 755 "$STAGE" 2>/dev/null
chmod 644 "$STAGE/"*.apk 2>/dev/null
chcon u:object_r:system_file:s0 "$STAGE" "$STAGE/"*.apk 2>/dev/null
mount -t overlay overlay -o "ro,lowerdir=$STAGE:/product/overlay" /product/overlay 2>/dev/null || true
exit 0
