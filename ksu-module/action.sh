#!/system/bin/sh
echo "=== /product/overlay mounts ==="
grep /product/overlay /proc/mounts
echo "=== overlay status ==="
cmd overlay dump local.foldnav.overlay.innerbar 2>&1 | head -n 14
echo "=== active status_bar_height ==="
cmd overlay lookup --verbose android android:dimen/status_bar_height 2>&1 | tail -n 3
