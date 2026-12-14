package dev.stick.tool;

import java.util.HashSet;
import java.util.Set;

/** Minimal strict reader for Minecraft language assets: a flat JSON object of string values. */
final class LanguageCatalog {
    private final String text;
    private int at;
    private LanguageCatalog(String text) { this.text=text; }

    static Set<String> nonblankKeys(String text) {
        var in=new LanguageCatalog(text);
        var seen=new HashSet<String>();
        var nonblank=new HashSet<String>();
        in.need('{');
        if(!in.take('}')) {
            do {
                String key=in.string();
                if(!seen.add(key)) throw in.bad("Duplicate translation key");
                in.need(':');
                if(!in.string().isBlank()) nonblank.add(key);
            } while(in.take(','));
            in.need('}');
        }
        in.whitespace();
        if(in.at!=in.text.length()) throw in.bad("Unexpected content after language object");
        return nonblank;
    }

    private String string() {
        need('"');
        var out=new StringBuilder();
        while(at<text.length()) {
            char c=text.charAt(at++);
            if(c=='"') return out.toString();
            if(c<32) throw bad("Unescaped control character in JSON string");
            if(c!='\\') {
                out.append(c);
                continue;
            }
            if(at>=text.length()) break;
            out.append(switch(text.charAt(at++)) {
                case '"','\\','/' -> text.charAt(at-1);
                case 'b' -> '\b';
                case 'f' -> '\f';
                case 'n' -> '\n';
                case 'r' -> '\r';
                case 't' -> '\t';
                case 'u' -> unicodeUnit();
                default -> throw bad("Unsupported JSON escape");
            });
        }
        throw bad("Unclosed JSON string");
    }

    private char unicodeUnit() {
        if(at+4>text.length()) throw bad("Incomplete Unicode escape");
        int value=0;
        for(int i=0;i<4;i++) {
            char c=text.charAt(at++);
            int digit=c>='0'&&c<='9' ? c-'0' : c>='a'&&c<='f' ? c-'a'+10 : c>='A'&&c<='F' ? c-'A'+10 : -1;
            if(digit<0) throw bad("Invalid Unicode escape");
            value=value*16+digit;
        }
        return (char)value;
    }

    private void whitespace() {
        while(at<text.length()) {
            char c=text.charAt(at);
            if(c!=' ' && c!='\t' && c!='\n' && c!='\r') break;
            at++;
        }
    }
    private boolean take(char ch) {
        whitespace();
        if(at>=text.length() || text.charAt(at)!=ch) return false;
        at++;
        return true;
    }
    private void need(char ch) { if(!take(ch)) throw bad("Expected '"+ch+"'"); }
    private IllegalArgumentException bad(String why) { return new IllegalArgumentException(why+" at character "+(at+1)); }
}
