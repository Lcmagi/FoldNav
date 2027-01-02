package local.foldnav;

import android.content.Context;
import android.content.pm.PackageInfo;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class KsuModuleManager {
    static final String OVERLAY_PORT_PKG = "local.foldnav.overlay.innerbar";
    static final String OVERLAY_LAND_PKG = "local.foldnav.overlay.innerbar.land";
    static final String OVERLAY_OUTER_PKG = "local.foldnav.overlay.outerbar";
    static final String MOD_ID = "foldnav_innerbar";
    static final String LEGACY_MOD_ID = "foldnav_innerbar_110";

    static final int MIN_PORT_HEIGHT = 72;
    static final int MAX_PORT_HEIGHT = 136;
    static final int MIN_LAND_HEIGHT = 48;
    static final int MAX_LAND_HEIGHT = 136;
    static final int MIN_OUTER_HEIGHT = 60;
    static final int MAX_OUTER_HEIGHT = 120;
    static final int DEFAULT_OUTER_HEIGHT = 76;
    static final int MIN_VISUAL_HEIGHT = 54;
    static final int STEP = 2;

    static final class State {
        final boolean rootGranted;
        final boolean ksuAvailable;
        final boolean installed;
        final boolean legacyInstalled;
        final boolean legacyMountPath;
        final int configuredPort;
        final int configuredLand;
        final boolean configuredOuterEnabled;
        final int configuredOuter;

        State(boolean rootGranted, boolean ksuAvailable, boolean installed, boolean legacyInstalled,
              boolean legacyMountPath, int configuredPort, int configuredLand,
              boolean configuredOuterEnabled, int configuredOuter) {
            this.rootGranted = rootGranted;
            this.ksuAvailable = ksuAvailable;
            this.installed = installed;
            this.legacyInstalled = legacyInstalled;
            this.legacyMountPath = legacyMountPath;
            this.configuredPort = configuredPort;
            this.configuredLand = configuredLand;
            this.configuredOuterEnabled = configuredOuterEnabled;
            this.configuredOuter = configuredOuter;
        }
    }

    static final class Result {
        final boolean ok;
        final String message;

        Result(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }
    }

    static int snapPortHeight(int raw) {
        int clamped = Math.max(MIN_PORT_HEIGHT, Math.min(MAX_PORT_HEIGHT, raw));
        int offset = clamped - MIN_PORT_HEIGHT;
        return MIN_PORT_HEIGHT + Math.round((float) offset / STEP) * STEP;
    }

    static int snapLandHeight(int raw) {
        int clamped = Math.max(MIN_LAND_HEIGHT, Math.min(MAX_LAND_HEIGHT, raw));
        int offset = clamped - MIN_LAND_HEIGHT;
        return MIN_LAND_HEIGHT + Math.round((float) offset / STEP) * STEP;
    }

    static int snapOuterHeight(int raw) {
        int clamped = Math.max(MIN_OUTER_HEIGHT, Math.min(MAX_OUTER_HEIGHT, raw));
        int offset = clamped - MIN_OUTER_HEIGHT;
        return MIN_OUTER_HEIGHT + Math.round((float) offset / STEP) * STEP;
    }

    static int getActivePortRroHeight(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(OVERLAY_PORT_PKG, 0);
            if (info == null) return -1;
            long vc = info.getLongVersionCode();
            if (vc == 1L) return 110;
            if (vc >= 60L && vc <= 160L) return (int) vc;
            return 110;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static int getActiveLandRroHeight(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(OVERLAY_LAND_PKG, 0);
            if (info == null) return -1;
            long vc = info.getLongVersionCode();
            if (vc >= 24L && vc <= 160L) return (int) vc;
            return -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static int getActiveOuterRroHeight(Context context) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(OVERLAY_OUTER_PKG, 0);
            if (info == null) return -1;
            long vc = info.getLongVersionCode();
            if (vc >= 56L && vc <= 130L) return (int) vc;
            return -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static State queryState() {
        String cmd = "if [ -x /data/adb/ksud ]; then echo KSU=1; else echo KSU=0; fi; "
                + "INST=0; LEGACY=0; LEGACY_MNT=0; CFG_P=-1; CFG_L=-1; CFG_OE=-1; CFG_O=-1; "
                + "if [ -d /data/adb/modules/" + LEGACY_MOD_ID + " ] && [ ! -f /data/adb/modules/" + LEGACY_MOD_ID + "/remove ]; then LEGACY=1; fi; "
                + "if grep -qE 'foldnav_innerbar/overlay|foldnav_rro_' /proc/1/mounts 2>/dev/null; then LEGACY_MNT=1; fi; "
                + "PFD=''; "
                + "if [ -f /data/adb/modules_update/" + MOD_ID + "/post-fs-data.sh ]; then PFD=/data/adb/modules_update/" + MOD_ID + "/post-fs-data.sh; "
                + "elif [ -f /data/adb/modules/" + MOD_ID + "/post-fs-data.sh ]; then PFD=/data/adb/modules/" + MOD_ID + "/post-fs-data.sh; fi; "
                + "if [ -n \"$PFD\" ] && ! grep -q '\\.ovl_rro' \"$PFD\" 2>/dev/null; then LEGACY_MNT=1; fi; "
                + "if [ -f /data/adb/foldnav_innerbar.conf ]; then "
                + "  . /data/adb/foldnav_innerbar.conf 2>/dev/null; "
                + "  [ \"$ENABLED\" = \"1\" ] && INST=1; "
                + "  [ -n \"$HEIGHT\" ] && CFG_P=\"$HEIGHT\"; "
                + "  [ -n \"$LAND_HEIGHT\" ] && CFG_L=\"$LAND_HEIGHT\"; "
                + "  if [ \"$OUTER_ENABLED\" = \"1\" ]; then CFG_OE=1; elif [ \"$OUTER_ENABLED\" = \"0\" ]; then CFG_OE=0; fi; "
                + "  [ -n \"$OUTER_HEIGHT\" ] && CFG_O=\"$OUTER_HEIGHT\"; "
                + "fi; "
                + "for d in /data/adb/modules_update/" + MOD_ID + " /data/adb/modules/" + MOD_ID
                + " /data/adb/modules_update/" + LEGACY_MOD_ID + " /data/adb/modules/" + LEGACY_MOD_ID + "; do "
                + "  if [ -d \"$d\" ] && [ ! -f \"$d/remove\" ] && [ ! -f \"$d/disable\" ]; then "
                + "    INST=1; "
                + "    if [ -f \"$d/config\" ]; then "
                + "      . \"$d/config\" 2>/dev/null; "
                + "      [ \"$CFG_P\" = \"-1\" ] && [ -n \"$HEIGHT\" ] && CFG_P=\"$HEIGHT\"; "
                + "      [ \"$CFG_L\" = \"-1\" ] && [ -n \"$LAND_HEIGHT\" ] && CFG_L=\"$LAND_HEIGHT\"; "
                + "      [ \"$CFG_OE\" = \"-1\" ] && [ \"$OUTER_ENABLED\" = \"1\" ] && CFG_OE=1; "
                + "      [ \"$CFG_O\" = \"-1\" ] && [ -n \"$OUTER_HEIGHT\" ] && CFG_O=\"$OUTER_HEIGHT\"; "
                + "    fi; "
                + "    if [ \"$CFG_P\" = \"-1\" ]; then "
                + "      VC=$(grep '^versionCode=' \"$d/module.prop\" 2>/dev/null | cut -d= -f2); "
                + "      if [ \"$VC\" = \"1\" ]; then CFG_P=110; elif [ -n \"$VC\" ]; then CFG_P=\"$VC\"; fi; "
                + "    fi; "
                + "    break; "
                + "  fi; "
                + "done; "
                + "[ \"$CFG_OE\" = \"-1\" ] && CFG_OE=0; "
                + "echo INST=$INST; echo LEGACY=$LEGACY; echo LEGACY_MNT=$LEGACY_MNT; echo CFG_P=$CFG_P; echo CFG_L=$CFG_L; echo CFG_OE=$CFG_OE; echo CFG_O=$CFG_O";
        ExecOut out = runSu(cmd, 10);
        if (!out.ok) return new State(false, false, false, false, false, -1, -1, false, -1);
        boolean ksu = false, inst = false, legacy = false, legacyMnt = false, outerEn = false;
        int cfgP = -1, cfgL = -1, cfgO = -1;
        for (String line : out.output.split("\n")) {
            line = line.trim();
            if ("KSU=1".equals(line)) ksu = true;
            else if ("INST=1".equals(line)) inst = true;
            else if ("LEGACY=1".equals(line)) legacy = true;
            else if ("LEGACY_MNT=1".equals(line)) legacyMnt = true;
            else if ("CFG_OE=1".equals(line)) outerEn = true;
            else if (line.startsWith("CFG_P=")) {
                try { cfgP = Integer.parseInt(line.substring(6).trim()); } catch (NumberFormatException ignored) {}
            } else if (line.startsWith("CFG_L=")) {
                try { cfgL = Integer.parseInt(line.substring(6).trim()); } catch (NumberFormatException ignored) {}
            } else if (line.startsWith("CFG_O=")) {
                try { cfgO = Integer.parseInt(line.substring(6).trim()); } catch (NumberFormatException ignored) {}
            }
        }
        return new State(true, ksu, inst, legacy, legacyMnt, cfgP, cfgL, outerEn, cfgO);
    }

    static final String PENDING_MOUNT_FILE = "/data/adb/foldnav_pending_overlay";
    static final String STAGE_PREFIX = "/data/resource-cache/.ovl_rro";

    static String buildSoftRebootCommand() {
        return "PENDING='" + PENDING_MOUNT_FILE + "'; "
                + "if [ -f \"$PENDING\" ]; then "
                + "  TARGET=$(cat \"$PENDING\" 2>/dev/null); "
                + "  rm -f \"$PENDING\"; "
                + "  N=0; while [ $N -lt 4 ] && grep -qE '\\.ovl_rro|foldnav_rro|foldnav_innerbar' /proc/1/mounts 2>/dev/null; do "
                + "    nsenter -m -t 1 -- umount -l /product/overlay 2>/dev/null || break; "
                + "    N=$((N+1)); "
                + "  done; "
                + "  rm -f /data/resource-cache/product@overlay@FoldNavInnerBarOverlay.apk@idmap"
                + "   /data/resource-cache/product@overlay@FoldNavInnerLandOverlay.apk@idmap"
                + "   /data/resource-cache/product@overlay@FoldNavOuterBarOverlay.apk@idmap; "
                + "  rm -rf /data/local/tmp/foldnav_rro_*; "
                + "  if [ \"$TARGET\" = 'UNMOUNT' ]; then "
                + "    rm -rf " + STAGE_PREFIX + "*; "
                + "  elif [ -n \"$TARGET\" ] && [ -d \"$TARGET\" ]; then "
                + "    nsenter -m -t 1 -- mount -t overlay overlay -o \"ro,lowerdir=${TARGET}:/product/overlay\" /product/overlay; "
                + "    for old in " + STAGE_PREFIX + "*; do [ \"$old\" = \"$TARGET\" ] || rm -rf \"$old\" 2>/dev/null || true; done; "
                + "  fi; "
                + "fi; "
                + "setprop ctl.restart zygote";
    }

    static Result applyNativeDpi(int targetDpi) {
        String cmd;
        if (targetDpi >= 440 || targetDpi <= 0) {
            cmd = "wm density reset -d 1 >/dev/null 2>&1 || true; "
                    + "wm density reset -d 0; "
                    + "echo DPI_OK";
        } else {
            int safe = Math.max(384, Math.min(440, targetDpi));
            cmd = "wm density " + safe + " -d 1 >/dev/null 2>&1 || true; "
                    + "wm density " + safe + " -d 0; "
                    + "echo DPI_OK";
        }
        ExecOut out = runSu(cmd, 10);
        if (out.ok && out.output.contains("DPI_OK")) {
            return new Result(true, targetDpi >= 440
                    ? "已通过系统原生接口恢复内外屏原厂 DPI（440）"
                    : ("已通过系统原生接口同步内外屏为 " + targetDpi + " dpi"));
        }
        return new Result(false, "设置 DPI 失败，请检查 Root 授权：" + trimErr(out.output));
    }

    static Result factoryRestore() {
        String cleanUnmounted = "CUR_MNT=$(grep -oE '(/data/resource-cache/\\.ovl_rro[^: ]*|/data/local/tmp/foldnav_rro_[^: ]*)' /proc/1/mounts 2>/dev/null || true); "
                + "for old in " + STAGE_PREFIX + "* /data/local/tmp/foldnav_rro_*; do "
                + "  [ -e \"$old\" ] || continue; "
                + "  case \"$CUR_MNT\" in *\"$old\"*) continue ;; esac; "
                + "  rm -rf \"$old\" 2>/dev/null || true; "
                + "done; ";
        String cmd = "KSUD=/data/adb/ksud; "
                + "if [ -x \"$KSUD\" ]; then "
                + "  \"$KSUD\" module uninstall " + MOD_ID + " >/dev/null 2>&1 || true; "
                + "  \"$KSUD\" module uninstall " + LEGACY_MOD_ID + " >/dev/null 2>&1 || true; "
                + "fi; "
                + "rm -rf /data/adb/modules/" + MOD_ID + " /data/adb/modules_update/" + MOD_ID
                + " /data/adb/modules/" + LEGACY_MOD_ID + " /data/adb/modules_update/" + LEGACY_MOD_ID
                + " /data/adb/foldnav_innerbar.conf; "
                + cleanUnmounted
                + "printf 'UNMOUNT\\n' > " + PENDING_MOUNT_FILE + "; "
                + "wm density reset -d 1 >/dev/null 2>&1 || true; "
                + "wm density reset -d 0 >/dev/null 2>&1 || true; "
                + "settings delete secure show_rotation_suggestions >/dev/null 2>&1 || true; "
                + "echo RESTORE_OK";
        ExecOut out = runSu(cmd, 25);
        if (out.ok && out.output.contains("RESTORE_OK")) {
            return new Result(true, "已清理模块、恢复原厂 DPI 与旋转建议键值，软重启或重启后生效");
        }
        return new Result(false, "还原失败，请检查 Root 授权：" + trimErr(out.output));
    }

    static Result apply(Context context, boolean enable, int rawPort, int rawLand,
                        boolean outerEnable, int rawOuter) {
        int portH = snapPortHeight(rawPort);
        int landH = snapLandHeight(rawLand);
        int outerH = snapOuterHeight(rawOuter);
        if (!enable) {
            String cleanUnmounted = "CUR_MNT=$(grep -oE '(/data/resource-cache/\\.ovl_rro[^: ]*|/data/local/tmp/foldnav_rro_[^: ]*)' /proc/1/mounts 2>/dev/null || true); "
                    + "for old in " + STAGE_PREFIX + "* /data/local/tmp/foldnav_rro_*; do "
                    + "  [ -e \"$old\" ] || continue; "
                    + "  case \"$CUR_MNT\" in *\"$old\"*) continue ;; esac; "
                    + "  rm -rf \"$old\" 2>/dev/null || true; "
                    + "done; ";
            String cmd = "KSUD=/data/adb/ksud; "
                    + "if [ -x \"$KSUD\" ]; then "
                    + "  \"$KSUD\" module uninstall " + MOD_ID + " >/dev/null 2>&1 || true; "
                    + "  \"$KSUD\" module uninstall " + LEGACY_MOD_ID + " >/dev/null 2>&1 || true; "
                    + "fi; "
                    + "rm -rf /data/adb/modules/" + MOD_ID + " /data/adb/modules_update/" + MOD_ID
                    + " /data/adb/modules/" + LEGACY_MOD_ID + " /data/adb/modules_update/" + LEGACY_MOD_ID
                    + " /data/adb/foldnav_innerbar.conf; "
                    + cleanUnmounted
                    + "printf 'UNMOUNT\\n' > " + PENDING_MOUNT_FILE + "; "
                    + "echo UNINSTALL_OK";
            ExecOut out = runSu(cmd, 25);
            if (out.ok && out.output.contains("UNINSTALL_OK")) {
                return new Result(true, "已关闭并卸载 KernelSU 全局模块，软重启或重启后恢复原厂高度");
            }
            return new Result(false, "卸载失败，请检查 Root 授权：" + trimErr(out.output));
        }

        File cacheDir = context.getCacheDir();
        File stagedPortApk = new File(cacheDir, "FoldNavInnerBarOverlay.apk");
        File stagedLandApk = new File(cacheDir, "FoldNavInnerLandOverlay.apk");
        File stagedOuterApk = new File(cacheDir, "FoldNavOuterBarOverlay.apk");
        File stagedZip = new File(cacheDir, "foldnav_ksu_module.zip");
        byte[] outerBytes = null;
        try {
            byte[] portBytes = readAsset(context, "rro_port_" + portH + ".apk");
            byte[] landBytes = readAsset(context, "rro_land_" + landH + ".apk");
            try (FileOutputStream fos = new FileOutputStream(stagedPortApk)) {
                fos.write(portBytes);
            }
            try (FileOutputStream fos = new FileOutputStream(stagedLandApk)) {
                fos.write(landBytes);
            }
            if (outerEnable) {
                outerBytes = readAsset(context, "rro_outer_" + outerH + ".apk");
                try (FileOutputStream fos = new FileOutputStream(stagedOuterApk)) {
                    fos.write(outerBytes);
                }
            }
            buildKsuZip(stagedZip, portBytes, landBytes, outerBytes, portH, landH, outerEnable, outerH);
        } catch (IOException e) {
            android.util.Log.w("FoldNavKSU", "extract failed: " + e);
            return new Result(false, "提取内置 RRO 资源失败：" + e.getMessage());
        }

        String portPath = stagedPortApk.getAbsolutePath();
        String landPath = stagedLandApk.getAbsolutePath();
        String outerPath = stagedOuterApk.getAbsolutePath();
        String zipPath = stagedZip.getAbsolutePath();
        String liveDir = STAGE_PREFIX + "_" + System.currentTimeMillis();
        String outerCopyCmd = outerEnable
                ? ("cp -f '" + outerPath + "' '" + liveDir + "/FoldNavOuterBarOverlay.apk'; "
                   + "chown 0:0 '" + liveDir + "/FoldNavOuterBarOverlay.apk'; "
                   + "chmod 644 '" + liveDir + "/FoldNavOuterBarOverlay.apk'; "
                   + "chcon u:object_r:system_file:s0 '" + liveDir + "/FoldNavOuterBarOverlay.apk' 2>/dev/null || true; ")
                : "";
        String cmd = "set -e; "
                + "KSUD=/data/adb/ksud; "
                + "if [ ! -x \"$KSUD\" ]; then echo NO_KSUD; exit 2; fi; "
                + "rm -rf /data/adb/modules/" + LEGACY_MOD_ID + " /data/adb/modules_update/" + LEGACY_MOD_ID + "; "
                + "cp -f '" + zipPath + "' /data/local/tmp/foldnav_ksu_install.zip; "
                + "\"$KSUD\" module install /data/local/tmp/foldnav_ksu_install.zip; "
                + "rm -f /data/local/tmp/foldnav_ksu_install.zip; "
                + "printf 'ENABLED=1\\nHEIGHT=" + portH + "\\nLAND_HEIGHT=" + landH
                + "\\nOUTER_ENABLED=" + (outerEnable ? 1 : 0) + "\\nOUTER_HEIGHT=" + outerH
                + "\\n' > /data/adb/foldnav_innerbar.conf; "
                + "chmod 644 /data/adb/foldnav_innerbar.conf; "
                + "mkdir -p '" + liveDir + "'; "
                + "cp -f '" + portPath + "' '" + liveDir + "/FoldNavInnerBarOverlay.apk'; "
                + "cp -f '" + landPath + "' '" + liveDir + "/FoldNavInnerLandOverlay.apk'; "
                + "chown 0:0 '" + liveDir + "' '" + liveDir + "/FoldNavInnerBarOverlay.apk' '" + liveDir + "/FoldNavInnerLandOverlay.apk'; "
                + "chmod 755 '" + liveDir + "'; "
                + "chmod 644 '" + liveDir + "/FoldNavInnerBarOverlay.apk' '" + liveDir + "/FoldNavInnerLandOverlay.apk'; "
                + "chcon u:object_r:system_file:s0 '" + liveDir + "' '" + liveDir + "/FoldNavInnerBarOverlay.apk' '" + liveDir + "/FoldNavInnerLandOverlay.apk' 2>/dev/null || true; "
                + outerCopyCmd
                + "printf '%s\\n' '" + liveDir + "' > " + PENDING_MOUNT_FILE + "; "
                + "CUR_MNT=$(grep -oE '(/data/resource-cache/\\.ovl_rro[^: ]*|/data/local/tmp/foldnav_rro_[^: ]*)' /proc/1/mounts 2>/dev/null || true); "
                + "for old in " + STAGE_PREFIX + "* /data/local/tmp/foldnav_rro_*; do "
                + "  [ -e \"$old\" ] || continue; "
                + "  [ \"$old\" = '" + liveDir + "' ] && continue; "
                + "  case \"$CUR_MNT\" in *\"$old\"*) continue ;; esac; "
                + "  rm -rf \"$old\" 2>/dev/null || true; "
                + "done; "
                + "echo INSTALL_OK";

        ExecOut out = runSu(cmd, 30);
        stagedPortApk.delete();
        stagedLandApk.delete();
        stagedOuterApk.delete();
        stagedZip.delete();
        if (out.ok && out.output.contains("INSTALL_OK")) {
            String summary = "竖 " + portH + " / 横 " + landH + (outerEnable ? (" / 外 " + outerH) : "") + " px";
            return new Result(true, "已部署 KernelSU 模块（" + summary + "），软重启后全局生效");
        }
        if (out.output.contains("NO_KSUD")) {
            return new Result(false, "未检测到 KernelSU（/data/adb/ksud 不存在）");
        }
        android.util.Log.w("FoldNavKSU", "apply failed: " + out.output);
        return new Result(false, "部署失败，请检查 Root 授权：" + trimErr(out.output));
    }

    private static byte[] readAsset(Context context, String path) throws IOException {
        try (InputStream is = context.getAssets().open(path)) {
            return is.readAllBytes();
        }
    }

    private static void buildKsuZip(File outZip, byte[] portBytes, byte[] landBytes, byte[] outerBytes,
                                    int portH, int landH, boolean outerEnable, int outerH) throws IOException {
        int vc = portH * 1000 + landH;
        String moduleProp = "id=" + MOD_ID + "\n"
                + "name=FoldNav 全局状态栏高度 (RRO)\n"
                + "version=v1.6-p" + portH + "-l" + landH + (outerEnable ? ("-o" + outerH) : "") + "\n"
                + "versionCode=" + vc + "\n"
                + "author=Lcmagi\n"
                + "description=Managed by FoldNav app. Static RROs: inner portrait=" + portH
                + "px, inner landscape=" + landH + "px"
                + (outerEnable ? (", outer=" + outerH + "px") : ", outer=stock(126px)")
                + " via post-fs-data overlayfs (no metamodule needed). Hardware cutouts untouched.\n";

        String config = "ENABLED=1\nHEIGHT=" + portH + "\nLAND_HEIGHT=" + landH
                + "\nOUTER_ENABLED=" + (outerEnable ? 1 : 0) + "\nOUTER_HEIGHT=" + outerH + "\n";

        String customize = "chown 0:0 \"$MODPATH/overlay\" \"$MODPATH/overlay/\"*.apk 2>/dev/null || true\n"
                + "chmod 755 \"$MODPATH/overlay\" \"$MODPATH/post-fs-data.sh\" \"$MODPATH/uninstall.sh\" \"$MODPATH/action.sh\" 2>/dev/null || true\n"
                + "chmod 644 \"$MODPATH/overlay/\"*.apk 2>/dev/null || true\n"
                + "chcon u:object_r:system_file:s0 \"$MODPATH/overlay\" \"$MODPATH/overlay/\"*.apk 2>/dev/null || true\n"
                + "rm -f /data/resource-cache/product@overlay@FoldNavInnerBarOverlay.apk@idmap"
                + " /data/resource-cache/product@overlay@FoldNavInnerLandOverlay.apk@idmap"
                + " /data/resource-cache/product@overlay@FoldNavOuterBarOverlay.apk@idmap\n"
                + "ui_print \"- Installed FoldNav StatusBar RRO: inner P=" + portH + "px L=" + landH + "px"
                + (outerEnable ? (" outer=" + outerH + "px") : " outer=stock") + "\"\n";

        String postFsData = "#!/system/bin/sh\n"
                + "MODDIR=\"${0%/*}\"\n"
                + "SRC=\"$MODDIR/overlay\"\n"
                + "STAGE=\"" + STAGE_PREFIX + "\"\n"
                + "[ -f \"$SRC/FoldNavInnerBarOverlay.apk\" ] || exit 0\n"
                + "[ -d /product/overlay ] || exit 0\n"
                + "[ -d /data/resource-cache ] || exit 0\n"
                + "grep -q \"\\.ovl_rro\" /proc/mounts && exit 0\n"
                + "rm -rf " + STAGE_PREFIX + "* /data/local/tmp/foldnav_rro_* 2>/dev/null || true\n"
                + "mkdir \"$STAGE\" 2>/dev/null || exit 0\n"
                + "cp -f \"$SRC/\"*.apk \"$STAGE/\" 2>/dev/null || exit 0\n"
                + "chown 0:0 \"$STAGE\" \"$STAGE/\"*.apk 2>/dev/null\n"
                + "chmod 755 \"$STAGE\" 2>/dev/null\n"
                + "chmod 644 \"$STAGE/\"*.apk 2>/dev/null\n"
                + "chcon u:object_r:system_file:s0 \"$STAGE\" \"$STAGE/\"*.apk 2>/dev/null\n"
                + "CUR=$(cat \"$MODDIR/config\" 2>/dev/null)\n"
                + "PREV=$(cat \"$MODDIR/.applied_config\" 2>/dev/null)\n"
                + "if [ \"$CUR\" != \"$PREV\" ]; then\n"
                + "  rm -f /data/resource-cache/product@overlay@FoldNavInnerBarOverlay.apk@idmap"
                + " /data/resource-cache/product@overlay@FoldNavInnerLandOverlay.apk@idmap"
                + " /data/resource-cache/product@overlay@FoldNavOuterBarOverlay.apk@idmap\n"
                + "  printf '%s\\n' \"$CUR\" > \"$MODDIR/.applied_config\" 2>/dev/null\n"
                + "fi\n"
                + "mount -t overlay overlay -o \"ro,lowerdir=$STAGE:/product/overlay\" /product/overlay 2>/dev/null || true\n"
                + "exit 0\n";

        String uninstall = "#!/system/bin/sh\n"
                + "rm -f /data/resource-cache/product@overlay@FoldNavInnerBarOverlay.apk@idmap"
                + " /data/resource-cache/product@overlay@FoldNavInnerLandOverlay.apk@idmap"
                + " /data/resource-cache/product@overlay@FoldNavOuterBarOverlay.apk@idmap\n"
                + "rm -rf " + STAGE_PREFIX + "* /data/local/tmp/foldnav_rro_*\n"
                + "rm -f /data/adb/foldnav_innerbar.conf\n";

        String action = "#!/system/bin/sh\n"
                + "MODDIR=\"${0%/*}\"\n"
                + "echo \"=== FoldNav RRO config ===\"\n"
                + "cat \"$MODDIR/config\" 2>/dev/null\n"
                + "echo \"=== /product/overlay mounts ===\"\n"
                + "grep /product/overlay /proc/mounts\n"
                + "echo \"=== active status_bar_height ===\"\n"
                + "cmd overlay lookup android android:dimen/status_bar_height_portrait 2>&1\n"
                + "cmd overlay lookup android android:dimen/status_bar_height_landscape 2>&1\n";

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outZip))) {
            addTextEntry(zos, "module.prop", moduleProp);
            addTextEntry(zos, "skip_mount", "");
            addTextEntry(zos, "config", config);
            addTextEntry(zos, "customize.sh", customize);
            addTextEntry(zos, "post-fs-data.sh", postFsData);
            addTextEntry(zos, "uninstall.sh", uninstall);
            addTextEntry(zos, "action.sh", action);
            addBinaryEntry(zos, "overlay/FoldNavInnerBarOverlay.apk", portBytes);
            addBinaryEntry(zos, "overlay/FoldNavInnerLandOverlay.apk", landBytes);
            if (outerEnable && outerBytes != null) {
                addBinaryEntry(zos, "overlay/FoldNavOuterBarOverlay.apk", outerBytes);
            }
        }
    }

    private static void addTextEntry(ZipOutputStream zos, String name, String content) throws IOException {
        ZipEntry e = new ZipEntry(name);
        zos.putNextEntry(e);
        if (!content.isEmpty()) {
            zos.write(content.getBytes(StandardCharsets.UTF_8));
        }
        zos.closeEntry();
    }

    private static void addBinaryEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static String trimErr(String s) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() > 140 ? t.substring(t.length() - 140) : t;
    }

    private static final class ExecOut {
        final boolean ok;
        final String output;
        ExecOut(boolean ok, String output) {
            this.ok = ok;
            this.output = output;
        }
    }

    private static ExecOut runSu(String command, int timeoutSec) {
        StringBuilder sb = new StringBuilder();
        try {
            Process p = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            boolean done = p.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                return new ExecOut(false, "timeout");
            }
            return new ExecOut(p.exitValue() == 0, sb.toString());
        } catch (Throwable t) {
            return new ExecOut(false, t.toString());
        }
    }
}
