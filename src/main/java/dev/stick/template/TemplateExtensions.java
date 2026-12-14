package dev.stick.template;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Immutable, opt-in helpers for one template render or controller. Never shared globally. */
public final class TemplateExtensions {
    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]{0,47}::[a-z][a-z0-9_]{0,63}");
    private static final TemplateExtensions EMPTY = new TemplateExtensions(Map.of());
    static final int MAX_ARGS = 12;
    private final Map<Key, Entry> entries;

    private TemplateExtensions(Map<Key, Entry> entries) { this.entries = Map.copyOf(entries); }

    /**
     * Trusted host code only. Arguments are immutable template data; an absent input is passed as null.
     * Return only ordinary template data (including null). Run synchronously: keep helpers pure and cheap.
     */
    @FunctionalInterface
    public interface Helper { Object call(List<Object> arguments); }

    public static TemplateExtensions none() { return EMPTY; }
    public static Builder builder() { return new Builder(); }

    enum Kind { FUNCTION, FILTER, TEST }
    record Key(Kind kind, String name) {}
    record Entry(int arity, Helper helper) {}
    Entry lookup(Kind kind, String name) { return entries.get(new Key(kind, name)); }
    static boolean validName(String value) { return NAME.matcher(value).matches(); }

    public static final class Builder {
        private final Map<Key, Entry> entries = new LinkedHashMap<>();
        private Builder() {}

        public Builder function(String name, int arity, Helper helper) { return add(Kind.FUNCTION, name, arity, helper); }
        /** Arity excludes the piped input, which is argument zero in Java. */
        public Builder filter(String name, int arity, Helper helper) { return add(Kind.FILTER, name, arity, helper); }
        /** Arity excludes the tested input. The helper must return a Boolean. */
        public Builder test(String name, int arity, Helper helper) { return add(Kind.TEST, name, arity, helper); }

        private Builder add(Kind kind, String name, int arity, Helper helper) {
            Objects.requireNonNull(name);
            Objects.requireNonNull(helper);
            if (!validName(name)) throw new IllegalArgumentException("Expected a qualified helper name: namespace::name");
            if (arity < 0 || arity > MAX_ARGS) throw new IllegalArgumentException("Invalid template helper arity");
            var key = new Key(kind, name);
            if (entries.containsKey(key)) throw new IllegalArgumentException("Duplicate template helper: " + name);
            if (entries.size() >= 128) throw new IllegalArgumentException("Too many template helpers");
            entries.put(key, new Entry(arity, helper));
            return this;
        }

        public TemplateExtensions build() { return entries.isEmpty() ? EMPTY : new TemplateExtensions(entries); }
    }
}
