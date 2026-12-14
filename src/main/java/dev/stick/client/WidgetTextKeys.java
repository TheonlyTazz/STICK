package dev.stick.client;

import java.util.ArrayList;
import java.util.List;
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
        check(attrs,"label-key",tag.equals("text-field") || tag.equals("range-field") || tag.equals("button")
                || tag.equals("widget") && attrs.containsKey("action"),attrs.get("label"));
        check(attrs,"placeholder-key",tag.equals("text-field"),attrs.get("placeholder"));
        boolean helpSupported=tag.equals("text-field") || tag.equals("range-field") || tag.equals("button")
                || tag.equals("widget") && attrs.containsKey("action");
        String help=attrs.get("help");
        if(help!=null && (!helpSupported || help.length()>MAX_TRANSLATED_CHARS))
            throw new IllegalArgumentException("'help' is limited to 1024 characters on an interactive widget");
        check(attrs,"help-key",helpSupported,help);
        String fieldError=attrs.get("field-error");
        if(fieldError!=null && (!tag.equals("text-field") || fieldError.length()>MAX_TRANSLATED_CHARS))
            throw new IllegalArgumentException("'field-error' is limited to 1024 characters on a text field");
        check(attrs,"field-error-key",tag.equals("text-field"),fieldError);
    }

    static boolean hasFieldError(Map<String,String> attrs) {
        return !attrs.getOrDefault("field-error","").isBlank();
    }

    static String fieldNarration(String label,String error) {
        return error.isBlank() ? label : label + ": " + error;
    }

    private static String argPrefix(String attribute) {
        return switch(attribute) {
            case "text-key" -> "text-arg-";
            case "label-key" -> "label-arg-";
            case "placeholder-key" -> "placeholder-arg-";
            case "help-key" -> "help-arg-";
            case "field-error-key" -> "field-error-arg-";
            default -> throw new IllegalArgumentException("Unknown translation attribute " + attribute);
        };
    }

    private static List<String> arguments(Map<String,String> attrs,String prefix) {
        if(!attrs.containsKey(prefix+"1")) return List.of(); // Contiguity is checked before layout.
        var out=new ArrayList<String>(4);
        for(int i=1;i<=4;i++) {
            var value=attrs.get(prefix+i);
            if(value==null) break;
            out.add(value);
        }
        return out;
    }

    private static void check(Map<String,String> attrs,String attribute,boolean supported,String fallback) {
        String key=attrs.get(attribute);
        String prefix=argPrefix(attribute);
        int highest=0;
        for(var entry:attrs.entrySet()) {
            String name=entry.getKey();
            if(!name.startsWith(prefix)) continue;
            if(name.length()!=prefix.length()+1 || name.charAt(prefix.length())<'1'
                    || name.charAt(prefix.length())>'4' || entry.getValue().length()>256)
                throw new IllegalArgumentException("Invalid bounded translation argument '" + name + "'");
            highest=Math.max(highest,name.charAt(prefix.length())-'0');
        }
        if(key==null && highest==0) return;
        if(key==null) throw new IllegalArgumentException("Translation arguments require '" + attribute + "'");
        if(!supported) throw new IllegalArgumentException("'" + attribute + "' is not supported on this widget");
        if(!KEY.matcher(key).matches()) throw new IllegalArgumentException("Invalid translation key for '" + attribute + "'");
        if(fallback==null || fallback.isBlank())
            throw new IllegalArgumentException("'" + attribute + "' requires readable fallback text");
        var args=arguments(attrs,prefix);
        if(args.size()!=highest) throw new IllegalArgumentException("Translation arguments must be consecutive from 1");
        if(!args.isEmpty() && format(fallback,args)==null)
            throw new IllegalArgumentException("Invalid fallback placeholders for '" + attribute + "'");
    }

    /** The lookup chooses the player's language and Minecraft's usual resource-pack fallbacks. */
    static String resolve(Map<String,String> attrs,String attribute,String fallback,BiFunction<String,String,String> lookup) {
        String key=attrs.get(attribute);
        if(key==null) return fallback;
        String display=lookup.apply(key,fallback);
        var args=arguments(attrs,argPrefix(attribute));
        if(!args.isEmpty()) {
            String translated=format(display,args);
            if(translated==null || translated.isBlank()) translated=format(fallback,args);
            return translated==null?cap(fallback):translated;
        }
        return display==null || display.isBlank() ? fallback : cap(display);
    }

    private static String cap(String display) {
        if(display.length()<=MAX_TRANSLATED_CHARS) return display;
        int end=MAX_TRANSLATED_CHARS;
        if(Character.isSurrogatePair(display.charAt(end-1),display.charAt(end))) end--;
        return display.substring(0,end);
    }

    /** Minecraft-style string placeholders only. Substituted text is never scanned as a pattern. */
    private static String format(String pattern,List<String> args) {
        if(pattern==null || pattern.length()>4096) return null;
        var out=new StringBuilder(Math.min(pattern.length(),MAX_TRANSLATED_CHARS));
        int next=0;
        for(int i=0;i<pattern.length();i++) {
            char c=pattern.charAt(i);
            if(c!='%') {if(out.length()<=MAX_TRANSLATED_CHARS) out.append(c);continue;}
            if(++i==pattern.length()) return null;
            char token=pattern.charAt(i);
            if(token=='%') {if(out.length()<=MAX_TRANSLATED_CHARS) out.append('%');continue;}
            int arg;
            if(token=='s') arg=next++;
            else if(token>='1' && token<='4' && i+2<pattern.length()
                    && pattern.charAt(i+1)=='$' && pattern.charAt(i+2)=='s') {
                arg=token-'1';
                i+=2;
            } else return null;
            if(arg>=args.size()) return null;
            String value=args.get(arg);
            int room=MAX_TRANSLATED_CHARS+1-out.length();
            if(room>0) out.append(value,0,Math.min(value.length(),room));
        }
        return cap(out.toString());
    }
}
