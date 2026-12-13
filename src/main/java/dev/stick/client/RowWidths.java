package dev.stick.client;

/** Deterministic horizontal allocation in logical GUI pixels. */
final class RowWidths {
    private RowWidths() {}

    static int[] fit(int available, int gap, int[] preferred, int[] minimum, int[] maximum) {
        int count = preferred.length;
        var widths = new int[count];
        var headroom = new int[count];
        int remaining = Math.max(0, available - Math.max(0, count - 1) * gap);
        int flex = 0, upper = 0;
        for (int i = 0; i < count; i++) {
            int min = minimum[i], max = Math.max(min, maximum[i]);
            if (preferred[i] >= 0) {
                widths[i] = Math.clamp(preferred[i], min, max);
            } else {
                widths[i] = min;
                headroom[i] = max - min;
                if (headroom[i] != 0) flex++;
                upper = Math.max(upper, headroom[i]);
            }
            remaining -= widths[i];
        }
        if (remaining <= 0 || flex == 0) return widths;

        // The common case needs just one even split. Caps trigger a bounded water-fill.
        int level = remaining / flex;
        if (level < upper && fill(headroom, level + 1) <= remaining || level > upper) {
            int lo = level, hi = Math.min(remaining, upper);
            if (hi < lo) lo = hi;
            while (lo < hi) {
                int mid = lo + (hi - lo + 1) / 2;
                if (fill(headroom, mid) <= remaining) lo = mid;
                else hi = mid - 1;
            }
            level = lo;
        }
        remaining -= fill(headroom, level);
        // Keep the existing left-to-right layout with any leftover pixels going to the right.
        for (int i = count - 1; i >= 0; i--) {
            widths[i] += Math.min(level, headroom[i]);
            if (remaining > 0 && headroom[i] > level) {
                widths[i]++;
                remaining--;
            }
        }
        return widths;
    }

    private static int fill(int[] headroom, int level) {
        int total = 0;
        for (int room : headroom) total += Math.min(room, level);
        return total;
    }
}
