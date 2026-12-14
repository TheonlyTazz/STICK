package com.breakinblocks.icon;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/** Transactional draft kept separate from ICON's shared live alias state. */
final class StickAliasDraft<T> {
    final TreeMap<String, T> entries;
    private final Map<String, T> base;
    private final Predicate<String> validName;
    private final int limit;
    String name = "";
    String editing;
    T target;

    StickAliasDraft(Map<String, T> saved, Predicate<String> validName, int limit) {
        this.base = Map.copyOf(saved);
        this.entries = new TreeMap<>(base);
        this.validName = validName;
        this.limit = limit;
    }
    boolean dirty() { return !entries.equals(base); }
    boolean pending() { return editing != null || !name.isBlank() || target != null; }
    String key() {
        String value = name.strip();
        if (value.startsWith(":@") && value.endsWith(":") && value.length() > 3)
            return value.substring(2, value.length() - 1);
        return value.startsWith("@") ? value.substring(1) : value;
    }
    String error(Predicate<T> usable) {
        if (!pending()) return "";
        String candidate = key();
        if (!validName.test(candidate)) return "Use 1–24 lowercase letters, digits, dot, dash or underscore.";
        if (!candidate.equals(editing) && entries.containsKey(candidate)) return "That alias already exists.";
        if (target == null) return "Pick an item or block.";
        if (!usable.test(target)) return "This target has no available ICON glyph.";
        if (editing == null && entries.size() >= limit) return "Alias table is full.";
        return "";
    }
    void edit(String key) {
        if (entries.containsKey(key)) {
            editing = key;
            name = "@" + key;
            target = entries.get(key);
        }
    }
    boolean stage(Predicate<T> usable) {
        if (!pending() || !error(usable).isEmpty()) return false;
        String candidate = key();
        if (editing != null) entries.remove(editing);
        entries.put(candidate, target);
        clear();
        return true;
    }
    void remove(String key) {
        entries.remove(key);
        if (key.equals(editing)) clear();
    }
    void clear() { name = ""; editing = null; target = null; }
    static String normalize(String value) { return value.strip().toLowerCase(Locale.ROOT); }
    static <T> List<T> page(List<T> ordered, int index, int size) {
        if (ordered.isEmpty()) return List.of();
        int start = Math.min(Math.max(0, index), (ordered.size() - 1) / size) * size;
        return new ArrayList<>(ordered.subList(start, Math.min(start + size, ordered.size())));
    }
}
