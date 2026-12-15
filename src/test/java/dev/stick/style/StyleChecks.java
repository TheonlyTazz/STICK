package dev.stick.style;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static dev.stick.style.StyleSheet.Element;

/** Dependency-free style contracts. Run the main class or the project's styleChecks task. */
public final class StyleChecks {
    private static int cases;
    private StyleChecks() {}

    public static void main(String[] args) {
        defaultsAndState();
        specificityAndOrder();
        pathCombinators();
        ancestorInteraction();
        matchScratch();
        declarationValidation();
        colors();
        immutability();
        bounds();
        styleCache();
        customProperties();
        focusedFieldInk();
        focusRing();
        System.out.println("STICK style checks passed (" + cases + " assertions)");
    }

    private static void focusRing() {
        var sheet=StyleSheet.parse("""
            .panel { --ring: #8af3ec; }
            button:selected { background-color: #514024; border-color: gold; }
            button:focus { focus-ring-color: var(--ring, white); }
            """);
        var panel=el("panel",null,Set.of("panel"));
        eq(sheet.resolve(List.of(panel,el("button",null,Set.of()))), Map.of(),"unfocused unselected remains unchanged");
        eq(sheet.resolve(List.of(panel,el("button",null,Set.of(),"selected"))), Map.of(
                "background-color","#514024", "border-color","gold"),"selected retains its face independently");
        eq(sheet.resolve(List.of(panel,el("button",null,Set.of(),"focus"))), Map.of(
                "focus-ring-color","#8af3ec"),"focus resolves its own color from ancestor tokens");
        eq(sheet.resolve(List.of(panel,el("button",null,Set.of(),"selected","focus"))), Map.of(
                "background-color","#514024", "border-color","gold","focus-ring-color","#8af3ec"),"focus and selection coexist");
        eq(sheet.resolve(List.of(el("button",null,Set.of(),"focus"))).get("focus-ring-color"), "white","token fallback");
        for (String value:List.of("transparent", "rgba(12, 14, 16, 0.6)", "999px")) {
            try { StyleSheet.parse("button:focus { focus-ring-color:"+value+" }"); throw new AssertionError("invalid ring "+value); }
            catch (StyleSheet.StyleException expected) {eq(expected.line(),1,"invalid ring reports source line");}
        }
        eq(StyleSheet.parse(".panel {--ring:transparent} button:focus {focus-ring-color:var(--ring)}")
                .resolve(List.of(panel,el("button",null,Set.of(),"focus"))), Map.of(), "invalid computed ring leaves native fallback");
    }

