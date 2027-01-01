package app.feedlimit;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Hears back from Android's installer. Not reachable by other apps. */
public class InstallReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask == null) { Updater.say("Android didn't open its installer. Try again."); return; }
            Updater.say("Waiting for you to confirm the install.");
            try { c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (RuntimeException e) { Updater.say("Android's installer couldn't be opened."); }
        } else if (s == PackageInstaller.STATUS_FAILURE_ABORTED || s == PackageInstaller.STATUS_FAILURE_BLOCKED) {
            Updater.say("Not installed. If Android blocked it, turn off Auto Blocker under Settings > Security and privacy, then try again.");
        } else if (s == PackageInstaller.STATUS_FAILURE_CONFLICT || s == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
            Updater.say("This update doesn't match the installed app. It may be signed with a different key.");
        } else if (s != PackageInstaller.STATUS_SUCCESS) {
            String why = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Updater.say("The install failed" + (why == null ? "." : ": " + why));
        }
    }
}
