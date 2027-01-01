package app.feedlimit;

import java.util.Arrays;

/** Rebuilds the bar behind a button from the pixels at the button's left and right edges. */
final class Patch {
    /**
     * px holds the button's pixels, row by row. Each row is refilled by blending its two edges,
     * which sit beside the icon. Working row by row keeps divider lines, gradients and blur.
     */
    static int[] fill(int[] px, int w, int h) {
        int strip = Math.max(1, Math.min(w / 2, w / 16));
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            int a = middle(px, y * w, strip), b = middle(px, y * w + w - strip, strip);
            for (int x = 0; x < w; x++) {
                int t = w < 2 ? 0 : x * 256 / (w - 1);
                out[y * w + x] = 0xFF000000 | mix(a, b, t, 16) | mix(a, b, t, 8) | mix(a, b, t, 0);
            }
        }
        return out;
    }

    private static int mix(int a, int b, int t, int shift) {
        return (((a >> shift & 255) * (256 - t) + (b >> shift & 255) * t) >> 8) << shift;
    }

    /** The median of each channel, so a stray bright pixel does not streak across the patch. */
    private static int middle(int[] px, int from, int n) {
        int c = 0;
        int[] v = new int[n];
        for (int shift = 0; shift <= 16; shift += 8) {
            for (int i = 0; i < n; i++) v[i] = px[from + i] >> shift & 255;
            Arrays.sort(v);
            c |= v[n / 2] << shift;
        }
        return c;
    }
}
