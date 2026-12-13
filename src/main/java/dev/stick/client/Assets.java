package dev.stick.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import dev.stick.template.TemplateEngine;
import dev.stick.style.StyleSheet;

final class Assets {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_][a-z0-9_-]{0,47}:[a-z0-9_][a-z0-9_/-]{0,119}");
    private static final int LIMIT = 131_072;
    record Bundle(TemplateEngine templates, StyleSheet style, Map<String,String> sources) { }

    static String id(String value) {
        if (value == null || !NAME.matcher(value).matches() || value.contains("//") || value.endsWith("/"))
            throw new IllegalArgumentException("Invalid STICK asset identifier: " + value);
        return value;
    }

    /** Opt-in developer folder; it is not set by a template, resource pack or server. */
    private static Path devRoot() {
        var property = System.getProperty("stick.devResources", "");
        return property.isBlank() ? null : Path.of(property).toAbsolutePath().normalize();
    }

    static boolean watchEnabled() { return devRoot() != null; }

    static Bundle load(ResourceManager resources, StickUi.Definition definition) {
        return load(resources, definition, true);
    }

    static Bundle packaged(ResourceManager resources, StickUi.Definition definition) {
        return load(resources, definition, false);
    }

    private static Bundle load(ResourceManager resources, StickUi.Definition definition, boolean dev) {
        var sources = new LinkedHashMap<String,String>();
        var styles = read(resources, definition.stylesheet(), ".css", dev);
        sources.put(definition.stylesheet()+".css", styles);
        return new Bundle(new TemplateEngine(name -> {
            String key = id(name)+".stick";
            return sources.computeIfAbsent(key, k -> read(resources, name, ".stick", dev));
        }), StyleSheet.parse(styles), sources);
    }

    static String fingerprint(ResourceManager resources, Map<String, String> previous) {
        // Always include bytes, not just timestamps: many editors swap files atomically.
        var out = new StringBuilder();
        previous.keySet().stream().sorted().forEach(key -> {
            int dot = key.lastIndexOf('.');
            try { out.append(read(resources, key.substring(0,dot), key.substring(dot), true)); }
            catch (RuntimeException e) { out.append(e.getMessage()); }
            out.append('\0');
        });
        return out.toString();
    }

    static String read(ResourceManager resources, String name, String suffix, boolean dev) {
        id(name);
        String[] parts = name.split(":",2);
        var location = Identifier.fromNamespaceAndPath(parts[0], "stick/" + parts[1] + suffix);
        try {
            Path root = dev ? devRoot() : null;
            if (root != null) {
                Path candidate = root.resolve(parts[0]).resolve(parts[1] + suffix).normalize();
                if (Files.exists(candidate)) {
                    var realRoot = root.toRealPath();
                    var realFile = candidate.toRealPath();
                    if (!realFile.startsWith(realRoot) || !Files.isRegularFile(realFile))
                        throw new IOException("Asset is outside the STICK development root");
                    try (var in = Files.newInputStream(realFile)) { return readBounded(in); }
                }
            }
            try (var in = resources.open(location)) { return readBounded(in); }
        } catch (IOException e) {
            throw new IllegalArgumentException("Cannot read " + name + suffix + ": " + e.getMessage(), e);
        }
    }

    private static String readBounded(InputStream stream) throws IOException {
        byte[] bytes = stream.readNBytes(LIMIT+1);
        if (bytes.length > LIMIT) throw new IOException("Asset exceeds 128 KiB");
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
