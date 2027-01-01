package app.feedlimit;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Draws the ring used in the app and in the bubble. */
final class RingPainter {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG),
            label = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    RingPainter(float stroke, int trackColor, int ink) {
        for (Paint p : new Paint[]{track, arc}) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(stroke); p.setStrokeCap(Paint.Cap.ROUND); }
        track.setColor(trackColor);
        label.setColor(ink); label.setTextAlign(Paint.Align.CENTER); label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    /** back is the color inside the ring, or 0 for none. left runs from 0 to 1. */
    void draw(Canvas c, int w, int h, int back, int color, float left, String text) {
        float half = arc.getStrokeWidth() / 2 + 1;
        if (back != 0) { fill.setColor(back); c.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, fill); half *= 1.6f; }
        box.set(half, half, w - half, h - half);
        c.drawOval(box, track);
        arc.setColor(color);
        if (left > 0) c.drawArc(box, -90, 360 * left, false, arc);
        label.setTextSize(h * (text.length() > 4 ? 0.235f : text.length() > 2 ? 0.27f : 0.34f));
        c.drawText(text, w / 2f, h / 2f - (label.ascent() + label.descent()) / 2, label);
    }
}
