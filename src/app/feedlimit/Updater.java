package app.feedlimit;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Checks for, downloads and hands over updates. Only runs while the app is open; the blocker never calls it. */
final class Updater {
    private static final long CHECK_EVERY = 12 * 60 * 60 * 1000L;
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    // Main thread only.
    static Release found;
    static boolean busy;
    static String message = "";
    static Runnable changed;

    static void say(String m) { message = m; if (changed != null) changed.run(); }
    private static void finish(final Release r, final String m) {
        main.post(new Runnable() { @Override public void run() { busy = false; if (r != null) found = r; say(m); } });
    }

    static String installed(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { return "0"; }
    }

    /** Quiet checks run when the app opens, twice a day at most, and only speak up about a new version. */
    static void check(Context context, final boolean quiet) {
        final Context c = context.getApplicationContext();
        final SharedPreferences p = c.getSharedPreferences("updates", Context.MODE_PRIVATE);
        long now = System.currentTimeMillis(), since = now - p.getLong("checked", 0);
        if (busy || (quiet && since >= 0 && since < CHECK_EVERY)) return;
        busy = true;
        say(quiet ? "" : "Checking\u2026");
        worker.execute(new Runnable() { @Override public void run() {
            try {
                Release r = Release.latest();
                boolean is = Release.newer(r.version, installed(c));
                // A found update isn't remembered after the app closes, so leave the next check open.
                if (!is) p.edit().putLong("checked", System.currentTimeMillis()).apply();
                finish(is ? r : null, is ? "Version " + r.version + " is ready to install." : quiet ? "" : "You have the latest version.");
            } catch (IOException | RuntimeException e) {
                finish(null, quiet ? "" : reason(e));
            }
        } });
    }

    static void install(Context context) {
        final Context c = context.getApplicationContext();
        final Release r = found;
        if (busy || r == null) return;
        if (!mayInstall(c)) {
            say("Allow Feed Limit to install apps, then come back and tap Update again.");
            try { context.startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + c.getPackageName()))); }
            catch (RuntimeException e) { say("Allow Feed Limit under Settings > Apps > Special access > Install unknown apps."); }
            return;
        }
        busy = true;
        say("Downloading version " + r.version + "\u2026");
        worker.execute(new Runnable() { @Override public void run() {
            File f = new File(c.getCacheDir(), "update.apk");
            try {
                r.download(f);
                PackageInfo got = c.getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
                int mine = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
                if (got == null || !c.getPackageName().equals(got.packageName)) throw new IOException("The download isn't Feed Limit.");
                if (got.versionCode <= mine) throw new IOException("The release holds version " + got.versionName + ", which isn't newer than yours.");
                hand(c, f);
                finish(null, "Opening Android's installer\u2026");
            } catch (IOException | RuntimeException | PackageManager.NameNotFoundException e) {
                finish(null, reason(e));
            } finally { f.delete(); }
        } });
    }

    /** Android checks the signature itself and refuses anything not signed with this app's key. */
    private static void hand(Context c, File f) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        params.setSize(f.length());
        int id = pi.createSession(params);
        boolean sent = false;
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(f); OutputStream out = s.openWrite("update.apk", 0, f.length())) {
                byte[] b = new byte[16384];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                s.fsync(out);
            }
            // The installer adds its answer to this intent, so from Android 12 it must be marked FLAG_MUTABLE.
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0);
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, InstallReceiver.class), flags).getIntentSender());
            sent = true;
        } finally { if (!sent) pi.abandonSession(id); }
    }

    private static boolean mayInstall(Context c) { // public since Android 8, newer than our build library
        try { return (Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(c.getPackageManager()); }
        catch (Exception e) { return true; } // Android will ask by itself
    }

    private static String reason(Exception e) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.SocketException || e instanceof java.net.SocketTimeoutException)
            return "Couldn't reach GitHub. Check your connection.";
        return e.getMessage() == null ? "Something went wrong. Try again." : e.getMessage();
    }
}
