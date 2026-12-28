chown 0:0 "$MODPATH/overlay" "$MODPATH/overlay/FoldNavInnerBarOverlay.apk"
chmod 755 "$MODPATH/overlay"
chmod 644 "$MODPATH/overlay/FoldNavInnerBarOverlay.apk"
chcon u:object_r:system_file:s0 "$MODPATH/overlay" "$MODPATH/overlay/FoldNavInnerBarOverlay.apk" 2>/dev/null || true
ui_print "- Installed FoldNav Inner StatusBar 110px RRO (sw550dp only)"
ui_print "- Outer screen (126px) and display cutouts are untouched"
ui_print "- Takes effect automatically on next KSU boot (no reboot needed now)"
