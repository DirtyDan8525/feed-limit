package app.feedlimit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** A ring that empties as the day's minutes are used, with the number left in the middle. */
final class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private float left = 1;
    private String text = "";

    RingView(Context c, int color, int trackColor, int ink) {
        super(c);
        float d = getResources().getDisplayMetrics().density;
        for (Paint p : new Paint[]{track, arc}) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(7 * d); p.setStrokeCap(Paint.Cap.ROUND); }
        track.setColor(trackColor); arc.setColor(color);
        label.setColor(ink); label.setTextAlign(Paint.Align.CENTER); label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the text beside it says the same
    }

    void show(float fractionLeft, String middle) {
        if (fractionLeft == left && middle.equals(text)) return;
        left = fractionLeft; text = middle; invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float half = arc.getStrokeWidth() / 2 + 1;
        box.set(half, half, getWidth() - half, getHeight() - half);
        c.drawOval(box, track);
        if (left > 0) c.drawArc(box, -90, 360 * left, false, arc);
        label.setTextSize(getHeight() * (text.length() > 2 ? 0.27f : 0.34f));
        c.drawText(text, getWidth() / 2f, getHeight() / 2f - (label.ascent() + label.descent()) / 2, label);
    }
}
