package app.feedlimit;

/** Minutes allowed and used per feed. No Android classes, so it can be tested on a PC. */
final class Budget {
    interface Store {
        long get(String key, long fallback);
        void put(String key, long value);
    }

    static final int NO_LIMIT = 1441; // one more than a day has, so it sorts above every real limit
    static final int DEFAULT_MINUTES = 15;

    private final Store store;
    Budget(Store store) { this.store = store; }

    /** Call before reading anything. Days are local calendar days. */
    synchronized void roll(long today) {
        if (store.get("firstDay", -1) < 0) store.put("firstDay", today);
        if (store.get("day", -1) == today) return;
        store.put("day", today);
        for (Feed f : Feed.values()) {
            store.put("used." + f.key, 0);
            long next = store.get("next." + f.key, -1);
            if (next >= 0) { store.put("limit." + f.key, next); store.put("next." + f.key, -1); }
        }
        if (store.get("strictNext", -1) >= 0) { store.put("strict", store.get("strictNext", 1)); store.put("strictNext", -1); }
    }

    synchronized int limit(Feed f) { return (int) store.get("limit." + f.key, DEFAULT_MINUTES); }
    /** The higher limit waiting for tomorrow, or -1. */
    synchronized int pending(Feed f) { return (int) store.get("next." + f.key, -1); }
    synchronized long usedMs(Feed f) { return store.get("used." + f.key, 0); }
    synchronized void addUsed(Feed f, long ms) { if (ms > 0) store.put("used." + f.key, usedMs(f) + ms); }
    synchronized long leftMs(Feed f) {
        if (limit(f) >= NO_LIMIT) return Long.MAX_VALUE;
        return Math.max(0, limit(f) * 60000L - usedMs(f));
    }
    boolean spent(Feed f) { return leftMs(f) == 0; }

    /** True when raises wait until tomorrow. Setup day is exempt so limits can be tried out. */
    synchronized boolean raisesWait(long today) { return strict() && today != store.get("firstDay", today); }
    synchronized boolean strict() { return store.get("strict", 1) == 1; }
    synchronized boolean strictEndsTomorrow() { return store.get("strictNext", -1) == 0; }

    synchronized void setLimit(Feed f, int minutes, long today) {
        roll(today);
        minutes = Math.max(0, Math.min(NO_LIMIT, minutes));
        if (minutes > limit(f) && raisesWait(today)) { store.put("next." + f.key, minutes); return; }
        store.put("limit." + f.key, minutes);
        store.put("next." + f.key, -1);
    }

    synchronized void setStrict(boolean on, long today) {
        roll(today);
        if (!on && raisesWait(today)) { store.put("strictNext", 0); return; }
        store.put("strictNext", -1);
        store.put("strict", on ? 1 : 0);
    }

    // ---- the floating bubble ----

    synchronized boolean bubbleOn() { return store.get("bubble", 1) == 1; }
    /** Turning it on also brings back bubbles that were dropped on the X today. */
    synchronized void setBubble(boolean on) {
        store.put("bubble", on ? 1 : 0);
        for (Feed f : Feed.values()) store.put("bubbleGone." + f.key, 0);
    }
    synchronized void hideBubble(Feed f, long today) { store.put("bubbleGone." + f.key, today); }
    /** Shown only while there is a limit and some time left. */
    synchronized boolean showsBubble(Feed f, long today) {
        return bubbleOn() && limit(f) < NO_LIMIT && leftMs(f) > 0 && store.get("bubbleGone." + f.key, 0) != today;
    }
    synchronized boolean bubbleRight() { return store.get("bubbleRight", 1) == 1; }
    synchronized long bubbleY() { return store.get("bubbleY", 180); } // thousandths of the screen height
    synchronized void moveBubble(boolean right, long y) { store.put("bubbleRight", right ? 1 : 0); store.put("bubbleY", y); }

    /** 9:05, or 75m from an hour up. Rounds up, so 0:00 means finished. */
    static String shortClock(long ms) {
        long s = (ms + 999) / 1000;
        return s >= 3600 ? (s + 59) / 60 + "m" : s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }
}
