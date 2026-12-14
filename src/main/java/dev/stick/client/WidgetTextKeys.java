package dev.stick.client;

import java.util.Map;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

/** Only presentation text can be translated; keys never resolve widget identities or actions. */
final class WidgetTextKeys {
    private static final Pattern KEY=Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,127}");
    private static final int MAX_TRANSLATED_CHARS=1024;
    private WidgetTextKeys() {}

    static void validate(String tag,Map<String,String> attrs,String text,boolean hasChildren) {
        check(attrs,"text-key",(tag.equals("text") || tag.equals("button")) && !hasChildren,text);
        check(attrs,"label-key",tag.equals("text-field") || tag.equals("button")
                || tag.equals("widget") && attrs.containsKey("action"),attrs.get("label"));
        check(attrs,"placeholder-key",tag.equals("text-field"),attrs.get("placeholder"));
    }

    private static void check(Map<String,String> attrs,String attribute,boolean supported,String fallback) {
        String key=attrs.get(attribute);
        if(key==null) return;
        if(!supported) throw new IllegalArgumentException("'" + attribute + "' is not supported on this widget");
        if(!KEY.matcher(key).matches()) throw new IllegalArgumentException("Invalid translation key for '" + attribute + "'");
        if(fallback==null || fallback.isBlank())
            throw new IllegalArgumentException("'" + attribute + "' requires readable fallback text");
    }

    /** The lookup chooses the player's language and Minecraft's usual resource-pack fallbacks. */
    static String resolve(Map<String,String> attrs,String attribute,String fallback,BiFunction<String,String,String> lookup) {
        String key=attrs.get(attribute);
        if(key==null) return fallback;
        String display=lookup.apply(key,fallback);
        if(display==null || display.isBlank()) return fallback;
        if(display.length()<=MAX_TRANSLATED_CHARS) return display;
        int end=MAX_TRANSLATED_CHARS;
        if(Character.isSurrogatePair(display.charAt(end-1),display.charAt(end))) end--;
        return display.substring(0,end);
    }
}
