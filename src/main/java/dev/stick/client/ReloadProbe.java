package dev.stick.client;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Revision signatures and bounded dependency bookkeeping for developer hot reload. */
final class ReloadProbe {
    static final int CAP = 128;
    record Digest(boolean readable, String sha256) {}
    private final Set<String> initial;
    private final Set<String> failed = new LinkedHashSet<>();

    ReloadProbe(String template, String css) {
        this.initial = Set.of(template + ".stick", css + ".css");
    }

    Set<String> keys(Collection<String> loadedOrAttempted) {
        var all = new LinkedHashSet<>(initial);
        copyWithinCap(all, loadedOrAttempted);
        copyWithinCap(all, failed);
        return Set.copyOf(all);
    }

    void failed(Collection<String> keys) { copyWithinCap(failed, keys); }

    void accepted() { failed.clear(); }

    private static void copyWithinCap(Set<String> into, Collection<String> keys) {
        for (String key : keys) {
            if (into.size() >= CAP) return;
            into.add(key);
        }
    }

    static Map<String,Digest> capture(Set<String> keys, Function<String,String> load) {
        var snapshot = new LinkedHashMap<String,Digest>();
        for (var key: keys) {
            try { snapshot.put(key, digest(true, load.apply(key))); }
            catch (RuntimeException e) { snapshot.put(key, digest(false, String.valueOf(e.getMessage()))); }
        }
        return Map.copyOf(snapshot);
    }

    static Map<String,Digest> loaded(Map<String,String> sources) {
        var snapshot = new LinkedHashMap<String,Digest>();
        sources.forEach((key, content) -> snapshot.put(key, digest(true, content)));
        return Map.copyOf(snapshot);
    }

    private static Digest digest(boolean readable, String text) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            return new Digest(readable, HexFormat.of().formatHex(md.digest(text.getBytes(StandardCharsets.UTF_8))));
        } catch(NoSuchAlgorithmException e) {
            throw new IllegalStateException("Missing SHA-256 support", e);
        }
    }
}
