package example.stickstarter;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import dev.stick.template.TemplateEngine;

public final class CheckPickerSamples {
    public static void main(String[] args) {
        var state=new PickerState();
        var search=state.inputs().get("query");
        var choose=state.actions().get("choose");
        var original=state.snapshot();
        same(rows(state).size(),4);
        same(selected(state),"minecraft:lantern");
        same(original.get("hasQuery"),false);
        search.accept("  SOUL  ");
        same(rows(state),List.of(Map.of("id","minecraft:soul_lantern","label","Soul lantern")));
        choose.accept("minecraft:glowstone");
        same(selected(state),"minecraft:lantern");
        choose.accept("minecraft:diamond");
        same(selected(state),"minecraft:lantern");
        choose.accept("minecraft:soul_lantern");
        same(selected(state),"minecraft:soul_lantern");
        search.accept("SEA_LANTERN");
        same(rows(state).size(),1);
        same(selected(state),"minecraft:soul_lantern");
        search.accept("no-match");
        same(rows(state),List.of());
        choose.accept(null);
        same(selected(state),"minecraft:soul_lantern");
        state.actions().get("clear-query").accept("");
        same(rows(state).size(),4);
        same(state.snapshot().get("query"),"");
        same(selected(state),"minecraft:soul_lantern");
        same(original.get("selected"),Map.of("id","minecraft:lantern","label","Lantern"));
        search.accept("x".repeat(90));
        same(state.snapshot().get("query"),"x".repeat(32));
        search.accept(null);
        same(rows(state).size(),4);
        same(new PickerState().snapshot(),original);
        checkView(state);
        System.out.println("STICK picker: model and rendered view checks passed (26 assertions)");
    }

    private static void checkView(PickerState state) {
        var engine=new TemplateEngine(CheckLanternBindings::template);
        var root=engine.render("stickstarter:picker/main",state.snapshot());
        var all=buttons(root);
        same(all.size(),4);
        var expected=all.get(1).attrs();
        same(expected.get("key"),"light:minecraft:soul_lantern");
        same(expected.get("checked"),"true");
        state.inputs().get("query").accept("soul");
        var filtered=buttons(engine.render("stickstarter:picker/main",state.snapshot()));
        same(filtered.size(),1);
        same(filtered.getFirst().attrs(),expected);
        state.inputs().get("query").accept("no-match");
        var empty=engine.render("stickstarter:picker/main",state.snapshot());
        same(buttons(empty).size(),0);
        same(empty.children().stream().anyMatch(node->node.text().contains("No matching lights.")),true);
        same(empty.children().stream().anyMatch(node->"light-query".equals(node.attrs().get("key"))),true);
    }

    private static List<TemplateEngine.Node> buttons(TemplateEngine.Node root) {
        return root.children().stream().filter(node->"choose".equals(node.attrs().get("action"))).toList();
    }

    private static List<?> rows(PickerState state) {return (List<?>)state.snapshot().get("rows");}
    private static Object selected(PickerState state) {return ((Map<?,?>)state.snapshot().get("selected")).get("id");}
    private static void same(Object actual,Object expected) {
        if(!Objects.equals(actual,expected)) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
