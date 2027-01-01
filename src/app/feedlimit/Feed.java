package app.feedlimit;

enum Feed {
    REELS("Instagram Reels", "reels"), SHORTS("YouTube Shorts", "shorts"), TIKTOK("TikTok", "tiktok");
    final String label, key;
    Feed(String label, String key) { this.label = label; this.key = key; }
}
