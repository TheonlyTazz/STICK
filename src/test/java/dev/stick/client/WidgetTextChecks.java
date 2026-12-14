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
        var ordered=Map.of("text-key","stick.demo.alias.saved","text-arg-1",":@demo%2$s:","text-arg-2","<Apfel>");
        WidgetTextKeys.validate("text",ordered,"%1$s -> %2$s",false);
        expect(WidgetTextKeys.resolve(ordered,"text-key","%1$s -> %2$s",(k,f)->"%2$s als %1$s gespeichert")
                .equals("<Apfel> als :@demo%2$s: gespeichert"));
        expect(WidgetTextKeys.resolve(ordered,"text-key","%s -> %s",(k,f)->"Falsch %3$s")
                .equals(":@demo%2$s: -> <Apfel>"));
        expect(WidgetTextKeys.resolve(ordered,"text-key","%s %% %s",(k,f)->null)
                .equals(":@demo%2$s: % <Apfel>"));
        expect(WidgetTextKeys.resolve(attrs,"text-key","literal",(k,f)->"50% done").equals("50% done"));
        reject("text",Map.of("text-arg-1","x"),"fallback",false);
        reject("text",Map.of("text-key","mod.text","text-arg-2","x"),"%2$s",false);
        reject("text",Map.of("text-key","mod.text","text-arg-5","x"),"%s",false);
        reject("text",Map.of("text-key","mod.text","text-arg-1","x".repeat(257)),"%s",false);
        reject("text",Map.of("text-key","mod.text","text-arg-1","x"),"%d",false);
        var repeated=Map.of("text-key","mod.text","text-arg-1","a".repeat(255));
        expect(WidgetTextKeys.resolve(repeated,"text-key","literal %s",(k,f)->"%s"+"%1$s".repeat(20)).length()==1024);
        expect(WidgetTextKeys.resolve(repeated,"text-key","literal %s",(k,f)->"%1$s".repeat(20)+"%9$s")
                .equals("literal "+"a".repeat(255)));
        var tip=Map.of("help","Activate %s","help-key","mod.help","help-arg-1","West");
        WidgetTextKeys.validate("button",tip,"Signal",false);
        expect(WidgetTextKeys.resolve(tip,"help-key","Activate %s",(k,f)->"%s aktivieren").equals("West aktivieren"));
        expect(WidgetTextKeys.resolve(tip,"help-key","Activate %s",(k,f)->"%2$s").equals("Activate West"));
        WidgetTextKeys.validate("text-field",Map.of("help","Search by ID."),"",false);
        WidgetTextKeys.validate("widget",Map.of("help","Activate signal.","action","test"),"",false);
        reject("widget",Map.of("help","Not interactive"),"",false);
        reject("text",Map.of("help","Not interactive"),"",false);
        reject("button",Map.of("help","x".repeat(1025)),"",false);
        reject("button",Map.of("help-key","mod.help"),"",false);
        reject("button",Map.of("help-arg-1","no key","help","Fallback"),"",false);
        var field=Map.of("field-error","Range: %s max","field-error-key","mod.err","field-error-arg-1","64");
        WidgetTextKeys.validate("text-field",field,"",false);
        expect(WidgetTextKeys.hasFieldError(field));
        expect(!WidgetTextKeys.hasFieldError(Map.of()));
        expect(!WidgetTextKeys.hasFieldError(Map.of("field-error","  ")));
        String translated=WidgetTextKeys.resolve(field,"field-error-key","Range: %s max",(k,f)->"Höchstens %s");
        expect(WidgetTextKeys.fieldNarration("Reichweite",translated).equals("Reichweite: Höchstens 64"));
        expect(WidgetTextKeys.fieldNarration("Range","").equals("Range"));
        expect(WidgetTextKeys.resolve(field,"field-error-key","Range: %s max",(k,f)->"%2$s").equals("Range: 64 max"));
        reject("button",Map.of("field-error","Wrong target"),"",false);
        reject("text-field",Map.of("field-error","x".repeat(1025)),"",false);
        reject("text-field",Map.of("field-error"," ", "field-error-key","mod.err"),"",false);
        reject("text-field",Map.of("field-error-arg-1","64"),"",false);
        System.out.println("STICK widget localization checks passed (49 contracts)");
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
