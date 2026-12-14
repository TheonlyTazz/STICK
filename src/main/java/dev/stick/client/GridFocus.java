package dev.stick.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Orders directional destinations; the screen owns eligibility and scroll reveal. */
final class GridFocus {
    private GridFocus() {}
    record Bounds(int x, int y, int width, int height) {
        private boolean usable() { return width > 0 && height > 0; }
        private long center(boolean horizontal) {
            return horizontal ? 2L * x + width : 2L * y + height;
        }
    }
    enum Direction { LEFT, RIGHT, UP, DOWN }
    private record Candidate(int index, boolean diagonal, long advance, long sideways) {}

    static int[] order(List<Bounds> boxes, int from, Direction direction) {
        var current = boxes.get(from);
        if (!current.usable()) return new int[0];
        boolean horizontal = direction == Direction.LEFT || direction == Direction.RIGHT;
        int sign = direction == Direction.LEFT || direction == Direction.UP ? -1 : 1;
        long start = current.center(horizontal);
        long cross = current.center(!horizontal);
        var candidates = new ArrayList<Candidate>(boxes.size());
        for (int i = 0; i < boxes.size(); i++) {
            var next = boxes.get(i);
            long advance = sign * (next.center(horizontal) - start);
            if (!next.usable() || advance <= 0) continue;
            boolean aligned = horizontal ? overlaps(current.y, current.height, next.y, next.height)
                    : overlaps(current.x, current.width, next.x, next.width);
            // Left/right never wrap into another row; up/down may find a row with no aligned choice.
            if (horizontal && !aligned) continue;
            candidates.add(new Candidate(i, !aligned, advance, Math.abs(next.center(!horizontal) - cross)));
        }
        candidates.sort(Comparator.comparing(Candidate::diagonal)
                .thenComparingLong(Candidate::advance).thenComparingLong(Candidate::sideways));
        return candidates.stream().mapToInt(Candidate::index).toArray();
    }

    private static boolean overlaps(int a, int sizeA, int b, int sizeB) {
        return a < (long)b + sizeB && b < (long)a + sizeA;
    }
}
