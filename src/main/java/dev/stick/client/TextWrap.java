package dev.stick.client;

import java.util.List;
import java.util.Map;

/** Opt-in text wrapping policy; the native font supplies the visual line breaks. */
final class TextWrap {
    private static final int DEFAULT_LINES = 4;
    private static final int MAX_LINES = 12;
    private static final int MAX_TEXT_UNITS = 4096;

    private TextWrap() {}

    static int lineLimit(String tag, Map<String,String> attrs) {
        String mode = attrs.get("wrap"), cap = attrs.get("max-lines");
        if (mode == null && cap == null) return 0;
        if (!tag.equals("text") || mode != null && !mode.equals("true") && !mode.equals("false"))
            throw new IllegalArgumentException("'wrap' requires true or false on a text widget");
        if (!"true".equals(mode)) {
            if (cap != null) throw new IllegalArgumentException("'max-lines' requires wrap=\"true\"");
            return 0;
        }
        if (cap == null) return DEFAULT_LINES;
        if (cap.length() <= 2 && !cap.isEmpty() && cap.charAt(0) >= '1' && cap.charAt(0) <= '9'
                && (cap.length() == 1 || cap.charAt(1) >= '0' && cap.charAt(1) <= '9')) {
            int value = Integer.parseInt(cap);
            if (value <= MAX_LINES) return value;
        }
        throw new IllegalArgumentException("'max-lines' must be a whole number from 1 to 12");
    }

    static String bounded(String text) {
        if(text.length() <= MAX_TEXT_UNITS) return text;
        int end=MAX_TEXT_UNITS;
        if(Character.isSurrogatePair(text.charAt(end-1),text.charAt(end))) end--;
        return text.substring(0,end);
    }

    static <T> List<T> capped(List<T> lines, int limit) {
        // Copy just displayed lines; don't retain the splitter's backing list.
        return List.copyOf(lines.subList(0, Math.min(lines.size(), limit)));
    }

    static int contentHeight(int count, int step, int glyphHeight) {
        return glyphHeight + Math.max(0, count - 1) * step;
    }

    static int visibleCount(int count, int contentHeight, int step, int glyphHeight) {
        return contentHeight < glyphHeight ? 0 : Math.min(count, 1 + (contentHeight - glyphHeight) / step);
    }
}
