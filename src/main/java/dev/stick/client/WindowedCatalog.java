package dev.stick.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * Fixed-row virtual list model. A template only receives the window returned by {@link #view};
 * an author supplies navigation, row size, and selection. Own it on one UI thread.
 */
public final class WindowedCatalog<T> {
    private static final int MAX_ROWS = 40;
    private static final int MAX_QUERY = 128;
    private final List<T> entries;
    private final List<String> searchIndex;
    private final int rowBudget;
    private List<T> matches;
    private String[] terms = {};
    private int start;
    private long revision;

    /** start is zero-based; end is exclusive. No coordinates depend on total list size. */
    public record Window<T>(List<T> rows, int start, int end, int total, int rowBudget, long revision) {
        public Window { rows = List.copyOf(rows); }
        public boolean canMoveBack() { return start > 0; }
        public boolean canMoveForward() { return end < total; }
        public int lastStart() { return Math.max(0, total - rowBudget); }
    }

    /** Copies display order and caches a normalized key per row once. */
    public WindowedCatalog(List<T> entries, Function<? super T, String> indexText, int rowBudget) {
        if (rowBudget < 1 || rowBudget > MAX_ROWS) throw new IllegalArgumentException("Expected 1–40 visible rows");
        this.entries = List.copyOf(entries);
        this.searchIndex = this.entries.stream().map(Objects.requireNonNull(indexText))
            .map(value -> Objects.requireNonNull(value).toLowerCase(Locale.ROOT)).toList();
        this.rowBudget = rowBudget;
        matches = this.entries;
    }

    /** Locale-independent substring search. Every whitespace-delimited term must match. */
    public boolean search(String query) {
        Objects.requireNonNull(query);
        int safeEnd = Math.min(query.length(), MAX_QUERY);
        if (safeEnd < query.length() && Character.isHighSurrogate(query.charAt(safeEnd-1))) safeEnd--;
        String clean = query.substring(0,safeEnd).strip().toLowerCase(Locale.ROOT);
        String[] wanted = clean.isEmpty() ? new String[0] : clean.split("(?U)\\s+");
        if (Arrays.equals(terms,wanted)) return false;
        terms = wanted;
        start = 0;
        revision++;
        if (wanted.length == 0) {
            matches = entries;
            return true;
        }
        var result = new ArrayList<T>();
        rows: for (int i=0; i<entries.size();i++) {
            String key = searchIndex.get(i);
            for (String word : wanted) if (!key.contains(word)) continue rows;
            result.add(entries.get(i));
        }
        matches = List.copyOf(result);
        return true;
    }

    public boolean move(int rows) { return seek((long) start + rows); }

    /** Clamp thumb or keyboard navigation. Huge deltas cannot wrap the integer index. */
    public boolean seek(long row) {
        int next = (int) Math.clamp(row, 0, Math.max(0,matches.size()-rowBudget));
        if (start == next) return false;
        start = next;
        revision++;
        return true;
    }

    /** At most rowBudget entries are copied, even for an unfiltered registry. */
    public Window<T> view() {
        int end = start + Math.min(rowBudget,matches.size()-start);
        return new Window<>(matches.subList(start,end),start,end,matches.size(),rowBudget,revision);
    }
}
