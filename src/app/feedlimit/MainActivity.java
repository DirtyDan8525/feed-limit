package app.feedlimit;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.EnumMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int STEP = 5, TOP = 180; // slider: 0..180 in fives, then "No limit"

    private final Handler handler = new Handler();
    private final Runnable tick = new Runnable() { @Override public void run() { refresh(); handler.postDelayed(this, 1000); } };
    private final Map<Feed, Row> rows = new EnumMap<>(Feed.class);
    private Budget budget;
    private View setup;
    private TextView status, strictNote;
    private Switch strict, floating;
    private Button update;
    private TextView updateNote;
    private boolean refreshing;

    private static final class Row { TextView left, limit, note; RingView ring; SeekBar seek; boolean dragging; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        budget = App.budget(this);
        LinearLayout page = column();
        page.setPadding(dp(20), dp(28), dp(20), dp(32));
        LinearLayout head = line();
        head.addView(text("Feed Limit", 28, R.color.ink, true), new LinearLayout.LayoutParams(0, -2, 1));
        status = text("", 14, R.color.dim, true);
        status.setPadding(dp(14), dp(6), dp(14), dp(6));
        head.addView(status);
        page.addView(head);
        page.addView(text("Time resets at midnight", 15, R.color.dim, false));

        LinearLayout s = card(page);
        setup = s;
        s.addView(text("Turn it on", 19, R.color.ink, true));
        s.addView(text("1. Tap Open accessibility, then Installed apps, then Feed Limit, and switch it on.\n\n"
                + "2. If the switch is greyed out or says restricted, come back, tap Open app info, then the three dots, "
                + "then Allow restricted settings. Then do step 1 again.", 15, R.color.dim, false));
        s.addView(gap());
        s.addView(button("Open accessibility", new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        s.addView(gap());
        s.addView(button("Open app info", new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));

        for (Feed f : Feed.values()) feedCard(page, f);

        LinearLayout c = card(page);
        strict = toggle("Raising a limit waits until tomorrow", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                if (refreshing) return;
                budget.setStrict(on, App.today()); App.flush(); refresh();
            }
        });
        c.addView(strict);
        strictNote = text("", 14, R.color.dim, false);
        c.addView(strictNote);

        LinearLayout bc = card(page);
        floating = toggle("Floating time left", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton v, boolean on) {
                if (refreshing) return;
                budget.setBubble(on); App.flush(); refresh();
            }
        });
        bc.addView(floating);
        bc.addView(text("A bubble you can drag around while you scroll. Drop it on the X to hide it for that app until tomorrow. "
                + "To bring it back sooner, turn this off and on.", 14, R.color.dim, false));

        LinearLayout uc = card(page);
        LinearLayout u = line();
        u.addView(text("Version " + Updater.installed(this), 16, R.color.ink, false), new LinearLayout.LayoutParams(0, -2, 1));
        update = button("Check for updates", new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Updater.found != null) Updater.install(MainActivity.this); else Updater.check(MainActivity.this, false);
            }
        });
        u.addView(update);
        uc.addView(u);
        updateNote = text("", 14, R.color.dim, false);
        uc.addView(updateNote);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
    }

    private void feedCard(LinearLayout page, final Feed f) {
        int color = getColor(f == Feed.REELS ? R.color.reels : f == Feed.SHORTS ? R.color.shorts : R.color.tiktok);
        LinearLayout c = card(page);
        final Row r = new Row();

        LinearLayout top = line();
        r.ring = new RingView(this, color, getColor(R.color.track), getColor(R.color.ink));
        top.addView(r.ring, new LinearLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout words = column();
        words.setPadding(dp(16), 0, 0, 0);
        words.addView(text(f.label, 18, R.color.ink, true));
        r.left = text("", 15, R.color.dim, false);
        words.addView(r.left);
        top.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(top);

        LinearLayout pick = line();
        pick.setPadding(0, dp(14), 0, 0);
        pick.addView(stepper("\u2212", f, -1), new LinearLayout.LayoutParams(dp(48), dp(48)));
        r.limit = text("", 17, R.color.ink, true);
        r.limit.setGravity(Gravity.CENTER);
        pick.addView(r.limit, new LinearLayout.LayoutParams(0, -2, 1));
        pick.addView(stepper("+", f, 1), new LinearLayout.LayoutParams(dp(48), dp(48)));
        c.addView(pick);

        r.seek = new SeekBar(this);
        r.seek.setMax(TOP / STEP + 1);
        r.seek.setContentDescription(f.label + " daily minutes");
        r.seek.setPadding(dp(14), dp(14), dp(14), dp(14));
        r.seek.setProgressTintList(ColorStateList.valueOf(color));
        r.seek.setThumbTintList(ColorStateList.valueOf(color));
        r.seek.setProgressBackgroundTintList(ColorStateList.valueOf(getColor(R.color.dim)));
        r.seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                if (r.dragging) r.limit.setText(name(minutes(p)));
                else set(f, minutes(p)); // keyboard or screen reader
            }
            @Override public void onStartTrackingTouch(SeekBar s) { r.dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar s) { r.dragging = false; set(f, minutes(s.getProgress())); }
        });
        c.addView(r.seek);
        r.note = text("", 14, R.color.dim, false);
        c.addView(r.note);
        rows.put(f, r);
    }

    private static int minutes(int progress) { return progress * STEP > TOP ? Budget.NO_LIMIT : progress * STEP; }
    private static String name(int min) { return min >= Budget.NO_LIMIT ? "No limit" : min == 0 ? "Always blocked" : min + " min a day"; }
    private int chosen(Feed f) { int p = budget.pending(f); return p >= 0 ? p : budget.limit(f); }
    private void set(Feed f, int min) { budget.setLimit(f, min, App.today()); App.flush(); refresh(); }

    private View stepper(String sign, final Feed f, final int by) {
        TextView b = new TextView(this);
        b.setText(sign);
        b.setTextSize(24);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(getColor(R.color.ink));
        b.setBackground(pressable(R.color.track, 24));
        b.setContentDescription(f.label + (by > 0 ? " one minute more" : " one minute less"));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                int now = chosen(f);
                int next = now >= Budget.NO_LIMIT ? (by < 0 ? TOP : now) : now + by > TOP ? Budget.NO_LIMIT : Math.max(0, now + by);
                set(f, next);
            }
        });
        return b;
    }

    private void refresh() {
        budget.roll(App.today());
        refreshing = true;
        boolean on = FeedService.running, waits = budget.raisesWait(App.today());
        setup.setVisibility(on ? View.GONE : View.VISIBLE);
        status.setText(on ? "On" : "Off");
        status.setBackground(shape(R.color.track, 16));
        status.setTextColor(getColor(on ? R.color.accent : R.color.warn));
        for (Feed f : Feed.values()) {
            Row r = rows.get(f);
            int limit = budget.limit(f), pending = budget.pending(f);
            long used = budget.usedMs(f), left = budget.leftMs(f);
            r.left.setText(limit >= Budget.NO_LIMIT ? clock(used) + " used today"
                    : limit == 0 ? "Blocked all day" : left == 0 ? "Done for today" : clock(left) + " left today");
            if (limit >= Budget.NO_LIMIT) r.ring.show(1, "\u221E");
            else r.ring.show(limit == 0 ? 0 : left / (limit * 60000f), String.valueOf((left + 59999) / 60000));
            if (!r.dragging) {
                int c = chosen(f);
                r.limit.setText(name(c));
                r.seek.setProgress(c >= Budget.NO_LIMIT ? TOP / STEP + 1 : Math.min(TOP / STEP, c / STEP));
            }
            r.note.setVisibility(pending >= 0 ? View.VISIBLE : View.GONE);
            r.note.setText("Starts tomorrow. Today's limit is still " + (limit == 0 ? "0 min." : limit + " min."));
        }
        strict.setChecked(budget.strict() && !budget.strictEndsTomorrow());
        strictNote.setText(budget.strictEndsTomorrow() ? "Turns off tomorrow."
                : !budget.strict() ? "Any change to a limit applies right away."
                : waits ? "Lowering a limit applies right away."
                : "Not in force today, so you can try out limits. It starts tomorrow.");
        floating.setChecked(budget.bubbleOn());
        refreshing = false;
    }

    private static String clock(long ms) { long s = (ms + 999) / 1000; return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60); }

    @Override protected void onResume() { super.onResume(); handler.post(tick);
        Updater.changed = new Runnable() { @Override public void run() { showUpdate(); } };
        showUpdate();
        Updater.check(this, true);
    }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(tick); Updater.changed = null; }

    // ---- small view helpers ----
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private View gap() { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(10))); return v; }
    private LinearLayout line() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(getColor(color));
        g.setCornerRadius(dp(radius));
        return g;
    }
    private RippleDrawable pressable(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x33888888), shape(color, radius), null);
    }
    private LinearLayout card(LinearLayout page) {
        LinearLayout l = column();
        l.setBackground(shape(R.color.card, 24));
        l.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        page.addView(l, lp);
        return l;
    }
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(getColor(color));
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }
    private Switch toggle(String label, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(16);
        s.setTextColor(getColor(R.color.ink));
        s.setMinHeight(dp(48));
        s.setOnCheckedChangeListener(l);
        return s;
    }

    private void showUpdate() {
        update.setText(Updater.found != null ? "Update to " + Updater.found.version : "Check for updates");
        update.setEnabled(!Updater.busy);
        update.setAlpha(Updater.busy ? 0.5f : 1);
        update.setTextColor(getColor(Updater.found != null ? R.color.onaccent : R.color.ink));
        update.setBackground(pressable(Updater.found != null ? R.color.accent : R.color.track, 24));
        update.setPadding(dp(18), 0, dp(18), 0);
        updateNote.setText(Updater.message);
        updateNote.setVisibility(Updater.message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private Button button(String s, final Intent go) {
        return button(s, new View.OnClickListener() { @Override public void onClick(View v) {
            try { startActivity(go); }
            catch (android.content.ActivityNotFoundException e) { Toast.makeText(MainActivity.this, "No app can open this", Toast.LENGTH_LONG).show(); }
        } });
    }
    private Button button(String s, View.OnClickListener tap) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(15);
        b.setTextColor(getColor(R.color.ink));
        b.setBackground(pressable(R.color.track, 24));
        b.setStateListAnimator(null);
        b.setPadding(dp(18), 0, dp(18), 0);
        b.setOnClickListener(tap);
        return b;
    }
}