    private static void customProperties() {
        var root=el("panel","root",Set.of("theme"));
        var hovering=el("panel","root",Set.of("theme"),"hover");
        var nested=el("column",null,Set.of("quiet"));
        var leaf=el("button",null,Set.of("card"));
        var sheet=StyleSheet.parse("""
            .theme {
              --tone: #dde4ee;
              --cached-tone: var(--tone);
              --Tone: gold;
              --card-border: 1px solid rgb(0, 0, 255);
              --spacing: 5px;
              color: lime;
            }
            .theme:hover { --tone: #fbaf54; }
            .theme > .quiet { --tone: gray; }
            .quiet { --tone: orange; }
            .card {
              color: var(--tone, white);
              background-color: var(--cached-tone);
              border: var(--card-border);
              border-width: var(--spacing);
              width: var(--width, var(--missing, 90%));
              min-height: var(--spacing);
            }
            #rare { color: VAR(--Tone); }
            """);
        eq(sheet.resolve(List.of(root,leaf)),Map.of("color","#dde4ee","background-color","#dde4ee",
                "border-width","5px","border-color","rgb(0, 0, 255)","width","90%","min-height","5px"),
                "whole color, border, length and nested fallback substitute");
        eq(sheet.resolve(List.of(hovering,leaf)).get("color"),"#fbaf54","interaction changes inherited tokens");
        eq(sheet.inputSelectors(),new StyleSheet.InputSelectors(true,false,false,true),"state tokens propagate ancestor repaint");
        eq(sheet.resolve(List.of(hovering,nested,leaf)).get("color"),"gray","specific scoped override beats later rule");
        eq(sheet.resolve(List.of(hovering,nested,leaf)).get("background-color"),"#fbaf54",
                "alias computed before inheritance keeps parent's value");
        eq(sheet.resolve(List.of(nested,leaf)).get("color"),"orange","disconnected subtree uses its own scope");
        eq(sheet.resolve(List.of(root,el("button","rare",Set.of("card")))).get("color"),"gold","token names are case-sensitive");
        eq(sheet.resolve(List.of(leaf)),Map.of("color","white","width","90%"),"absent token uses fallback or widget default");
        eq(sheet.resolve(List.of(root)),Map.of("color","lime"),"custom names never leak into native output");
        eq(StyleSheet.parse("""
                .theme {--a: red}
                .quiet {--a:var(--b,var(--c));--b:var(--a);--c:var(--b);--d:var(--a,rgb(9,8,7))}
                .card {color:var(--a,blue);border-color:var(--c,green);background-color:var(--d)}
                """).resolve(List.of(root,nested,leaf)),Map.of("color","blue","border-color","green","background-color","rgb(9,8,7)"),
                "cycles through fallback invalidate all members and shadow inherited declarations");
        eq(StyleSheet.parse(".theme {--a: 5px}.card{color:red;color:var(--a,blue);width:var(--a)}")
                .resolve(List.of(root,leaf)),Map.of("width","5px"),"wrong-kind tokens never revive an earlier rule or use fallback");
        eq(StyleSheet.parse(".card {border:var(--none,none)}").resolve(List.of(leaf)),
                Map.of("border-width","0px","border-color","transparent"),"var shorthand can reset both longhands");
        eq(StyleSheet.parse(".card {color:var(--missing,rgb(9, 8, 7))}").resolve(List.of(leaf)).get("color"),
                "rgb(9, 8, 7)","RGB commas inside the fallback do not split arguments");
        for(String bad:List.of(".x {--: red}","a { color:var(red) }","a {--bad:url(example)}",
                "a { padding: var(--gap) 2px }","a { color:var(--tone,) }","a { cursor:var(--ignored) }",
                "a { color:rgb(var(--r),0,1) }")) {
            try { StyleSheet.parse(bad); throw new AssertionError("style lint accepted "+bad); }
            catch(StyleSheet.StyleException expected) { eq(expected.line(),1,"invalid token syntax reports source line"); }
        }
        for(int i=0;i<StyleSheet.CACHED_PATHS+72;i++) {
            var sibling=el("button","token-test-"+i,Set.of("card"));
            eq(sheet.resolve(List.of(root,sibling)).get("color"),"#dde4ee","siblings reuse the parent scope");
        }
        eq(sheet.cachedTokenScopeCount(),StyleSheet.CACHED_PATHS,"token scope cache has a hard cap");
        eq(sheet.resolve(List.of(hovering,nested,leaf)).get("background-color"),"#fbaf54","eviction preserves scope semantics");
        var many=new StringBuilder();
        for(int i=0;i<65;i++)many.append("a{--token").append(i).append(":red}");
        try {StyleSheet.parse(many.toString());throw new AssertionError("unbounded token names");}
        catch(StyleSheet.StyleException expected){eq(expected.line(),1,"distinct token names cap");}
    }

    private static void focusedFieldInk() {
        var sheet=StyleSheet.parse("""
            .form {--field-ink:#f4efff; --active-ink:#ff6abe}
            .form:focus-within {--field-ink:#b8c5dd}
            text-field {color:var(--field-ink)}
            text-field:focus {color:var(--active-ink)}
            text-field:disabled {color:#b7acc8}
            """);
        var form=el("panel",null,Set.of("form"));
        var within=el("panel",null,Set.of("form"),"focus-within");
        eq(sheet.resolve(List.of(form,el("text-field","query",Set.of()))).get("color"),"#f4efff","unfocused field returns baseline ink");
        eq(sheet.resolve(List.of(within,el("text-field","query",Set.of()))).get("color"),"#b8c5dd","ancestor input state can theme sibling ink");
        eq(sheet.resolve(List.of(within,el("text-field","query",Set.of(),"focus"))).get("color"),"#ff6abe","focused field resolves its own ink");
        eq(sheet.resolve(List.of(within,el("text-field","query",Set.of(),"disabled"))).get("color"),"#b7acc8","disabled field keeps authored readability");
    }

