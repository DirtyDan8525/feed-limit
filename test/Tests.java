package app.feedlimit;
import app.feedlimit.Screens.Screen;
import java.util.*;

public class Tests {
    static int n, bad;
    static void eq(String what, Object want, Object got) { n++; if (!want.equals(got)) { bad++; System.out.println("FAIL " + what + ": wanted " + want + ", got " + got); } }

    static Budget fresh() {
        final Map<String, Long> m = new HashMap<>();
        return new Budget(new Budget.Store() {
            public long get(String k, long d) { return m.containsKey(k) ? m.get(k) : d; }
            public void put(String k, long v) { m.put(k, v); }
        });
    }
    /** ids: "x" shown, "x#" fills the window, "x*" selected, "yt:Shorts" selected YouTube tab. */
    static Screens.Ui ui(String... ids) {
        final Set<String> s = new HashSet<>(Arrays.asList(ids));
        return new Screens.Ui() {
            public boolean shown(String i) { return s.contains(i) || fills(i) || selected(i); }
            public boolean fills(String i) { return s.contains(i + "#"); }
            public boolean selected(String i) { return s.contains(i + "*"); }
            public boolean youtubeTabSelected(String l) { return s.contains("yt:" + l); }
        };
    }
    static Screen ig(String... ids) { return Screens.classify(Feed.REELS, ui(ids)); }
    static Screen yt(String... ids) { return Screens.classify(Feed.SHORTS, ui(ids)); }

    static String release(String tag, String name, String url, String digest) {
        return "{\"tag_name\":\"" + tag + "\",\"assets\":[{\"name\":\"notes.txt\",\"browser_download_url\":\"https://x/notes.txt\"},{\"name\":\"" + name
                + "\",\"browser_download_url\":\"" + url + "\",\"digest\":" + digest + "}]}";
    }
    static String refused(String json) { try { Release.parse(json); return "accepted"; } catch (Exception e) { return "refused"; } }

