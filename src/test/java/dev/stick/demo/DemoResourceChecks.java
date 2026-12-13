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
        data.put("matches",List.of(entry));data.put("selected",entry);
        data.put("canSave",true);data.put("savedCount",0);data.put("message","");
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
        System.out.println("STICK: 7 bundled demo asset checks passed");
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
    private static boolean contains(TemplateEngine.Node node,String text){
        return node.text().contains(text) || node.children().stream().anyMatch(n->contains(n,text));
    }
    private static void assertValue(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
