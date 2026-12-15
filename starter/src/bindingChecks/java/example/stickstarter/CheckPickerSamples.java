package example.stickstarter;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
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
        same(original.get("matchCount"),4);
        for(String term:List.of("lantern SOUL","minecraft soul","minecraft:soul_lantern")) {
            search.accept(term);
            same(rows(state),List.of(Map.of("id","minecraft:soul_lantern","label","Soul lantern")));
            same(state.snapshot().get("matchCount"),1);
        }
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
        modalRoundTrip();
        clearReturnsToSearch();
        System.out.println("STICK picker: filtering, shared view, and confirm/cancel round trips passed");
    }

    private static void clearReturnsToSearch() {
        for(boolean modal:List.of(false,true)) {
            var requests=new AtomicInteger();
            java.util.function.Consumer<String> apply=modal ? id->{throw new AssertionError("Unexpected apply");} : null;
            Runnable cancel=modal ? ()->{throw new AssertionError("Unexpected cancel");} : null;
            var state=new PickerState(PickerState.DEFAULT_LIGHT,apply,cancel,requests::incrementAndGet);
            var clear=state.actions().get("clear-query");
            clear.accept("");
            same(requests.get(),0);
            state.actions().get("choose").accept("minecraft:soul_lantern");
            state.inputs().get("query").accept("nothing");
            clear.accept("ignored");
            same(requests.get(),1);
            same(state.snapshot().get("query"),"");
            same(state.snapshot().get("matchCount"),4);
            same(state.snapshot().get("pending"),modal);
            same(selected(state),"minecraft:soul_lantern");
        }
    }

    private static void modalRoundTrip() {
        var opened=new AtomicReference<PickerState>();
        var deliveries=new ArrayList<String>();
        var callbacks=new ArrayList<String>();
        var parent=new LanternState(false,form->opened.set(new PickerState(form.lightId(),id->{
            deliveries.add(id);
            form.useLight(id);
            callbacks.add("close");
        },()->callbacks.add("cancel"))));
        parent.inputs().get("name").accept("My unsaved draft");
        var before=parent.snapshot();
        parent.actions().get("open-picker").accept("untrusted template argument");
        var child=opened.get();
        same(child.snapshot().get("modal"),true);
        same(selected(child),PickerState.DEFAULT_LIGHT);
        child.inputs().get("query").accept("soul");
        child.actions().get("choose").accept("minecraft:soul_lantern");
        same(child.snapshot().get("pending"),true);
        child.inputs().get("query").accept("no-match");
        same(child.snapshot().get("matchCount"),0);
        same(child.snapshot().get("pending"),true);
        same(parent.snapshot(),before);
        child.actions().get("cancel-picker").accept("");
        same(callbacks,List.of("cancel"));
        same(deliveries,List.of());
        same(parent.snapshot(),before);

        parent.actions().get("open-picker").accept("");
        child=opened.get();
        same(selected(child),PickerState.DEFAULT_LIGHT);
        same(child.snapshot().get("query"),"");
        child.actions().get("choose").accept("minecraft:glowstone");
        same(parent.snapshot(),before);
        // The confirmation commits the child's validated selection, not an arbitrary template argument.
        child.actions().get("use-light").accept("minecraft:diamond");
        same(deliveries,List.of("minecraft:glowstone"));
        same(callbacks,List.of("cancel","close"));
        same(parent.snapshot().get("draft"),"My unsaved draft");
        same(parent.snapshot().get("caption"),"Lantern");
        same(parent.lightId(),"minecraft:glowstone");
        parent.useLight("minecraft:diamond");
        same(parent.lightId(),"minecraft:glowstone");

        parent.actions().get("open-picker").accept("");
        child=opened.get();
        same(selected(child),"minecraft:glowstone");
        same(child.snapshot().get("pending"),false);
        same(new PickerState("unknown",ignored->{},()->{}).snapshot().get("selected"),new PickerState().snapshot().get("selected"));
        var engine=new TemplateEngine(CheckLanternBindings::template);
        var parentTree=engine.render("stickstarter:main",parent.snapshot());
        var pickerTree=engine.render("stickstarter:picker/main",child.snapshot());
        same(find(parentTree,"lantern-model").attrs().get("item"),"minecraft:glowstone");
        same(parentTree.children().getFirst().attrs().get("class"),"stone-inset");
        same(pickerTree.children().getFirst().attrs().get("class"),"stone-inset stone-inset-two-lines");
        same(find(pickerTree,"picker-model").attrs().get("item"),"minecraft:glowstone");
        same(find(parentTree,"open-picker").attrs().get("action"),"open-picker");
        same(find(pickerTree,"use-light").attrs().get("action"),"use-light");
        same(find(pickerTree,"cancel-picker").attrs().get("action"),"cancel-picker");
        same(find(engine.render("stickstarter:picker/main",new PickerState().snapshot()),"use-light"),null);
    }

    private static TemplateEngine.Node find(TemplateEngine.Node node,String key) {
        if(key.equals(node.attrs().get("key"))) return node;
        for(var child:node.children()) {
            var match=find(child,key);
            if(match!=null) return match;
        }
        return null;
    }

    private static void checkView(PickerState state) {
        var engine=new TemplateEngine(CheckLanternBindings::template);
        var root=engine.render("stickstarter:picker/main",state.snapshot());
        same(root.attrs().get("class"),"stone");
        var all=buttons(root);
        same(all.size(),4);
        var expected=all.get(1).attrs();
        same(expected.get("key"),"light:minecraft:soul_lantern");
        same(expected.get("checked"),"true");
        state.inputs().get("query").accept("soul");
        var filtered=buttons(engine.render("stickstarter:picker/main",state.snapshot()));
        same(filtered.size(),1);
        same(filtered.getFirst().attrs(),expected);
        same(find(engine.render("stickstarter:picker/main",state.snapshot()),"light-query").attrs().get("label"),
            "Find item · 1 match");
        state.inputs().get("query").accept("no-match");
        var empty=engine.render("stickstarter:picker/main",state.snapshot());
        same(buttons(empty).size(),0);
        for(var view:List.of(root,empty)) {
            var results=find(view,"light-results");
            same(results.tag(),"scroll-list");
            same(results.attrs().get("class"),"stone-results");
            same(results.attrs().get("scrollbar"),"true");
            var footer=view.children().getLast();
            if(footer!=find(view,"clear-query")) throw new AssertionError("Standalone Clear must stay outside results");
        }
        same(find(empty,"light-results").children().stream()
            .anyMatch(node->node.text().contains("No matching lights.")),true);
        same(find(empty,"light-query").attrs().get("label"),"Find item · 0 matches");
        var modal=new PickerState(PickerState.DEFAULT_LIGHT,id->{},()->{});
        modal.actions().get("choose").accept("minecraft:glowstone");
        modal.inputs().get("query").accept("no-match");
        var staged=engine.render("stickstarter:picker/main",modal.snapshot());
        same(staged.attrs().get("class"),"stone stone-window");
        same(find(find(staged,"light-results"),"clear-query"),null);
        same(find(staged.children().getLast(),"use-light").tag(),"button");
        same(staged.children().stream().flatMap(node->node.children().stream())
            .anyMatch(node->node.text().contains("Pending: Glowstone")),true);
    }

    private static List<TemplateEngine.Node> buttons(TemplateEngine.Node root) {
        return find(root,"light-results").children().stream().filter(node->"choose".equals(node.attrs().get("action"))).toList();
    }

    private static List<?> rows(PickerState state) {return (List<?>)state.snapshot().get("rows");}
    private static Object selected(PickerState state) {return ((Map<?,?>)state.snapshot().get("selected")).get("id");}
    private static void same(Object actual,Object expected) {
        if(!Objects.equals(actual,expected)) throw new AssertionError("Expected "+expected+", got "+actual);
    }
}
