package dev.stick.client;

import dev.stick.template.TemplateEngine;
import dev.stick.validation.RenderedKeys;
import java.util.Map;
import java.util.Set;

public final class WidgetDiagnosticsChecks {
    public static void main(String[] args) {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:home" -> "<panel>{% include 'spec:footer' only %}</panel>";
            case "spec:footer" -> "\r\n  <button key='save' action='svae'>Save</button>";
            default -> null;
        });
        var inspected=templates.renderInspected("spec:home",Map.of(),dev.stick.template.TemplateExtensions.none());
        var button=inspected.root().children().getFirst();
        WidgetDiagnostics.require(button,"action",Set.of("svae"),"Controller.actions");
        var bad=expect(()->WidgetDiagnostics.require(button,"action",Set.of("save"),"Controller.actions"));
        String message=WidgetDiagnostics.at("spec:home",button,inspected.sourceOf(button),null,bad).getMessage();
        if(!message.equals("spec:footer:2:3 <button> [save]: Unknown action 'svae'. Use a name registered in Controller.actions."))
            throw new AssertionError(message);
        var field=new TemplateEngine.Node("text-field",Map.of("value","Private contents"),java.util.List.of(),"");
        var unbound=expect(()->WidgetDiagnostics.require(field,"model",Set.of(),"Controller.inputs"));
        if(!WidgetDiagnostics.at("spec:home",field,null,null,unbound).getMessage().equals(
            "spec:home <text-field>: Missing 'model'. Use a name registered in Controller.inputs."))
            throw new AssertionError(unbound);
        var widget=new TemplateEngine.Node("widget",Map.of("type","Sensitive data provided by a user", "key","Not an author key"),
            java.util.List.of(),"");
        var rejected=expect(()->WidgetDiagnostics.require(widget,"type",Set.of(),"Controller.customWidgets"));
        if(!WidgetDiagnostics.at("spec:home",widget,null,null,rejected).getMessage().equals(
            "spec:home <widget>: Invalid or unregistered 'type'. Use a name registered in Controller.customWidgets."))
            throw new AssertionError(rejected);
        componentUseAndDefinition();
        menuGeometry();
        duplicateWidgetKeys();
        System.out.println("Widget diagnostics: component, menu geometry, duplicate key locations, fallback, and redaction passed");
    }
    private static void componentUseAndDefinition() {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:home" -> "{% component 'spec:shared' as c %}\n<panel>\n  <stick:c handler='svae' />\n</panel>";
            case "spec:shared" -> "{% inputs handler %}\r\n <button key='save' action='{{ handler }}'>Save</button>";
            default -> null;
        });
        var inspected=templates.renderInspected("spec:home",Map.of(),dev.stick.template.TemplateExtensions.none());
        var button=inspected.root().children().getFirst();
        var definition=inspected.sourceOf(button);
        var invocation=inspected.invocationOf(button);
        var bad=expect(()->WidgetDiagnostics.require(button,"action",Set.of("save"),"Controller.actions"));
        var result=WidgetDiagnostics.at("spec:home",button,definition,invocation,bad);
        if(!(result instanceof WidgetDiagnostics.ComponentBindingError component)
            || !result.getMessage().equals("spec:home:3:3 <button> [save]: Unknown action 'svae'. Use a name registered in Controller.actions. (defined at spec:shared:2:2)")
            || !component.banner().equals("Used at: spec:home:3:3\n<button> [save]: Unknown action 'svae'. Use a name registered in Controller.actions.\nDefined: spec:shared:2:2"))
            throw new AssertionError(result);
        var structural=WidgetDiagnostics.at("spec:home",button,definition,invocation,new IllegalArgumentException("Invalid layout"));
        if(!structural.getMessage().equals("spec:shared:2:2 <button> [save]: Invalid layout"))
            throw new AssertionError(structural);
        var same=WidgetDiagnostics.at("spec:home",button,definition,definition,bad);
        if(same instanceof WidgetDiagnostics.ComponentBindingError || same.getMessage().contains("defined at"))
            throw new AssertionError(same);
        var untraced=WidgetDiagnostics.at("spec:home",button,null,null,bad);
        if(!untraced.getMessage().startsWith("spec:home <button>") || untraced.getMessage().contains("spec:shared"))
            throw new AssertionError(untraced);
    }
    private static void menuGeometry() {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:home" -> "<panel>{% include 'spec:inventory' only %}\n"
                +"    <button key='apply' action='apply'>Private draft</button></panel>";
            case "spec:inventory" -> "\r\n  <menu-slot key='input' bind='tray.input'/>";
            default -> null;
        });
        var inspected=templates.renderInspected("spec:home",Map.of(),dev.stick.template.TemplateExtensions.none());
        var slot=inspected.root().children().getFirst();
        var button=inspected.root().children().getLast();
        var overlap=new MenuPlacements.InvalidSocket(MenuPlacements.Problem.CONTROL_OVERLAP,0,0,"Menu slot overlaps an input control.");
        var error=WidgetDiagnostics.menuGeometry("spec:home",slot,button,inspected,overlap);
        if(!error.getMessage().equals("spec:inventory:2:3 <menu-slot> [input] (tray.input)\n"
            +"Menu slot overlaps an input control.\nConflicts with: spec:home:2:5 <button> [apply]")
            || error.getCause()!=overlap) throw new AssertionError(error);
        var clipped=new MenuPlacements.InvalidSocket(MenuPlacements.Problem.CLIPPED,0,-1,"Menu slot is clipped.");
        var fallback=WidgetDiagnostics.menuGeometry("spec:home",slot,null,null,clipped);
        if(!fallback.getMessage().equals("spec:home <menu-slot> [input] (tray.input)\nMenu slot is clipped."))
            throw new AssertionError(fallback);
    }
    private static void duplicateWidgetKeys() {
        var engine=new TemplateEngine(id->"""
            <panel>
              <button key="{{ value }}" action="choose"/>
              <row key="{{ value }}"/>
            </panel>
            """);
        var view=engine.renderInspected("spec:loop",Map.of("value","private-id"),dev.stick.template.TemplateExtensions.none());
        var first=view.root().children().getFirst();
        var later=view.root().children().getLast();
        var tracker=new RenderedKeys();
        if(tracker.add(view.root())!=null || tracker.add(first)!=null) throw new AssertionError();
        var duplicate=tracker.add(later);
        if(duplicate==null || duplicate.first()!=first) throw new AssertionError();
        var banner=WidgetDiagnostics.key("spec:loop",later,view,duplicate).getMessage();
        if(!banner.startsWith("spec:loop:3:3\nDuplicate widget key")
            || !banner.endsWith("First rendered at: spec:loop:2:3") || banner.contains("private-id"))
            throw new AssertionError(banner);
        var fallback=WidgetDiagnostics.key("spec:loop",later,null,duplicate).getMessage();
        if(!fallback.startsWith("spec:loop\nDuplicate widget key") || fallback.contains("First rendered at"))
            throw new AssertionError(fallback);
    }

    private static IllegalArgumentException expect(Runnable run) {
        try { run.run(); }
        catch(IllegalArgumentException ex) { return ex; }
        throw new AssertionError("Expected author-facing error");
    }
}
