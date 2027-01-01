package app.feedlimit;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FeedService extends AccessibilityService {
    static volatile boolean running;
    private static final String TAG = "FeedLimit";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = new Runnable() { @Override public void run() { safeCheck(); } };
    private final Map<Feed, Cover> covers = new EnumMap<>(Feed.class);
    private final EnumSet<Feed> counting = EnumSet.noneOf(Feed.class);
    private final Screens.SharedReel sharedReel = new Screens.SharedReel();
    private Budget budget;
    private Bubble bubble;
    private long lastInFeed;
    private long lastCheck, lastFlush, lastClose;
    private int closeTries;

    @Override protected void onServiceConnected() {
        budget = App.budget(this);
        if (bubble == null) bubble = new Bubble(this, budget);
        running = true;
        schedule(0);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (budget == null) return;
        if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED && Screens.INSTAGRAM.contentEquals(str(e.getPackageName()))) {
            AccessibilityNodeInfo src = e.getSource();
            if (src != null && (Screens.INSTAGRAM + ":id/" + Screens.REELS_PAGER_ID).equals(src.getViewIdResourceName())) {
                sharedReel.scrolled(e.getToIndex() >= 0 ? e.getToIndex() : e.getFromIndex());
            }
        }
        // Videos fire events constantly. Look at most about seven times a second.
        schedule(Math.max(0, 150 - (SystemClock.elapsedRealtime() - lastCheck)));
    }

    private void schedule(long delay) { handler.removeCallbacks(check); handler.postDelayed(check, delay); }

    private void safeCheck() {
        boolean again = false;
        try {
            again = checkScreen();
        } catch (RuntimeException ex) { // views can vanish while being read
            Log.w(TAG, "check failed", ex);
            again = true;
        }
        if (again) schedule(500);
    }

    /** Returns true if it must keep checking even without new events. */
    private boolean checkScreen() {
        long now = SystemClock.elapsedRealtime(), passed = Math.min(now - lastCheck, 1500);
        lastCheck = now;
        budget.roll(App.today());
        for (Feed f : counting) {
            long before = budget.leftMs(f);
            budget.addUsed(f, passed);
            long after = budget.leftMs(f);
            if (before > 60000 && after <= 60000) toast(f.label + ": 1 minute left today");
            if (before > 0 && after == 0) toast(f.label + ": that's today's time");
        }
        EnumSet<Feed> inFeed = EnumSet.noneOf(Feed.class), covered = EnumSet.noneOf(Feed.class);
        boolean appShowing = false;

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm.isInteractive()) {
            for (AccessibilityWindowInfo w : getWindows()) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo root = w.getRoot();
                if (root == null) continue;
                Feed f = Screens.feedOf(str(root.getPackageName()));
                if (f == null) continue;
                // A small floating window can't be closed from here, so leave it alone.
                if (!w.isActive() && isSmall(w)) continue;
                appShowing = true;
                NodeUi ui = new NodeUi(root, str(root.getPackageName()));
                Screens.Screen s = Screens.classify(f, ui);
                boolean counts = f != Feed.REELS ? s != Screens.Screen.OTHER
                        : sharedReel.counts(s, s == Screens.Screen.REEL_VIEWER && Screens.isDmReel(ui));
                if (counts) inFeed.add(f);
                if (!budget.spent(f)) continue;
                if (counts) close(w, ui, s, now);
                Rect tab = f == Feed.REELS ? ui.boundsOf(Screens.REELS_TAB_ID) : f == Feed.SHORTS ? ui.youtubeTabBounds("Shorts") : null;
                if (tab != null && !tab.isEmpty()) { cover(f, tab); covered.add(f); match(f, w, now); }
            }
        }
        for (Feed f : Feed.values()) if (!covered.contains(f)) uncover(f);
        if (inFeed.isEmpty()) closeTries = 0;

        showBubble(inFeed, appShowing, now);
        boolean stopped = !counting.isEmpty() && inFeed.isEmpty();
        counting.clear();
        counting.addAll(inFeed);
        if (stopped || now - lastFlush > 5000) { App.flush(); lastFlush = now; }
        return appShowing || bubble.held();
    }

    private void showBubble(EnumSet<Feed> inFeed, boolean appShowing, long now) {
        for (Feed f : inFeed) {
            if (!budget.showsBubble(f, App.today())) continue;
            lastInFeed = now;
            bubble.show(f, budget.leftMs(f), budget.limit(f) * 60000L);
            return;
        }
        // Screens blink in and out while loading, so wait a moment. Never vanish from under a finger mid-drag.
        boolean ended = !inFeed.isEmpty() || !appShowing || now - lastInFeed > 800;
        if (ended && !bubble.held()) bubble.hide();
    }

    /** Leave a feed that has no time left. Tries the polite way first, then the home screen. */
    private void close(AccessibilityWindowInfo w, NodeUi ui, Screens.Screen s, long now) {
        // Never fight the user endlessly: after six tries in a row, pause for five seconds.
        if (now - lastClose < (closeTries >= 6 ? 5000 : 700)) return;
        closeTries = now - lastClose > 5000 ? 1 : closeTries + 1;
        lastClose = now;
        boolean done = false;
        if (s != Screens.Screen.TIKTOK && closeTries <= 3) {
            if (s == Screens.Screen.REELS_TAB) done = click(ui.first(Screens.HOME_TAB_ID));
            else if (s == Screens.Screen.SHORTS_TAB) done = click(ui.youtubeTab("Home"));
            if (!done && w.isActive()) done = performGlobalAction(GLOBAL_ACTION_BACK);
        }
        if (!done) performGlobalAction(GLOBAL_ACTION_HOME);
        Log.i(TAG, "closed " + s + ", try " + closeTries);
    }

    private boolean isSmall(AccessibilityWindowInfo w) {
        Rect r = new Rect();
        w.getBoundsInScreen(r);
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return (long) r.width() * r.height() * 10 < (long) m.widthPixels * m.heightPixels * 3;
    }

    private static boolean click(AccessibilityNodeInfo n) {
        for (int i = 0; n != null && i < 4; i++, n = n.getParent()) {
            if (n.isClickable()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        return false;
    }

    // ---- the patch over the Reels / Shorts button ----

    private static final class Cover { View view; WindowManager.LayoutParams lp; Rect want; int fixes; int[] pixels; long nextShot; boolean shooting; }
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();

    private void cover(Feed f, Rect r) {
        Cover c = covers.get(f);
        if (c != null && c.want.equals(r)) return;
        final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (c == null) {
            final Cover made = new Cover();
            made.view = new View(this);
            made.view.setBackgroundColor(barColor(f));
            made.view.setClickable(true); // swallow taps
            made.view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            made.lp = new WindowManager.LayoutParams(r.width(), r.height(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.OPAQUE);
            made.lp.gravity = Gravity.TOP | Gravity.LEFT;
            made.lp.setTitle("Feed Limit cover");
            made.lp.windowAnimations = 0;
            made.view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int a, int b, int d, int e, int g, int h, int i, int j) {
                    v.post(new Runnable() { @Override public void run() { nudge(wm, made); } });
                }
            });
            c = made;
        }
        c.want = new Rect(r);
        c.nextShot = 0;
        c.fixes = 0;
        c.lp.x = r.left; c.lp.y = r.top; c.lp.width = r.width(); c.lp.height = r.height();
        try {
            if (covers.containsKey(f)) {
                wm.updateViewLayout(c.view, c.lp);
                final Cover moved = c;
                handler.postDelayed(new Runnable() { @Override public void run() { nudge(wm, moved); } }, 60);
            } else {
                wm.addView(c.view, c.lp);
                covers.put(f, c);
            }
        } catch (RuntimeException ex) { Log.w(TAG, "cover failed", ex); }
    }

    /** The camera cutout can shift where an overlay lands. Measure it and correct. */
    private static void nudge(WindowManager wm, Cover c) {
        if (!c.view.isAttachedToWindow() || c.fixes >= 2) return;
        int[] at = new int[2];
        c.view.getLocationOnScreen(at);
        int dx = c.want.left - at[0], dy = c.want.top - at[1];
        if (dx == 0 && dy == 0) return;
        c.fixes++;
        c.lp.x += dx; c.lp.y += dy;
        wm.updateViewLayout(c.view, c.lp);
    }

    /** Paint the cover with the bar that is behind it. Only the button's own pixels are kept, and only in memory. */
    private void match(final Feed f, AccessibilityWindowInfo w, long now) {
        final Cover c = covers.get(f);
        if (c != null && c.shooting && now > c.nextShot + 5000) c.shooting = false; // the answer never came
        if (c == null || c.shooting || now < c.nextShot || !WindowShot.supported()) return;
        final Rect win = new Rect(), tab = new Rect(c.want);
        w.getBoundsInScreen(win);
        c.shooting = true;
        c.nextShot = now + 2500;
        try {
            WindowShot.take(this, w.getId(), worker, new WindowShot.Done() {
                @Override public void got(Bitmap shot, Runnable release) {
                    int[] px = null;
                    try { if (shot != null) px = read(shot, win, tab); }
                    catch (RuntimeException ex) { Log.w(TAG, "match failed", ex); }
                    finally { if (release != null) release.run(); }
                    final int[] filled = px == null ? null : Patch.fill(px, tab.width(), tab.height());
                    handler.post(new Runnable() { @Override public void run() { paint(f, c, tab, filled); } });
                }
            });
        } catch (Exception ex) {
            c.shooting = false;
            c.nextShot = now + 60000; // not available here: keep the plain color
            Log.w(TAG, "no window picture", ex);
        }
    }

    private static int[] read(Bitmap shot, Rect win, Rect tab) {
        int x = tab.left - win.left, y = tab.top - win.top, width = tab.width(), height = tab.height();
        // If the picture isn't the same size as the window, positions wouldn't line up.
        if (shot.getWidth() != win.width() || shot.getHeight() != win.height()) return null;
        if (x < 0 || y < 0 || x + width > shot.getWidth() || y + height > shot.getHeight()) return null;
        Bitmap soft = shot.copy(Bitmap.Config.ARGB_8888, false);
        int[] px = new int[width * height];
        soft.getPixels(px, 0, width, x, y, width, height);
        soft.recycle();
        return px;
    }

    private void paint(Feed f, Cover c, Rect tab, int[] px) {
        c.shooting = false;
        if (px == null || covers.get(f) != c || !c.want.equals(tab)) return;
        if (java.util.Arrays.equals(px, c.pixels)) return; // nothing moved: look again in 2.5 seconds
        c.pixels = px;
        c.nextShot = SystemClock.elapsedRealtime() + 600; // content is moving behind the bar: keep up
        c.view.setBackground(new BitmapDrawable(getResources(), Bitmap.createBitmap(px, tab.width(), tab.height(), Bitmap.Config.ARGB_8888)));
    }

    private void uncover(Feed f) {
        Cover c = covers.remove(f);
        if (c == null) return;
        try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(c.view); }
        catch (RuntimeException ex) { Log.w(TAG, "uncover failed", ex); }
    }

    private int barColor(Feed f) {
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (!night) return 0xFFFFFFFF;
        return f == Feed.REELS ? 0xFF0C1014 : 0xFF0F0F0F;
    }

    @Override public void onConfigurationChanged(Configuration c) { // rotation or dark mode: redraw
        super.onConfigurationChanged(c);
        for (Feed f : Feed.values()) uncover(f);
        if (bubble != null) bubble.hide();
        schedule(100);
    }

    // ---- reading the screen ----

    private static final class NodeUi implements Screens.Ui {
        private final AccessibilityNodeInfo root;
        private final String prefix;
        private final Rect win = new Rect();

        NodeUi(AccessibilityNodeInfo root, String pkg) { this.root = root; prefix = pkg + ":id/"; root.getBoundsInScreen(win); }

        AccessibilityNodeInfo first(String id) {
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(prefix + id)) if (n.isVisibleToUser()) return n;
            return null;
        }
        Rect boundsOf(String id) { return rect(first(id)); }
        @Override public boolean shown(String id) { return first(id) != null; }
        @Override public boolean selected(String id) { return anySelected(first(id), 0); }
        @Override public boolean fills(String id) {
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(prefix + id)) {
                if (!n.isVisibleToUser()) continue;
                Rect r = new Rect();
                n.getBoundsInScreen(r);
                if (r.intersect(win) && (long) r.width() * r.height() * 100 >= (long) win.width() * win.height() * 55) return true;
            }
            return false;
        }

        // YouTube's tabs have labels but no IDs. Something called "Shorts" is the tab only if it
        // sits at the bottom, is narrow, and is level with "Home".
        @Override public boolean youtubeTabSelected(String label) {
            AccessibilityNodeInfo n = youtubeTab(label);
            return n != null && (anySelected(n, 0) || (n.getParent() != null && n.getParent().isSelected()));
        }
        Rect youtubeTabBounds(String label) { return rect(youtubeTab(label)); }
        AccessibilityNodeInfo youtubeTab(String label) {
            for (AccessibilityNodeInfo n : labelled(label)) {
                Rect r = rect(n);
                for (AccessibilityNodeInfo m : labelled("Home".equals(label) ? "Shorts" : "Home")) {
                    Rect o = rect(m);
                    if (Math.abs(r.centerY() - o.centerY()) < win.height() / 50 && !Rect.intersects(r, o)) return n;
                }
            }
            return null;
        }
        private List<AccessibilityNodeInfo> labelled(String label) {
            List<AccessibilityNodeInfo> out = new java.util.ArrayList<>();
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(label)) {
                if (!n.isVisibleToUser() || !(str(n.getContentDescription()).startsWith(label) || label.equals(str(n.getText())))) continue;
                // Step up from a bare caption to the whole button, so the cover hides the icon too.
                AccessibilityNodeInfo p = n;
                for (int i = 0; i < 4 && p != null && rect(p).width() * 5 < win.width() * 2; i++, p = p.getParent()) {
                    if (p.isClickable()) { n = p; break; }
                }
                Rect r = rect(n);
                if (r.centerY() > win.top + win.height() * 4 / 5 && r.width() * 5 < win.width() * 2) out.add(n);
            }
            return out;
        }
    }

    private static Rect rect(AccessibilityNodeInfo n) {
        if (n == null) return null;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        return r;
    }

    private static boolean anySelected(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 4) return false;
        if (n.isSelected()) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (anySelected(n.getChild(i), depth + 1)) return true;
        return false;
    }

    private static String str(CharSequence s) { return s == null ? "" : s.toString(); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override public void onInterrupt() {}
    @Override public boolean onUnbind(Intent i) { stop(); return super.onUnbind(i); }
    @Override public void onDestroy() { stop(); super.onDestroy(); }
    private void stop() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        for (Feed f : Feed.values()) uncover(f);
        if (bubble != null) bubble.hide();
        App.flush();
    }
}
