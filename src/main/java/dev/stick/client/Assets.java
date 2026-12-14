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
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Map;
import java.util.regex.Pattern;
import dev.stick.template.TemplateEngine;
import dev.stick.style.StyleSheet;

final class Assets {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_][a-z0-9_-]{0,47}:[a-z0-9_][a-z0-9_/-]{0,119}");
    private static final int LIMIT = 131_072;
    record Bundle(TemplateEngine templates, StyleSheet style, Map<String,String> sources, Set<String> requested) { }

    static String id(String value) {
        if (value == null || !NAME.matcher(value).matches() || value.contains("//") || value.endsWith("/"))
            throw new IllegalArgumentException("Invalid STICK asset identifier: " + value);
        return value;
    }

    /** Opt-in developer folder; it is not set by a template, resource pack or server. */
    private record DevRoot(Path directory, boolean resourceLayout) {
        Path candidate(String namespace, String name, String suffix) {
            var scope=directory.resolve(namespace);
            return (resourceLayout ? scope.resolve("stick") : scope).resolve(name+suffix);
        }
    }

    private static DevRoot devRoot() {
        var assets=System.getProperty("stick.devAssets", "");
        if (!assets.isBlank()) return new DevRoot(Path.of(assets).toAbsolutePath().normalize(),true);
        var property=System.getProperty("stick.devResources", "");
        return property.isBlank() ? null : new DevRoot(Path.of(property).toAbsolutePath().normalize(),false);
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
        var requested = new LinkedHashSet<String>();
        var cssKey=definition.stylesheet()+".css";
        var styles = read(resources, definition.stylesheet(), ".css", dev);
        sources.put(cssKey, styles);
        requested.add(cssKey);
        return new Bundle(new TemplateEngine(name -> {
            String key = id(name)+".stick";
            if(!requested.contains(key) && requested.size()>=ReloadProbe.CAP)
                throw new IllegalArgumentException("STICK screen exceeds its asset dependency limit");
            requested.add(key); // Remember failed reads too so creating the file can trigger recovery.
            if(!sources.containsKey(key)) sources.put(key, read(resources, name, ".stick", dev, true));
            return sources.get(key);
        }), StyleSheet.parse(styles), sources, requested);
    }

    static Map<String,ReloadProbe.Digest> fingerprint(ResourceManager resources, Set<String> keys) {
        return ReloadProbe.capture(keys,key -> {
            int dot = key.lastIndexOf('.');
            return read(resources,key.substring(0,dot),key.substring(dot),true,key.endsWith(".stick"));
        });
    }

    static String read(ResourceManager resources, String name, String suffix, boolean dev) {
        return read(resources,name,suffix,dev,false);
    }

    private static String read(ResourceManager resources, String name, String suffix, boolean dev, boolean missingAllowed) {
        id(name);
        String[] parts = name.split(":",2);
        var location = Identifier.fromNamespaceAndPath(parts[0], "stick/" + parts[1] + suffix);
        try {
            var root = dev ? devRoot() : null;
            if (root != null) {
                Path candidate = root.candidate(parts[0],parts[1],suffix).normalize();
                if (Files.exists(candidate)) {
                    var realRoot = root.directory().toRealPath();
                    var realFile = candidate.toRealPath();
                    if (!realFile.startsWith(realRoot) || !Files.isRegularFile(realFile))
                        throw new IOException("Asset is outside the STICK development root");
                    try (var in = Files.newInputStream(realFile)) { return readBounded(in); }
                }
            }
            var asset=resources.getResource(location);
            if(asset.isEmpty()) {
                if(missingAllowed)return null;
                throw new IOException("Asset not found: " + location);
            }
            try (var in = asset.get().open()) { return readBounded(in); }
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
