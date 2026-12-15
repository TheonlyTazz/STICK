package dev.stick.client;

import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/** Opt-in text wrapping policy; the native font supplies the visual line breaks. */
final class TextWrap {
    private static final int DEFAULT_LINES = 4;
    private static final int MAX_LINES = 12;
    private static final int MAX_TEXT_UNITS = 4096;

    private TextWrap() {}

    record Policy(int limit,int reserve) {}
    private static final Policy DISABLED = new Policy(0,0), DEFAULT = new Policy(DEFAULT_LINES,0);

    static int lineLimit(String tag, Map<String,String> attrs) { return policy(tag,attrs).limit; }

    static Policy policy(String tag, Map<String,String> attrs) {
        String mode = attrs.get("wrap"), cap = attrs.get("max-lines"), reserve = attrs.get("reserve-lines");
        if (mode == null && cap == null && reserve == null) return DISABLED;
        if (!tag.equals("text") || mode != null && !mode.equals("true") && !mode.equals("false"))
            throw new IllegalArgumentException("'wrap' requires true or false on a text widget");
        if (!"true".equals(mode)) {
            if (cap != null || reserve != null) throw new IllegalArgumentException("Line limits require wrap=\"true\"");
            return DISABLED;
        }
        if (cap == null && reserve == null) return DEFAULT;
        int limit = cap == null ? DEFAULT_LINES : boundedLines("max-lines",cap,MAX_LINES);
        int floor = reserve == null ? 0 : boundedLines("reserve-lines",reserve,limit);
        return new Policy(limit,floor);
    }

    private static int boundedLines(String name,String digits,int max) {
        if (digits.length() <= 2 && !digits.isEmpty() && digits.charAt(0) >= '1' && digits.charAt(0) <= '9'
                && (digits.length() == 1 || digits.charAt(1) >= '0' && digits.charAt(1) <= '9')) {
            int value = Integer.parseInt(digits);
            if (value <= max) return value;
        }
        throw new IllegalArgumentException("'"+name+"' must be a whole number from 1 to "+max);
    }

    record FittedCaption(String text,boolean clipped) {}

    /** Use native glyph metrics, including resource fonts; never cut by Java character count. */
    static FittedCaption fitCaption(String full,int room,ToIntFunction<String> width,IntFunction<String> prefix) {
        int available=Math.max(0,room);
        if(width.applyAsInt(full)<=available) return new FittedCaption(full,false);
        String mark="…";
        int markWidth=width.applyAsInt(mark);
        if(markWidth>available) return new FittedCaption("",true);
        return new FittedCaption(prefix.apply(available-markWidth)+mark,true);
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

    static boolean needsEllipsis(int lineCount,int visible,boolean lineCapClipped) {
        return visible>0 && (visible<lineCount || lineCapClipped);
    }

    static int contentHeight(int count, int step, int glyphHeight) {
        return glyphHeight + Math.max(0, count - 1) * step;
    }

    static int visibleCount(int count, int contentHeight, int step, int glyphHeight) {
        return contentHeight < glyphHeight ? 0 : Math.min(count, 1 + (contentHeight - glyphHeight) / step);
    }
}