    private static void matchScratch() {
        var red = ".hit > .wrap .target { color: red; }";
        var miss = ".miss > .wrap .target { color: green; }";
        var blue = ".hit .target { width: 90%; }";
        var hit = el("panel", null, Set.of("hit"));
        var wrap = el("row", null, Set.of("wrap"));
        var breakLink = el("panel", null, Set.of());
        var target = el("text", null, Set.of("target"));
        for (String css : List.of(red + miss + blue, miss + red + blue, blue + miss + red)) {
            var sheet = StyleSheet.parse(css);
            eq(sheet.cascade(List.of(hit,wrap,target)), Map.of("color","red","width","90%"),
                "Alternating passes and early misses must not leave stale rows");
            eq(sheet.cascade(List.of(hit,breakLink,wrap,target)), Map.of("width","90%"),
                "An early missing child cannot become a descendant match");
            eq(sheet.resolve(List.of(wrap,target)), Map.of(), "Reuse remains local to each path");
        }
    }

    private static void ancestorInteraction() {
        var sheet=StyleSheet.parse("""
            .group > button { color: white; }
            .group:hover > button { color: gold; }
            .group:focus-within button { border-color: green; }
            button:focus { background-color: blue; }
            """);
        var group=el("panel",null,Set.of("group"),"hover","focus-within");
        var button=el("button",null,Set.of());
        eq(sheet.inputSelectors(),new StyleSheet.InputSelectors(true,true,true,true),"full selector plan");
        eq(sheet.resolve(List.of(group,button)),Map.of("border-color","green","color","gold"),"propagate ancestor input states");
        eq(sheet.resolve(List.of(group,el("button",null,Set.of(),"focus"))),
            Map.of("border-color","green","color","gold","background-color","blue"),"combine ancestor and direct focus");
        eq(sheet.resolve(List.of(el("panel",null,Set.of("group")),button)),Map.of("color","white"),"static state continues to match");
        eq(StyleSheet.parse(".group:hover button { color: white; }").inputSelectors(),
            new StyleSheet.InputSelectors(true,false,false,true),"ancestor hover needs lineage");
        eq(StyleSheet.parse(".group button:focus { color: white; }").inputSelectors(),
            new StyleSheet.InputSelectors(false,true,false,false),"leaf focus does not need live ancestor flags");
        eq(StyleSheet.parse(".group button:selected { color: white; }").inputSelectors(),
            new StyleSheet.InputSelectors(false,false,false,false),"selected is static model state");
    }

    private static Element el(String tag, String id, Set<String> classes, String... states) {
        return new Element(tag, id, classes, Set.of(states));
    }

    private static void styleCache() {
        var sheet=StyleSheet.parse("panel .row {color:red} .row:hover {color:gold} #specific {height:28px}");
        var panel=el("panel","root",Set.of());
        var first=el("button","specific",Set.of("row"));
        var mutable=new ArrayList<>(List.of(panel,first));
        var cold=sheet.resolve(mutable);
        if (cold != sheet.resolve(List.of(panel,first))) throw new AssertionError("Cache must reuse immutable output"); cases++;
        mutable.set(1,el("button","specific",Set.of("row"),"hover"));
        eq(sheet.resolve(mutable),Map.of("color","gold","height","28px"),"pseudo-state separates cache keys");
        eq(sheet.resolve(List.of(panel,first)),Map.of("color","red","height","28px"),"caller path can change without corrupting cached keys");
        eq(sheet.resolve(List.of(first)),Map.of("height","28px"),"different ancestors resolve separately");
        for (int i=0;i<StyleSheet.CACHED_PATHS+72;i++) sheet.resolve(List.of(panel,el("button","row-"+i,Set.of("row"))));
        eq(sheet.cachedPathCount(),StyleSheet.CACHED_PATHS,"cache eviction respects hard cap");
        int before=sheet.cachedPathCount();
        eq(sheet.resolve(List.of(panel,el("button","very-long-id".repeat(200),Set.of("row")))).get("color"),"red","oversized path is still resolved");
        eq(sheet.cachedPathCount(),before,"oversized path does not displace normal entries");
        eq(sheet.resolve(List.of(panel,first)),cold,"evicted declarations resolve identically");
        eq(StyleSheet.parse("panel .row {color:blue}").resolve(List.of(panel,first)).get("color"),"blue","replacement theme has independent cache");
    }

