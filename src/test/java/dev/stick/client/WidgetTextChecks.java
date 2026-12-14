package dev.stick.client;

import java.util.Map;

public final class WidgetTextChecks {
    public static void main(String[] args) {
        var attrs=Map.of("text-key","stick.demo.alias.title");
        WidgetTextKeys.validate("text",attrs,"Add an alias",false);
        WidgetTextKeys.validate("button",attrs,"Add an alias",false);
        WidgetTextKeys.validate("text-field",Map.of("label-key","mod.input.label","label","Input",
                "placeholder-key","mod.input.hint","placeholder","Type"),"",false);
        expect(WidgetTextKeys.resolve(attrs,"text-key","fallback",(k,f)->k).equals("stick.demo.alias.title"));
        expect(WidgetTextKeys.resolve(attrs,"text-key","fallback",(k,f)->" ").equals("fallback"));
        expect(WidgetTextKeys.resolve(attrs,"text-key","fallback",(k,f)->null).equals("fallback"));
        expect(WidgetTextKeys.resolve(Map.of(),"text-key","literal",(k,f)->{throw new AssertionError();}).equals("literal"));
        var capped=WidgetTextKeys.resolve(attrs,"text-key","fallback",(k,f)->"a".repeat(1023)+"🍎z");
        expect(capped.length()==1023 && capped.endsWith("a"));
        reject("row",attrs,"fallback",false);
        reject("button",attrs,"fallback",true);
        reject("text",attrs," ",false);
        reject("text",Map.of("text-key","mod.bad key"),"fallback",false);
        reject("text",Map.of("text-key","x".repeat(129)),"fallback",false);
        reject("text-field",Map.of("label-key","mod.label"),"",false);
        reject("button",Map.of("placeholder-key","mod.hint","placeholder","Type"),"",false);
        reject("widget",Map.of("label-key","mod.label","label","Map"),"",false);
        System.out.println("STICK widget localization checks passed (16 contracts)");
    }
    private static void expect(boolean ok) {
        if(!ok) throw new AssertionError("Unexpected localized text");
    }
    private static void reject(String tag,Map<String,String> attrs,String text,boolean children) {
        try {
            WidgetTextKeys.validate(tag,attrs,text,children);
            throw new AssertionError("Accepted invalid translation annotation");
        } catch(IllegalArgumentException expected) { }
    }
}
