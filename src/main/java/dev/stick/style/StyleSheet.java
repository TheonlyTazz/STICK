package dev.stick.style;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A bounded, immutable, strict subset of compiled CSS for native STICK widgets. */
public final class StyleSheet {
    private static final int MAX_CHARS = 131_072;
    private static final int MAX_RULES = 512;
    private static final int MAX_SELECTOR_PARTS = 16;
    private static final int MAX_PATH = 128;
    private static final int MAX_DECLARATIONS = 64;
    private static final Set<String> STATES = Set.of("hover", "focus", "focus-within", "selected", "disabled", "checked", "invalid");
    private static final Set<String> SIZE = Set.of("width", "height", "min-width", "min-height", "max-width", "max-height");
    private static final Set<String> ALIGN = Set.of("start", "end", "center", "stretch", "flex-start", "flex-end", "space-between", "space-around", "space-evenly");
    private static final Pattern LENGTH = Pattern.compile("([0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(px|%)?");
    private static final Pattern NUM = Pattern.compile("(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)");
    private static final Pattern RGB = Pattern.compile("rgba?\\(([^()]+)\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHARSET = Pattern.compile("(?i)@charset\\s+[\"']utf-8[\"']\\s*;");
    private static final Map<String, Integer> COLORS = Map.ofEntries(
        Map.entry("transparent", 0), Map.entry("black", 0xff000000), Map.entry("white", 0xffffffff),
        Map.entry("gray", 0xff808080), Map.entry("grey", 0xff808080), Map.entry("silver", 0xffc0c0c0),
        Map.entry("red", 0xffff0000), Map.entry("maroon", 0xff800000), Map.entry("green", 0xff008000),
        Map.entry("lime", 0xff00ff00), Map.entry("blue", 0xff0000ff), Map.entry("navy", 0xff000080),
        Map.entry("yellow", 0xffffff00), Map.entry("olive", 0xff808000), Map.entry("purple", 0xff800080),
        Map.entry("fuchsia", 0xffff00ff), Map.entry("teal", 0xff008080), Map.entry("aqua", 0xff00ffff),
        Map.entry("orange", 0xffffa500), Map.entry("gold", 0xffffd700)
    );
    static final int CACHED_PATHS = 512;
    private static final int MAX_CACHED_PATH_DEPTH = 24;
    private static final int MAX_CACHED_KEY_TEXT = 1024;
    private final List<Rule> rules;
    private final List<Rule> tokenRules;
    // A stylesheet is one revision: replacing it discards all outcomes from the prior theme.
    private final LinkedHashMap<List<Element>, Map<String,String>> cache = new LinkedHashMap<>(32,.75f,true);
    private final LinkedHashMap<List<Element>,Map<String,String>> tokenScopes=new LinkedHashMap<>(16,.75f,true);

    /** Which native input states can change this stylesheet's paint results. */
    public record InputSelectors(boolean hover, boolean focus, boolean focusWithin, boolean ancestorDependent) {}
    private final InputSelectors inputSelectors;

    private StyleSheet(List<Rule> rules) {
        this.rules = List.copyOf(rules);
        boolean hover = false, focus = false, focusWithin = false, ancestor = false;
        var tokens=new ArrayList<Rule>();
        for (Rule rule : rules) {
            var definitions=rule.declarations.stream().filter(Declaration::token).toList();
            boolean definesTokens=!definitions.isEmpty();
            if(definesTokens) tokens.add(new Rule(rule.selector,definitions));
            var parts = rule.selector.parts;
            for (int i = 0; i < parts.size(); i++) {
                var states = parts.get(i).states;
                boolean h = states.contains("hover");
                boolean f = states.contains("focus");
                boolean w = states.contains("focus-within");
                hover |= h;
                focus |= f;
                focusWithin |= w;
                ancestor |= (definesTokens || i + 1 < parts.size()) && (h || f || w);
            }
        }
        tokenRules=List.copyOf(tokens);
        inputSelectors = new InputSelectors(hover, focus, focusWithin, ancestor);
    }

    public InputSelectors inputSelectors() { return inputSelectors; }

    /**
     * A native widget's selector metadata. The tag and states are lowercase; class and ID
     * names are case-sensitive. Sets are snapshotted for safe reuse.
     */
    public record Element(String tag, String id, Set<String> classes, Set<String> states) {
        public Element {
            tag = Objects.requireNonNull(tag, "tag").toLowerCase(Locale.ROOT);
            classes = classes == null ? Set.of() : Set.copyOf(classes);
            states = states == null ? Set.of() : Set.copyOf(states);
        }
    }

    /** A validation error with a one-based location in the compiled CSS. */
    public static final class StyleException extends IllegalArgumentException {
        private final int line;
        private final int column;
        private final String detail;

        private StyleException(String message, int line, int column) {
            super("CSS " + line + ":" + column + ": " + message);
            this.line = line;
            this.column = column;
            this.detail = message;
        }
        public String detail() { return detail; }
        public int line() { return line; }
        public int column() { return column; }
    }

    public static StyleSheet parse(String css) {
        Objects.requireNonNull(css, "css");
        if (css.length() > MAX_CHARS) throw new StyleException("Style sheet exceeds " + MAX_CHARS + " characters", 1, 1);
        return new Parser(css).parse();
    }

    /**
     * Resolve declarations for the last element, with every ancestor supplied root first.
     * Only custom properties are inherited. Results contain immutable resolved native properties;
     * border shorthand emits the border-width and border-color longhands.
     */
    public Map<String, String> resolve(List<Element> path) {
        Objects.requireNonNull(path, "path");
        if (path.isEmpty()) return Map.of();
        if (path.size() > MAX_PATH) throw new IllegalArgumentException("Style path exceeds " + MAX_PATH + " widgets");
        path = List.copyOf(path);
        if (!cacheable(path)) return cascade(path);
        synchronized (cache) {
            var hit = cache.get(path);
            if (hit != null) return hit;
        }
        var fresh = cascade(path);
        synchronized (cache) {
            var previous = cache.get(path);
            if (previous != null) return previous;
            cache.put(path, fresh);
            if (cache.size() > CACHED_PATHS) cache.pollFirstEntry();
        }
        return fresh;
    }

    private static boolean cacheable(List<Element> path) {
        if (path.size() > MAX_CACHED_PATH_DEPTH) return false;
        int budget = MAX_CACHED_KEY_TEXT;
        for (Element el : path) {
            budget -= 1 + el.tag.length() + (el.id == null ? 0 : el.id.length());
            for (String token : el.classes) {
                budget -= 1 + token.length();
                if (budget < 0) return false;
            }
            for (String state : el.states) {
                budget -= 1 + state.length();
                if (budget < 0) return false;
            }
            if (budget < 0) return false;
        }
        return true;
    }

    int cachedPathCount() { synchronized (cache) { return cache.size(); } }
    int cachedTokenScopeCount() { synchronized (tokenScopes) { return tokenScopes.size(); } }

    Map<String, String> cascade(List<Element> path) {
        var work=new MatchWork();
        var winners=winners(path,rules,work,false);
        if(winners.isEmpty()) return Map.of();
        Map<String,String> scope=!tokenRules.isEmpty() && winners.values().stream().anyMatch(w->w.declaration.expression!=null)
                ? tokenScope(path,work) : Map.of();
        Map<String, String> result = new LinkedHashMap<>();
        for(var winner:winners.values()) {
            var d=winner.declaration;
            if(d.expression==null) {
                result.put(d.key,d.value);
                continue;
            }
            String value=d.expression.read(scope::get);
            if(value==null) continue;
            try {
                for(var parsed:checked(d.sourceKey,value))
                    if(parsed.key.equals(d.key)) result.put(d.key,parsed.value);
            } catch(IllegalArgumentException invalid) {
                // Invalid at computed-value time: revert to the widget default, not an earlier rule.
            }
        }
        return Map.copyOf(result);
    }

    private Map<String,String> tokenScope(List<Element> path,MatchWork work) {
        Map<String,String> scope=Map.of();
        int start=1;
        synchronized(tokenScopes) {
            for(int i=Math.min(path.size(),MAX_CACHED_PATH_DEPTH);i>=1;i--) {
                var known=tokenScopes.get(path.subList(0,i));
                if(known==null) continue;
                scope=known;
                start=i+1;
                break;
            }
        }
        // Sibling widgets and repeated templates share the ancestor's immutable scope.
        for(int i=start;i<=path.size();i++) {
            var prefix=path.subList(0,i);
            var declarations=winners(prefix,tokenRules,work,true);
            if(!declarations.isEmpty()) {
                Map<String,StyleTokens.Value> values=new LinkedHashMap<>();
                declarations.forEach((name,winner)->values.put(name,winner.declaration.expression));
                scope=StyleTokens.scope(scope,values);
            }
            if(cacheable(prefix)) synchronized(tokenScopes) {
                tokenScopes.put(List.copyOf(prefix),scope);
                if(tokenScopes.size()>CACHED_PATHS) tokenScopes.pollFirstEntry();
            }
        }
        return scope;
    }

    private static Map<String,Winner> winners(List<Element> path,List<Rule> rules,MatchWork work,boolean tokens) {
        Map<String,Winner> winners=new LinkedHashMap<>();
        for(var rule:rules) {
            if(!rule.selector.matches(path,work)) continue;
            for(var d:rule.declarations) {
                if(d.token()!=tokens) continue;
                var prior=winners.get(d.key);
                if(prior==null || rule.selector.specificity>=prior.specificity)
                    winners.put(d.key,new Winner(rule.selector.specificity,d));
            }
        }
        return winners;
    }

    /** Convert a supported CSS color to packed ARGB (including CSS's trailing hex alpha). */
    public static int argb(String cssColor) {
        String value = cssColor.strip().toLowerCase(Locale.ROOT);
        Integer named = COLORS.get(value);
        if (named != null) return named;
        if (value.startsWith("#")) {
            String hex = value.substring(1);
            if (!hex.matches("(?:[0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})")) throw new IllegalArgumentException("invalid hex color");
            if (hex.length() <= 4) {
                StringBuilder full = new StringBuilder();
                for (int i = 0; i < hex.length(); i++) full.append(hex.charAt(i)).append(hex.charAt(i));
                hex = full.toString();
            }
            long n = Long.parseUnsignedLong(hex, 16);
            return hex.length() == 6 ? (int) (0xff000000L | n) : (int) (((n & 255) << 24) | (n >>> 8));
        }
        Matcher match = RGB.matcher(value);
        if (!match.matches()) throw new IllegalArgumentException("color must be hex, rgb(), rgba(), or a supported basic keyword");
        String inside = match.group(1).strip();
        String[] channels;
        String alpha = "1";
        if (inside.contains(",")) {
            channels = inside.split("\\s*,\\s*", -1);
            if (channels.length == 4) alpha = channels[3];
            else if (channels.length != 3 || value.startsWith("rgba(")) throw new IllegalArgumentException("expected 3 channels and optional alpha");
        } else {
            String[] slash = inside.split("\\s*/\\s*", -1);
            if (slash.length == 2) alpha = slash[1];
            else if (slash.length != 1) throw new IllegalArgumentException("invalid rgb alpha");
            channels = slash[0].strip().split("\\s+");
            if (channels.length != 3) throw new IllegalArgumentException("expected 3 channels and optional alpha");
        }
        return channel(alpha, 1) << 24 | channel(channels[0], 255) << 16 | channel(channels[1], 255) << 8 | channel(channels[2], 255);
    }

    private static int channel(String token, int max) {
        token = token.strip();
        boolean percent = token.endsWith("%");
        if (percent) token = token.substring(0, token.length() - 1);
        double value = decimal(token, percent ? 100 : max);
        return (int) Math.round(value * 255 / (percent ? 100 : max));
    }

    private static double decimal(String token, double max) {
        if (!NUM.matcher(token).matches()) throw new IllegalArgumentException("expected a nonnegative number");
        double numeric = Double.parseDouble(token);
        if (numeric > max) throw new IllegalArgumentException("expected a value between 0 and " + max);
        return numeric;
    }

    private static void length(String value, boolean percent, boolean auto) {
        if (auto && value.equals("auto")) return;
        Matcher m = LENGTH.matcher(value);
        if (!m.matches() || ("%".equals(m.group(2)) && !percent) || (m.group(2) == null && Double.parseDouble(m.group(1)) != 0)) {
            throw new IllegalArgumentException("expected logical px" + (percent ? " or %" : "") + (auto ? ", or auto" : ""));
        }
        decimal(m.group(1), "%".equals(m.group(2)) ? 100 : 4096);
    }

    private static List<Declaration> checked(String key, String value) {
        if (value.isEmpty()) throw new IllegalArgumentException("missing value");
        if (value.length() > 200) throw new IllegalArgumentException("value is too long");
        switch (key) {
            case "color", "background-color", "border-color", "backdrop-color" -> argb(value);
            case "placeholder-color", "focus-ring-color" -> {
                if((argb(value)>>>24)!=255) throw new IllegalArgumentException("expected an opaque " + (key.equals("placeholder-color") ? "placeholder" : "focus ring") + " color");
            }
            case "background-motion" -> {
                if(!value.equals("aurora") && !value.equals("none"))
                    throw new IllegalArgumentException("expected background-motion: aurora or none");
            }
            case "motion-period" -> {
                if(!value.matches("[0-9]{4,5}ms")) throw new IllegalArgumentException("expected 4000ms to 20000ms");
                int ms=Integer.parseInt(value.substring(0,value.length()-2));
                if(ms<4000||ms>20000) throw new IllegalArgumentException("expected 4000ms to 20000ms");
            }
            case "motion-color" -> argb(value);
            case "border-radius" -> {
                if (!value.matches("0|(?:[0-9]|1[0-2])px"))
                    throw new IllegalArgumentException("expected a whole radius from 0px to 12px");
            }
            case "font-family" -> {
                if (!value.matches("[a-z0-9_][a-z0-9_-]{0,47}:[a-z0-9_][a-z0-9_/-]{0,119}") || value.contains("//") || value.endsWith("/"))
                    throw new IllegalArgumentException("expected a namespaced Minecraft font id");
            }
            case "text-overflow" -> {
                if (!value.equals("clip") && !value.equals("ellipsis"))
                    throw new IllegalArgumentException("expected text-overflow: clip or ellipsis");
            }
            case "text-shadow" -> {
                if (!value.equals("none")) throw new IllegalArgumentException("expected text-shadow: none");
            }
            case "border-width", "gap", "font-size" -> length(value, false, false);
            case "padding" -> {
                String[] parts = value.split("\\s+");
                if (parts.length > 4) throw new IllegalArgumentException("padding needs one to four lengths");
                for (String part : parts) length(part, false, false);
            }
            case "opacity" -> decimal(value, 1);
            case "align-items", "justify-content" -> {
                if (!ALIGN.contains(value)) throw new IllegalArgumentException("unsupported alignment '" + value + "'");
            }
            case "border" -> {
                if (value.equals("none")) return List.of(new Declaration("border-width", "0px"), new Declaration("border-color", "transparent"));
                String[] parts = value.split("\\s+", 3);
                if (parts.length != 3 || !parts[1].equals("solid")) throw new IllegalArgumentException("expected border: <length> solid <color>");
                length(parts[0], false, false);
                argb(parts[2]);
                return List.of(new Declaration("border-width", parts[0]), new Declaration("border-color", parts[2]));
            }
            default -> {
                if (!SIZE.contains(key)) throw new IllegalArgumentException("unsupported property");
                if (!key.equals("height") || !value.equals("fill"))
                    length(value, true, key.equals("width") || key.equals("height"));
            }
        }
        return List.of(new Declaration(key, value));
    }

    private record Winner(int specificity, Declaration declaration) {}
    private record Declaration(String key,String value,StyleTokens.Value expression,String sourceKey) {
        Declaration(String key,String value) { this(key,value,null,null); }
        boolean token() { return key.startsWith("--"); }
    }

    private static List<Declaration> reference(String key,String value) {
        var expression=StyleTokens.parse(value);
        return switch(key) {
            case "border" -> List.of(new Declaration("border-width",null,expression,key),
                    new Declaration("border-color",null,expression,key));
            case "color","background-color","border-color","backdrop-color","placeholder-color","focus-ring-color","border-width","border-radius","font-family","text-shadow","text-overflow","motion-color","motion-period","background-motion","gap","font-size","padding",
                    "opacity","align-items","justify-content" -> List.of(new Declaration(key,null,expression,key));
            default -> {
                if(!SIZE.contains(key)) throw new IllegalArgumentException("unsupported property");
                yield List.of(new Declaration(key,null,expression,key));
            }
        };
    }
    private record Rule(Selector selector, List<Declaration> declarations) {}
    private enum Join { DESCENDANT, CHILD }

    private record Compound(String tag, List<String> ids, List<String> classes, List<String> states) {
        boolean matches(Element element) {
            if (tag != null && !tag.equals(element.tag)) return false;
            for (int i = 0; i < ids.size(); i++) if (!ids.get(i).equals(element.id)) return false;
            for (int i = 0; i < classes.size(); i++) if (!element.classes.contains(classes.get(i))) return false;
            for (int i = 0; i < states.size(); i++) if (!element.states.contains(states.get(i))) return false;
            return true;
        }
        int specificity() { return ids.size() * 65_536 + (classes.size() + states.size()) * 256 + (tag == null ? 0 : 1); }
    }

    /** Lazy, per-cascade rows; never shared between paths or reader threads. */
    private static final class MatchWork {
        private boolean[] first, second;
        void prepare(int size) {
            if (first != null && first.length>=size) return;
            first = new boolean[size];
            second = new boolean[size];
        }
    }

    private record Selector(List<Compound> parts, List<Join> joins, int specificity) {
        boolean matches(List<Element> path, MatchWork work) {
            int size = path.size();
            if (parts.size() > size || !parts.getLast().matches(path.getLast())) return false;
            if (parts.size() == 1) return true;
            // Each row is a selector prefix; each column is a matching path position.
            // Every used entry is overwritten before being read, even after an early miss.
            work.prepare(size);
            boolean[] previous = work.first, current = work.second;
            boolean found = false;
            Compound head = parts.getFirst();
            for (int position = 0; position < size; position++) {
                previous[position] = head.matches(path.get(position));
                found |= previous[position];
            }
            if (!found) return false;
            for (int p = 1; p < parts.size(); p++) {
                boolean anyPrevious = false;
                found = false;
                boolean child = joins.get(p - 1) == Join.CHILD;
                Compound part = parts.get(p);
                for (int position = 0; position < size; position++) {
                    if (position > 0) anyPrevious |= previous[position - 1];
                    boolean parentMatches = child ? position > 0 && previous[position - 1] : anyPrevious;
                    current[position] = parentMatches && part.matches(path.get(position));
                    found |= current[position];
                }
                if (!found) return false;
                boolean[] swap = previous;
                previous = current;
                current = swap;
            }
            return previous[size - 1];
        }
    }

    private static final class Parser {
        private final String css;
        private final Set<String> tokenNames=new HashSet<>();
        private int index;
        private int line = 1;
        private int column = 1;

        Parser(String css) { this.css = css; }
        private boolean done() { return index >= css.length(); }
        private char peek() { return done() ? '\0' : css.charAt(index); }
        private char take() {
            char c = css.charAt(index++);
            if (c == '\n') { line++; column = 1; }
            else column++;
            return c;
        }
        private StyleException error(String message) { return new StyleException(message, line, column); }

        StyleSheet parse() {
            if (peek() == '\ufeff') take();
            space();
            if (peek() == '@') {
                Matcher charset = CHARSET.matcher(css);
                charset.region(index, css.length());
                if (charset.lookingAt()) {
                    int end = charset.end();
                    while (index < end) take();
                    space();
                }
            }
            List<Rule> rules = new ArrayList<>();
            while (!done()) {
                List<Selector> selectors = new ArrayList<>();
                while (true) {
                    if (rules.size() + selectors.size() >= MAX_RULES) throw error("too many selectors");
                    selectors.add(selector());
                    if (peek() != ',') break;
                    take();
                    space();
                }
                if (peek() != '{') throw error("expected '{' after selector");
                take();
                List<Declaration> declarations = declarations();
                for (Selector selector : selectors) rules.add(new Rule(selector, declarations));
                space();
            }
            return new StyleSheet(rules);
        }

        private boolean space() {
            boolean spaced = false;
            while (!done()) {
                if (Character.isWhitespace(peek())) { take(); spaced = true; }
                else if (css.startsWith("/*", index)) { comment(); }
                else break;
            }
            return spaced;
        }

        private void comment() {
            int end = css.indexOf("*/", index + 2);
            if (end < 0) throw error("unterminated comment");
            while (index < end + 2) take();
        }

        private Selector selector() {
            List<Compound> parts = new ArrayList<>();
            List<Join> joins = new ArrayList<>();
            int specificity = 0;
            while (true) {
                if (parts.size() >= MAX_SELECTOR_PARTS) throw error("selector is too deep");
                Compound p = compound();
                parts.add(p);
                specificity += p.specificity();
                boolean spaced = space();
                if (peek() == ',' || peek() == '{' || done()) break;
                if (peek() == '>') { take(); joins.add(Join.CHILD); space(); }
                else if (spaced && startCompound(peek())) joins.add(Join.DESCENDANT);
                else throw error("unsupported selector operator '" + peek() + "'");
            }
            return new Selector(List.copyOf(parts), List.copyOf(joins), specificity);
        }

        private Compound compound() {
            String tag = null;
            boolean found = false;
            if (peek() == '*') { take(); found = true; }
            else if (startName(peek())) { tag = name().toLowerCase(Locale.ROOT); found = true; }
            List<String> ids = new ArrayList<>();
            List<String> classes = new ArrayList<>();
            List<String> states = new ArrayList<>();
            while (peek() == '#' || peek() == '.' || peek() == ':' || css.startsWith("/*", index)) {
                if (css.startsWith("/*", index)) { comment(); continue; }
                if (ids.size() + states.size() + classes.size() >= 12) throw error("compound selector is too complex");
                char operator = take();
                String key = name();
                if (operator == '#') ids.add(key);
                else if (operator == '.') classes.add(key);
                else {
                    key = key.toLowerCase(Locale.ROOT);
                    if (!STATES.contains(key)) throw error("unsupported pseudo-class :" + key);
                    states.add(key);
                }
                found = true;
            }
            if (!found) throw error("expected a supported selector");
            return new Compound(tag, List.copyOf(ids), List.copyOf(classes), List.copyOf(states));
        }

        private List<Declaration> declarations() {
            List<Declaration> result = new ArrayList<>();
            space();
            while (peek() != '}') {
                if (done()) throw error("unterminated rule");
                if (peek() == ';') { take(); space(); continue; }
                if (result.size() >= MAX_DECLARATIONS) throw error("too many declarations");
                int keyLine = line, keyColumn = column;
                String name = name();
                String key = name.startsWith("--") ? name : name.toLowerCase(Locale.ROOT);
                space();
                if (peek() != ':') throw error("expected ':' after " + key);
                take();
                space();
                String value = value().strip();
                try {
                    if(key.startsWith("--")) {
                        if(!StyleTokens.name(key)) throw new IllegalArgumentException("invalid --token name");
                        if(tokenNames.add(key) && tokenNames.size()>StyleTokens.MAX_NAMES)
                            throw new IllegalArgumentException("more than "+StyleTokens.MAX_NAMES+" distinct tokens");
                        result.add(new Declaration(key,null,StyleTokens.parse(value),null));
                    } else result.addAll(StyleTokens.isReference(value)?reference(key,value):checked(key,value));
                }
                catch (IllegalArgumentException ex) { throw new StyleException(key + ": " + ex.getMessage(), keyLine, keyColumn); }
                if (peek() == ';') take();
                space();
            }
            take();
            return List.copyOf(result);
        }

        private String value() {
            StringBuilder sb = new StringBuilder();
            int parens = 0;
            while (!done()) {
                char c = peek();
                if (c == ';' || c == '}') {
                    if (parens != 0) throw error("unterminated function");
                    return sb.toString();
                }
                if (c == '{' || c == '\'' || c == '"' || c == '!' || c == '\\') throw error("unsupported declaration syntax");
                if (css.startsWith("/*", index)) { comment(); continue; }
                if (c == '(') parens++;
                if (c == ')') parens--;
                if (parens < 0 || parens > StyleTokens.MAX_NESTING+1) throw error("unsupported function nesting");
                sb.append(take());
                if (sb.length() > 200) throw error("declaration value is too long");
            }
            throw error("unterminated declaration");
        }

        private String name() {
            int start = index;
            if (!startName(peek())) throw error("expected a CSS identifier");
            take();
            while (startName(peek()) || (peek() >= '0' && peek() <= '9')) take();
            if (index - start > 100) throw error("identifier exceeds 100 characters");
            return css.substring(start, index);
        }
        private static boolean startName(char c) {
            return c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '_' || c == '-';
        }
        private static boolean startCompound(char c) { return startName(c) || c == '#' || c == '.' || c == ':' || c == '*'; }
    }
}