    private static void defaultsAndState() {
        var sheet = StyleSheet.parse("""
            /* canonical Sass output */
            .alias-editor {
              background-color: #1b1826;
              padding: 8px 10px 12px 10px;
            }
            .alias-editor .result { color: white; width: 100%; }
            .alias-editor .result:hover { background-color: #302940; }
            .alias-editor .result:selected { border: 1px solid #ffd479; }
            .alias-editor .result:focus { border-width: 2px; }
            .alias-editor .result:disabled { opacity: .42; }
            toggle:checked { color: lime; }
            text-field { border-color: green; }
            text-field:invalid { border-color: red; }
            text-field:invalid:focus { border-width: 2px; }
            """);
        Element root = el("panel", null, Set.of("alias-editor"));
        eq(sheet.resolve(List.of(root)), Map.of("background-color", "#1b1826", "padding", "8px 10px 12px 10px"), "root styling");
        eq(sheet.resolve(List.of(root, el("button", null, Set.of("result")))),
            Map.of("color", "white", "width", "100%"), "default rule, without parent inheritance");
        eq(sheet.resolve(List.of(root, el("BUTTON", null, Set.of("result"), "hover", "selected", "focus", "disabled"))),
            Map.of("color", "white", "width", "100%", "background-color", "#302940", "border-color", "#ffd479", "border-width", "2px", "opacity", ".42"),
            "compound pseudo-classes combine, shorthand participates in cascade");
        eq(sheet.resolve(List.of(el("toggle", null, Set.of(), "checked"))), Map.of("color", "lime"), "checked pseudo-class");
        eq(sheet.resolve(List.of(el("text-field",null,Set.of(),"invalid","focus"))),
            Map.of("border-color","red","border-width","2px"),"invalid and focus compose");
        eq(sheet.resolve(List.of(el("text-field",null,Set.of(),"focus"))),
            Map.of("border-color","green"),"fresh valid input clears invalid styling");
    }

    private static void specificityAndOrder() {
        var sheet = StyleSheet.parse("""
            * { color: black; }
            #save { color: red; width: auto; }
            .primary, .secondary { color: green; height: 28px }
            button.primary { color: blue; }
            .primary { color: orange; }
            button.primary { color: gold; gap: .5px; gap: 1px; }
            """);
        eq(sheet.resolve(List.of(el("button", "save", Set.of("primary")))).get("color"), "red", "ID beats later classes");
        eq(sheet.resolve(List.of(el("button", null, Set.of("primary")))), Map.of("color","gold","height","28px","gap","1px"),
            "type + class specificity, later equal specificity, and last declaration");
        eq(sheet.resolve(List.of(el("button", "Save", Set.of("secondary")))), Map.of("color", "green", "height", "28px"), "grouped selectors and case-sensitive IDs");
        eq(sheet.resolve(List.of(el("text", null, Set.of("Secondary")))), Map.of("color", "black"), "case-sensitive classes");
        eq(StyleSheet.parse("a { border: none; }").resolve(List.of(el("a", null, Set.of()))),
            Map.of("border-width", "0px", "border-color", "transparent"), "none resets both longhands");
    }

    private static void pathCombinators() {
        var sheet = StyleSheet.parse("""
            .root > .wrapper .target { color: red; }
            .root > .target { color: blue; }
            .root .target { width: 90%; }
            .root .middle > .target { height: 20px; }
            """);
        var root = el("panel", null, Set.of("root"));
        var wrapper = el("panel", null, Set.of("wrapper"));
        var middle = el("row", null, Set.of("middle"));
        var target = el("text", null, Set.of("target"));
        eq(sheet.resolve(List.of(root, target)), Map.of("color", "blue", "width", "90%"), "direct child");
        eq(sheet.resolve(List.of(root, wrapper, middle, wrapper, target)), Map.of("color", "red", "width", "90%"),
            "descendant needs non-nearest wrapper when only its ancestor meets the child condition");
        eq(sheet.resolve(List.of(root, wrapper, middle, wrapper, middle, target)), Map.of("color", "red", "width", "90%", "height", "20px"),
            "mixed prefix and direct parent");
        eq(sheet.resolve(List.of(target)), Map.of(), "scoped selectors do not leak");
        eq(sheet.resolve(List.of()), Map.of(), "empty UI path");
    }

