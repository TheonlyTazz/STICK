package dev.stick.demo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/** Ordered, client-thread-owned search results. Repeated renders do not repeat registry searches. */
public final class CatalogPager<T> {
    private final List<T> catalog;
    private final Function<T,String> normalizedSearchText;
    private final int pageSize;
    private List<T> matches;
    private String[] terms = {};
    private int page;
    private long revision;

    public record Page<T>(List<T> rows, int first, int last, int total, int number, int pages, long revision) {
        public boolean hasPrevious() { return number > 1; }
        public boolean hasNext() { return number < pages; }
    }

    /** The extractor supplies cached lowercase text; the catalog is already in display order. */
    public CatalogPager(List<T> catalog, Function<T,String> normalizedSearchText, int pageSize) {
        if (pageSize < 1 || pageSize > 40) throw new IllegalArgumentException("Invalid STICK demo page size");
        this.catalog = List.copyOf(catalog);
        this.normalizedSearchText = Objects.requireNonNull(normalizedSearchText);
        this.pageSize = pageSize;
        matches = this.catalog;
    }

    public void search(String input) {
        String clean = input.strip().toLowerCase(Locale.ROOT);
        String[] wanted = clean.isEmpty() ? new String[0] : clean.split("\\s+");
        if (java.util.Arrays.equals(terms,wanted)) return;
        terms = wanted;
        page = 0;
        revision++;
        if (terms.length == 0) {
            matches = catalog;
            return;
        }
        var result = new ArrayList<T>();
        for (T row : catalog) {
            String text = normalizedSearchText.apply(row);
            boolean matching = true;
            for (String word : terms) {
                if (!text.contains(word)) { matching = false; break; }
            }
            if (matching) result.add(row);
        }
        matches = List.copyOf(result);
    }

    public void move(int delta) {
        if (delta != 1 && delta != -1) return;
        int next = page + delta;
        if (next < 0 || next >= pageCount()) return;
        page = next;
        revision++;
    }

    public Page<T> view() {
        int count = matches.size();
        if (count == 0) return new Page<>(List.of(),0,0,0,0,0,revision);
        int start = page * pageSize;
        int end = start + Math.min(pageSize,count-start);
        return new Page<>(matches.subList(start,end),start+1,end,count,page+1,pageCount(),revision);
    }

    private int pageCount() { return matches.isEmpty() ? 0 : (matches.size()-1)/pageSize+1; }
}
