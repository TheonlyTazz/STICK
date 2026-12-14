package dev.stick.client;

import dev.stick.template.TemplateEngine;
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
        System.out.println("Widget diagnostics: component call site, definition, fallback, and redaction passed");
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
    private static IllegalArgumentException expect(Runnable run) {
        try { run.run(); }
        catch(IllegalArgumentException ex) { return ex; }
        throw new AssertionError("Expected author-facing error");
    }
}
