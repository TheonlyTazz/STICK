package dev.stick.template;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Finds authored attributes without rendering template branches or evaluating expressions. */
final class TranslationRefs {
    private static final Set<String> ATTRS=Set.of("text-key","label-key","placeholder-key","help-key","field-error-key");
    private static final Pattern KEY=Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,127}");
    record Hit(int at,int singleExpression,String attribute,String key,String kind) {}
    private TranslationRefs() {}

    static List<Hit> read(String text,char marker) {
        var hits=new ArrayList<Hit>();
        int i=0;
        while(i<text.length()) {
            int open=text.indexOf('<',i);
            if(open<0 || open+1>=text.length()) break;
            i=open+1;
            if(text.startsWith("<!--",open) || text.startsWith("<![CDATA[",open) || text.startsWith("<?",open)) {
                String closer=text.startsWith("<!--",open) ? "-->" : text.startsWith("<?",open) ? "?>" : "]]>";
                int end=text.indexOf(closer,i);
                i=end<0 ? text.length() : end+closer.length();
                continue;
            }
            if(!asciiLetter(text.charAt(i))) continue;
            // Do not mistake text after a tag name for an attribute unless separated by space or a directive.
            while(i<text.length() && nameChar(text.charAt(i))) i++;
            if(i<text.length() && !space(text.charAt(i),marker)) continue;
            while(i<text.length()) {
                while(i<text.length() && space(text.charAt(i),marker)) i++;
                if(i==text.length() || !asciiLetter(text.charAt(i))) break;
                int at=i++;
                while(i<text.length() && nameChar(text.charAt(i))) i++;
                String attr=text.substring(at,i);
                while(i<text.length() && space(text.charAt(i),marker)) i++;
                if(i==text.length() || text.charAt(i)!='=') break;
                i++;
                while(i<text.length() && space(text.charAt(i),marker)) i++;
                if(i==text.length() || text.charAt(i)!='\'' && text.charAt(i)!='"') break;
                int end=text.indexOf(text.charAt(i),i+1);
                if(end<0) return List.copyOf(hits);
                if(ATTRS.contains(attr)) {
                    String value=text.substring(i+1,end);
                    String kind=value.indexOf(marker)>=0 ? "dynamic" :
                            literalKey(value) ? "literal" : "unsupported";
                    int single=value.length()==1 && value.charAt(0)==marker ? i+1 : -1;
                    hits.add(new Hit(at,single,attr,kind.equals("literal")?value:null,kind));
                }
                i=end+1;
                // Quoted values cannot introduce markup, even if an author wrote a raw '<' there.
                if(i<text.length() && !space(text.charAt(i),marker)) break;
            }
        }
        return List.copyOf(hits);
    }

    static boolean literalKey(String value) { return KEY.matcher(value).matches(); }

    private static boolean space(char ch,char marker) {
        return ch==marker || ch==' ' || ch=='\t' || ch=='\r' || ch=='\n';
    }
    private static boolean asciiLetter(char ch) {
        return ch>='a' && ch<='z' || ch>='A' && ch<='Z';
    }
    private static boolean nameChar(char ch) {
        return asciiLetter(ch) || ch>='0' && ch<='9' || ch=='_' || ch=='-' || ch=='.' || ch==':';
    }
}
