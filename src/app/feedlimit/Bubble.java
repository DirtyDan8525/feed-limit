package app.feedlimit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** The floating countdown. Drag it anywhere; it settles on the nearest side. Drop it on the X to remove it. */
final class Bubble {
    private static final int BACK = 0xFF18211C, TRACK = 0xFF3A463F, INK = 0xFFFFFFFF, REMOVE = 0xFFC8402C;
    private static final int SIZE = 66, TARGET = 64, MARGIN = 6; // dp

    private final Context context;
    private final Budget budget;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float density;
    private Feed feed;
    private Face face;
    private Target target;
    private WindowManager.LayoutParams lp;
    private boolean dragging;

    Bubble(Context c, Budget b) {
        context = c; budget = b;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        density = c.getResources().getDisplayMetrics().density;
    }

    boolean held() { return dragging; }

    void show(Feed f, long leftMs, long limitMs) {
        if (face == null) {
            Point s = screen();
            lp = params(dp(SIZE), 0);
            lp.x = budget.bubbleRight() ? s.x - dp(SIZE + MARGIN) : dp(MARGIN);
            lp.y = clampY((int) (budget.bubbleY() * s.y / 1000), s);
            Face made = new Face(context);
            try { wm.addView(made, lp); } catch (RuntimeException e) { Log.w("FeedLimit", "bubble failed", e); return; }
            face = made;
        }
        feed = f;
        face.show(f, leftMs, limitMs);
    }

    void hide() {
        endDrag();
        if (face == null) return;
        face.animate().cancel();
        remove(face);
        face = null;
    }

    private void endDrag() {
        dragging = false;
        if (target != null) { remove(target); target = null; }
    }

    private void remove(View v) { try { wm.removeView(v); } catch (RuntimeException e) { Log.w("FeedLimit", "remove failed", e); } }
    private int dp(float v) { return Math.round(v * density); }
    private Point screen() { Point p = new Point(); wm.getDefaultDisplay().getRealSize(p); return p; }
    private int clampY(int y, Point s) { return Math.max(dp(36), Math.min(s.y - dp(SIZE + 56), y)); }

    private WindowManager.LayoutParams params(int size, int extraFlags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | extraFlags, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.setTitle("Feed Limit bubble");
        return p;
    }

    private void move(int x, int y) {
        if (face == null) return;
        lp.x = x; lp.y = y;
        try { wm.updateViewLayout(face, lp); } catch (RuntimeException e) { Log.w("FeedLimit", "move failed", e); }
    }

    private void beginDrag() {
        dragging = true;
        Point s = screen();
        Target made = new Target(context);
        WindowManager.LayoutParams p = params(dp(TARGET), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        p.x = (s.x - dp(TARGET)) / 2;
        p.y = s.y - dp(TARGET + 72);
        try { wm.addView(made, p); target = made; } catch (RuntimeException e) { Log.w("FeedLimit", "target failed", e); }
    }

    private boolean overTarget() {
        if (target == null || face == null || !target.isAttachedToWindow()) return false;
        int[] a = new int[2], b = new int[2];
        target.getLocationOnScreen(a);
        face.getLocationOnScreen(b);
        float dx = a[0] + target.getWidth() / 2f - b[0] - face.getWidth() / 2f, dy = a[1] + target.getHeight() / 2f - b[1] - face.getHeight() / 2f;
        return Math.hypot(dx, dy) < dp(64);
    }

    private void drop() {
        if (overTarget()) {
            budget.hideBubble(feed, App.today());
            App.flush();
            hide();
            return;
        }
        endDrag();
        final Point s = screen();
        final boolean right = lp.x + dp(SIZE) / 2 > s.x / 2;
        final int fromX = lp.x, fromY = lp.y, toX = right ? s.x - dp(SIZE + MARGIN) : dp(MARGIN), toY = clampY(lp.y, s);
        budget.moveBubble(right, toY * 1000L / Math.max(1, s.y));
        App.flush();
        final Face moving = face;
        final long start = System.nanoTime();
        handler.post(new Runnable() { @Override public void run() { // slide to the side
            if (face != moving || face == null || dragging) return;
            float t = Math.min(1, (System.nanoTime() - start) / 180e6f), e = 1 - (1 - t) * (1 - t);
            move(Math.round(fromX + (toX - fromX) * e), Math.round(fromY + (toY - fromY) * e));
            if (t < 1) handler.postDelayed(this, 12);
        } });
    }

    private final class Face extends View {
        private final RingPainter ring;
        private float downX, downY;
        private int startX, startY;
        private String text = "";
        private float left;
        private int color;

        Face(Context c) { super(c); ring = new RingPainter(density * 5, TRACK, INK); }

        void show(Feed f, long leftMs, long limitMs) {
            String t = Budget.shortClock(leftMs);
            int col = f == Feed.REELS ? 0xFFFF7DB8 : f == Feed.SHORTS ? 0xFFFF8A75 : 0xFF5CD6DC;
            if (t.equals(text) && col == color) return;
            text = t; color = col; left = limitMs <= 0 ? 0 : Math.min(1, leftMs / (float) limitMs);
            setContentDescription(f.label + ", " + t + " left");
            invalidate();
        }

        @Override protected void onDraw(Canvas c) { ring.draw(c, getWidth(), getHeight(), BACK, color, left, text); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX(); downY = e.getRawY(); startX = lp.x; startY = lp.y;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (!dragging && Math.hypot(dx, dy) > dp(8)) beginDrag();
                    if (dragging) {
                        move(startX + Math.round(dx), startY + Math.round(dy));
                        if (target != null) target.hot(overTarget());
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: if (dragging) drop(); return true;
                case MotionEvent.ACTION_CANCEL: endDrag(); return true;
                default: return true;
            }
        }
    }

    private final class Target extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), cross = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean hot;
        Target(Context c) {
            super(c);
            cross.setColor(INK); cross.setStrokeWidth(dp(3)); cross.setStrokeCap(Paint.Cap.ROUND);
        }
        void hot(boolean on) { if (on != hot) { hot = on; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            float m = getWidth() / 2f, a = dp(hot ? 11 : 9);
            fill.setColor(hot ? REMOVE : BACK);
            c.drawCircle(m, m, hot ? m : m * 0.84f, fill);
            c.drawLine(m - a, m - a, m + a, m + a, cross);
            c.drawLine(m + a, m - a, m - a, m + a, cross);
        }
    }
}
