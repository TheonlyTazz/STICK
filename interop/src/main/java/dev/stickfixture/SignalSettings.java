package dev.stickfixture;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.regex.Pattern;

/** Example-only state. A template gets values and named actions, never a path or a persistence callback. */
final class SignalSettings {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 -]{2,19}");
    private static final Pattern RANGE = Pattern.compile("[1-9][0-9]?");
    private static final String DEFAULT_NAME = "North Lantern", DEFAULT_RANGE = "24";
    private final Path file;
    private String savedName = DEFAULT_NAME, savedRange = DEFAULT_RANGE;
    private String name = savedName, range = savedRange, status = "";
    private boolean readable = true;

    SignalSettings(Path file) {
        this.file = file;
        try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = in.readNBytes(129);
            var fields = new String(data, StandardCharsets.UTF_8).split("\n", -1);
            if (data.length > 128 || fields.length != 3 || !fields[2].isEmpty()
                    || !validName(fields[0]) || !validRange(fields[1]))
                throw new IOException("Invalid settings");
            name = savedName = fields[0];
            range = savedRange = fields[1];
        } catch (java.nio.file.NoSuchFileException e) {
            // An absent example file is normal. Opening the screen never creates it.
        } catch (IOException e) {
            readable = false;
            status = "Settings could not be read. The existing file was left alone.";
        }
    }

    private static boolean validName(String name) {
        return name.equals(name.strip()) && NAME.matcher(name).matches();
    }
    private static boolean validRange(String range) {
        return RANGE.matcher(range).matches() && Integer.parseInt(range) <= 64;
    }

    void editName(String value) { name = value.substring(0, Math.min(20, value.length())); clearNotice(); }
    void editRange(String value) { range = value.substring(0, Math.min(2, value.length())); clearNotice(); }
    private void clearNotice() { if (readable) status = ""; }

    private boolean dirty() { return !name.equals(savedName) || !range.equals(savedRange); }
    private boolean canSave() { return readable && dirty() && validName(name) && validRange(range); }

    String firstError() { return !validName(name) ? "name" : !validRange(range) ? "range" : ""; }

    Map<String,?> view() {
        return Map.of("name", name, "range", range, "savedName", savedName, "savedRange", Integer.parseInt(savedRange),
            "dirty", dirty(), "canSave", canSave(), "status", status, "hasError", !firstError().isEmpty(),
            "nameError", validName(name) ? "" : "Use 3 to 20 letters, digits, spaces or hyphens.",
            "rangeError", validRange(range) ? "" : "Enter a whole number from 1 to 64.");
    }

    void discard() {
        if (!dirty()) return;
        name = savedName;
        range = savedRange;
        if (readable) status = "Draft discarded.";
    }

    void apply() {
        if (!canSave()) return;
        Path tmp = null;
        try {
            Files.createDirectories(file.getParent());
            tmp = Files.createTempFile(file.getParent(), ".signal-settings-", ".tmp");
            Files.writeString(tmp, name + "\n" + range + "\n", StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            savedName = name;
            savedRange = range;
            status = "Settings saved.";
        } catch (IOException e) {
            status = "Could not save. Your draft is still here.";
        } finally {
            if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException ignored) {}
        }
    }
}
