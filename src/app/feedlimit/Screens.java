package app.feedlimit;

/**
 * Works out which feed is on screen. Every app-specific name lives here, so when an
 * Instagram or YouTube update breaks detection this is the file to change.
 */
final class Screens {
    enum Screen { OTHER, MAIN, DM, REELS_TAB, REEL_VIEWER, SHORTS_TAB, SHORTS_PLAYER, TIKTOK }

    /** What we can ask about one app window. All answers ignore hidden views. */
    interface Ui {
        boolean shown(String id);
        boolean fills(String id);          // covers over half the window
        boolean selected(String id);
        boolean youtubeTabSelected(String label);
    }

    static final String INSTAGRAM = "com.instagram.android", YOUTUBE = "com.google.android.youtube";
    static final String REELS_TAB_ID = "clips_tab", HOME_TAB_ID = "feed_tab", REELS_PAGER_ID = "clips_viewer_view_pager";
    private static final String[] REEL_VIEWER = {REELS_PAGER_ID, "clips_viewer_root"};
    // Instagram calls Stories "reels" internally; real Reels are "clips".
    private static final String[] STORY = {"reel_viewer_root", "reel_viewer_image_view", "reel_viewer_texture_view"};
    private static final String[] DM = {"direct_inbox", "message_list", "row_thread_composer", "thread_fragment_container"};
    private static final String[] DM_REEL = {"reel_viewer_message_composer", "reply_bar_container"};
    private static final String[] MAIN_TABS = {HOME_TAB_ID, "search_tab", "profile_tab"};
    private static final String[] SHORTS = {"reel_recycler", "reel_watch_fragment_root", "reel_player_page_container", "shorts_player_view_pager"};

    static Feed feedOf(String pkg) {
        if (INSTAGRAM.equals(pkg)) return Feed.REELS;
        if (YOUTUBE.equals(pkg)) return Feed.SHORTS;
        if ("com.zhiliaoapp.musically".equals(pkg) || "com.ss.android.ugc.trill".equals(pkg)) return Feed.TIKTOK;
        return null;
    }

    static Screen classify(Feed app, Ui ui) {
        if (app == Feed.TIKTOK) return Screen.TIKTOK;
        if (app == Feed.SHORTS) {
            if (ui.youtubeTabSelected("Shorts")) return Screen.SHORTS_TAB;
            return anyFills(ui, SHORTS) ? Screen.SHORTS_PLAYER : Screen.OTHER;
        }
        if (anyFills(ui, REEL_VIEWER)) return ui.selected(REELS_TAB_ID) ? Screen.REELS_TAB : Screen.REEL_VIEWER;
        if (anyShown(ui, STORY)) return Screen.OTHER;
        if (anyShown(ui, DM) || ui.selected("direct_tab")) return Screen.DM;
        for (String id : MAIN_TABS) if (ui.selected(id)) return Screen.MAIN;
        // A tall reel inside the normal feed also has this, so it only counts with no main tab showing.
        if (ui.fills("clips_video_container")) return Screen.REEL_VIEWER;
        // Backup in case the viewer's name changes. A profile opened from Reels also keeps the
        // Reels tab selected, so a back button or profile header rules this out.
        if (ui.selected(REELS_TAB_ID) && !ui.shown("action_bar_button_back") && !ui.shown("profile_header_container")
                && !ui.shown("row_profile_header")) return Screen.REELS_TAB;
        return Screen.OTHER;
    }

    static boolean isDmReel(Ui ui) { return anyShown(ui, DM_REEL); }

    private static boolean anyFills(Ui ui, String[] ids) { for (String s : ids) if (ui.fills(s)) return true; return false; }
    private static boolean anyShown(Ui ui, String[] ids) { for (String s : ids) if (ui.shown(s)) return true; return false; }

    /** Lets one reel opened from a chat play for free, until the user swipes to another. */
    static final class SharedReel {
        private boolean fromDm, swiped;
        private int page = -1;

        /** Returns true when this screen counts as the feed. */
        boolean counts(Screen s, boolean dmReel) {
            switch (s) {
                case DM: fromDm = true; swiped = false; page = -1; return false;
                case MAIN: fromDm = false; swiped = false; page = -1; return false;
                case REELS_TAB: fromDm = false; swiped = false; page = -1; return true;
                case REEL_VIEWER: if (dmReel) fromDm = true; return !fromDm || swiped;
                case OTHER: return false; // comments, a profile, loading: keep what we knew
                default: return true;
            }
        }

        /** A scroll of the reel pager. Scrolls with no page number (comments) pass -1. */
        void scrolled(int index) {
            if (index < 0) return;
            if (page < 0) { page = index; if (index > 0) swiped = true; }
            else if (index != page) swiped = true;
        }
    }
}
