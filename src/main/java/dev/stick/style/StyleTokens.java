package dev.stick.style;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** CSS-shaped whole-value substitutions for STICK's bounded native stylesheet subset. */
final class StyleTokens {
    private static final Pattern NAME = Pattern.compile("--[A-Za-z_][A-Za-z0-9_-]{0,62}");
    private static final Pattern WORDS = Pattern.compile("[#.%A-Za-z0-9_\\s-]+");
    private static final Pattern RGB = Pattern.compile("(?:[0-9.]+(?:px)?\\s+solid\\s+)?rgba?\\([0-9.%+/,\\s-]+\\)",Pattern.CASE_INSENSITIVE);
    static final int MAX_NESTING = 8;
    static final int MAX_NAMES = 64;

    private StyleTokens() {}

    static boolean name(String s) { return NAME.matcher(s).matches(); }

    sealed interface Value permits Literal, Reference {
        default String read(java.util.function.Function<String,String> token) {
            return switch(this) {
                case Literal var -> var.text;
                case Reference var -> {
                    String value=token.apply(var.name);
                    yield value!=null || var.fallback==null ? value : var.fallback.read(token);
                }
            };
        }
    }

    private record Literal(String text) implements Value {}
    private record Reference(String name,Value fallback) implements Value {}

    static boolean isReference(String text) { return text.regionMatches(true,0,"var(",0,4); }

    static Value parse(String text) { return parse(text,0); }

    private static Value parse(String text,int depth) {
        if(text.isEmpty()) throw new IllegalArgumentException("missing token value");
        if(depth>MAX_NESTING) throw new IllegalArgumentException("var() nesting exceeds "+MAX_NESTING);
        if(!isReference(text)) {
            if(!WORDS.matcher(text).matches() && !RGB.matcher(text).matches())
                throw new IllegalArgumentException("expected a literal style value or an entire var() reference");
            return new Literal(text);
        }
        int comma=-1, level=1;
        for(int i=4;i<text.length();i++) {
            char c=text.charAt(i);
            if(c=='(') level++;
            else if(c==')') {
                if(--level==0 && i!=text.length()-1)
                    throw new IllegalArgumentException("var() must be the entire value");
            } else if(c==',' && level==1 && comma<0) comma=i;
        }
        if(level!=0) throw new IllegalArgumentException("unterminated var()");
        int end=text.length()-1;
        String token=text.substring(4,comma>=0?comma:end).strip();
        if(!name(token)) throw new IllegalArgumentException("var() requires a valid --token name");
        return new Reference(token,comma<0?null:parse(text.substring(comma+1,end).strip(),depth+1));
    }

    /** Inherit already-computed token values, not raw expressions from the ancestor. */
    static Map<String,String> scope(Map<String,String> parent,Map<String,Value> local) {
        if(local.isEmpty()) return parent;
        var resolver=new Resolver(parent,local);
        for(String name:local.keySet())
            if(resolver.reachesItself(name)) resolver.cyclic.add(name);
        var values=new HashMap<>(parent);
        for(String name:local.keySet()) {
            String result=resolver.resolve(name);
            if(result==null) values.remove(name);
            else values.put(name,result);
        }
        return Map.copyOf(values);
    }

    private static final class Resolver {
        private final Map<String,String> parent;
        private final Map<String,Value> local;
        private final Set<String> cyclic=new HashSet<>();
        private final Map<String,String> computed=new HashMap<>();

        Resolver(Map<String,String> parent,Map<String,Value> local) {
            this.parent=parent;
            this.local=local;
        }
        boolean reachesItself(String name) {
            return reaches(local.get(name),name,new HashSet<>());
        }
        private boolean reaches(Value expr,String target,Set<String> visited) {
            for(Value value=expr; value instanceof Reference ref; value=ref.fallback) {
                if(ref.name.equals(target)) return true;
                if(visited.add(ref.name) && reaches(local.get(ref.name),target,visited)) return true;
            }
            return false;
        }
        String resolve(String name) {
            if(!local.containsKey(name)) return parent.get(name);
            if(cyclic.contains(name)) return null;
            if(computed.containsKey(name)) return computed.get(name);
            String value=local.get(name).read(this::resolve);
            computed.put(name,value);
            return value;
        }
    }
}
