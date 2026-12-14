package dev.stick.tool;

import dev.stick.template.TemplateEngine;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BindingLintChecks {
    private static int checks;
    public static void main(String[] args) {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:home" -> """
                {% component 'spec:shared' as c %}
                <panel>
                  <stick:c key="save" :handler="action" />
                  {% if editing %}<text-field key="field" model="draf" />{% endif %}
                  <widget key="signal" type="spec:meter" />
                </panel>
                """;
            case "spec:shared" -> """
                {% inputs key, handler %}
                <row><button key="{{ key }}" action="{{ handler }}">Apply</button></row>
                """;
            default -> null;
        });
        var schema=new BindingLint.Bindings(Set.of("reset","apply"),Set.of("draft"),Set.of("spec:meter"),Set.of());
        var base=new BindingLint.Sample("default",Map.of("editing",false,"action","apply"));
        var editing=new BindingLint.Sample("editing",Map.of("editing",true,"action","aplpy","secret","do not include me"));
        var ok=BindingLint.check(templates,"spec:home",schema,List.of(base));
        check(ok.ok());
        check(templates.render("spec:home",base.values()).equals(
            templates.renderInspected("spec:home",base.values(),base.helpers()).root()));
        var report=BindingLint.check(templates,"spec:home",schema,List.of(base,editing));
        check(!report.ok() && !report.truncated());
        check(report.samples().equals(List.of("default","editing")));
        check(report.problems().size()==2);
        var action=report.problems().getFirst();
        check("apply".equals(action.suggestion()));
        check(action.source().equals(new TemplateEngine.SourceLocation("spec:home",3,3)));
        check(action.definition().equals(new TemplateEngine.SourceLocation("spec:shared",2,6)));
        check("save".equals(action.widgetKey()) && "editing".equals(action.sample()));
        var field=report.problems().getLast();
        check("draft".equals(field.suggestion()) && field.definition()==null);
        check(field.source().equals(new TemplateEngine.SourceLocation("spec:home",4,19)));
        var asJson=new ByteArrayOutputStream();
        report.writeJson(new PrintStream(asJson,false,StandardCharsets.UTF_8));
        String json=asJson.toString(StandardCharsets.UTF_8);
        check(json.contains("\"action\":[\"apply\",\"reset\"]") && json.contains("\"model\":[\"draft\"]"));
        check(!json.contains("do not include me") && json.contains("\"definition\":{\"resourceId\":\"spec:shared\""));
        asJson.reset();
        BindingLint.writeHtmlCustomData(new PrintStream(asJson,false,StandardCharsets.UTF_8),schema,
            Map.of("stick:c",Map.of("handler",BindingLint.Kind.ACTION)));
        check(asJson.toString(StandardCharsets.UTF_8).contains(
            "{\"name\":\"stick:c\",\"attributes\":[{\"name\":\"handler\",\"values\":[{\"name\":\"apply\"},{\"name\":\"reset\"}]}]}"));
        check(BindingLint.nearest("cat",Set.of("car","cap"))==null);
        check(BindingLint.nearest("no-close-value",Set.of("apply"))==null);
        check(BindingLint.nearest("aplpy",Set.of("apply","reset")).equals("apply"));

        var bounded=new TemplateEngine(id->"<panel>"+("<button action=\"private long field\"/>").repeat(65)+"</panel>");
        var limit=BindingLint.check(bounded,"spec:limit",schema,List.of(base));
        check(limit.truncated() && limit.problems().size()==64);
        check(limit.problems().stream().noneMatch(p->p.message().contains("private")));
        try {
            BindingLint.check(templates,"spec:home",schema,List.of(base,base));
            throw new AssertionError("duplicate samples accepted");
        } catch(IllegalArgumentException ex) {check(ex.getMessage().contains("Duplicate"));}
        System.out.println("STICK binding check: "+checks+" checks passed");
    }
    private static void check(boolean value) {
        if(!value) throw new AssertionError("failed binding assertion "+(checks+1));
        checks++;
    }
}
