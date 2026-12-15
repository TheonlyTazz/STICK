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
        editorComponentContracts(schema);
        rangeContracts();
        menuContracts();
        menuStructure();
        widgetKeys();
        submitTargets();
        System.out.println("STICK binding check: "+checks+" checks passed");
    }
    private static void widgetKeys() {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:loop" -> """
                <panel>
                  {% for key in ids %}
                    {% include 'spec:choice' with {id: key} only %}
                  {% endfor %}
                </panel>
                """;
            case "spec:choice" -> "{% inputs id %}<button key='{{ id }}' action='choose'/>";
            case "spec:compose" -> """
                {% component 'spec:choice' as choice %}
                <panel>
                  <stick:choice id="same" />
                  <stick:choice id="same" />
                </panel>
                """;
            case "spec:empty" -> "<panel><row key=''/></panel>";
            default -> null;
        });
        var schema=new BindingLint.Bindings(Set.of("choose"),Set.of(),Set.of(),Set.of());
        var first=new BindingLint.Sample("normal",Map.of("ids",List.of("a","b")));
        var duplicate=new BindingLint.Sample("duplicate",Map.of("ids",List.of("private-id","private-id")));
        var reset=new BindingLint.Sample("reset",first.values());
        var report=BindingLint.check(templates,"spec:loop",schema,List.of(first,duplicate,reset));
        check(report.problems().size()==1 && !report.truncated());
        var issue=report.problems().getFirst();
        check(issue.sample().equals("duplicate") && issue.attribute().equals("key"));
        check(issue.message().contains("Duplicate widget key") && issue.message().contains("source rendered more than once"));
        check(issue.source().template().equals("spec:choice"));
        check(issue.widgetKey()==null && !issue.message().contains("private-id"));
        var excess=new BindingLint.Sample("excess",Map.of("ids",List.of("x".repeat(161))));
        check(BindingLint.check(templates,"spec:loop",schema,List.of(excess)).problems().getFirst()
            .message().contains("1–160"));
        check(BindingLint.check(templates,"spec:empty",schema,List.of(first)).problems().getFirst()
            .message().contains("1–160"));
        var component=BindingLint.check(templates,"spec:compose",schema,List.of(first)).problems().getFirst();
        check(component.source().equals(new TemplateEngine.SourceLocation("spec:compose",4,3)));
        check(component.definition().template().equals("spec:choice"));
        check(component.message().endsWith("First rendered at spec:compose:3:3."));
        var heavy=new BindingLint.Sample("many",Map.of("ids",java.util.Collections.nCopies(100,"same")));
        var capped=BindingLint.check(templates,"spec:loop",schema,List.of(heavy));
        check(capped.truncated() && capped.problems().size()==64);
    }

    private static void submitTargets() {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:form" -> """
                {% component 'spec:field' as input %}
                <panel>
                  <stick:input :target="target" />
                  {% if show %}<button key="save" action="store" disabled="true" />{% endif %}
                  <row key="layout" />
                </panel>
                """;
            case "spec:field" -> "{% inputs target %}<text-field model='name' submit='{{ target }}'/>";
            case "spec:misplaced" -> "<panel submit='save'/>";
            default -> null;
        });
        var schema=new BindingLint.Bindings(Set.of("store"),Set.of("name"),Set.of(),Set.of());
        var good=new BindingLint.Sample("disabled-forward",Map.of("target","save","show",true));
        var absent=new BindingLint.Sample("hidden",Map.of("target","save","show",false));
        var wrong=new BindingLint.Sample("wrong-kind",Map.of("target","layout","show",true));
        var actionName=new BindingLint.Sample("handler-instead",Map.of("target","store","show",true));
        var sensitive=new BindingLint.Sample("private-target",Map.of("target","private-user-derived-value","show",true));
        var blank=new BindingLint.Sample("blank",Map.of("target"," ","show",true));
        var longKey=new BindingLint.Sample("long",Map.of("target","a".repeat(161),"show",true));
        var report=BindingLint.check(templates,"spec:form",schema,List.of(good,absent,wrong,actionName,sensitive,blank,longKey,new BindingLint.Sample("fresh-render",good.values())));
        check(report.problems().size()==6 && !report.truncated());
        var issues=report.problems();
        check(issues.get(0).sample().equals("hidden") && issues.get(0).attribute().equals("submit"));
        check(issues.get(0).source().equals(new TemplateEngine.SourceLocation("spec:form",3,3)));
        check(issues.get(0).definition().template().equals("spec:field") && issues.get(0).message().contains("not rendered"));
        check(issues.get(1).message().contains("not a button"));
        check(issues.get(2).message().contains("not its Java action name"));
        check(issues.get(3).widgetKey()==null && !issues.get(3).message().contains("private-user-derived-value"));
        check(issues.get(4).message().contains("nonblank") && issues.get(5).message().contains("160"));
        check(BindingLint.check(templates,"spec:misplaced",schema,List.of(good)).problems().getFirst()
            .message().contains("only supported on text fields"));
        var many=new TemplateEngine(id->"<panel>"+("<text-field model='name' submit='missing' />").repeat(65)+"</panel>");
        var cap=BindingLint.check(many,"spec:many",schema,List.of(good));
        check(cap.truncated() && cap.problems().size()==64);
    }

    private static void editorComponentContracts(BindingLint.Bindings schema) {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:first" -> """
                {% component 'spec:shared' as c %}
                {% component 'spec:shared' as different %}
                {% component 'spec:shared' as both %}
                """;
            case "spec:second" -> """
                {% component 'spec:other' as c %}
                {% component 'spec:shared' as both %}
                {% component 'spec:other' as plain %}
                """;
            case "spec:shared" -> "{% inputs handler, caption = 'private default' %}<text/>";
            case "spec:other" -> "{% inputs handler %}<text/>";
            default -> null;
        });
        var data=new ByteArrayOutputStream();
        BindingLint.writeHtmlCustomData(new PrintStream(data,false,StandardCharsets.UTF_8),schema,templates,
            Set.of("spec:second","spec:first"),Map.of("spec:shared",Map.of("handler",BindingLint.Kind.ACTION)));
        String json=data.toString(StandardCharsets.UTF_8);
        check(!json.contains("\"name\":\"stick:c\""));
        check(json.contains("\"name\":\"stick:both\""));
        check(json.contains("\"name\":\"stick:different\""));
        check(json.contains("\"name\":\"caption\",\"description\":\"Optional component input.\""));
        check(json.contains("\"name\":\"handler\",\"description\":\"Required component input.\",\"values\":[{\"name\":\"apply\"}"));
        check(json.contains("{\"name\":\"stick:plain\",\"attributes\":[{\"name\":\"handler\",\"description\":\"Required component input.\"}]}"));
        check(!json.contains("private default"));
    }

    private static void menuContracts() {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:menu" -> """
                <screen>
                  {% for socket in slots %}
                    {% include 'spec:socket' with {name: socket} only %}
                  {% endfor %}
                </screen>
                """;
            case "spec:socket" -> "{% inputs name %}<menu-slot bind=\"{{ name }}\" />";
            default -> null;
        });
        var schema=new BindingLint.Bindings(Set.of(),Set.of(),Set.of(),Set.of("tray","p-0"));
        var good=new BindingLint.Sample("good",Map.of("slots",List.of("p-0","tray")));
        var duplicate=new BindingLint.Sample("duplicate",Map.of("slots",List.of("tray","p-0","tray")));
        var typo=new BindingLint.Sample("typo",Map.of("slots",List.of("tary","p-0")));
        var missing=new BindingLint.Sample("missing",Map.of("slots",List.of("p-0")));
        check(BindingLint.checkMenu(templates,"spec:menu",schema,List.of(good)).ok());
        check(BindingLint.check(templates,"spec:menu",schema,List.of(duplicate,missing)).ok());
        var report=BindingLint.checkMenu(templates,"spec:menu",schema,List.of(good,duplicate,typo,missing,new BindingLint.Sample("good-again",good.values())));
        check(!report.ok() && !report.truncated() && report.problems().size()==4);
        var problems=report.problems();
        check(problems.get(0).sample().equals("duplicate") && problems.get(0).message().contains("more than once"));
        check(problems.get(0).source()!=null && problems.get(0).attribute().equals("bind"));
        check(problems.get(1).sample().equals("typo") && problems.get(1).suggestion().equals("tray"));
        check(problems.get(2).sample().equals("typo") && problems.get(2).message().endsWith("tray"));
        check(problems.get(3).sample().equals("missing") && problems.get(3).message().endsWith("tray"));
        check(problems.get(3).source().template().equals("spec:menu"));
    }

    private static void menuStructure() {
        var templates=new TemplateEngine(id->switch(id) {
            case "spec:layout" -> """
                <screen>
                  {% if compact %}
                    <scroll-list key="outer"><column>{% include 'spec:socket' with {disabled: lock} only %}</column></scroll-list>
                  {% else %}
                    <row>{% include 'spec:socket' with {disabled: lock} only %}</row>
                  {% endif %}
                  <scroll-list><text>Help can still scroll</text></scroll-list>
                  <menu-slot key="p" bind="p-0" />
                </screen>
                """;
            case "spec:socket" -> "{% inputs disabled %}<menu-slot key=\"tray\" bind=\"tray\" disabled=\"{{ disabled }}\" />";
            default -> null;
        });
        var schema=new BindingLint.Bindings(Set.of(),Set.of(),Set.of(),Set.of("tray","p-0"));
        var normal=new BindingLint.Sample("normal",Map.of("compact",false,"lock",false));
        var scrolled=new BindingLint.Sample("compact",Map.of("compact",true,"lock",false));
        var disabled=new BindingLint.Sample("locked",Map.of("compact",false,"lock","TRUE"));
        var both=new BindingLint.Sample("both",Map.of("compact",true,"lock",true));
        var report=BindingLint.checkMenu(templates,"spec:layout",schema,List.of(normal,scrolled,disabled,both));
        check(!report.ok() && !report.truncated());
        check(report.problems().stream().map(BindingLint.Problem::sample).toList().equals(List.of("compact","locked","both")));
        check(report.problems().stream().map(BindingLint.Problem::attribute).toList().equals(List.of("scroll-list","disabled","scroll-list")));
        check(report.problems().stream().map(BindingLint.Problem::widgetKey).toList().equals(List.of("outer","tray","outer")));
        check(report.problems().stream().allMatch(p->p.suggestion()==null));
        check(report.problems().get(0).source().equals(new TemplateEngine.SourceLocation("spec:layout",3,5)));
        check(report.problems().stream().allMatch(p->p.source()!=null &&
            ("spec:socket".equals(p.source().template()) || p.definition()!=null && "spec:socket".equals(p.definition().template()))));
        check(report.problems().get(0).message().contains("outside the scrolling region"));
        check(report.problems().get(1).message().contains("server menu"));
        check(BindingLint.checkMenu(templates,"spec:layout",schema,List.of(normal)).ok());
        check(BindingLint.check(templates,"spec:layout",schema,List.of(normal,scrolled,disabled,both)).ok());
    }

    private static void rangeContracts() {
        var templates = new TemplateEngine(id -> switch (id) {
            case "spec:settings" -> """
                {% component 'spec:slider' as c %}
                <panel>
                  <stick:c :first="first" :last="last" :ticks="ticks" :current="current"
                           :caption="caption" :unit="unit" />
                </panel>
                """;
            case "spec:slider" -> """
                {% inputs first, last, ticks, current, caption, unit %}
                <range-field key="timeout" model="timeout" min="{{ first }}" max="{{ last }}"
                    step="{{ ticks }}" value="{{ current }}" label="{{ caption }}" suffix="{{ unit }}" />
                """;
            default -> null;
        });
        var schema = new BindingLint.Bindings(Set.of(), Set.of("timeout"), Set.of(), Set.of());
        var samples = List.of(
            range("valid", "5", "300", "1", "25", "Timeout", "s"),
            range("off-grid-is-allowed", "5", "300", "1", "25.5", "Timeout", "s"),
            range("clamping-is-allowed", "5", "300", "1", "400", "Timeout", "s"),
            range("fractional", "0.1", "4", "0.1", "1.1", "Pan speed", "x"),
            range("private-value", "5", "300", "1", "PRIVATE_MODEL_VALUE", "Timeout", "s"),
            range("equal-endpoints", "5", "5", "1", "5", "Timeout", "s"),
            range("bad-min", "?", "300", "1", "25", "Timeout", "s"),
            range("zero-step", "5", "300", "0", "25", "Timeout", "s"),
            range("partial-step", "5", "300", "2", "25", "Timeout", "s"),
            range("too-many-steps", "0", "10001", "1", "25", "Timeout", "s"),
            range("blank-label", "5", "300", "1", "25", " ", "s"),
            range("long-unit", "5", "300", "1", "25", "Timeout", "SENSITIVE_UNIT_VALUE")
        );
        var report = BindingLint.check(templates,"spec:settings",schema,samples);
        check(!report.ok() && !report.truncated());
        check(report.problems().stream().map(BindingLint.Problem::sample).toList().equals(
            samples.subList(4, samples.size()).stream().map(BindingLint.Sample::name).toList()));
        check(report.problems().stream().map(BindingLint.Problem::attribute).toList().equals(
            List.of("value","max","min","step","step","step","label","suffix")));
        for (var problem : report.problems()) {
            check("timeout".equals(problem.widgetKey()) && problem.suggestion()==null);
            check(problem.source().equals(new TemplateEngine.SourceLocation("spec:settings",3,3)));
            check(problem.definition().equals(new TemplateEngine.SourceLocation("spec:slider",2,1)));
        }
        var reportBytes=new ByteArrayOutputStream();
        report.writeJson(new PrintStream(reportBytes,false,StandardCharsets.UTF_8));
        String json=reportBytes.toString(StandardCharsets.UTF_8);
        check(!json.contains("PRIVATE_MODEL_VALUE") && !json.contains("SENSITIVE_UNIT_VALUE"));
        check(json.contains("\"attribute\":\"step\"") && json.contains("\"attribute\":\"label\""));
    }

    private static BindingLint.Sample range(String name,String min,String max,String step,String value,String label,String unit) {
        return new BindingLint.Sample(name,Map.of("first",min,"last",max,"ticks",step,"current",value,"caption",label,"unit",unit));
    }

    private static void check(boolean value) {
        if(!value) throw new AssertionError("failed binding assertion "+(checks+1));
        checks++;
    }
}