    public static void main(String[] a) throws Exception {
        String good = "https://github.com/DirtyDan8525/feed-limit/releases/download/v1.3/FeedLimit.apk";
        Release rel = Release.parse(release("v1.3", "FeedLimit.apk", good, "\"sha256:abc\""));
        eq("version", "1.3", rel.version); eq("url", good, rel.url); eq("checksum", "abc", rel.sha256);
        eq("other site", "refused", refused(release("v1.3", "FeedLimit.apk", "https://evil.example/FeedLimit.apk", "\"sha256:abc\"")));
        eq("no checksum", "refused", refused(release("v1.3", "FeedLimit.apk", good, "null")));
        eq("no apk", "refused", refused(release("v1.3", "source.zip", good, "\"sha256:abc\"")));
        eq("1.3 > 1.2", true, Release.newer("1.3", "1.2")); eq("1.10 > 1.9", true, Release.newer("1.10", "1.9"));
        eq("same", false, Release.newer("1.2", "1.2")); eq("1.2.0 = 1.2", false, Release.newer("1.2.0", "1.2"));
        eq("older", false, Release.newer("1.1", "1.2")); eq("2 > 1.9", true, Release.newer("2", "1.9")); eq("junk tag", false, Release.newer("beta", "1.2"));

        long d1 = 20270101, d2 = 20270102, d3 = 20270103;
        Budget b = fresh(); b.roll(d1);
        eq("default", 15, b.limit(Feed.REELS));
        b.setLimit(Feed.REELS, 1, d1); b.addUsed(Feed.REELS, 59000);
        eq("1s left", 1000L, b.leftMs(Feed.REELS)); eq("not spent", false, b.spent(Feed.REELS));
        b.addUsed(Feed.REELS, 1500); eq("spent", true, b.spent(Feed.REELS));
        eq("feeds are separate", 15 * 60000L, b.leftMs(Feed.SHORTS));
        b.setLimit(Feed.REELS, 5, d1); eq("setup day raise is instant", 5, b.limit(Feed.REELS));
        b.roll(d2); eq("midnight reset", 0L, b.usedMs(Feed.REELS));
        b.setLimit(Feed.REELS, 30, d2); eq("raise waits", 5, b.limit(Feed.REELS)); eq("pending", 30, b.pending(Feed.REELS));
        b.setLimit(Feed.REELS, 3, d2); eq("lower is instant", 3, b.limit(Feed.REELS)); eq("lower cancels raise", -1, b.pending(Feed.REELS));
        b.setLimit(Feed.REELS, 30, d2); b.roll(d3); eq("raise lands", 30, b.limit(Feed.REELS)); eq("pending cleared", -1, b.pending(Feed.REELS));
        b.setStrict(false, d3); eq("strict still on today", true, b.raisesWait(d3)); b.roll(20270104); eq("strict off next day", false, b.raisesWait(20270104));
        b.setLimit(Feed.REELS, 60, 20270104); eq("raise instant when not strict", 60, b.limit(Feed.REELS));
        b.setLimit(Feed.SHORTS, 0, 20270104); eq("zero is blocked", true, b.spent(Feed.SHORTS));
        b.setLimit(Feed.TIKTOK, Budget.NO_LIMIT, 20270104); b.addUsed(Feed.TIKTOK, 99999999L); eq("no limit never spent", false, b.spent(Feed.TIKTOK));

        Budget u = fresh(); u.roll(d1);
        eq("bubble on by default", true, u.showsBubble(Feed.REELS, d1));
        u.hideBubble(Feed.REELS, d1); eq("dropped on X", false, u.showsBubble(Feed.REELS, d1)); eq("other apps keep theirs", true, u.showsBubble(Feed.SHORTS, d1));
        eq("back tomorrow", true, u.showsBubble(Feed.REELS, d2));
        u.setBubble(false); eq("switched off", false, u.showsBubble(Feed.SHORTS, d1)); u.setBubble(true); eq("off and on restores", true, u.showsBubble(Feed.REELS, d1));
        u.setLimit(Feed.SHORTS, 0, d1); eq("none when blocked", false, u.showsBubble(Feed.SHORTS, d1));
        u.setLimit(Feed.SHORTS, Budget.NO_LIMIT, d1); eq("none without a limit", false, u.showsBubble(Feed.SHORTS, d1));
        u.moveBubble(false, 400); eq("side kept", false, u.bubbleRight()); eq("height kept", 400L, u.bubbleY());
        eq("clock", "9:05", Budget.shortClock(545000)); eq("rounds up", "0:01", Budget.shortClock(1)); eq("zero", "0:00", Budget.shortClock(0));
        eq("just under an hour", "59:59", Budget.shortClock(3599000)); eq("an hour", "60m", Budget.shortClock(3600000)); eq("180", "180m", Budget.shortClock(10800000));

        eq("reels tab", Screen.REELS_TAB, ig("clips_viewer_view_pager#", "clips_tab*"));
        eq("reel opened elsewhere", Screen.REEL_VIEWER, ig("clips_viewer_view_pager#"));
        eq("home feed", Screen.MAIN, ig("feed_tab*", "clips_tab"));
        eq("inline reel in feed", Screen.MAIN, ig("feed_tab*", "clips_video_container"));
        eq("tall reel in feed", Screen.MAIN, ig("feed_tab*", "clips_video_container#"));
        eq("reel with no pager", Screen.REEL_VIEWER, ig("clips_video_container#"));
        eq("story", Screen.OTHER, ig("reel_viewer_root", "reply_bar_container"));
        eq("inbox", Screen.DM, ig("direct_tab*", "clips_tab"));
        eq("thread", Screen.DM, ig("message_list"));
        eq("profile opened from reels", Screen.OTHER, ig("clips_tab*", "action_bar_button_back"));
        eq("viewer renamed by an update", Screen.REELS_TAB, ig("clips_tab*"));
        eq("youtube home", Screen.OTHER, yt("yt:Home"));
        eq("shorts tab", Screen.SHORTS_TAB, yt("yt:Shorts", "reel_recycler#"));
        eq("short from a shelf", Screen.SHORTS_PLAYER, yt("reel_recycler#"));
        eq("shorts shelf preview", Screen.OTHER, yt("reel_recycler"));

        Screens.SharedReel r = new Screens.SharedReel();
        eq("chat", false, r.counts(Screen.DM, false));
        eq("friend's reel is free", false, r.counts(Screen.REEL_VIEWER, false));
        r.scrolled(0); eq("settling is free", false, r.counts(Screen.REEL_VIEWER, false));
        r.scrolled(-1); eq("comment scroll is free", false, r.counts(Screen.REEL_VIEWER, false));
        eq("comments sheet", false, r.counts(Screen.OTHER, false)); eq("back from comments", false, r.counts(Screen.REEL_VIEWER, false));
        r.scrolled(1); eq("swipe counts", true, r.counts(Screen.REEL_VIEWER, false));
        r.scrolled(0); eq("swiping back still counts", true, r.counts(Screen.REEL_VIEWER, false));
        r.counts(Screen.DM, false); eq("next shared reel is free", false, r.counts(Screen.REEL_VIEWER, false));
        r.counts(Screen.MAIN, false); eq("reel from home counts", true, r.counts(Screen.REEL_VIEWER, false));
        r.counts(Screen.DM, false); eq("reels tab after chat counts", true, r.counts(Screen.REELS_TAB, false));
        // 32 wide, 2 rows: a divider line on top, a bar below, an icon in the middle, one stray edge pixel
        int w = 32; int[] px = new int[w * 2];
        for (int x = 0; x < w; x++) { px[x] = 0xFF303030; px[w + x] = x > 8 && x < 24 ? 0xFFFFFFFF : 0xFF0C1014; }
        int[] got = Patch.fill(px, w, 2);
        boolean flat = true; for (int x = 0; x < w; x++) flat &= got[x] == 0xFF303030 && got[w + x] == 0xFF0C1014;
        eq("icon removed, divider kept", true, flat);
        int[] grad = new int[w]; for (int x = 0; x < w; x++) grad[x] = 0xFF000000 | x * 4;
        got = Patch.fill(grad, w, 1); boolean close = true;
        for (int x = 0; x < w; x++) close &= Math.abs((got[x] & 255) - x * 4) <= 4;
        eq("gradient followed", true, close);
        eq("one pixel button", 1, Patch.fill(new int[]{5}, 1, 1).length);

        System.out.println(n + " checks, " + bad + " failed");
        System.exit(bad == 0 ? 0 : 1);
    }
}