    private static void declarationValidation() {
        eq(StyleSheet.parse("\ufeff/* start */ @charset \"UTF-8\"; A/**/.one { color: rgb(25 80 120 / 50%); }")
            .resolve(List.of(el("a", null, Set.of("one")))).get("color"), "rgb(25 80 120 / 50%)", "charset, comments and trimmed values");
        var checked = StyleSheet.parse("a {padding: 0 2px; min-width: 2.5%; max-height: 80%; align-items: flex-start; justify-content: space-between}");
        eq(checked.resolve(List.of(el("a", null, Set.of()))).get("align-items"), "flex-start", "aligned layout keywords");
        var fill = StyleSheet.parse("scroll-list { --body: fill; height: var(--body); min-height: 20px; }");
        eq(fill.resolve(List.of(el("scroll-list", null, Set.of()))).get("height"), "fill", "native window fill");
        reject("a { width: fill; }", "expected logical px");
        reject("a { min-height: fill; }", "expected logical px");
        var err = reject("a {\n  display: grid;\n}", "unsupported property");
        eq(err.line(), 2, "diagnostic line");
        eq(err.column(), 3, "diagnostic column");
        reject("a:hover + b { color: white; }", "unsupported selector operator");
        reject("a:not(.x) { color: white; }", "unsupported pseudo-class");
        reject("a { &.b { color: white; } }", "expected a CSS identifier");
        reject("a { color: url(https://example.test/a); }", "color must be");
        reject("a { color: red !important; }", "unsupported declaration syntax");
        reject("a { padding: 8px 5%; }", "expected logical px");
        reject("a {width: 101%;}", "between 0 and");
        reject("a { width: 12em; }", "expected logical px");
        reject("a { gap: -1px; }", "expected logical px");
        reject("a { background-motion: jiggle; }", "aurora or none");
        reject("a { motion-period: 80ms; }", "4000ms to 20000ms");
        reject("a { motion-period: 60000ms; }", "4000ms to 20000ms");
        var bloom=StyleSheet.parse("a { --shift: 7600ms; background-motion: aurora; motion-period: var(--shift); motion-color:#33ffd992; }");
        eq(bloom.resolve(List.of(el("a",null,Set.of()))),Map.of("background-motion","aurora","motion-period","7600ms","motion-color","#33ffd992"),
            "bounded opt-in motion supports tokens");
        reject("a { border-radius: 13px; }", "0px to 12px");
        reject("a { border-radius: 50%; }", "0px to 12px");
        reject("text-field { placeholder-color: transparent; }", "opaque placeholder color");
        reject("text-field { placeholder-color: rgba(200, 200, 200, 0.5); }", "opaque placeholder color");
        var hints=StyleSheet.parse("panel { --hint: #d0d0d0; } text-field { placeholder-color: var(--hint); color: white; }"
                + " text-field:hover { placeholder-color: #ffffff; }");
        var parent=el("panel",null,Set.of());
        eq(hints.resolve(List.of(parent,el("text-field",null,Set.of()))),
                Map.of("placeholder-color","#d0d0d0","color","white"),"hint resolves a scoped token without altering field ink");
        eq(hints.resolve(List.of(parent,new StyleSheet.Element("text-field",null,Set.of(),Set.of("hover")))),
                Map.of("placeholder-color","#ffffff","color","white"),"live hover can override hint color only");
        var badHint=StyleSheet.parse("text-field { --hint: transparent; placeholder-color: var(--hint); }");
        eq(badHint.resolve(List.of(el("text-field",null,Set.of()))),Map.of(),"wrong-type token falls back to native hint");
        reject("a { font-family: Verdana; }", "namespaced Minecraft font id");
        reject("a { font-family: example:x//y; }", "namespaced Minecraft font id");
        var glass=StyleSheet.parse("a { --corner: 9px; border-radius: var(--corner); font-family: demo:noto; backdrop-color:#10102077; }");
        eq(glass.resolve(List.of(el("a",null,Set.of()))),Map.of("border-radius","9px","font-family","demo:noto","backdrop-color","#10102077"),
            "paint tokens support curvature, a resource font and backdrop alpha");
        eq(StyleSheet.parse("panel { --ink-shadow: none; } panel text { text-shadow: var(--ink-shadow); }")
                .resolve(List.of(el("panel",null,Set.of()),el("text",null,Set.of()))).get("text-shadow"),"none","inventory text can opt out of shadows using a scoped token");
        reject("a { text-shadow: 1px 2px black; }", "expected text-shadow: none");
        var truncation=StyleSheet.parse("panel { --overflow: ellipsis; } text.caption { text-overflow: var(--overflow); } text.full { text-overflow: clip; }");
        var panel=el("panel",null,Set.of());
        eq(truncation.resolve(List.of(panel,el("text",null,Set.of("caption")))).get("text-overflow"),"ellipsis",
            "wrapped caption can opt into native ellipsis with a style token");
        eq(truncation.resolve(List.of(panel,el("text",null,Set.of("caption","full")))).get("text-overflow"),"clip",
            "later selector can restore clipping");
        reject("text { text-overflow: fade; }", "expected text-overflow: clip or ellipsis");

        reject("a { opacity: 1.2; }", "expected a value between");
        reject("a { border: 1px dashed #fff; }", "expected border:");
        reject("a { color: #aaabbbzzz; }", "invalid hex color");
        reject("a { color: rgb(1,2,3; }", "unterminated function");
        reject("a { color: red;", "unterminated rule");
        reject("a { color: red", "unterminated declaration");
        reject("/* left open", "unterminated comment");
        reject("a, { color: red; }", "expected a supported selector");
    }

