package local.foldnav;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.provider.Settings;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * On-demand diagnostic log collector.
 * Never runs in the background or registers listeners; only collects when explicitly triggered by the user.
 */
final class LogExporter {
    private LogExporter() {}

    static String collect(Context context, SharedPreferences prefs) {
        StringBuilder sb = new StringBuilder(4096);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        sb.append("=== FoldNav Diagnostic Report ===\n");
        sb.append("Time: ").append(fmt.format(new Date())).append('\n');
        sb.append("App: FoldNav v").append(UpdateChecker.getCurrentVersionName(context))
                .append(" (").append(UpdateChecker.getCurrentVersionCode(context)).append(")\n");
        sb.append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (").append(Build.DEVICE).append(")\n");
        sb.append("Build: ").append(Build.DISPLAY).append(" | API ").append(Build.VERSION.SDK_INT).append('\n');

        Configuration cfg = context.getResources().getConfiguration();
        android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
        sb.append("Display: ").append(dm.widthPixels).append('x').append(dm.heightPixels)
                .append(" | densityDpi=").append(cfg.densityDpi)
                .append(" | sw=").append(cfg.smallestScreenWidthDp).append("dp\n");

        int portRro = KsuModuleManager.getActivePortRroHeight(context);
        int landRro = KsuModuleManager.getActiveLandRroHeight(context);
        int outerRro = KsuModuleManager.getActiveOuterRroHeight(context);
        sb.append("Active RRO: innerPort=").append(portRro)
                .append(" innerLand=").append(landRro)
                .append(" outer=").append(outerRro).append('\n');

        int hideLine = -1;
        try {
            hideLine = Settings.Global.getInt(context.getContentResolver(), "hide_gesture_line", -1);
        } catch (Throwable ignored) {}
        sb.append("System hide_gesture_line=").append(hideLine).append('\n');

        long loaded = prefs.getLong("loaded", 0L);
        sb.append("\n=== FoldNav Config ===\n");
        sb.append("enabled=").append(prefs.getBoolean("enabled", false))
                .append(" rotationEnabled=").append(prefs.getBoolean("rotationEnabled", false))
                .append(" rotationScope=").append(prefs.getInt("rotationScope", 1))
                .append(" hide=").append(prefs.getBoolean("hide", false))
                .append(" clear=").append(prefs.getBoolean("clear", false)).append('\n');
        sb.append("ksuEnabled=").append(prefs.getBoolean("ksuEnabled", false))
                .append(" height=").append(prefs.getInt("height", 96))
                .append(" landHeight=").append(prefs.getInt("landHeight", 76))
                .append(" portPad=").append(prefs.getInt("portPad", 28))
                .append(" landPad=").append(prefs.getInt("landPad", 24)).append('\n');
        sb.append("outerEnabled=").append(prefs.getBoolean("outerEnabled", false))
                .append(" outerHeight=").append(prefs.getInt("outerHeight", 76))
                .append(" dpiPreset=").append(prefs.getInt("dpiPreset", 440))
                .append(" notifWidthComp=").append(prefs.getBoolean("notifWidthComp", false)).append('\n');
        sb.append("hotReady=").append(prefs.getBoolean("hotReady", false))
                .append(" lastLoaded=").append(loaded > 0 ? fmt.format(new Date(loaded)) : "never").append('\n');
        sb.append("currentFp=").append(ConfigProvider.computeSysUiFingerprint(prefs)).append('\n');
        sb.append("appliedFp=").append(prefs.getString("appliedFp", "null")).append('\n');

        String rootCmd = "echo '=== Display Density ==='; "
                + "wm density -d 0 2>&1; wm density -d 1 2>&1; "
                + "echo '=== /product/overlay Mounts ==='; "
                + "grep '/product/overlay' /proc/1/mounts 2>/dev/null || echo '(none)'; "
                + "echo '=== KSU Module Status ==='; "
                + "if [ -x /data/adb/ksud ]; then echo 'ksud=present'; else echo 'ksud=missing'; fi; "
                + "cat /data/adb/foldnav_innerbar.conf 2>/dev/null || echo '(no conf)'; "
                + "grep -E '^(id|version|versionCode)=' /data/adb/modules/foldnav_innerbar/module.prop 2>/dev/null || echo '(no active module)'; "
                + "echo '=== LSPosed FoldNav Logs (latest 100 lines) ==='; "
                + "LOG=$(ls -t /data/adb/lspd/log/modules_*.log 2>/dev/null | head -n 1); "
                + "if [ -n \"$LOG\" ]; then grep 'FoldNav:' \"$LOG\" | tail -n 100; else echo '(no lspd module log)'; fi; "
                + "echo '=== Recent FoldNav / Runtime Errors ==='; "
                + "logcat -d -t 200 -s FoldNavKSU:W AndroidRuntime:E 2>/dev/null | tail -n 40";

        String rootOut = runOneShotSu(rootCmd, 8);
        if (rootOut != null && !rootOut.isEmpty()) {
            sb.append('\n').append(rootOut);
        } else {
            sb.append("\n=== Root Diagnostics ===\n");
            sb.append("(Root not granted or timed out; only app-side diagnostics collected)\n");
        }
        return sb.toString();
    }

    static String defaultFileName() {
        return "FoldNav-log-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
    }

    private static String runOneShotSu(String command, int timeoutSec) {
        StringBuilder sb = new StringBuilder();
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                int lines = 0;
                while ((line = br.readLine()) != null && lines < 300) {
                    sb.append(line).append('\n');
                    lines++;
                }
            }
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            return p.exitValue() == 0 ? sb.toString() : null;
        } catch (Throwable ignored) {
            if (p != null && p.isAlive()) p.destroyForcibly();
            return null;
        }
    }
}
