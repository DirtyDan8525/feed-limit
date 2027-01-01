package app.feedlimit;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

/** One Budget shared by the screen and the service. Values live in memory and are saved by flush(). */
final class App {
    private static Budget budget;
    private static SharedPreferences prefs;
    private static final Map<String, Long> dirty = new HashMap<>();

    static synchronized Budget budget(Context c) {
        if (budget == null) {
            prefs = c.getApplicationContext().getSharedPreferences("budget", Context.MODE_PRIVATE);
            budget = new Budget(new Budget.Store() {
                @Override public long get(String k, long d) {
                    synchronized (dirty) { Long v = dirty.get(k); return v != null ? v : prefs.getLong(k, d); }
                }
                @Override public void put(String k, long v) { synchronized (dirty) { dirty.put(k, v); } }
            });
        }
        budget.roll(today());
        return budget;
    }

    static void flush() {
        if (prefs == null) return;
        synchronized (dirty) {
            if (dirty.isEmpty()) return;
            SharedPreferences.Editor e = prefs.edit();
            for (Map.Entry<String, Long> x : dirty.entrySet()) e.putLong(x.getKey(), x.getValue());
            e.apply();      // visible to getLong straight away, written to disk in the background
            dirty.clear();
        }
    }

    /** Local calendar day as yyyymmdd. */
    static long today() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.YEAR) * 10000L + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }
}
