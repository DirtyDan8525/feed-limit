package app.feedlimit;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The newest GitHub release. All of this app's internet use is in this file, and it only asks GitHub. */
final class Release {
    private static final String REPO = "DirtyDan8525/feed-limit";
    private static final String LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String FILES = "https://github.com/" + REPO + "/releases/download/";
    private static final long MAX_BYTES = 50L * 1024 * 1024;

    final String version, url, sha256;
    private Release(String version, String url, String sha256) { this.version = version; this.url = url; this.sha256 = sha256; }

    static Release latest() throws IOException {
        HttpURLConnection c = open(LATEST);
        try {
            int code = c.getResponseCode();
            if (code == 404) throw new IOException("No release found. The GitHub repo may still be private.");
            if (code == 403 || code == 429) throw new IOException("GitHub is limiting requests. Try again in an hour.");
            if (code != 200) throw new IOException("GitHub answered with error " + code + ".");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            copy(c.getInputStream(), out, null, 1024 * 1024);
            return parse(out.toString("UTF-8"));
        } catch (JSONException e) {
            throw new IOException("Could not read GitHub's answer.");
        } finally { c.disconnect(); }
    }

    static Release parse(String json) throws JSONException, IOException {
        JSONObject o = new JSONObject(json);
        JSONArray files = o.getJSONArray("assets");
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.getJSONObject(i);
            String url = f.getString("browser_download_url"), digest = f.optString("digest", "");
            if (!f.getString("name").endsWith(".apk") || !url.startsWith(FILES)) continue;
            if (!digest.startsWith("sha256:")) throw new IOException("The release has no checksum, so it can't be verified.");
            return new Release(o.getString("tag_name").replaceFirst("^[vV]", ""), url, digest.substring(7));
        }
        throw new IOException("The latest release has no APK attached.");
    }

    /** True if a is a higher version than b. Handles 1.10 > 1.9 and 1.2 = 1.2.0. */
    static boolean newer(String a, String b) {
        String[] x = a.split("[^0-9]+"), y = b.split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int m = part(x, i), n = part(y, i);
            if (m != n) return m > n;
        }
        return false;
    }
    private static int part(String[] v, int i) {
        try { return i < v.length ? Integer.parseInt(v[i]) : 0; } catch (NumberFormatException e) { return 0; }
    }

    /** Downloads to the file, and deletes it again unless it matches GitHub's checksum. */
    void download(File to) throws IOException {
        boolean ok = false;
        HttpURLConnection c = open(url);
        try {
            if (c.getResponseCode() != 200) throw new IOException("The download failed with error " + c.getResponseCode() + ".");
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            try (OutputStream out = new FileOutputStream(to)) { copy(c.getInputStream(), out, d, MAX_BYTES); }
            StringBuilder got = new StringBuilder();
            for (byte b : d.digest()) got.append(String.format("%02x", b & 255));
            if (!got.toString().equalsIgnoreCase(sha256)) throw new IOException("The download was damaged. Try again.");
            ok = true;
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally { c.disconnect(); if (!ok) to.delete(); }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "FeedLimit");
        return c;
    }

    private static void copy(InputStream in, OutputStream out, MessageDigest d, long max) throws IOException {
        byte[] b = new byte[16384];
        long total = 0;
        for (int n; (n = in.read(b)) > 0; ) {
            if ((total += n) > max) throw new IOException("The file is too large.");
            out.write(b, 0, n);
            if (d != null) d.update(b, 0, n);
        }
    }
}
