package local.foldnav;

import android.content.Context;
import android.content.pm.PackageInfo;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

final class UpdateChecker {
    static final String REPO_URL = "https://github.com/Lcmagi/FoldNav";
    static final String RELEASES_URL = "https://github.com/Lcmagi/FoldNav/releases";

    // {zhLabel, enLabel, url, kind}
    private static final String[][] SOURCES = {
            {"jsDelivr Fastly（大陆直连）", "jsDelivr Fastly CDN", "https://fastly.jsdelivr.net/gh/Lcmagi/FoldNav@main/update.json", "manifest"},
            {"jsDelivr CDN（大陆直连）", "jsDelivr CDN", "https://cdn.jsdelivr.net/gh/Lcmagi/FoldNav@main/update.json", "manifest"},
            {"gh-proxy（大陆代理）", "gh-proxy Mirror", "https://gh-proxy.com/https://raw.githubusercontent.com/Lcmagi/FoldNav/main/update.json", "manifest"},
            {"GitHub 官方 API", "GitHub Official API", "https://api.github.com/repos/Lcmagi/FoldNav/releases/latest", "github_api"}
    };

    static final class CheckResult {
        final boolean ok;
        final boolean hasUpdate;
        final String sourceName;
        final String currentVersion;
        final String latestVersion;
        final String releaseUrl;
        final String apkUrl;
        final String mirrorUrl;
        final String notes;
        final String error;

        CheckResult(boolean ok, boolean hasUpdate, String sourceName, String currentVersion,
                    String latestVersion, String releaseUrl, String apkUrl, String mirrorUrl,
                    String notes, String error) {
            this.ok = ok;
            this.hasUpdate = hasUpdate;
            this.sourceName = sourceName;
            this.currentVersion = currentVersion;
            this.latestVersion = latestVersion;
            this.releaseUrl = releaseUrl;
            this.apkUrl = apkUrl;
            this.mirrorUrl = mirrorUrl;
            this.notes = notes;
            this.error = error;
        }
    }

    static String getCurrentVersionName(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (pi != null && pi.versionName != null) return pi.versionName;
        } catch (Throwable ignored) {}
        return "1.2";
    }

    static long getCurrentVersionCode(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (pi != null) return pi.getLongVersionCode();
        } catch (Throwable ignored) {}
        return 12L;
    }

    static CheckResult check(Context context, boolean enMode) {
        String curName = getCurrentVersionName(context);
        long curCode = getCurrentVersionCode(context);
        String lastErr = enMode ? "Network timeout or unreachable" : "网络连接超时或不可达";

        for (String[] src : SOURCES) {
            String label = enMode ? src[1] : src[0];
            String url = src[2];
            String kind = src[3];
            try {
                String body = httpGet(url, curName);
                if (body == null || body.isEmpty()) continue;
                JSONObject json = new JSONObject(body);
                if ("manifest".equals(kind)) {
                    long remoteCode = json.optLong("versionCode", 0L);
                    String remoteName = json.optString("versionName", "").trim();
                    if (remoteName.isEmpty()) {
                        remoteName = stripV(json.optString("tag", curName));
                    }
                    String relUrl = json.optString("releaseUrl", RELEASES_URL);
                    String apkUrl = json.optString("apkUrl", relUrl);
                    String mirrorUrl = json.optString("mirrorUrl", "");
                    if (mirrorUrl.isEmpty() && apkUrl.startsWith("https://github.com/")) {
                        mirrorUrl = "https://hk.gh-proxy.com/" + apkUrl;
                    }
                    String notes = json.optString("notes", "").trim();
                    boolean newer = remoteCode > 0
                            ? (remoteCode > curCode)
                            : (compareSemver(remoteName, curName) > 0);
                    return new CheckResult(true, newer, label, curName, remoteName,
                            relUrl, apkUrl, mirrorUrl, notes, null);
                } else {
                    String tag = json.optString("tag_name", "").trim();
                    String remoteName = stripV(tag);
                    if (remoteName.isEmpty()) continue;
                    String relUrl = json.optString("html_url", RELEASES_URL);
                    String apkUrl = relUrl;
                    JSONArray assets = json.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.optJSONObject(i);
                            if (a == null) continue;
                            String name = a.optString("name", "");
                            if (name.endsWith(".apk")) {
                                apkUrl = a.optString("browser_download_url", relUrl);
                                break;
                            }
                        }
                    }
                    String mirrorUrl = apkUrl.startsWith("https://github.com/")
                            ? ("https://hk.gh-proxy.com/" + apkUrl)
                            : "";
                    String notes = json.optString("body", "").trim();
                    if (notes.length() > 360) notes = notes.substring(0, 360) + "…";
                    boolean newer = compareSemver(remoteName, curName) > 0;
                    return new CheckResult(true, newer, label, curName, remoteName,
                            relUrl, apkUrl, mirrorUrl, notes, null);
                }
            } catch (Throwable t) {
                lastErr = t.getClass().getSimpleName() + ": " + (t.getMessage() != null ? t.getMessage() : "failed");
            }
        }
        return new CheckResult(false, false, "", curName, curName, RELEASES_URL, RELEASES_URL, "", "", lastErr);
    }

    private static String httpGet(String urlStr, String ver) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try {
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(6000);
            conn.setInstanceFollowRedirects(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("User-Agent", "FoldNav/" + ver);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                char[] buf = new char[2048];
                int n;
                while ((n = br.read(buf)) != -1) {
                    sb.append(buf, 0, n);
                    if (sb.length() > 131072) break;
                }
            }
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    private static String stripV(String s) {
        if (s == null) return "";
        String t = s.trim();
        return (t.startsWith("v") || t.startsWith("V")) ? t.substring(1) : t;
    }

    private static int compareSemver(String a, String b) {
        String[] pa = stripV(a).split("\\.");
        String[] pb = stripV(b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseIntSafe(String s) {
        String digits = s.replaceAll("[^0-9].*$", "");
        if (digits.isEmpty()) return 0;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
