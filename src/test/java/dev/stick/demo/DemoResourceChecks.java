package dev.stick.demo;

import dev.stick.style.StyleSheet;
import dev.stick.template.TemplateEngine;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class DemoResourceChecks {
    public static void main(String[] args) {
        var entry=Map.of("id","minecraft:enchanted_golden_apple","name","Enchanted Golden Apple");
        var data=new LinkedHashMap<String,Object>();
        data.put("alias","@gap");data.put("query","apple");data.put("matchesCount",1);
        data.put("matches",List.of(entry));data.put("selected",entry); data.put("page",Map.of("pages",1));
        data.put("canSave",true);data.put("savedCount",0);data.put("savedNotice",Map.of());
        var engine=new TemplateEngine(id->read(id,".stick"));
        var tree=engine.render("stick:demo/alias",data);
        assertValue(tree.tag().equals("panel"),"inherits demo shell");
        assertValue(find(tree,"alias").attrs().get("value").equals("@gap"),"includes editable alias");
        assertValue(find(tree,"minecraft:enchanted_golden_apple").attrs().get("selected").equals("true"),"selected item stable key");
        assertValue(find(tree,"save").attrs().get("disabled").equals("false"),"valid alias can save");
        data.put("selected",null);data.put("canSave",false);data.put("matches",List.of());data.put("matchesCount",0);
        tree=engine.render("stick:demo/alias",data);
        assertValue(find(tree,"save").attrs().get("disabled").equals("true"),"save gated until selection");
        assertValue(contains(tree,"No matching items"),"empty result visible");
        var style=StyleSheet.parse(read("stick:demo/alias",".css"));
        var element=new StyleSheet.Element("button","",Set.of("result"),Set.of("selected"));
        assertValue(style.resolve(List.of(element)).get("border-color").equals("#ffd479"),"compiled Sass selected styling");
        engine.validate("stick:demo/map");
        var east=Map.of("id","east","label","East center","blocked",true);
        var west=Map.of("id","west","label","West north","blocked",false);
        var blocked=engine.render("stick:demo/map",Map.of("selected",east,"shelves",List.of(east,west),"activeCount",1,"blockedCount",1));
        assertValue(find(blocked,"map").attrs().get("selected").equals("east"),"custom map remains selected by its stable key");
        assertValue(tone(blocked,"SELECTED SHELF").equals("muted"),"status label uses its default tone");
        assertValue(tone(blocked,"BLOCKED").equals("warn"),"shared label renders blocked status");
        assertValue(contains(blocked,"East center") && contains(blocked,"Amethyst Block"),
                "detail fragment reads selected map fields and renders blocked content");
        assertValue(tone(blocked,"1 active").equals("good") && tone(blocked,"1 blocked").equals("warn"),"footer uses the same component");
        var active=engine.render("stick:demo/map",Map.of("selected",west,"shelves",List.of(west,east),"activeCount",1,"blockedCount",1));
        assertValue(tone(active,"ACTIVE").equals("good"),"changing shelf updates the status tone");
        assertValue(find(active,"shelves").children().getFirst().children().size()==2,"batched layout places two normal rows in one group");
        assertValue("grid".equals(find(active,"shelves").attrs().get("navigation")),"two-column shelf list opts into directional focus");
        assertValue(find(active,"shelves").children().getFirst().children().getFirst().attrs().get("key").equals("east"),
                "shelf picker sorts presentation order without rewriting keys");
        assertValue(find(active,"west").attrs().get("selected").equals("true"),"shelf list stays in sync");
        var filtered=engine.render("stick:demo/map",Map.of("selected",west,"shelves",List.of(east,west),
                "activeCount",1,"blockedCount",1,"blockedOnly",true));
        assertValue(find(filtered,"shelves-blocked")!=null && find(filtered,"shelves")==null,"filter resets scroll identity");
        assertValue(find(filtered,"west")==null && find(filtered,"east").attrs().get("arg").equals("east"),"display filter preserves stable action keys");
        assertValue(find(filtered,"east").text().equals("East center [blocked]"),"mapped row marks the blocked shelf without changing its action ID");
        assertValue(find(filtered,"map").attrs().get("selected").equals("west"),"filtered list never changes selection by itself");
        assertValue(find(filtered,"blocked-only").attrs().get("checked").equals("true"),"toggle announces its checked state");
        var noBlocked=engine.render("stick:demo/map",Map.of("selected",west,"shelves",List.of(west),
                "activeCount",1,"blockedCount",0,"blockedOnly",true));
        assertValue(contains(noBlocked,"No blocked shelves"),"blocked-only filter has an empty state");
        assertValue(tone(noBlocked,"0 blocked").equals("muted"),"blocked badge only warns when some shelves are blocked");
        data.put("query","slab");data.put("matches",List.of(entry));data.put("matchesCount",51);
        data.put("page",Map.of("first",49,"last",51,"pages",5,"previous",true,"next",false,"revision",9));
        var lastPage=engine.render("stick:demo/alias",data);
        assertValue(hasTranslation(lastPage,"stick.demo.alias.range",Map.of("text-arg-1","49","text-arg-2","51","text-arg-3","51")),
                "pager binds the real result range as plain locale arguments");
        data.put("savedNotice",Map.of("alias",":@gap:","item","Enchanted Golden Apple"));
        assertValue(hasTranslation(engine.render("stick:demo/alias",data),"stick.demo.alias.saved",
                Map.of("text-arg-1",":@gap:","text-arg-2","Enchanted Golden Apple")),"save announcement binds literal inputs independently");
        data.put("savedNotice",Map.of());
        assertValue(find(lastPage,"previous").attrs().get("disabled").equals("false"),"last page can go backward");
        assertValue(find(lastPage,"next").attrs().get("disabled").equals("true"),"last page cannot advance");
        assertValue(find(lastPage,"results-9")!=null,"page revision resets the list's scroll identity");
        assertValue(!find(lastPage,"results-9").attrs().containsKey("navigation"),"one-column alias results retain legacy navigation");
        assertValue(find(lastPage,"alias").attrs().get("submit").equals("save"),"Alias Enter points to the visible Save button key");
        assertValue(!find(lastPage,"query").attrs().containsKey("submit"),"typing a search never submits the alias");
        var idsOn=find(lastPage,"toggle-ids");
        assertValue(idsOn.attrs().get("checked").equals("true") && idsOn.text().equals("IDs: on"),"ID display defaults on");
        assertValue(contains(lastPage,"minecraft:enchanted_golden_apple"),"on state displays the registry ID");
        data.put("showIds",false);
        var idsOff=engine.render("stick:demo/alias",data);
        assertValue(find(idsOff,"toggle-ids").attrs().get("checked").equals("false"),"controller can uncheck the native toggle");
        assertValue(find(idsOff,"toggle-ids").text().equals("IDs: off") && !contains(idsOff,"minecraft:enchanted_golden_apple"),"IDs disappear, not the item");
        assertValue(find(idsOff,"minecraft:enchanted_golden_apple")!=null,"toggle preserves row key and position");
        var stone=engine.render("stick:demo/stone",Map.of(
            "caption","Lantern","draft","<night>","error","Try again","canSave",false));
        var field=find(stone,"name");
        assertValue(field.attrs().get("label").equals("Display name"),"Stone labels native input");
        assertValue(field.attrs().get("value").equals("<night>"),"Stone passes text without creating markup");
        assertValue(field.attrs().get("field-error").equals("Try again"),"Stone conveys errors to native narration");
        assertValue(field.attrs().get("submit").equals("save"),"Stone uses explicit enter target");
        assertValue(find(stone,"save").attrs().get("disabled").equals("true"),"Stone gates primary action");
        var palette=StyleSheet.parse(read("stick:themes/stone",".css"));
        var root=new StyleSheet.Element("panel","",Set.of("stone"),Set.of());
        var disabled=new StyleSheet.Element("button","",Set.of("stone-primary"),Set.of("disabled","hover"));
        assertValue(palette.resolve(List.of(root,disabled)).get("background-color").equals("#b7b7b7"),
            "Stone disabled treatment wins over primary hover");
        var invalid=new StyleSheet.Element("text-field","",Set.of(),Set.of("invalid","focus"));
        assertValue(palette.resolve(List.of(root,invalid)).get("border-color").equals("#ac4635"),
            "Stone focused field retains validation emphasis");
        assertValue(!palette.resolve(List.of(disabled)).containsKey("background-color"),"Stone does not leak to other screens");
        assertValue(hintContrast(palette,root,Set.of())>=4.5,"Stone empty hint meets the normal-text contrast target");
        assertValue(hintContrast(palette,root,Set.of("disabled"))>=4.5,"Stone disabled hint remains legible");
        assertValue(!palette.resolve(List.of(invalid)).containsKey("placeholder-color"),"unstyled controls retain their native hint style");
        System.out.println("STICK: 46 bundled demo asset checks passed");
    }
    private static double hintContrast(StyleSheet style,StyleSheet.Element root,Set<String> states) {
        var fields=style.resolve(List.of(root,new StyleSheet.Element("text-field","",Set.of(),states)));
        double fg=luminance(StyleSheet.argb(fields.get("placeholder-color")));
        double bg=luminance(StyleSheet.argb(fields.get("background-color")));
        return (Math.max(fg,bg)+0.05)/(Math.min(fg,bg)+0.05);
    }
    private static double luminance(int color) {
        return 0.2126*linear(color>>>16)+0.7152*linear(color>>>8)+0.0722*linear(color);
    }
    private static double linear(int component) {
        double c=(component&255)/255d;
        return c<=0.04045?c/12.92:Math.pow((c+0.055)/1.055,2.4);
    }
    private static String read(String id,String suffix){
        var parts=id.split(":");
        try(var in=DemoResourceChecks.class.getResourceAsStream("/assets/"+parts[0]+"/stick/"+parts[1]+suffix)) {
            return new String(Objects.requireNonNull(in,id+suffix).readAllBytes(),StandardCharsets.UTF_8);
        } catch(java.io.IOException e){throw new AssertionError(e);}
    }
    private static TemplateEngine.Node find(TemplateEngine.Node node,String key) {
        if(key.equals(node.attrs().get("key")))return node;
        for(var child:node.children()){var found=find(child,key);if(found!=null)return found;}
        return null;
    }
    private static String tone(TemplateEngine.Node node,String text){
        if(node.tag().equals("text") && node.text().equals(text))return node.attrs().getOrDefault("class","");
        for(var child:node.children()){var found=tone(child,text);if(!found.isEmpty())return found;}
        return "";
    }
    private static boolean hasTranslation(TemplateEngine.Node node,String translation,Map<String,String> arguments) {
        if(translation.equals(node.attrs().get("text-key")) && node.attrs().entrySet().containsAll(arguments.entrySet())) return true;
        for(var child:node.children()) if(hasTranslation(child,translation,arguments)) return true;
        return false;
    }
    private static boolean contains(TemplateEngine.Node node,String text){
        return node.text().contains(text) || node.children().stream().anyMatch(n->contains(n,text));
    }
    private static void assertValue(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
