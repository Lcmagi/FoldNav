package local.foldnav;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;

public final class ConfigProvider extends ContentProvider {
    static SharedPreferences settings(Context context) {
        return context.createDeviceProtectedStorageContext().getSharedPreferences("options", 0);
    }

    @Override public boolean onCreate() { return true; }

    static String computeSysUiFingerprint(SharedPreferences prefs) {
        boolean enabled = prefs.getBoolean("enabled", false);
        if (!enabled) return "off";
        boolean hide = prefs.getBoolean("hide", false);
        boolean clear = prefs.getBoolean("clear", false);
        boolean rotEnabled = prefs.contains("rotationEnabled")
                ? prefs.getBoolean("rotationEnabled", false)
                : (prefs.contains("rotationMode") && prefs.getInt("rotationMode", 0) != 0);
        int rotScope = prefs.contains("rotationScope")
                ? prefs.getInt("rotationScope", 1)
                : (prefs.getInt("rotationMode", 1) == 2 ? 2 : 1);
        int rotationMode = rotEnabled ? rotScope : 0;
        boolean compact = prefs.getBoolean("experimentalLayout", false);
        int portH = prefs.getInt("height", 96);
        int landH = prefs.getInt("landHeight", 76);
        int defaultPortPad = Math.max(0, Math.min(52, portH - 68));
        int defaultLandPad = Math.max(0, Math.min(40, landH - 52));
        int portPad = prefs.getInt("portPad", defaultPortPad);
        int landPad = prefs.getInt("landPad", defaultLandPad);
        return "on:" + (hide ? 1 : 0) + ":" + (clear ? 1 : 0) + ":" + rotationMode
                + ":" + (compact ? 1 : 0) + ":" + portH + ":" + landH + ":" + portPad + ":" + landPad;
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!"load".equals(method) || !"com.android.systemui".equals(getCallingPackage())) {
            throw new SecurityException("SystemUI only");
        }
        SharedPreferences prefs = settings(getContext());
        Bundle result = new Bundle();
        result.putBoolean("enabled", prefs.getBoolean("enabled", false));
        result.putBoolean("hide", prefs.getBoolean("hide", false));
        result.putBoolean("clear", prefs.getBoolean("clear", false));
        boolean rotEnabled = prefs.contains("rotationEnabled")
                ? prefs.getBoolean("rotationEnabled", false)
                : (prefs.contains("rotationMode") && prefs.getInt("rotationMode", 0) != 0);
        int rotScope = prefs.contains("rotationScope")
                ? prefs.getInt("rotationScope", 1)
                : (prefs.getInt("rotationMode", 1) == 2 ? 2 : 1);
        int rotationMode = rotEnabled ? rotScope : 0;
        result.putInt("rotationMode", rotationMode);
        result.putBoolean("rotation", rotationMode != 0);
        result.putBoolean("compact", prefs.getBoolean("experimentalLayout", false));
        int portH = prefs.getInt("height", 96);
        int landH = prefs.getInt("landHeight", 76);
        int defaultPortPad = Math.max(0, Math.min(52, portH - 68));
        int defaultLandPad = Math.max(0, Math.min(40, landH - 52));
        result.putInt("height", portH);
        result.putInt("landHeight", landH);
        result.putInt("portPad", prefs.getInt("portPad", defaultPortPad));
        result.putInt("landPad", prefs.getInt("landPad", defaultLandPad));
        result.putInt("paddingDelta", prefs.getInt("paddingDelta", defaultPortPad - 58));
        prefs.edit().putLong("loaded", System.currentTimeMillis())
                .putInt("version", prefs.getInt("revision", 0))
                .putString("appliedFp", computeSysUiFingerprint(prefs)).apply();
        return result;
    }

    @Override public Cursor query(Uri uri, String[] columns, String where, String[] args, String sort) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
}
