package app.feedlimit;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/** A ring that empties as the day's minutes are used, with the number left in the middle. */
final class RingView extends View {
    private final RingPainter ring;
    private final int color;
    private float left = 1;
    private String text = "";

    RingView(Context c, int color, int trackColor, int ink) {
        super(c);
        this.color = color;
        ring = new RingPainter(7 * getResources().getDisplayMetrics().density, trackColor, ink);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the text beside it says the same
    }

    void show(float fractionLeft, String middle) {
        if (fractionLeft == left && middle.equals(text)) return;
        left = fractionLeft; text = middle; invalidate();
    }

    @Override protected void onDraw(Canvas c) { ring.draw(c, getWidth(), getHeight(), 0, color, left, text); }
}