    private static void colors() {
        eq(StyleSheet.argb("#abc"), 0xffaabbcc, "3-digit color");
        eq(StyleSheet.argb("#abc8"), 0x88aabbcc, "4-digit color");
        eq(StyleSheet.argb("#12345678"), 0x78123456, "8-digit CSS hex is RRGGBBAA, not ARGB");
        eq(StyleSheet.argb("rgb(255, 0, 0)"), 0xffff0000, "legacy RGB");
        eq(StyleSheet.argb("rgb(100% 0% 50% / 25%)"), 0x40ff0080, "modern RGB and percentages");
        eq(StyleSheet.argb("rgba(0, 255, 128, .5)"), 0x8000ff80, "legacy alpha");
        eq(StyleSheet.argb("transparent"), 0, "transparent");
        eq(StyleSheet.argb("WHITE"), 0xffffffff, "case-insensitive basic keyword");
    }

    private static void immutability() {
        var classes = new HashSet<String>();
        classes.add("x");
        var el = el("text", null, classes);
        classes.clear();
        eq(el.classes(), Set.of("x"), "element snapshots selector data");
        var result = StyleSheet.parse(".x {color: red}").resolve(List.of(el));
        try { result.put("color", "white"); throw new AssertionError("style result is mutable"); }
        catch (UnsupportedOperationException expected) { cases++; }
    }

    private static void bounds() {
        reject(" ".repeat(131_073), "exceeds");
        reject("a { color: white; } ".repeat(513), "too many selectors");
        reject(".a ".repeat(17) + "{ color: white; }", "selector is too deep");
        reject("." + "a".repeat(101) + "{ color: white; }", "identifier exceeds");
        reject("a {" + "color: white;".repeat(65) + "}", "too many declarations");
        var path = new ArrayList<Element>();
        for (int n = 0; n < 129; n++) path.add(el("a", null, Set.of()));
        try { StyleSheet.parse("a {color:white}").resolve(path); throw new AssertionError("accepted too-deep path"); }
        catch (IllegalArgumentException expected) { cases++; }
    }

    private static StyleSheet.StyleException reject(String input, String detail) {
        try {
            StyleSheet.parse(input);
            throw new AssertionError("accepted invalid stylesheet: " + input.substring(0, Math.min(80, input.length())));
        } catch (StyleSheet.StyleException e) {
            if (!e.getMessage().contains(detail)) throw new AssertionError("expected " + detail + ", got " + e.getMessage(), e);
            cases++;
            return e;
        }
    }

    private static void eq(Object actual, Object expected, String description) {
        if (!Objects.equals(actual, expected)) throw new AssertionError(description + ": expected " + expected + ", got " + actual);
        cases++;
    }
}
