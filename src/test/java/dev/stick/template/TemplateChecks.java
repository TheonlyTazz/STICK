package dev.stick.template;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.*;
import dev.stick.template.TemplateEngine.Node;
import dev.stick.template.TemplateEngine.TemplateException;

/** Dependency-free contract checks. Run with assertions independent of the JVM's -ea flag. */
public final class TemplateChecks {
    private static int covered;

    public static void main(String[] args) throws Exception {
        syntaxAndLayout();
        inheritedBlocks();
        inheritanceEdgeDiagnostics();
        expressions();
        keyedLoops();
        nestedLoopMetadata();
        cycleValues();
        withBlocks();
        scopedComposition();
        scopedMapAssignments();
        declaredFragmentInputs();
        conditionalFragmentInputs();
        namedSlotComposition();
        requiredSlotContracts();
        importedMacros();
        declarativeComponents();
        conditionalComponentContracts();
        widgetFragments();
        dynamicMacroSelection();
        selectiveAndVariadicMacros();
        declaredFragmentDefaults();
        lintFragmentInputKeys();
        optionalIncludes();
        includeFallbacks();
        optionalBindings();
        conditionalValues();
        collectionTests();
        collectionPredicates();
        extrema();
        decimalRounding();
        selectiveTrimming();
        containmentExpressions();
        strictComparisons();
        textEdgeComparisons();
        collectionFilters();
        endpointFilters();
        reverseCollections();
        slicedCollections();
        splitText();
        projectColumns();
        joinedText();
        concatenatedText();
        replaceText();
        filterCollections();
        mapCollections();
        batchCollections();
        sortCollections();
        helperExtensions();
        collectionAggregatesAndFormatting();
        whitespaceControl();
        interpolationIsData();
        resourceValidation();
        sourceOrigins();
        inspectedOrigins();
        expressionOrigins();
        budgetValidation();
        reloadAndParallelReaders();
        System.out.println("STICK TemplateChecks: " + covered + " checks passed");
    }

    private static void inspectedOrigins() {
        var assets=Map.of(
            "stick:entry","<panel>\r\n  {% include 'stick:card' with {title: name} only %}\r\n</panel>",
            "stick:card","{% inputs title %}\n  <button\n key='save' label='{{ title }}' />",
            "stick:composed","{% component 'stick:card' as pick %}\n<panel><stick:pick title='One'/><stick:pick title='One'/></panel>",
            "stick:capture-source","""
                <panel>
                  {% capture fragment %}<text>one</text>{% endcapture %}
                  {% mount fragment %}
                </panel>
                """,
            "stick:lexical","<panel><!--ignored <text/>--><text>é 🐝</text><text>two</text></panel>"
        );
        var engine=new TemplateEngine(assets::get);
        var inspected=engine.renderInspected("stick:entry",Map.of("name","<non-markup>"),TemplateExtensions.none());
        equal(engine.render("stick:entry",Map.of("name","<non-markup>")),inspected.root());
        equal("stick:entry:1:1",inspected.sourceOf(inspected.root()).toString());
        equal("stick:card:2:3",inspected.sourceOf(inspected.root().children().getFirst()).toString());
        equal(null,inspected.sourceOf(engine.render("stick:entry",Map.of("name","<non-markup>"))));
        var composed=engine.renderInspected("stick:composed",Map.of(),TemplateExtensions.none());
        equal(2,composed.root().children().size());
        for(var child:composed.root().children()) equal("stick:card:2:3",composed.sourceOf(child).toString());
        var capture=engine.renderInspected("stick:capture-source",Map.of(),TemplateExtensions.none());
        equal("stick:capture-source:2:25",capture.sourceOf(capture.root().children().getFirst()).toString());
        var lexical=engine.renderInspected("stick:lexical",Map.of(),TemplateExtensions.none());
        equal("stick:lexical:1:30",lexical.sourceOf(lexical.root().children().getFirst()).toString());
        equal("stick:lexical:1:47",lexical.sourceOf(lexical.root().children().getLast()).toString());
    }

    private static void declarativeComponents() {
        var assets = new HashMap<>(Map.of(
            "stick:action", "{% inputs key, handler, caption, disabled = false %}<button class='base pill' key='{{ key }}' action='{{ handler }}' help-key='stick.base' disabled='{{ disabled }}'>{{ caption }}</button>",
            "stick:layout", """
                {% component 'stick:action' as button %}
                <panel><!-- <stick:nonexistent/> --><stick:button key="open" handler="settings" :caption="title" class="pill primary" help="Open safely"/>
                <stick:component :is="kind" key="save" handler="apply" caption="Save" :disabled="locked"/></panel>
                """,
            "stick:root", "{% component 'stick:action' as button %}<stick:button key='root' handler='save' caption='Apply'/>",
            "stick:wrong", "{% component 'stick:action' as button %}<panel>{% if false %}<stick:button wrong='x'/>{% endif %}</panel>",
            "stick:shape", "{% component 'stick:multi' as button %}<panel><stick:button/></panel>",
            "stick:multi", "{% inputs %}<text>A</text><text>B</text>",
            "stick:slot", "{% inputs %}<panel>{% slot body required %}{% endslot %}</panel>",
            "stick:required", "{% component 'stick:slot' as card %}<stick:card/>"
        ));
        var engine=new TemplateEngine(assets::get);
        var unsafe="<button action='cheat'/>&";
        var data=Map.of("title",unsafe,"kind","button","locked",true);
        engine.validate("stick:layout");
        var nodes=engine.render("stick:layout",data).children();
        equal(List.of("button","button"),nodes.stream().map(Node::tag).toList());
        equal(unsafe,nodes.getFirst().text());
        equal("base pill primary",nodes.getFirst().attrs().get("class"));
        equal("Open safely",nodes.getFirst().attrs().get("help"));
        equal(false,nodes.getFirst().attrs().containsKey("help-key"));
        equal("settings",nodes.getFirst().attrs().get("action"));
        equal("apply",nodes.getLast().attrs().get("action"));
        equal("true",nodes.getLast().attrs().get("disabled"));
        equal("button",engine.render("stick:root",Map.of()).tag());
        rejects("not registered", () -> engine.render("stick:layout",Map.of("title","x","kind","stick:action")));
        rejects("missing input 'caption'", () -> engine.render("stick:layout",Map.of("kind","button")));
        rejects("missing input", () -> engine.validate("stick:wrong"));
        rejects("exactly one root", () -> engine.render("stick:shape",Map.of()));
        rejects("requires a fill", () -> engine.validate("stick:required"));
        rejects("self-closing", () -> new TemplateEngine(id->"<panel><stick:button></stick:button></panel>").validate("stick:bad"));
        rejects("Duplicate component attribute", () -> new TemplateEngine(id->"{% component 'stick:action' as button %}<stick:button key='one' :key='two'/>").validate("stick:bad"));
        rejects("Invalid component expansion", () -> new TemplateEngine(id->"<_stick_component guard='fake'><text>x</text></_stick_component>").render("stick:bad",Map.of()));
        equal("stick.open",TemplateEngine.translationReferences("stick:test","<stick:button help-key='stick.open' />").getFirst().key());
        assets.put("stick:action", assets.get("stick:action").replace("base pill","new-base"));
        equal("new-base pill primary",engine.render("stick:layout",data).children().getFirst().attrs().get("class"));
    }

    private static void conditionalComponentContracts() {
        var imports="""
            {% component 'stick:compact' as small %}
            {% component 'stick:detail' as large %}
            {% component 'stick:plain' as plain %}
            """;
        var assets = new HashMap<>(Map.of(
            "stick:compact", "{% inputs caption %}<text>Small: {{ caption }}</text>",
            "stick:detail", "{% inputs caption, extras = false %}<text>Large: {{ caption }}</text>",
            "stick:plain", "{% inputs requiredValue %}<text>{{ requiredValue }}</text>",
            "stick:choice", imports + """
                <panel><stick:component :is="compact ? 'small' : (expanded ? 'large' : 'small')" :caption="title" /></panel>
                """,
            "stick:missing", imports + """
                <panel>{% if false %}
                  <stick:component :is="compact ? 'small' : 'plain'" caption="Preview" />
                {% endif %}</panel>
                """,
            "stick:extra", imports + """
                <panel><stick:component :is="expanded ? 'large' : 'small'" caption="Preview" :extras="false" /></panel>
                """,
            "stick:unknown", imports + """
                <panel><stick:component :is="compact ? 'small' : (expanded ? 'large' : 'lareg')" caption="Preview" /></panel>
                """,
            "stick:mixed", imports + """
                <panel><stick:component :is="compact ? 'small' : selection" caption="Preview" /></panel>
                """,
            "stick:helper", imports + """
                <panel><stick:component :is="fixture::enabled() ? 'small' : fixture::select()" :caption="fixture::caption()" /></panel>
                """
        ));
        var engine=new TemplateEngine(assets::get);
        engine.validate("stick:choice");
        equal("Small: Signal",engine.render("stick:choice",Map.of("compact",true,"title","Signal")).children().getFirst().text());
        equal("Large: Signal",engine.render("stick:choice",Map.of("compact",false,"expanded",true,"title","Signal")).children().getFirst().text());
        equal("Small: Signal",engine.render("stick:choice",Map.of("compact",false,"expanded",false,"title","Signal")).children().getFirst().text());
        rejects("stick:missing:5:25: Fragment stick:plain is missing input 'requiredValue'",()->engine.validate("stick:missing"));
        rejects("Fragment stick:compact has undeclared input 'extras'",()->engine.validate("stick:extra"));
        rejects("Conditional component alias 'lareg' is not registered",()->engine.validate("stick:unknown"));
        engine.validate("stick:mixed");
        engine.validate("stick:helper"); // None of these Java functions are registered during source lint.
        equal("Large: Preview",engine.render("stick:mixed",Map.of("selection","large")).children().getFirst().text());
        rejects("not registered",()->engine.render("stick:mixed",Map.of("selection","stick:plain")));
        assets.put("stick:unknown",assets.get("stick:unknown").replace("'lareg'","'large'"));
        engine.validate("stick:unknown");
        assets.put("stick:helper",assets.get("stick:helper").replace("'small'","'smal'"));
        rejects("Conditional component alias 'smal' is not registered",()->engine.validate("stick:helper"));
    }

    private static void widgetFragments() {
        var engine=new TemplateEngine(Map.of(
            "stick:base","{% use 'stick:traits' %}<panel><text>Shell only</text>{% block badge %}{% endblock %}</panel>",
            "stick:traits","{% block badge %}<text>Shared badge</text>{% endblock %}",
            "stick:child","{% extends 'stick:base' %}{% block badge %}<text>Child badge</text>{{ parent() }}{% endblock %}",
            "stick:capture","{% import 'stick:macros' as ui %}<panel>{% capture piece %}{{ ui.label(title) }}<text>Peer</text>{% endcapture %}{% mount piece %}{% mount piece %}</panel>",
            "stick:macros","{% macro label(title) %}<text>{{ title }}</text>{% endmacro %}",
            "stick:text","<panel>{% capture piece %}Loose text{% endcapture %}{% mount piece %}</panel>",
            "stick:forged","<panel>{% mount piece %}</panel>",
            "stick:cycle","{% use 'stick:cycle' %}{% block loops %}<text>x</text>{% endblock %}"
        )::get);
        equal(List.of("Shell only","Shared badge"),engine.render("stick:base",Map.of()).children().stream().map(Node::text).toList());
        equal(List.of("Child badge","Shared badge"),engine.renderFragment("stick:child","badge",Map.of()).stream().map(Node::text).toList());
        equal(List.of("Shared badge"),engine.renderFragment("stick:base","badge",Map.of()).stream().map(Node::text).toList());
        failImmutable(()->engine.renderFragment("stick:child","badge",Map.of()).clear());
        rejects("Unknown fragment block",()->engine.renderFragment("stick:child","lost",Map.of()));
        var title="<text>literal & safe</text>";
        equal(List.of(title,"Peer",title,"Peer"),engine.render("stick:capture",Map.of("title",title)).children().stream().map(Node::text).toList());
        rejects("loose text",()->engine.render("stick:text",Map.of()));
        rejects("expects a captured widget fragment",()->engine.render("stick:forged",Map.of("piece",List.of("fake"))));
        rejects("only top-level blocks",()->engine.validate("stick:cycle"));
        rejects("Mounted widgets exceed",()->new TemplateEngine(id->"<panel>{% capture x %}<text>one</text>{% endcapture %}{% for k in keys %}{% mount x %}{% endfor %}</panel>").render("stick:test",Map.of("keys",Collections.nCopies(3000,"x"))));
    }

    private static void dynamicMacroSelection() {
        var assets=Map.of(
            "stick:demo","{% import 'stick:lib' as kit %}<panel>{% invoke kit using which with args %}</panel>",
            "stick:lib","{% macro note(title) %}<text>{{ title }}</text>{% endmacro %}{% macro alert(title) %}<text>Alert: {{ title }}</text>{% endmacro %}",
            "stick:unbound","<panel>{% invoke missing using 'note' with args %}</panel>"
        );
        var engine=new TemplateEngine(assets::get);
        engine.validate("stick:demo");
        equal("Signal",engine.render("stick:demo",Map.of("which","note","args",List.of("Signal"))).children().getFirst().text());
        equal("Alert: Signal",engine.render("stick:demo",Map.of("which","alert","args",List.of("Signal"))).children().getFirst().text());
        rejects("not exported",()->engine.render("stick:demo",Map.of("which","other","args",List.of("Signal"))));
        rejects("exported identifier",()->engine.render("stick:demo",Map.of("which","other:resource","args",List.of("Signal"))));
        rejects("must be a list",()->engine.render("stick:demo",Map.of("which","note","args","Signal")));
        rejects("requires an imported library alias",()->engine.validate("stick:unbound"));
    }

    private static void helperExtensions() {
        var builder = TemplateExtensions.builder()
            .function("studio::title", 1, args -> "<" + args.getFirst() + ">")
            .filter("studio::with_unit", 1, args -> args.getFirst() + " " + args.get(1))
            .test("studio::ready", 0, args -> Boolean.TRUE.equals(args.getFirst()))
            .function("studio::nested", 1, args -> {
                @SuppressWarnings("unchecked") var rows = (List<Object>) args.getFirst();
                failImmutable(() -> rows.clear());
                return Map.of("name", rows.getFirst());
            })
            .function("studio::null_input", 1, args -> args.getFirst() == null)
            .function("studio::fail", 0, args -> { throw new IllegalStateException("private detail"); })
            .function("studio::host", 0, args -> new Object())
            .test("studio::bad", 0, args -> "yes");
        var helpers = builder.build();
        builder.function("studio::later", 0, args -> null);
        var values = Map.of("name", "S+S", "rows", List.of("oak"));
        var live = new TemplateEngine(id -> """
            <panel title="{{ studio::title(name) }}">
              <text>{{ 12|studio::with_unit('m') }}</text>
              <text>{{ true is studio::ready }} / {{ true is not studio::ready }}</text>
              <text>{{ studio::nested(rows).name }} / {{ studio::null_input(unknown) }}</text>
              <text>{{ false ? studio::fail() : 'safe' }}</text>
            </panel>
            """);
        live.validate("stick:helper");
        var rendered = live.render("stick:helper", values, helpers);
        equal("<S+S>", rendered.attrs().get("title"));
        equal("12 m", rendered.children().get(0).text());
        equal("true / false", rendered.children().get(1).text());
        equal("oak / true", rendered.children().get(2).text());
        equal("safe", rendered.children().get(3).text());
        rejects("Unregistered template function 'studio::title'", () -> live.render("stick:helper", values));
        rejects("Unregistered template function 'studio::later'", () -> withHelpers("studio::later()", helpers));
        rejects("Unregistered template filter 'studio::title'", () -> withHelpers("'a' | studio::title", helpers));
        rejects("expects 1 explicit arguments", () -> withHelpers("studio::title()", helpers));
        rejects("must return a boolean", () -> withHelpers("true is studio::bad", helpers));
        rejects("returned invalid or excessive data", () -> withHelpers("studio::host()", helpers));
        rejects("stick:helper:1:", () -> withHelpers("studio::fail()", helpers));
        rejectsRegistration("Duplicate template helper", () -> builder.test("studio::bad", 0, args -> false));
        rejectsRegistration("qualified helper name", () -> builder.test("java.lang", 0, args -> false));
        rejects("Java helper call limit", () -> new TemplateEngine(id -> """
            <text>{% for n in values %}{% set unused = studio::null_input(n) %}{% endfor %}</text>
            """).render("stick:helper", Map.of("values", Collections.nCopies(1_025, 1)), helpers));
        equal("works", withHelpers("true ? 'works' : absent::example()", helpers));
    }

    private static void rejectsRegistration(String expected, Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected a helper registration failure");
        } catch (IllegalArgumentException ex) {
            equal(true, ex.getMessage().contains(expected));
        }
    }

    private static String withHelpers(String expression, TemplateExtensions helpers) {
        return new TemplateEngine(id -> "<text>{{ " + expression + " }}</text>")
            .render("stick:helper", Map.of(), helpers).text();
    }

    private static void collectionAggregatesAndFormatting() {
        equal("pear", withHelpers("['apple','pear','plum'] | find((row,i) => i == 1)", TemplateExtensions.none()));
        equal("plum", withHelpers("{a:'apple',b:'plum'} | find((row,k) => k == 'b')", TemplateExtensions.none()));
        equal("true", withHelpers("([null] | find(row => true)) is defined", TemplateExtensions.none()));
        equal("false", withHelpers("([] | find(row => true)) is defined", TemplateExtensions.none()));
        equal("first", withHelpers("['first','last']|find(v => v == 'first' or 3 > 'invalid')", TemplateExtensions.none()));
        equal("S:a=x:b=y", withHelpers("{a:'x',b:'y'}|reduce((acc,v,k) => acc ~ ':' ~ k ~ '=' ~ v, 'S')", TemplateExtensions.none()));
        equal("01", withHelpers("['a','b']|reduce((carry,v,i) => carry ~ i, '')", TemplateExtensions.none()));
        equal("seed", withHelpers("[]|reduce((carry,v) => carry ~ v, 'seed')", TemplateExtensions.none()));
        rejects("Reduce parameters must have different names", () -> withHelpers("[]|reduce((x,x) => x, '')", TemplateExtensions.none()));
        rejects("'find' expects a list or a map", () -> withHelpers("2|find(x => true)", TemplateExtensions.none()));
        rejects("'reduce' expects a list or a map", () -> withHelpers("2|reduce((a,v) => a, '')", TemplateExtensions.none()));
        equal("1.234,57", withHelpers("1234.565|format_number(2, 'de-DE')", TemplateExtensions.none()));
        equal("-3", withHelpers("-2.5|format_number", TemplateExtensions.none()));
        rejects("0–12 fraction digits", () -> withHelpers("2|format_number(1.5)", TemplateExtensions.none()));
        rejects("language tag", () -> withHelpers("2|format_number(0, 'not a locale')", TemplateExtensions.none()));
        equal("2024-02-29", withHelpers("'2024-02-29'|format_date", TemplateExtensions.none()));
        equal("December 14, 2026", withHelpers("'2026-12-14'|format_date('long', 'en-US')", TemplateExtensions.none()));
        rejects("valid calendar date", () -> withHelpers("'2026-02-29'|format_date", TemplateExtensions.none()));
        rejects("style must be", () -> withHelpers("'2026-12-14'|format_date('today')", TemplateExtensions.none()));
    }

    private static void syntaxAndLayout() {
        var engine = new TemplateEngine(Map.of(
            "stick:layout", "<screen><title>{{ page.title }}</title>{% block content %}<fallback/>{% endblock %}</screen>",
            "stick:middle", "{# comment #}{% extends \"stick:layout\" %}{% block content %}<intermediate/>{% endblock %}",
            "stick:page", """
                {% extends 'stick:middle' %}
                {% block content %}
                  <panel class="editor">
                    {% for row in rows %}
                      {% include 'stick:row' with row %}
                    {% else %}
                      <text>No rows</text>
                    {% endfor %}
                  </panel>
                {% endblock %}
                """,
            "stick:row", """
                <button key="{{ id }}" selected="{{ id == page.selected }}">
                  <text>{{ loop.index }}. {{ name }}</text>
                </button>
                """
        )::get);
        var data = Map.of("page", Map.of("title", "Alias editor", "selected", "a"),
            "rows", List.of(Map.of("id", "a", "name", "Apple"), Map.of("id", "b", "name", "Pear")));
        Node root = engine.render("stick:page", data);
        equal("screen", root.tag());
        equal("Alias editor", root.children().get(0).text());
        Node panel = root.children().get(1);
        equal("editor", panel.attrs().get("class"));
        equal("true", panel.children().get(0).attrs().get("selected"));
        equal("false", panel.children().get(1).attrs().get("selected"));
        equal("1. Apple", panel.children().get(0).children().getFirst().text());
        equal("2. Pear", panel.children().get(1).children().getFirst().text());
        equal("No rows", engine.render("stick:page", Map.of("rows", List.of()))
            .children().get(1).children().getFirst().text());
        equal("fallback", engine.render("stick:layout", data).children().get(1).tag());
        failImmutable(() -> panel.attrs().put("k", "v"));
        failImmutable(() -> panel.children().clear());
    }

    private static void inheritedBlocks() {
        var engine=new TemplateEngine(Map.of(
            "stick:layout","<panel>{% block header %}<text>Base</text>{% endblock %}{% block footer %}<text>Footer</text>{% endblock %}</panel>",
            "stick:middle","{% extends 'stick:layout' %}{% block header %}<text>Middle</text>{{ parent() }}{% endblock %}",
            "stick:gap","{% extends 'stick:middle' %}{% block footer %}{{ parent() }}<text>Extra</text>{% endblock %}",
            "stick:leaf","{% extends 'stick:gap' %}{% block header %}<text>{{ value }}</text>{% if show %}{{ parent () }}{% endif %}{% endblock %}"
        )::get);
        var base=engine.render("stick:layout",Map.of());
        equal(List.of("Base","Footer"),base.children().stream().map(Node::text).toList());
        equal(List.of("Leaf","Middle","Base","Footer","Extra"),
            engine.render("stick:leaf",Map.of("show",true,"value","Leaf")).children().stream().map(Node::text).toList());
        equal(List.of("Leaf","Footer","Extra"),
            engine.render("stick:leaf",Map.of("show",false,"value","Leaf")).children().stream().map(Node::text).toList());
        var injected=engine.render("stick:leaf",Map.of("show",true,"value","<button />"));
        equal("<button />",injected.children().getFirst().text());
        equal("text",injected.children().getFirst().tag());
        rejects("overriding block",()->new TemplateEngine(id->"<panel>{{ parent() }}</panel>").validate("stick:invalid"));
        rejects("overriding block",()->new TemplateEngine(id->id.endsWith("leaf")?
            "{% extends 'stick:base' %}{{ parent() }}":"<panel/>").validate("stick:leaf"));
        var nested=new TemplateEngine(Map.of(
            "stick:base","<panel>{% block outer %}<row>{% block inner %}<text>Inner base</text>{% endblock %}</row>{% endblock %}</panel>",
            "stick:leaf","{% extends 'stick:base' %}{% block outer %}{{ parent() }}{% endblock %}{% block inner %}<text>Inner leaf</text>{{ parent() }}{% endblock %}"
        )::get);
        equal(List.of("Inner leaf","Inner base"),
            nested.render("stick:leaf",Map.of()).children().getFirst().children().stream().map(Node::text).toList());
    }


    private static void namedSlotComposition() {
        var assets = new HashMap<>(Map.of(
            "stick:card", """
                {% inputs title = "Default", id = "unset" %}
                <column>
                  {% set heading = title | upper %}
                  {% slot header %}<text>{{ heading }}</text>{% endslot %}
                  {% slot body %}<text>Empty</text>{% endslot %}
                </column>
                """,
            "stick:page", """
                <panel>
                  {% compose "stick:card" with {title: "First", id: "one"} %}
                    {% fill body %}<button key="{{ id }}" action="choose">{{ title }}:{{ privateData ?? 'hidden' }}</button>{% endfill %}
                  {% endcompose %}
                  {% compose "stick:card" with {title: "Second", id: "two"} %}
                    {% fill header %}<text>{{ heading }} overrides</text>{% endfill %}
                    {% fill body %}<button key="{{ id }}" action="reset">{{ title }}</button>{% endfill %}
                  {% endcompose %}
                  {% include "stick:card" %}
                </panel>
                """
        ));
        var engine=new TemplateEngine(assets::get);
        engine.validate("stick:page");
        var cards=engine.render("stick:page",Map.of("privateData","secret","title","wrong")).children();
        equal(List.of("FIRST","First:hidden"),cards.get(0).children().stream().map(Node::text).toList());
        equal(List.of("SECOND overrides","Second"),cards.get(1).children().stream().map(Node::text).toList());
        equal(List.of("DEFAULT","Empty"),cards.get(2).children().stream().map(Node::text).toList());
        equal("one",cards.get(0).children().getLast().attrs().get("key"));
        equal("two",cards.get(1).children().getLast().attrs().get("key"));
        equal("choose",cards.get(0).children().getLast().attrs().get("action"));
        equal("reset",cards.get(1).children().getLast().attrs().get("action"));
        assets.put("stick:plain", "<text/>");
        assets.put("stick:bad", "{% compose 'stick:plain' %}{% endcompose %}");
        rejects("must declare inputs",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "{% compose 'stick:gone' %}{% endcompose %}");
        rejects("Missing STICK template stick:gone",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "{% compose 'stick:card' %}<text>Outside</text>{% endcompose %}");
        rejects("only contain named fills",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "{% compose 'stick:card' %}{% fill body %}{% endfill %}{% fill body %}{% endfill %}{% endcompose %}");
        rejects("Duplicate fill 'body'",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "{% if false %}{% compose 'stick:card' %}{% fill typo %}{% endfill %}{% endcompose %}{% endif %}<panel/>");
        rejects("has no slot 'typo'",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "<panel>{% compose 'stick:card' with {rogue: 1} %}{% endcompose %}</panel>");
        rejects("undeclared input 'rogue'",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "{% compose 'stick:card' %}{% fill body %}{% include 'stick:card' %}{% endfill %}{% endcompose %}");
        rejects("Circular",()->engine.validate("stick:bad"));
        rejects("Circular",()->engine.render("stick:bad", Map.of()));
        assets.put("stick:bad", "{% inputs name %}{% slot a %}{% endslot %}{% slot a %}{% endslot %}");
        rejects("Duplicate slot 'a'",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "{% slot a %}{% endslot %}");
        rejects("input-bound fragment",()->engine.validate("stick:bad"));
        assets.put("stick:bad", "<panel>{% compose 'stick:card' %}{% fill body %}{% endfill %}{% endcompose %}</panel>");
        var empty=engine.render("stick:bad",Map.of()).children().getFirst().children();
        equal(1,empty.size());
        equal("DEFAULT",empty.getFirst().text());
    }


    private static void requiredSlotContracts() {
        var assets = new HashMap<>(Map.of(
            "stick:layout", "{% inputs %}<panel>{% slot body required %}{# explicit fill needed #}{% endslot %}{% slot footer %}<text>Footer</text>{% endslot %}</panel>",
            "stick:valid", "{% compose 'stick:layout' %}{% fill body %}<text>{{ hidden ?? 'Button area' }}</text>{% endfill %}{% endcompose %}",
            "stick:blank", "{% compose 'stick:layout' %}{% fill body %}{% endfill %}{% endcompose %}",
            "stick:missing", "{% compose 'stick:layout' %}{% endcompose %}",
            "stick:unreachable", "<panel>{% if false %}{% compose 'stick:layout' %}{% endcompose %}{% endif %}</panel>",
            "stick:include", "{% include 'stick:layout' ignore missing with model %}",
            "stick:input", "{% compose 'stick:layout' with {extra: null} %}{% fill body %}{% endfill %}{% endcompose %}",
            "stick:default", "{% inputs %}<panel>{% slot body required %}<text>Invalid default</text>{% endslot %}</panel>"
        ));
        var engine=new TemplateEngine(assets::get);
        engine.validate("stick:layout");
        engine.validate("stick:valid");
        equal(List.of("Button area","Footer"),engine.render("stick:valid", Map.of("hidden","not passed"))
            .children().stream().map(Node::text).toList());
        equal(List.of("Footer"),engine.render("stick:blank",Map.of()).children().stream().map(Node::text).toList());
        for (String bad : List.of("stick:missing","stick:unreachable","stick:include"))
            rejects("requires a fill for slot 'body'", ()->engine.validate(bad));
        for (String bad : List.of("stick:missing","stick:include","stick:layout"))
            rejects("requires a fill for slot 'body'", ()->engine.render(bad,Map.of()));
        rejects("undeclared input 'extra'",()->engine.validate("stick:input"));
        rejects("cannot declare default content",()->engine.validate("stick:default"));
        for(String syntax : List.of("{% slot %}", "{% slot body unexpected %}", "{% slot body required extra %}")) {
            assets.put("stick:syntax","{% inputs %}<panel>"+syntax+"{% endslot %}</panel>");
            rejects("slot name [required]",()->engine.validate("stick:syntax"));
        }
    }


    private static void concatenatedText() {
        var engine=new TemplateEngine(id->"""
            <panel>
              <text>{{ 'Signal ' ~ subject | upper ~ ' / ' ~ 12.50 ~ ' / ' ~ false }}</text>
              <text>{{ 'A' ~ missing ~ null ~ 'B' }}</text>
              <text>{{ ('a' ~ subject) | upper }}</text>
              <text>{{ 'A' ~ 1 == 'A1' ? 'Match' : 'Mismatch' }}</text>
              <button label="{{ '<' ~ subject ~ '>' }}" />
              <text>trim {{~ 'X' ~ 'Y' ~}} tail</text>
              <text>{{ false ? ('x' ~ []) : 'Safe' }}</text>
            </panel>
            """);
        var children=engine.render("stick:concat",Map.of("subject","west")).children();
        equal("Signal WEST / 12.5 / false",children.get(0).text());
        equal("AB",children.get(1).text());
        equal("AWEST",children.get(2).text());
        equal("Match",children.get(3).text());
        equal("<west>",children.get(4).attrs().get("label"));
        equal("trimXYtail",children.get(5).text());
        equal("Safe",children.get(6).text());
        rejects("Interpolation expects",()->new TemplateEngine(id->"<panel>{{ 'x' ~ [] }}</panel>").render("stick:concat",Map.of()));
        rejects("Interpolation expects",()->new TemplateEngine(id->"<panel>{{ {} ~ 'x' }}</panel>").render("stick:concat",Map.of()));
        var injection=new TemplateEngine(id->"<panel label=\"{{ '<' ~ value ~ '>' }}\" />");
        equal("<a\"/><button/> >",injection.render("stick:concat",Map.of("value","a\"/><button/> ")).attrs().get("label"));
        var budget=new TemplateEngine(id->"<panel>{% for n in values %}{% set unused = payload ~ payload %}{% endfor %}</panel>");
        rejects("derived text limit",()->budget.render("stick:concat",Map.of("values",Collections.nCopies(32,0),"payload","p".repeat(8192))));
    }


    private static void importedMacros() {
        var assets=new HashMap<>(Map.of(
            "stick:layout","<panel>{% block main %}{% endblock %}</panel>",
            "stick:label","{% macro label(title) %}<text>{{ title }}</text>{% endmacro %}",
            "stick:kit","""
               {% import 'stick:label' as parts %}
               {% macro action(key, role = 'secondary', caption = 'Default', enabled = true) %}
                   <button key="{{ key }}" class="{{ role }}" disabled="{{ not enabled }}">{{ caption }}</button>
                   {{ parts.label(secret ?? 'isolated') }}
               {% endmacro %}
               """,
            "stick:page","""
               {% extends 'stick:layout' %}
               {% import 'stick:kit' as ui %}
               {% block main %}
                 {{ ui.action('apply', caption: supplied, enabled: false) }}
                 {{ ui.action('cancel', 'outline') }}
               {% endblock %}
               """
        ));
        var engine=new TemplateEngine(assets::get);
        engine.validate("stick:page");
        equal(List.of("<widget />","isolated","Default","isolated"),
            engine.render("stick:page", Map.of("supplied","<widget />","secret","hidden")).children().stream().map(Node::text).toList());
        var first=engine.render("stick:page", Map.of()).children().getFirst();
        equal("apply",first.attrs().get("key"));
        equal("secondary",first.attrs().get("class"));
        equal("true",first.attrs().get("disabled"));
        equal("button",first.tag());
        rejects("imported, not rendered",()->engine.render("stick:kit", Map.of()));
        assets.put("stick:bad","{% include 'stick:kit' %}");
        rejects("imported, not included",()->engine.validate("stick:bad"));
        for(var test:Map.of(
            "unknown",Map.entry("ui.missing()", "not exported"),
            "required",Map.entry("ui.action(caption: 'text')", "Missing macro argument 'key'"),
            "extraneous",Map.entry("ui.action('a', extra: 1)", "Unknown macro argument 'extra'"),
            "duplicate",Map.entry("ui.action('a', key: 'b')", "supplied twice"),
            "reordered",Map.entry("ui.action(key: 'a', 'b')", "must precede named"),
            "overflow",Map.entry("ui.action('a','b','c',true,'d')", "Too many positional")
        ).values()) {
            assets.put("stick:bad","{% import 'stick:kit' as ui %}<panel>{% if false %}{{ "+test.getKey()+" }}{% endif %}</panel>");
            rejects(test.getValue(),()->engine.validate("stick:bad"));
        }
        assets.put("stick:bad","{% import 'stick:kit' as ui %}<panel title=\"{{ ui.action('a') }}\" />");
        rejects("rendered markup",()->engine.render("stick:bad", Map.of()));
        assets.put("stick:bad","{% import 'stick:kit' as ui %}<panel><!-- {{ ui.action('a') }} --></panel>");
        rejects("inside a widget",()->engine.render("stick:bad", Map.of()));
        assets.put("stick:bad","{% import 'stick:kit' as ui %}{{ ui.action('a') }}");
        rejects("child content",()->engine.render("stick:bad", Map.of()));
        assets.put("stick:bad","{% macro plain() %}loose text{% endmacro %}");
        assets.put("stick:page","{% import 'stick:bad' as ui %}<panel>{{ ui.plain() }}</panel>");
        rejects("not loose text",()->engine.render("stick:page", Map.of()));
        assets.put("stick:bad","{% import 'stick:page' as page %}{% macro a() %}<text/>{% endmacro %}");
        assets.put("stick:page","{% import 'stick:bad' as b %}{% macro p() %}<text/>{% endmacro %}");
        rejects("Circular",()->engine.validate("stick:page"));
        assets.put("stick:bad","{% macro a() %}<text/>{% endmacro %}<text>Not a library</text>");
        rejects("may contain only imports and macro declarations",()->engine.validate("stick:bad"));
    }

    private static void selectiveAndVariadicMacros() {
        var assets = new HashMap<>(Map.of(
            "stick:labels", """
                {% macro label(title) %}<text>{{ title }}</text>{% endmacro %}
                {% macro badges(title = 'none', ...items) %}
                  <text>{{ title }}: {{ items | length }}</text>
                  {% for item in items %}
                    <text>{{ item ?? 'null' }}</text>
                  {% endfor %}
                {% endmacro %}
                """,
            "stick:demos", """
                {% from 'stick:labels' import badges as pills %}
                {% macro card() %}<panel>{{ pills('colors', 'amber') }}</panel>{% endmacro %}
                """,
            "stick:page", """
                {% from 'stick:labels' import label, badges as pills %}
                {% from 'stick:demos' import card %}
                {% import 'stick:labels' as ui %}
                <panel>
                  {{ label('&lt;') }}
                  {{ pills('colors', 'blue', null, 'green') }}
                  {{ pills(title: 'zero') }}
                  {{ ui.badges() }}
                  {{ card() }}
                </panel>
                """
        ));
        var engine=new TemplateEngine(assets::get);
        engine.validate("stick:page");
        var children=engine.render("stick:page",Map.of()).children();
        equal(List.of("&lt;","colors: 3","blue","null","green","zero: 0","none: 0"),
            children.subList(0,7).stream().map(Node::text).toList());
        equal(List.of("colors: 1","amber"),children.getLast().children().stream().map(Node::text).toList());
        assets.put("stick:bad","{% from 'stick:labels' import absent %}<panel/>");
        rejects("not exported",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% from 'stick:labels' import label as item, badges as item %}<panel/>");
        rejects("Duplicate macro import",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% import 'stick:labels' as item %}{% from 'stick:labels' import label as item %}<panel/>");
        rejects("Duplicate macro import",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% from 'stick:labels' import label as parent %}<panel/>");
        rejects("Reserved direct macro alias",()->engine.validate("stick:bad"));
        assets.put("stick:bad","<panel>{% from 'stick:labels' import label %}</panel>");
        rejects("before markup",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% from 'stick:labels' import badges as pills %}<panel>{% if false %}{{ pills(items: []) }}{% endif %}</panel>");
        rejects("Unknown macro argument 'items'",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% from 'stick:labels' import badges as pills %}<panel>{{ pills("
            + String.join(",",java.util.Collections.nCopies(17,"'x'")) + ") }}</panel>");
        rejects("at most 16 arguments",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% macro badges(...items, more) %}<text/>{% endmacro %}");
        rejects("must be last",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% macro badges(...items = null) %}<text/>{% endmacro %}");
        rejects("cannot have a default",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% macro badges(items, ...items) %}<text/>{% endmacro %}");
        rejects("Duplicate macro parameter",()->engine.validate("stick:bad"));
        assets.put("stick:bad","{% from 'stick:labels' import label %}<panel title=\"{{ label('x') }}\" />");
        rejects("rendered markup",()->engine.render("stick:bad",Map.of()));
        assets.put("stick:bad","{% from 'stick:demos' import card %}{% macro label(title) %}<text/>{% endmacro %}");
        assets.put("stick:demos","{% from 'stick:bad' import label %}{% macro card() %}<text/>{% endmacro %}");
        rejects("Circular",()->engine.validate("stick:bad"));
    }

    private static void expressions() {
        var engine = new TemplateEngine(id -> """
            <root>
              {% if selected and selected.id == 'minecraft:apple' %}
                <text>{{ (title | trim | upper) }} / {{ count >= 2 and not disabled }}</text>
              {% elseif count > 0 %}
                <text>{{ rows[0]['label'] | default('unknown') }}</text>
              {% else %}
                <text>{{ nullable | default("empty") }} / {{ rows | length }}</text>
              {% endif %}
              {% for value in rows %}<value i="{{ loop.index0 }}" end="{{ loop.last }}" />{% endfor %}
            </root>
            """);
        var selected = Map.of("id", "minecraft:apple");
        equal("APPLE / true", engine.render("stick:expr", Map.of("selected", selected,
            "title", " apple ", "count", new BigDecimal("2.00"), "disabled", false)).children().getFirst().text());
        Node rows = engine.render("stick:expr", Map.of("count", 1, "rows", List.of(Map.of("label", "fallback"), Map.of())));
        equal("fallback", rows.children().getFirst().text());
        equal("0", rows.children().get(1).attrs().get("i"));
        equal("true", rows.children().get(2).attrs().get("end"));
        equal("empty / 0", engine.render("stick:expr", Map.of()).children().getFirst().text());
        equal("}} %} &#", new TemplateEngine(id -> "<t>{{ '}} %} &#' }}</t>").render("stick:expr", Map.of()).text());
        equal("false", new TemplateEngine(id -> "<t>{{ false and (4 > 'x') }}</t>").render("stick:expr", Map.of()).text());
        equal("true", new TemplateEngine(id -> "<t>{{ true or (4 > 'x') }}</t>").render("stick:expr", Map.of()).text());
    }

    private static void keyedLoops() {
        var engine = new TemplateEngine(id -> """
            <panel>{% for key, value in choices %}
              <button key="{{ key }}" first="{{ loop.first }}" last="{{ loop.last }}"
                  remaining="{{ loop.revindex }}" after="{{ loop.revindex0 }}">{{ value ?? 'unknown' }}</button>
            {% else %}<text>No choices</text>{% endfor %}
            <text>{{ key }} / {{ loop is defined }}</text></panel>
            """);
        var options = new LinkedHashMap<String,Object>();
        options.put("mod:copper", "Copper");
        options.put("mod:iron & tin", null);
        var rows = engine.render("stick:keys", Map.of("choices", options, "key", "outside")).children();
        equal(List.of("mod:copper", "mod:iron & tin"), rows.subList(0, 2).stream().map(n -> n.attrs().get("key")).toList());
        equal("Copper", rows.getFirst().text());
        equal("unknown", rows.get(1).text());
        equal("true", rows.getFirst().attrs().get("first"));
        equal("2", rows.getFirst().attrs().get("remaining"));
        equal("1", rows.getFirst().attrs().get("after"));
        equal("true", rows.get(1).attrs().get("last"));
        equal("0", rows.get(1).attrs().get("after"));
        equal("outside / false", rows.getLast().text());
        equal("0", engine.render("stick:keys", Map.of("choices", List.of("zero"))).children().getFirst().attrs().get("key"));
        equal("No choices", engine.render("stick:keys", Map.of("choices", Map.of())).children().getFirst().text());
        equal("No choices", engine.render("stick:keys", Map.of()).children().getFirst().text());
        equal("Fine", new TemplateEngine(id -> "<t>{% for name in {a: 'Fine'} %}{{ name }}{% endfor %}</t>")
            .render("stick:keys", Map.of()).text());
        var letters = engine.render("stick:keys", Map.of("choices", "A😀<&", "key", "outside")).children();
        equal(List.of("A","😀","<","&"),letters.subList(0,4).stream().map(Node::text).toList());
        equal(List.of("0","1","2","3"),letters.subList(0,4).stream().map(n->n.attrs().get("key")).toList());
        equal("3",letters.get(1).attrs().get("remaining"));
        equal("true",letters.get(3).attrs().get("last"));
        equal("No choices",engine.render("stick:keys", Map.of("choices", "")).children().getFirst().text());
        equal("outside / false",letters.getLast().text());
        equal("e/́/",new TemplateEngine(id->"<t>{% for part in word %}{{ part }}/{% endfor %}</t>")
            .render("stick:letters",Map.of("word","é")).text());
        rejects("text, a list, or a map", () -> engine.render("stick:keys", Map.of("choices", 3)));
        var repeated = new TemplateEngine(id->"<t>{% for x in [1,2,3,4] %}{% for letter in word %}{% endfor %}{% endfor %}</t>");
        rejects("derived collection limit",()->repeated.render("stick:letters",Map.of("word","a".repeat(9000))));
        rejects("distinct, non-reserved", () -> new TemplateEngine(id -> "<t>{% for v, v in rows %}{% endfor %}</t>").validate("stick:bad"));
        rejects("distinct, non-reserved", () -> new TemplateEngine(id -> "<t>{% for loop, v in rows %}{% endfor %}</t>").validate("stick:bad"));
        rejects("distinct, non-reserved", () -> new TemplateEngine(id -> "<t>{% for v, null in rows %}{% endfor %}</t>").validate("stick:bad"));
    }

    private static void withBlocks() {
        var engine = new TemplateEngine(Map.of(
            "stick:scope", """
                <panel>
                {% set heading = 'Outer' %}
                {% with %}
                  {% set heading = 'Local' %}<text>{{ heading }} / {{ hint }}</text>
                {% endwith %}
                {% with {heading: heading | upper, note: 'say only', unset: null, detail: detail} only %}
                  <text>{{ heading }} / {{ hint is defined }} / {{ unset is defined }} / {{ note }}</text>
                  {% with detail %}<text>{{ heading }} / {{ count }}</text>{% endwith %}
                {% endwith %}
                {% with only %}<text>{{ heading is defined }}</text>{% endwith %}
                <text>{{ heading }} / {{ count is defined }}</text>
                {% with {title: raw} %}{% include 'stick:scope_card' %}{% endwith %}
                </panel>
                """,
            "stick:scope_card", "<text>{{ title }}</text>"
        )::get);
        var lines = engine.render("stick:scope", Map.of(
            "hint", "visible", "detail", Map.of("count", 99), "raw", "<button/>")).children();
        equal(List.of("Local / visible", "OUTER / false / true / say only", "OUTER / 99",
            "false", "Outer / false", "<button/>"), lines.stream().map(Node::text).toList());
        equal("2", new TemplateEngine(id -> "<t>{% with vars %}{{ n }}{% endwith %}</t>")
            .render("stick:scope", Map.of("vars", Map.of("n", 2))).text());
        rejects("'with' expects a map", () -> new TemplateEngine(id -> "<t>{% with flag %}{% endwith %}</t>")
            .render("stick:bad", Map.of("flag", true)));
        rejects("expected 'endwith'", () -> new TemplateEngine(id -> "<t>{% with %}").validate("stick:bad"));
        rejects("Expected 'endwith'", () -> new TemplateEngine(id -> "<t>{% with %}{% endif %}</t>").validate("stick:bad"));
        rejects("stick:absent", () -> new TemplateEngine(id -> "stick:bad".equals(id) ?
            "<t>{% if false %}{% with only %}{% include 'stick:absent' %}{% endwith %}{% endif %}</t>" : null).validate("stick:bad"));
    }

    private static void textEdgeComparisons() {
        var ctx=Map.of("itemId","minecraft:oak_slab","prefix","minecraft:","ends","friendly value");
        equal("true/true",expressionText("itemId starts with prefix }}/{{ itemId ends with '_slab'",ctx));
        equal("false/false",expressionText("itemId starts with 'Minecraft:' }}/{{ itemId ends with '_block'",ctx));
        equal("true/true",expressionText("'🎮 STICK' starts with '🎮' }}/{{ 'STICK 🚀' ends with '🚀'",ctx));
        equal("true/true",expressionText("'' starts with '' }}/{{ 'a' ends with ''",ctx));
        equal("false/false/false",expressionText("missing starts with 's' }}/{{ itemId ends with null }}/{{ 123 ends with '3'",ctx));
        equal("true",expressionText("itemId starts with 'MINECRAFT:' | lower and not itemId ends with '_block'",ctx));
        equal("ok",expressionText("ends ends with 'value' ? 'ok' : 'no'",ctx));
        equal("false",expressionText("itemId ends with '.*'",ctx));
        rejects("Expected 'with'",()->expressionText("itemId ends '_slab'",ctx));
        rejects("expression value",()->expressionText("itemId starts with",ctx));
    }

    private static void strictComparisons() {
        var ctx=new LinkedHashMap<String,Object>();
        ctx.put("present",null);
        ctx.put("keys",List.of("minecraft:oak"));
        ctx.put("different",List.of("minecraft:oak"));
        equal("true/false/true",expressionText("present === null }}/{{ missing === null }}/{{ missing !== null",ctx));
        equal("true/false",expressionText("missing == null }}/{{ missing != null",ctx));
        equal("true/false",expressionText("missing === absent }}/{{ missing !== absent",ctx));
        equal("false/false/true",expressionText("false === 0 }}/{{ '1' === 1 }}/{{ 1.0 === 1",ctx));
        equal("true/false",expressionText("keys === keys }}/{{ keys === different",ctx));
        equal("false/true",expressionText("missing is same as(null) }}/{{ missing is not same as(null)",ctx));
        equal("true/false",expressionText("present is same as(null) }}/{{ present is not same as(null)",ctx));
        equal("yes",expressionText("present === null and not (missing === null) ? 'yes' : 'no'",ctx));
        equal("true",expressionText("false is same as((false ?? true))",ctx));
        rejects("Expected 'as'",()->expressionText("present is same(null)",ctx));
        rejects("Expected '('",()->expressionText("present is same as null",ctx));
        rejects("expression value",()->expressionText("present ===",ctx));
    }

    private static void containmentExpressions() {
        var ctx=Map.of("choices",Map.of("minecraft:oak","Oak Shelf","minecraft:birch","Birch Shelf"));
        equal("true/false",expressionText("'Oak Shelf' in choices }}/{{ 'minecraft:oak' in choices",ctx));
        equal("true",expressionText("'minecraft:oak' in (choices | keys)",ctx));
        equal("true/false",expressionText("'Oak' in 'Oak Shelf' }}/{{ 'oak' in 'Oak Shelf'",ctx));
        equal("true",expressionText("'比' in '对比项目'",ctx));
        equal("true/false/false",expressionText("1 in [1.0] }}/{{ true in ['yes'] }}/{{ '1' in [1]",ctx));
        equal("true/true/false",expressionText("1 not in [2,3] }}/{{ not 1 in [2,3] }}/{{ not 1 in [1,2]",ctx));
        equal("true/false",expressionText("null in [null] }}/{{ missing in [null]",ctx));
        equal("true/false",expressionText("'' in '' }}/{{ 1 in '123'",ctx));
        equal("false/true",expressionText("'shelf' in missing }}/{{ 'shelf' not in null",ctx));
        equal("yes",expressionText("'x' in ['x'] and true ? 'yes' : 'no'",ctx));
        equal("true",expressionText("'x' in ['x'] or ('x' in 1)",ctx));
        rejects("expects text, a list, or a map",()->expressionText("'x' in 1",ctx));
        rejects("Expected 'in'",()->expressionText("'x' not 'x'",ctx));
        rejects("4096",()->expressionText("'match' in text",Map.of("text","x".repeat(4097))));
    }

    private static void collectionTests() {
        var ctx = new HashMap<String, Object>();
        ctx.put("emptyList", List.of());
        ctx.put("emptyMap", Map.of());
        ctx.put("choices", Map.of("a", "Alpha"));
        ctx.put("count", 0);
        ctx.put("nil", null);
        equal("true/true/true/true/true/true", expressionText(
            "emptyList is empty }}/{{ emptyMap is empty }}/{{ nil is empty }}/{{ false is empty }}/{{ missing is empty }}/{{ '' is empty", ctx));
        equal("false/false/false/false", expressionText(
            "count is empty }}/{{ '0' is empty }}/{{ ' ' is empty }}/{{ choices is empty", ctx));
        equal("true/true/false/false/false", expressionText(
            "choices is iterable }}/{{ emptyList is iterable }}/{{ 'abc' is iterable }}/{{ count is iterable }}/{{ missing is iterable", ctx));
        equal("true/true/true/false", expressionText(
            "count is not empty }}/{{ 'abc' is not iterable }}/{{ choices is iterable and choices is not empty }}/{{ emptyMap is not empty", ctx));
        equal("true/false/true", expressionText(
            "nil is defined }}/{{ missing is defined }}/{{ missing is not defined and missing is empty", ctx));
        rejects("Unknown template test 'sequence'", () -> new TemplateEngine(id -> "<t>{{ data is sequence }}</t>").validate("stick:wrong"));
        rejects("Expected a template test", () -> new TemplateEngine(id -> "<t>{{ data is 'empty' }}</t>").validate("stick:wrong"));
    }

    private static void decimalRounding() {
        var input = Map.<String, Object>of("value", new java.math.BigDecimal("42.55"), "digits", 1);
        equal("43/43", expressionText("value|round }}/{{ value|round()", input));
        equal("42.6/42.5", expressionText("value|round(digits) }}/{{ value|round(1, 'floor')", input));
        equal("2/-2", expressionText("1.5|round }}/{{ (-1.5)|round", input));
        equal("-1.2/-1.3", expressionText("(-1.25)|round(1, 'ceil') }}/{{ (-1.25)|round(1, 'floor')", input));
        equal("150/-150", expressionText("145|round(-1) }}/{{ (-145)|round(-1)", input));
        equal("true", expressionText("(value|round(1)) == 42.6", input));
        equal("9007199254740993", expressionText("9007199254740992.5|round", input));
        for (String invalid : List.of("null", "missing", "'2'", "1.5", "13", "-13", "2147483648"))
            rejects("'round' precision", () -> expressionText("value|round(" + invalid + ")", input));
        for (String invalid : List.of("null", "missing", "'nearest'", "true"))
            rejects("'round' method", () -> expressionText("value|round(1," + invalid + ")", input));
        rejects("'round' expects a number", () -> expressionText("'42.55'|round", input));
        var diagnostic = new TemplateEngine(id -> "<panel>\n  <text>{{ value | round(13) }}</text>\n</panel>");
        rejects("stick:round:2:20", () -> diagnostic.render("stick:round", input));
    }

    private static void extrema() {
        var input = Map.<String,Object>of("min", 5, "rows", List.of(3, -2.75, 4));
        equal("-4/3", expressionText("min(2, 0, -4) }}/{{ max(1, 3, 0)", input));
        equal("-2.75/4", expressionText("min(rows) }}/{{ max(rows)", input));
        equal("alpha/zulu", expressionText("min({z: 'zulu', a: 'alpha'}) }}/{{ max('zulu', 'alpha')", input));
        equal("4/5", expressionText("max(4) }}/{{ min", input));
        equal("empty/false", expressionText("min([]) ?? 'empty' }}/{{ max({}) is defined", input));
        equal("10/0", expressionText("max(0, min(10, 14)) }}/{{ max(0, min(10, -2))", input));
        rejects("expect all numbers or all text", () -> expressionText("max([1, '2'])", input));
        rejects("expect all numbers or all text", () -> expressionText("min([null])", input));
        rejects("expect all numbers or all text", () -> expressionText("min([1], 2)", input));
        rejects("Expected an expression value", () -> expressionText("max()", input));
        rejects("at most 64 arguments", () -> expressionText("min(" + "0,".repeat(64) + "0)", input));
        var diagnostic = new TemplateEngine(id -> "<panel>\n  <text>{{ max(1, '2') }}</text>\n</panel>");
        rejects("stick:extrema:2:12", () -> diagnostic.render("stick:extrema", input));
    }

    private static void collectionPredicates() {
        var input = Map.<String,Object>of("value", "outer", "list", List.of(1,2,3));
        equal("true", expressionText("list has some value => value == 2", input));
        equal("false", expressionText("list has some value => value > 9", input));
        equal("true", expressionText("list has every value => value > 0", input));
        equal("false", expressionText("list has every value => value < 3", input));
        equal("false/true", expressionText("[] has some x => true }}/{{ {} has every x => false", input));
        equal("true/outer", expressionText("list has some (value,i) => value == 3 and i == 2 }}/{{ value", input));
        equal("true", expressionText("{oak:true,birch:false} has some (x,k) => k == 'oak' and x", input));
        equal("passed", expressionText("(list has every x => x >= 1) and value == 'outer' ? 'passed' : 'failed'", input));
        equal("true", expressionText("(missing ?? []) has every x => 3 > 'invalid'", input));
        equal("true", expressionText("[true,false] has some x => x or 3 > 'invalid'", input));
        equal("false", expressionText("[false,true] has every x => x and 3 > 'invalid'", input));
        equal("true", expressionText("[[0,2],[0,3]] has every xs => xs has some x => x > 0", input));
        rejects("expects a list or a map", () -> expressionText("null has some x => true", input));
        rejects("Expected 'some' or 'every'", () -> expressionText("list has most x => true", input));
        rejects("Expected '=>'", () -> expressionText("list has every x == true", input));
        rejects("different names", () -> expressionText("list has some (x,x) => true", input));
        rejects("nesting exceeds 32", () -> expressionText("list has some x => ".repeat(33) + "true", input));
    }

    private static void collectionFilters() {
        var labels = new LinkedHashMap<String,Object>();
        labels.put("mod:alpha", "A");
        labels.put("mod:beta", null);
        var model = Map.of("labels", labels, "slots", List.of("first", "second"));
        equal("mod:alpha/mod:beta/0/1", expressionText(
            "(labels | keys)[0] }}/{{ (labels | keys)[1] }}/{{ (slots | keys)[0] }}/{{ (slots | keys)[1]", model));
        equal("mod:alpha/mod:beta/c", expressionText(
            "(labels | merge({'mod:alpha': 'Override', c: 'C'}) | keys)[0] }}/{{ (labels | merge({c: 'C'}) | keys)[1] }}/{{ (labels | merge({c: 'C'}) | keys)[2]", model));
        equal("Override/A/true/true", expressionText(
            "(labels | merge({'mod:alpha': 'Override'}))['mod:alpha'] }}/{{ labels['mod:alpha'] }}/{{ (labels | merge({}))['mod:beta'] is defined }}/{{ (labels | merge({}))['mod:beta'] is empty", model));
        equal("3/tail", expressionText("(slots | merge(tail) | length) }}/{{ (slots | merge(tail))[2]",
            Map.of("slots", List.of("one", "two"), "tail", List.of("tail"))));
        equal("false", expressionText("false and ((true | keys) is iterable)", model));
        equal("0/0", expressionText("{} | keys | length }}/{{ {} | merge({}) | length", model));
        rejects("'merge' expects two lists or two maps", () -> expressionText("labels | merge(slots)", model));
        rejects("'keys' expects a list or map", () -> expressionText("missing | keys", model));
        rejects("derived collection limit", () -> new TemplateEngine(id -> """
            <t>{% for row in rows %}{% with {slots: slots} only %}{% set a = slots | keys %}{% endwith %}{% endfor %}</t>
            """).render("stick:quota", Map.of("rows", Collections.nCopies(40, 0), "slots", Collections.nCopies(1000, 0))));
        rejects("derived collection limit", () -> new TemplateEngine(id -> """
            <t>{% for row in rows %}{% set a = slots | merge(slots) %}{% endfor %}</t>
            """).render("stick:quota", Map.of("rows", Collections.nCopies(20, 0), "slots", Collections.nCopies(1000, 0))));
    }

    private static void slicedCollections() {
        var labels = new LinkedHashMap<String,Object>();
        labels.put("oak","Oak");
        labels.put("birch",null);
        labels.put("spruce","Spruce");
        var ctx = Map.<String,Object>of("labels",labels,"rows",List.of("A","B","C","D"));
        equal("B,C",expressionText("rows | slice(1,2) | join(',')",ctx));
        equal("C,D",expressionText("rows | slice(-2) | join(',')",ctx));
        equal("B,C",expressionText("rows | slice(1,-1) | join(',')",ctx));
        equal("A,B,C,D",expressionText("rows | slice(-2147483648,2147483647) | join(',')",ctx));
        equal("0/0/0",expressionText("rows | slice(9) | length }}/{{ rows | slice(2,0) | length }}/{{ rows | slice(3,-9) | length",ctx));
        equal("🚀B",expressionText("'A🚀B🎮' | slice(1,2)",ctx));
        equal("🚀B",expressionText("'A🚀B🎮' | slice(-3,-1)",ctx));
        equal("birch,spruce",expressionText("labels | slice(1) | keys | join(',')",ctx));
        equal("true",expressionText("(labels | slice(1,1)).birch is defined",ctx));
        equal("0",expressionText("missing | slice(0) | length",ctx));
        equal("C,D",expressionText("rows | slice(2,null) | join(',')",ctx));
        rejects("slice' start",()->expressionText("rows | slice('1')",ctx));
        rejects("slice' length",()->expressionText("rows | slice(1,1.2)",ctx));
        rejects("slice' length",()->expressionText("rows | slice(1,2147483648)",ctx));
        rejects("slice' expects text",()->expressionText("true | slice(0)",ctx));
        equal("4",expressionText("rows | length",ctx));
    }

    private static void projectColumns() {
        var model = Map.<String,Object>of("field", "id");
        equal("oak,birch", expressionText("[{id:'oak'}, {}, 5, {id:'birch'}] | column(field) | join(',')", model));
        equal("z,a", expressionText("{north:{id:'z'}, south:{id:'a'}} | column('id') | join(',')", model));
        equal("true/3", expressionText("([{id:null}] | column(field) | first) is same as(null) }}/{{ [{id:false},{id:0},{id:''},{}] | column(field) | length", model));
        var typedRows = Map.of("rows", List.of(Map.of("id", false), Map.of("id", 0), Map.of("id", "")));
        equal("true", expressionText("""
                ((rows | column('id'))[0] is same as(false)) and
                ((rows | column('id'))[1] is same as(0)) and
                ((rows | column('id'))[2] is same as(''))
                """, typedRows));
        rejects("derived collection limit", () -> expressionText("rows | map(row => rows | column('id')) | length",
                Map.of("rows", Collections.nCopies(300, Map.of("id", "oak")))));
        equal("0/0", expressionText("missing | column('id') | length }}/{{ null | column('id') | length", model));
        equal("literal", expressionText("[{'item.id':'literal', item:{id:'nested'}}] | column('item.id') | first", model));
        equal("<button />", expressionText("[{id:'<button />'}] | column('id') | first", model));
        rejects("'column' expects a field name", () -> expressionText("[] | column(1)", model));
        rejects("'column' expects a field name", () -> expressionText("[] | column(field)", Map.of("field", "x".repeat(257))));
        rejects("stick:project:2:13: 'column' expects a list or a map",
                () -> new TemplateEngine(id -> "<text>\n{{  false | column('id') }}\n</text>").render("stick:project", model));
        var absent = Collections.nCopies(300, Map.of());
        rejects("evaluation limit", () -> expressionText("rows | map(row => rows | column('absent')) | length",
                Map.of("rows", absent)));
    }

    private static void selectiveTrimming() {
        var labels = Map.of("label", "  🧱-Beacon-🧱  ", "mask", " 🧱-", "side", "right");
        equal("[🧱-Beacon-🧱]", expressionText("'[' ~ (label|trim) ~ ']'", labels));
        equal("Beacon", expressionText("label|trim(mask)", labels));
        equal("[Beacon-🧱  ]", expressionText("'[' ~ (label|trim(mask,'left')) ~ ']'", labels));
        equal("[  🧱-Beacon]", expressionText("'[' ~ (label|trim(mask,side)) ~ ']'", labels));
        equal("[  🧱-Beacon-🧱]", expressionText("'[' ~ (label|trim(null,'right')) ~ ']'", labels));
        equal("[  🧱-Beacon-🧱  ]", expressionText("'[' ~ (label|trim('')) ~ ']'", labels));
        equal("a.b", expressionText("'...a.b.'|trim('.')", labels));
        equal("middle", expressionText("'az-middle-za'|trim('a-z')", labels));
        equal("🚀inner🧱text", expressionText("'🧱🚀inner🧱text🧱'|trim('🧱')", labels));
        equal("", expressionText("'🧱🧱'|trim('🧱')", labels));
        equal("", expressionText("missing|trim()", labels));
        equal("42", expressionText("42|trim()", labels));
        equal("<button/>", expressionText("'...<button/>...'|trim('.')", labels));
        rejects("'trim' side", () -> expressionText("label|trim(mask,'top')", labels));
        rejects("'trim' side", () -> expressionText("label|trim(mask,false)", labels));
        rejects("'trim' character set", () -> expressionText("label|trim(false)", labels));
        rejects("'trim' character set", () -> expressionText("label|trim(mask)", Map.of("label","hi","mask",".".repeat(65))));
        rejects("Text exceeds the filter input limit",
                () -> expressionText("label|trim", Map.of("label"," ".repeat(4097))));
        var diagnostic = new TemplateEngine(id -> "<panel>\n  <text>{{ label | trim(false) }}</text>\n</panel>");
        rejects("stick:trim:2:20", () -> diagnostic.render("stick:trim", labels));
    }

    private static void splitText() {
        var model = Map.<String,Object>of("value", ",a,,b,");
        equal("|a||b|", expressionText("value | split(',') | join('|')", model));
        equal("|a,,b,", expressionText("value | split(',',2) | join('|')", model));
        equal(",a,,b,", expressionText("value | split(',',0) | first", model));
        equal("|a||b", expressionText("value | split(',',-1) | join('|')", model));
        equal("0", expressionText("value | split(',',-2147483648) | length", model));
        equal("1/0", expressionText("'' | split(',') | length }}/{{ '' | split('') | length", model));
        equal("0/0", expressionText("missing | split(',') | length }}/{{ null | split(',') | length", model));
        equal("a|b|c", expressionText("'a.*b.*c' | split('.*') | join('|')", model));
        equal("b|na", expressionText("'banana' | split('ana') | join('|')", model));
        equal("A🧱|✦🚀|Z", expressionText("'A🧱✦🚀Z' | split('',2) | join('|')", model));
        equal("🧱|A", expressionText("'🧱A' | split('') | join('|')", model));
        equal("a+b", expressionText("'a+🧱+b' | split('+🧱+') | join('+')", model));
        equal("0|2", expressionText("'0;2' | split(';') | join('|')", model));
        rejects("'split' expects text", () -> expressionText("25 | split(',')", model));
        rejects("'split' delimiter", () -> expressionText("value | split(false)", model));
        rejects("'split' delimiter", () -> expressionText("value | split(separator)", Map.of("value","a","separator","x".repeat(65))));
        rejects("'split' limit", () -> expressionText("value | split(',',1.5)", model));
        rejects("'split' limit", () -> expressionText("value | split(',',2147483648)", model));
        rejects("'split' chunk size", () -> expressionText("value | split('',0)", model));
        rejects("'split' chunk size", () -> expressionText("value | split('',-1)", model));
        rejects("derived collection limit", () -> expressionText("value | split(',') | length", Map.of("value", ",".repeat(35_000))));
        equal("1", expressionText("value | split(',',1) | length", Map.of("value", ",".repeat(35_000))));
        var nodes = new TemplateEngine(id -> """
                <panel>{% for field in value | split(';') %}<text>{{ field }}</text>{% endfor %}</panel>
                """).render("stick:split", Map.of("value","<button key='fake'/>;🧱&mine"));
        equal(List.of("text","text"), nodes.children().stream().map(Node::tag).toList());
        equal(List.of("<button key='fake'/>","🧱&mine"), nodes.children().stream().map(Node::text).toList());
    }

    private static void endpointFilters() {
        var choices = new LinkedHashMap<String, Object>();
        choices.put("mod:first", null);
        choices.put("mod:last", "last choice");
        var model = Map.of("choices", choices, "arr", List.of(1, 0), "label", "✦Ore🧱", "empty", List.of());
        equal("1/0/✦/🧱", expressionText("arr | first }}/{{ arr | last }}/{{ label | first }}/{{ label | last", model));
        equal("true/last choice", expressionText("(choices | first) is defined }}/{{ choices | last", model));
        equal("false/false/false", expressionText("(empty | first) is defined }}/{{ (missing | last) is defined }}/{{ ('' | last) is defined", model));
        equal("one/new", expressionText("{a: 'one', b: 'two'} | first }}/{{ choices | merge({c: 'new'}) | last", model));
        equal("fallback", expressionText("empty | last ?? 'fallback'", model));
        rejects("'first' expects text", () -> expressionText("true | first", model));
        rejects("'last' expects text", () -> expressionText("22 | last", model));
    }

    private static void reverseCollections() {
        var choices = new LinkedHashMap<String,Object>();
        choices.put("stick:oak", "Oak");
        choices.put("stick:birch", null);
        choices.put("stick:spruce", "Spruce");
        var model = Map.<String,Object>of("choices", choices);
        equal("stick:spruce,stick:birch,stick:oak",
                expressionText("choices | reverse | keys | join(',')", model));
        equal("stick:oak,stick:birch,stick:spruce",
                expressionText("choices | reverse | reverse | keys | join(',')", model));
        equal("true", expressionText("((choices | reverse)['stick:birch'] is defined) and ((choices | reverse)['stick:birch'] is same as(null))", model));
        equal(List.of("stick:oak", "stick:birch", "stick:spruce"), new ArrayList<>(choices.keySet()));
        equal("three,one", expressionText("['one',null,'three'] | reverse | filter(v => v is not same as(null)) | join(',')", model));
        equal("null", expressionText("([1,null] | reverse | first) is same as(null) ? 'null' : 'wrong'", model));
        equal("✦🧱A", expressionText("'A🧱✦' | reverse()", model));
        equal("3", expressionText("'A🧱✦' | reverse | length", model));
        equal("2", expressionText("'é' | length", model)); // Unicode code points, not grapheme clusters.
        equal("2", expressionText("'A🧱B' | slice(1,2) | length", model));
        equal("false/false/0", expressionText("(missing | reverse) is defined }}/{{ (null | reverse) is defined }}/{{ [] | reverse | length", model));
        equal("untouched", expressionText("false ? (true | reverse) : 'untouched'", model));
        rejects("stick:reverse:2:13: 'reverse' expects", () ->
                new TemplateEngine(id -> "<text>\n{{  false | reverse }}\n</text>").render("stick:reverse", model));
        rejects("derived collection limit", () ->
                expressionText("rows | map(row => rows | reverse) | length",
                        Map.of("rows", Collections.nCopies(250, "x"))));
        rejects("derived text limit", () ->
                expressionText("rows | map(row => text | reverse | length) | length",
                        Map.of("rows", Collections.nCopies(20, 0), "text", "🧱".repeat(10_000))));

        var layout = new TemplateEngine(id -> """
                <panel>{% for id, caption in choices | reverse %}<button key="{{ id }}" action="{{ id }}">{{ caption }}</button>{% endfor %}</panel>
                """).render("stick:choices", model);
        equal(List.of("stick:spruce","stick:birch","stick:oak"), layout.children().stream().map(n -> n.attrs().get("key")).toList());
        equal(List.of("stick:spruce","stick:birch","stick:oak"), layout.children().stream().map(n -> n.attrs().get("action")).toList());
    }

    private static void filterCollections() {
        var model=Map.<String,Object>of("min",4,"item","outer");
        equal("5, 6",expressionText("[1,4,5,6] | filter(item => item > min) | join(', ')",model));
        equal("5",expressionText("([1,4,5,6] | filter((item, index) => index >= 2))[0]",model));
        equal("0, 1",expressionText("[4,5,6,7] | filter((item,index) => index >= 2) | keys | join(', ')",model));
        equal("second, third",expressionText("{first:2, second:7, third:8} | filter((v,k) => v > min and k != 'first') | keys | join(', ')",model));
        equal("true",expressionText("([null,false,1] | filter(n => n is same as(null)))[0] is same as(null)",model));
        equal("nil",expressionText("{nil:null, no:false} | filter(v => v is same as(null)) | keys | join",model));
        equal("outer",expressionText("([3] | filter(item => item > 1) | length) ? item : 'empty'",model));
        equal("2, 3",expressionText("[1,2,3] | filter(x => ([2,3] | filter(y => y == x)) is not empty) | join(', ')",model));
        equal("<enchanted & rare>",expressionText("['<enchanted & rare>','common'] | filter(v => v starts with '<') | first",model));
        equal("0",expressionText("[] | filter(x => 1 | slice(0)) | length",model));
        equal("true",expressionText("{} | filter(x => true) is iterable",model));
        rejects("'filter' expects a list or a map",()->expressionText("'shelf' | filter(x => true)",model));
        rejects("non-reserved collection parameter",()->expressionText("[1] | filter(loop => true)",model));
        rejects("different names",()->expressionText("[1] | filter((x,x) => true)",model));
        rejects("Expected '=>'",()->expressionText("[1] | filter(x = x)",model));
        rejects("Unexpected expression token '=>'",()->expressionText("item => item",model));
        var input=java.util.Collections.nCopies(300,1);
        rejects("evaluation limit",()->expressionText("values | filter(x => (values | filter(y => false)) is not empty) | length",Map.of("values",input)));
        rejects("derived collection limit",()->expressionText("values | filter(x => (values | filter(y => true)) is not empty) | length",Map.of("values",input)));
    }

    private static void mapCollections() {
        var model=Map.<String,Object>of("fallback","external","x","unchanged");
        equal("OAK, ASH",expressionText("['oak','ash'] | map(x => x | upper) | join(', ')",model));
        equal("0, 1",expressionText("['oak','ash'] | map((x,i) => i) | join(', ')",model));
        equal("oak, ash",expressionText("{oak:3, ash:5} | map((value,key) => key) | join(', ')",model));
        equal("oak, ash",expressionText("{oak:3, ash:5} | map(x => null) | keys | join(', ')",model));
        equal("external",expressionText("['oak'] | map((x) => fallback) | first",model));
        equal("unchanged",expressionText("([1] | map(x => 2) | first) == 2 ? x : 'wrong'",model));
        equal("true",expressionText("([1] | map(x => unknown))[0] === null",model));
        equal("true",expressionText("({oak:1} | map(x => null)).oak === null",model));
        equal("B, C",expressionText("['a','b','c'] | filter(v => v != 'a') | map(v => v | upper) | join(', ')",model));
        equal("<OAK & ASH>",expressionText("['<oak & ash>'] | map(x => x | upper) | first",model));
        equal("0",expressionText("[] | map(x => 1 | slice(0)) | length",model));
        rejects("'map' expects a list or a map",()->expressionText("'wood' | map(x => x)",model));
        rejects("different names",()->expressionText("[1] | map((x,x) => x)",model));
        var input=java.util.Collections.nCopies(300,1);
        rejects("derived collection limit",()->expressionText("values | map(x => values | map(y => y)) | length",Map.of("values",input)));
    }

    private static void sortCollections() {
        var model=Map.<String,Object>of();
        equal("-4, 1, 2, 10",expressionText("[10,2,-4,1] | sort | join(', ')",model));
        equal("10, 2, apple",expressionText("['2','apple','10'] | sort() | join(', ')",model));
        equal("left,right,late",expressionText("{late:10,left:1,right:1} | sort | keys | join(',')",model));
        equal("a,b,c",expressionText("{c:{rank:3},a:{rank:1},b:{rank:2}} | sort_by(row => row.rank) | keys | join(',')",model));
        equal("a,b,z",expressionText("{z:1,b:2,a:3} | sort_by((value,key) => key) | keys | join(',')",model));
        equal("a,b,c",expressionText("['a','b','c'] | sort_by((value,index) => index) | join(',')",model));
        equal("b,a,c",expressionText("{a:{},b:{rank:1},c:{rank:null}} | sort_by(row => row.rank) | keys | join(',')",model));
        equal("true",expressionText("([null,1,null] | sort)[1] === null",model));
        equal("0",expressionText("[] | sort | length",model));
        equal("0,1",expressionText("[2,1] | sort | keys | join(',')",model));
        equal("1",expressionText("({row:1} | sort).row",model));
        rejects("Sorting expects",()->expressionText("'wood' | sort",model));
        rejects("Sort keys must",()->expressionText("[1,'1'] | sort",model));
        rejects("Sort keys must",()->expressionText("[true] | sort",model));
        rejects("Sort keys must",()->expressionText("[[1],[2]] | sort",model));
        rejects("at most 512",()->expressionText("rows | sort",Map.of("rows",java.util.Collections.nCopies(513,1))));
        equal("512",expressionText("rows | sort | length",Map.of("rows",java.util.Collections.nCopies(512,1))));
        rejects("derived text limit",()->expressionText("rows | sort | sort | length",
                Map.of("rows",java.util.Collections.nCopies(512,"z".repeat(300)))));
    }

    private static void batchCollections() {
        var model=Map.<String,Object>of();
        equal("2",expressionText("['a','b','c'] | batch(2) | length",model));
        equal("a, b",expressionText("(['a','b','c'] | batch(2))[0] | join(', ')",model));
        equal("c",expressionText("(['a','b','c'] | batch(2))[1] | join(', ')",model));
        equal("c, -",expressionText("(['a','b','c'] | batch(2,'-'))[1] | join(', ')",model));
        equal("true",expressionText("(['a'] | batch(2,null))[0][1] === null",model));
        equal("three",expressionText("({one:1,two:2,three:3} | batch(2))[1] | keys | join",model));
        equal("3, -",expressionText("({one:1,two:2,three:3} | batch(2,'-',false))[1] | join(', ')",model));
        equal("2",expressionText("({one:1,two:2} | batch(2,null))[0].two",model));
        equal("0",expressionText("[] | batch(2,'-') | length",model));
        equal("true",expressionText("([1,2,3] | batch(2))[0][2] is not defined",model));
        rejects("whole number from 1 to 64",()->expressionText("[] | batch(0)",model));
        rejects("whole number from 1 to 64",()->expressionText("[] | batch(1.5)",model));
        rejects("whole number from 1 to 64",()->expressionText("[] | batch(65)",model));
        rejects("'batch' expects a list or a map",()->expressionText("'wood' | batch(2)",model));
        rejects("preserve-keys argument must be boolean",()->expressionText("[1] | batch(2,0,'true')",model));
        rejects("cannot pad a key-preserving map",()->expressionText("{one:1} | batch(2,null)",model));
        rejects("derived collection limit",()->expressionText("groups | batch(1) | length",Map.of(
                "groups",java.util.Collections.nCopies(16500,null))));
    }

    private static void replaceText() {
        var ctx = Map.<String, Object>of("label", "{item}: {count}", "item", "<Oak & Ash>", "count", 2);
        equal("<Oak & Ash>: 2", expressionText("label | replace({'{item}': item, '{count}': count})", ctx));
        equal("Y/X", expressionText("'ab/a' | replace({a:'X', ab:'Y'})", ctx));
        equal("Y/X", expressionText("'ab/a' | replace({ab:'Y', a:'X'})", ctx));
        equal("bc", expressionText("'ab' | replace({a:'b', b:'c'})", ctx));
        equal("ab", expressionText("'a.b' | replace({'.':''})", ctx));
        equal("a", expressionText("'a' | replace({})", ctx));
        equal("", expressionText("'' | replace({x:'y'})", ctx));
        equal("no match", expressionText("'no match' | replace({X:'y'})", ctx));
        equal("a👋", expressionText("'a✨' | replace({'✨':'👋'})", ctx));
        rejects("expects text", () -> expressionText("2 | replace({a:'x'})", ctx));
        rejects("map of placeholders", () -> expressionText("label | replace([])", ctx));
        rejects("1–64", () -> expressionText("label | replace({'':'x'})", ctx));
        rejects("1–64", () -> expressionText("label | replace(replacements)",
                Map.of("label", "x", "replacements", Map.of("x".repeat(65), "y"))));
        var many = new LinkedHashMap<String, String>();
        for (int i = 0; i < 33; i++) many.put("key" + i, "value");
        rejects("at most 32", () -> expressionText("label | replace(replacements)",
                Map.of("label", "x", "replacements", many)));
        rejects("scalar", () -> expressionText("label | replace({a:['x']})", ctx));
        var output = Map.of("source", "a".repeat(512), "expanded", "b".repeat(1024));
        rejects("derived text limit", () -> expressionText("source | replace({a:expanded})", output));
    }

    private static void joinedText() {
        var ctx = Map.of("arr", List.of("oak", "birch", "spruce"), "empty", List.of());
        equal("oakbirchspruce", expressionText("arr | join", ctx));
        equal("oak / birch / spruce", expressionText("arr | join(' / ')", ctx));
        equal("oak, birch and spruce", expressionText("arr | join(', ', ' and ')", ctx));
        equal("A + C", expressionText("{first: 'A', second: 'C'} | join(', ', ' + ')", ctx));
        equal("only", expressionText("'only' | join('!', '?')", ctx));
        equal("true/0//", expressionText("true | join }}/{{ 0 | join() }}/{{ missing | join }}/{{ empty | join", ctx));
        equal("A<em>B</em>", expressionText("{a: 'A', b: '<em>B</em>'} | join()", ctx));
        rejects("'join' separators must be text", () -> expressionText("arr | join(false)", ctx));
        rejects("Expected", () -> expressionText("arr | join('x', 'y', 'z')", ctx));
        rejects("derived text limit", () -> new TemplateEngine(id -> """
            <t>{% for row in rows %}{% set a = labels | join(separator) %}{% endfor %}</t>
            """).render("stick:quota", Map.of(
                "rows", Collections.nCopies(32, 0), "labels", List.of("a", "b", "c"), "separator", "x".repeat(8192))));
    }

    private static void optionalIncludes() {
        var assets = new HashMap<String, String>();
        assets.put("stick:root", """
            <panel>{% include 'stick:addon' ignore missing with model only %}<text>Base</text></panel>
            """);
        var engine = new TemplateEngine(assets::get);
        engine.validate("stick:root");
        equal(List.of("Base"), engine.render("stick:root", Map.of("model", false)).children().stream().map(Node::text).toList());
        assets.put("stick:addon", "<text>{{ caption }} / {{ hidden is defined }}</text>");
        engine.validate("stick:root");
        equal(List.of("Extra / false", "Base"), engine.render("stick:root", Map.of(
            "model", Map.of("caption", "Extra"), "hidden", true)).children().stream().map(Node::text).toList());
        rejects("expects a map", () -> engine.render("stick:root", Map.of("model", false)));
        assets.put("stick:addon", "<text>{% fake %}</text>");
        rejects("Unknown template tag", () -> engine.validate("stick:root"));
        rejects("Unknown template tag", () -> engine.render("stick:root", Map.of()));
        assets.put("stick:addon", "<text>{% include 'stick:nested' %}</text>");
        rejects("Missing STICK template stick:nested", () -> engine.validate("stick:root"));
        rejects("Missing STICK template stick:nested", () -> engine.render("stick:root", Map.of("model", Map.of())));
        assets.put("stick:addon", "{% extends 'stick:absent' %}");
        rejects("Missing STICK template stick:absent", () -> engine.validate("stick:root"));
        rejects("Missing STICK template stick:absent", () -> engine.render("stick:root", Map.of("model", Map.of())));
        assets.put("stick:addon", "{% include 'stick:root' ignore missing %}");
        rejects("Circular STICK template chain", () -> engine.validate("stick:root"));
        rejects("Circular STICK template chain", () -> engine.render("stick:root", Map.of("model", Map.of())));
    }

    private static void includeFallbacks() {
        var assets = new HashMap<String, String>();
        assets.put("stick:root", """
            <panel>{% include ['theme:premium', "stick:default"] with {title: title} only %}</panel>
            """);
        assets.put("stick:default", "<text>D: {{ title }} / {{ hidden is defined }}</text>");
        var engine=new TemplateEngine(assets::get);
        var view=Map.of("title","Preview","hidden",true);
        engine.validate("stick:root");
        equal("D: Preview / false",engine.render("stick:root",view).children().getFirst().text());
        assets.put("theme:premium","<text>P: {{ title }}</text>");
        equal("P: Preview",engine.render("stick:root",view).children().getFirst().text());
        assets.put("stick:default","<text>{% fake %}</text>");
        equal("P: Preview",engine.render("stick:root",view).children().getFirst().text());
        rejects("Unknown template tag",()->engine.validate("stick:root"));
        assets.put("stick:default","<text>Safe</text>");
        assets.put("theme:premium","<text>{% include 'theme:required' %}</text>");
        rejects("Missing STICK template theme:required",()->engine.render("stick:root",view));
        assets.remove("theme:premium");
        assets.remove("stick:default");
        rejects("No available STICK include candidate",()->engine.validate("stick:root"));
        rejects("No available STICK include candidate",()->engine.render("stick:root",view));
        assets.put("stick:root", "<text>A{% include ['theme:premium','stick:default'] ignore missing %}B</text>");
        engine.validate("stick:root");
        equal("AB",engine.render("stick:root",view).text());
        rejects("quoted resource IDs",()->new TemplateEngine(id->"<text>{% include [chosen, 'stick:x'] %}</text>").validate("stick:root"));
        rejects("Duplicate include candidate",()->new TemplateEngine(id->"<text>{% include ['stick:x', 'stick:x'] %}</text>").validate("stick:root"));
        rejects("at most 8",()->new TemplateEngine(id->"<text>{% include ["+
            String.join(",",java.util.stream.IntStream.range(0,9).mapToObj(i->"'stick:f"+i+"'").toList())+"] %}</text>").validate("stick:root"));
    }

    private static void nestedLoopMetadata() {
        var assets = Map.of(
            "stick:labels", """
                <panel>{% for group in groups %}
                  {% for row in group %}
                    <text>{{ loop.parent.loop.index }}.{{ loop.index }}: {{ row }} / {{ loop.parent.secret is defined }}</text>
                  {% endfor %}
                  {% with {group: group} only %}
                    {% for row in group %}<text>{{ loop.parent is defined }}</text>{% endfor %}
                  {% endwith %}
                  {% include 'stick:isolated' with {loop: loop, group: group} only %}
                {% endfor %}</panel>
                """,
            "stick:isolated", """
                {% for row in group %}<text>{{ loop.parent.loop.index }} via explicit include</text>{% endfor %}
                """
        );
        var rows=new TemplateEngine(assets::get).render("stick:labels",Map.of(
            "groups",List.of(List.of("oak"),List.of("birch")),"secret","private","loop",Map.of("index",99))).children();
        equal(List.of("1.1: oak / false", "false", "1 via explicit include",
            "2.1: birch / false", "false", "2 via explicit include"), rows.stream().map(Node::text).toList());
        equal("false",new TemplateEngine(id->"<t>{% for item in rows %}{{ loop.parent is defined }}{% endfor %}</t>")
            .render("stick:outer",Map.of("rows",List.of("oak"),"loop",Map.of("index",99))).text());
        equal("1.1.1",new TemplateEngine(id->"""
            <t>{% for a in rows %}{% for b in rows %}{% for c in rows %}
            {{ loop.parent.loop.parent.loop.index }}.{{ loop.parent.loop.index }}.{{ loop.index }}
            {% endfor %}{% endfor %}{% endfor %}</t>
            """).render("stick:three",Map.of("rows",List.of("oak"))).text());
    }

    private static void cycleValues() {
        var ctx = Map.of("name","Tazz","cycle","binding");
        equal("A/B/A",expressionText("cycle(['A','B'],0) }}/{{ cycle(['A','B'],1) }}/{{ cycle(['A','B'],2)",ctx));
        equal("Tazz/binding/0",expressionText("[name,null,][0] }}/{{ cycle }}/{{ [] | length",ctx));
        equal("B/true/true",expressionText("cycle(['A','B'],9223372036854775807) }}/{{ [null][0] is defined }}/{{ [missing][0] is empty",ctx));
        equal("inner",expressionText("cycle([[name],['inner']],1)[0]",ctx));
        rejects("nonempty list",()->expressionText("cycle([],0)",ctx));
        rejects("nonempty list",()->expressionText("cycle({a:'A'},0)",ctx));
        rejects("nonnegative whole number",()->expressionText("cycle(['a'],-1)",ctx));
        rejects("nonnegative whole number",()->expressionText("cycle(['a'],1.5)",ctx));
        rejects("nonnegative whole number",()->expressionText("cycle(['a'],'1')",ctx));
        rejects("at most 64",()->expressionText("["+String.join(",",java.util.Collections.nCopies(65,"0"))+"] | length",ctx));
    }

    private static void lintFragmentInputKeys() {
        var templates = Map.of(
            "stick:chip","{% inputs label, selected = false %}<button>{{ label }}</button>",
            "stick:good","<panel>{% include 'stick:chip' with {label: row.name} %}</panel>",
            "stick:typo","<panel>\n{% if false %}{% include 'stick:chip' with {label: 'x', seleced: true} %}{% endif %}</panel>",
            "stick:missing","<panel>{% include 'stick:chip' with {} %}</panel>",
            "stick:dynamic","<panel>{% include 'stick:chip' with row %}</panel>",
            "stick:alternate","{% inputs label, icon %}<button>{{ label }}</button>",
            "stick:fallback","<panel>{% include ['stick:chip','stick:alternate'] with {label: 'x'} %}</panel>");
        var engine=new TemplateEngine(templates::get);
        engine.validate("stick:good");
        engine.validate("stick:dynamic");
        rejects("stick:typo:2:15:",()->engine.validate("stick:typo"),"undeclared input 'seleced'");
        rejects("missing input 'label'",()->engine.validate("stick:missing"));
        rejects("missing input 'icon'",()->engine.validate("stick:fallback"));
        equal("x",engine.render("stick:fallback",Map.of()).children().getFirst().text());
        rejects("missing input 'label'",()->engine.render("stick:dynamic",Map.of("row",Map.of())));
        equal("From model",engine.render("stick:dynamic",Map.of("row",Map.of("label","From model"))).children().getFirst().text());
    }

    private static void declaredFragmentDefaults() {
        var templates = new LinkedHashMap<String,String>();
        templates.put("stick:component", "{% inputs title='Waiting, <here>', active=false, amount=-2.5, note=null %}<text class=\"{{active ? 'on' : 'off'}}\">{{ title ?? 'Explicit blank' }}/{{ amount }}/{{ note is defined }}</text>");
        templates.put("stick:isolated", "<panel>{% include 'stick:component' %}</panel>");
        templates.put("stick:explicit", "<panel>{% include 'stick:component' with {title:null, active:true, amount:0} %}</panel>");
        templates.put("stick:extra", "<panel>{% include 'stick:component' with {typo:'unintended'} %}</panel>");
        templates.put("stick:wrong", "<panel>{% include 'stick:component' with false %}</panel>");
        var engine=new TemplateEngine(templates::get);
        engine.validate("stick:isolated");
        var node=engine.render("stick:isolated",Map.of("title","not visible","active",true)).children().getFirst();
        equal("Waiting, <here>/-2.5/true",node.text());
        equal("off",node.attrs().get("class"));
        var explicit=engine.render("stick:explicit",Map.of()).children().getFirst();
        equal("Explicit blank/0/true",explicit.text());
        equal("on",explicit.attrs().get("class"));
        equal("Waiting, <here>/-2.5/true",engine.render("stick:component",Map.of()).text());
        rejects("undeclared input 'typo'",()->engine.render("stick:extra",Map.of()));
        rejects("expects an explicit 'with' map",()->engine.render("stick:wrong",Map.of()));
        rejects("scalar literals",()->new TemplateEngine(id->"{% inputs value = controller %}<text/>").validate("stick:x"));
        rejects("scalar literals",()->new TemplateEngine(id->"{% inputs value = [] %}<text/>").validate("stick:x"));
        rejects("Expected ','",()->new TemplateEngine(id->"{% inputs value = true or false %}<text/>").validate("stick:x"));
    }

    private static void conditionalFragmentInputs() {
        var assets = new LinkedHashMap<String,String>();
        assets.put("stick:choice", "{% inputs title, hint = '' %}<text>{{ title }}{{ hint }}</text>");
        assets.put("stick:card", "{% inputs title %}<panel>{% slot body %}<text>{{ title }}</text>{% endslot %}</panel>");
        assets.put("stick:valid", "<panel>{% include 'stick:choice' with on ? {title: 'A', hint: label} : {title: 'B'} only %}</panel>");
        assets.put("stick:missing", """
            <panel>
              {% include 'stick:choice' with ready
                ? {title: 'A'}
                : {hint: 'B'} only %}
            </panel>
            """);
        assets.put("stick:unknown", "<panel>{% include 'stick:choice' with on ? data : nested ? {title: 'A'} : {title: 'B', hnit: 1} %}</panel>");
        assets.put("stick:mixed", "<panel>{% include 'stick:choice' with on ? {title: 'A'} : data %}</panel>");
        assets.put("stick:compose", "{% compose 'stick:card' with ready ? { title: subtitle } : {} %}{% endcompose %}");
        assets.put("stick:legacy", "<text>{{ anything }}</text>");
        assets.put("stick:unbound", "<panel>{% include 'stick:legacy' with on ? {anything: 'A'} : {} %}</panel>");
        var engine=new TemplateEngine(assets::get);
        engine.validate("stick:valid");
        engine.validate("stick:mixed");
        engine.validate("stick:unbound");
        equal("AX",engine.render("stick:valid",Map.of("on",true,"label","X")).children().getFirst().text());
        equal("B",engine.render("stick:valid",Map.of("on",false)).children().getFirst().text());
        equal("A",engine.render("stick:missing",Map.of("ready",true)).children().getFirst().text());
        rejects("stick:missing:4:7:",()->engine.validate("stick:missing"),"missing input 'title'");
        rejects("undeclared input 'hnit'",()->engine.validate("stick:unknown"));
        rejects("missing input 'title'",()->engine.validate("stick:compose"));
        rejects("missing input 'title'",()->engine.render("stick:mixed",Map.of("on",false,"data",Map.of())));
    }

    private static void declaredFragmentInputs() {
        var templates = new LinkedHashMap<String,String>();
        templates.put("stick:component", "{# Palette cell #}\n{% inputs title, active %}<button class=\"{{active ? 'on' : 'off'}}\">{{ title }} / {{ caller ?? 'private' }}</button>");
        templates.put("stick:screen", "<panel>{% include 'stick:component' with {title:label, active:enabled} %}</panel>");
        templates.put("stick:missing", "<panel>\n{% include 'stick:component' with {title:label} %}</panel>");
        templates.put("stick:extra", "<panel>{% include 'stick:component' with {title:label, active:false, caller:'extra'} %}</panel>");
        templates.put("stick:implicit", "<panel>{% include 'stick:component' %}</panel>");
        templates.put("stick:alternate", "<button>Fallback</button>");
        templates.put("stick:fallback", "<panel>{% include ['stick:component','stick:alternate'] ignore missing with {title:label} %}</panel>");
        templates.put("stick:descendant", "{% extends 'stick:component' %}");
        var engine=new TemplateEngine(templates::get);
        var values=Map.of("label","Oak < Ash","enabled",true,"caller","hidden");
        engine.validate("stick:screen");
        var node=engine.render("stick:screen",values).children().getFirst();
        equal("Oak < Ash / private",node.text());
        equal("on",node.attrs().get("class"));
        equal("off",engine.render("stick:screen",Map.of("label","Spruce","enabled",false)).children().getFirst().attrs().get("class"));
        equal(" / private",engine.render("stick:component",Map.of("title","","active",true)).text());
        var nullable=new LinkedHashMap<String,Object>();
        nullable.put("title",null);
        nullable.put("active",false);
        equal(" / private",engine.render("stick:component",nullable).text());
        rejects("stick:missing:2:1:",()->engine.render("stick:missing",values),"missing input 'active'");
        rejects("undeclared input 'caller'",()->engine.render("stick:extra",values));
        rejects("requires an explicit 'with' map",()->engine.validate("stick:implicit"));
        rejects("expects an explicit 'with' map",()->engine.render("stick:implicit",Map.of("title","Hi","active",true)));
        rejects("missing input 'active'",()->engine.render("stick:fallback",values));
        rejects("Cannot extend input-bound fragment",()->engine.validate("stick:descendant"));
        rejects("Cannot extend input-bound fragment",()->engine.render("stick:descendant",values));
        templates.remove("stick:component");
        equal("Fallback",engine.render("stick:fallback",values).children().getFirst().text());
        rejects("Duplicate fragment input",()->new TemplateEngine(id->"{% inputs status, status %}<text/>").validate("stick:x"));
        rejects("standalone fragment",()->new TemplateEngine(id->"<panel>{% inputs title %}</panel>").validate("stick:x"));
        rejects("non-reserved",()->new TemplateEngine(id->"{% inputs loop %}<text/>").validate("stick:x"));
    }

    private static void scopedComposition() {
        var engine = new TemplateEngine(Map.of(
            "stick:layout", """
                <panel>
                  {% set title = user.name | upper %}
                  {% include 'stick:card' with {title: title, "inner": {n: 2}} only %}
                  {% include 'stick:card' with {title: 'second', inner: {n: 3}} %}
                  {% include 'stick:empty' only %}
                  {% for x in rows %}{% set title = x %}<loop>{{ title }}</loop>{% endfor %}
                  <after>{{ title }} / {{ nested | default('not leaked') }}</after>
                </panel>
                """,
            "stick:card","""
                {% set nested = title | lower %}
                <card title="{{ title }}" number="{{ inner.n }}" parent="{{ hidden | default('isolated') }}">{{ nested }}</card>
                """,
            "stick:empty","<empty>{{ hidden | default('none') }}</empty>"
        )::get);
        var root=engine.render("stick:layout", Map.of("user", Map.of("name", "Apple"), "hidden", "caller-only", "rows", List.of("one", "two")));
        var children=root.children();
        equal("APPLE",children.get(0).attrs().get("title"));
        equal("2",children.get(0).attrs().get("number"));
        equal("isolated",children.get(0).attrs().get("parent"));
        equal("apple",children.get(0).text());
        equal("caller-only",children.get(1).attrs().get("parent"));
        equal("none",children.get(2).text());
        equal("one",children.get(3).text());
        equal("two",children.get(4).text());
        equal("APPLE / not leaked",children.get(5).text());
        equal("ok", new TemplateEngine(id -> "<t>{{ {a: 'ok'}.a }}</t>").render("stick:map",Map.of()).text());
        equal("only", new TemplateEngine(id -> id.equals("stick:root") ?
            "{% include 'stick:child' with {p: 'only'} %}" : "<t>{{ p }}</t>").render("stick:root",Map.of()).text());
        rejects("Duplicate map key", () -> new TemplateEngine(id -> "<t>{{ {a: 1, 'a': 2}.a }}</t>").render("stick:map",Map.of()));
        rejects("set name", () -> new TemplateEngine(id -> "<t>{% set loop = 1 %}</t>").render("stick:set",Map.of()));
        rejects("set name", () -> new TemplateEngine(id -> "<t>{% set bad = %}</t>").render("stick:set",Map.of()));
    }

    private static void scopedMapAssignments() {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var helpers = TemplateExtensions.builder().function("fixture::shelf", 0, args -> {
            calls.incrementAndGet();
            return Map.of("title", "<Shelf>", "blocked", false, "item-id", "minecraft:bookshelf");
        }).build();
        var engine = new TemplateEngine(id -> """
                <panel>{% set {title: name, blocked, 'item-id': id, missing: extra} = fixture::shelf() %}
                  <button key="{{ id }}" disabled="{{ blocked }}">{{ name }}</button>
                  {% if true %}{% set {title: name} = {title: 'Local'} %}<text>{{ name }}</text>{% endif %}
                  <text>{{ name }} / {{ extra is same as(null) }} / {{ extra is defined }}</text>
                </panel>
                """);
        var root = engine.render("stick:map-set", Map.of("name", "Parent", "extra", "Parent extra"), helpers);
        equal(1, calls.get());
        equal("minecraft:bookshelf", root.children().get(0).attrs().get("key"));
        equal("false", root.children().get(0).attrs().get("disabled"));
        equal("<Shelf>", root.children().get(0).text());
        equal("Local", root.children().get(1).text());
        equal("<Shelf> / true / true", root.children().get(2).text());
        var swap = new TemplateEngine(id -> "<t>{% set {right: left, left: right} = {left: left,right: right} %}{{ left }}/{{ right }}</t>");
        equal("B/A", swap.render("stick:swap", Map.of("left", "A", "right", "B")).text());
        var fallback = new TemplateEngine(id -> "<t>{% set {title} = view ?? {} %}{{ title ?? 'Untitled' }}</t>");
        equal("Untitled", fallback.render("stick:map-set", Map.of()).text());
        var zeros = new TemplateEngine(id -> "<t>{% set {zero, blank} = {zero: 0, blank: ''} %}{{ zero }}/{{ blank is same as('') }}</t>");
        equal("0/true", zeros.render("stick:map-set", Map.of()).text());
        rejects("Map assignment expects a map", () -> new TemplateEngine(id ->
                "<text>{% set {a} = ['nope'] %}</text>").render("stick:map-set", Map.of()));
        rejects("stick:map-set:3:8: Duplicate map assignment target 'local'", () -> new TemplateEngine(id ->
                "<text>\n{% set {a: local,\n    b: local} = input %}\n</text>").validate("stick:map-set"));
        rejects("non-reserved name", () -> new TemplateEngine(id ->
                "<text>{% set {a: loop} = {} %}</text>").validate("stick:map-set"));
        rejects("explicit binding name", () -> new TemplateEngine(id ->
                "<text>{% set {'item-id'} = {} %}</text>").validate("stick:map-set"));
        rejects("Expected a map key", () -> new TemplateEngine(id ->
                "<text>{% set {} = {} %}</text>").validate("stick:map-set"));
        var many = String.join(",", java.util.stream.IntStream.range(0, 17).mapToObj(i -> "key" + i).toList());
        rejects("at most 16 targets", () -> new TemplateEngine(id ->
                "<text>{% set {" + many + "} = {} %}</text>").validate("stick:map-set"));
    }

    private static void conditionalValues() {
        var ctx = Map.<String, Object>of("ready", true, "caption", "A < B");
        equal("A < B", expressionText("ready ? caption : 'Waiting'", ctx));
        equal("Waiting", expressionText("missing ? caption : 'Waiting'", ctx));
        equal("ok", expressionText("true ? 'ok' : (4 > 'x')", ctx));
        equal("ok", expressionText("false ? (4 > 'x') : 'ok'", ctx));
        equal("yes", expressionText("missing ?? true ? 'yes' : 'no'", ctx));
        equal("no", expressionText("false ?? true ? 'yes' : 'no'", ctx));
        equal("inner", expressionText("true ? false ? 'unselected' : 'inner' : 'outer'", ctx));
        equal("inner", expressionText("false ? 'outer' : (true ? 'inner' : 'unselected')", ctx));
        equal("tail", expressionText("true ? false : true ? 'head' : 'tail'", ctx));
        equal("A < B", expressionText("{label: ready ? caption : 'empty'}.label", ctx));
        equal("one", expressionText("cycle(ready ? ['one'] : [], 0)", ctx));
        equal("a", expressionText("'A' | replace(ready ? {A:'a'} : {})", ctx));
        rejects("Expected ':'", () -> expressionText("true ? 'yes'", ctx));
        rejects("expression value", () -> expressionText("true ? : 'no'", ctx));
        rejects("expression value", () -> expressionText("true ? 'yes' :", ctx));
    }

    private static void optionalBindings() {
        var ctx = new HashMap<String,Object>();
        ctx.put("presentNull", null);
        ctx.put("presentFalse", false);
        ctx.put("presentZero", 0);
        ctx.put("presentEmpty", "");
        ctx.put("map", Collections.singletonMap("nullable", null));
        ctx.put("list", Collections.singletonList(null));
        equal("true/false/true", expressionText("presentNull is defined }}/{{ missing is defined }}/{{ missing is not defined", ctx));
        equal("true/false/true/false", expressionText("map.nullable is defined }}/{{ map['missing'] is defined }}/{{ list[0] is defined }}/{{ list[1] is defined", ctx));
        equal("false/0/", expressionText("presentFalse ?? 'fallback' }}/{{ presentZero ?? 'fallback' }}/{{ presentEmpty ?? 'fallback'", ctx));
        equal("fallback/fallback/end", expressionText("presentNull ?? 'fallback' }}/{{ missing ?? 'fallback' }}/{{ missing ?? map.nullable ?? 'end'", ctx));
        equal("0", expressionText("presentZero ?? (4 > 'x')", ctx));
        equal("false", expressionText("missing or false ?? 'fallback'", ctx));
        equal("true", expressionText("missing or (missing ?? 'fallback')", ctx));
        equal("fallback", expressionText("missing | default('fallback')", ctx));
        equal("0", expressionText("missing | length", ctx));
        equal("", expressionText("missing", ctx));
        equal("true", expressionText("missing == null", ctx));
        equal("a", expressionText("{label: missing ?? 'a'}.label", ctx));
        equal("true", expressionText("{field: missing}.field is defined", ctx));
        equal("true", new TemplateEngine(id -> "<t>{% set written = missing %}{{ written is defined }}</t>").render("stick:set",ctx).text());
        rejects("expression value", () -> expressionText("missing ??", ctx));
    }

    private static String expressionText(String expr, Map<String, ?> ctx) {
        return new TemplateEngine(id -> "<t>{{ " + expr + " }}</t>").render("stick:expr",ctx).text();
    }

    private static void whitespaceControl() {
        var model=Map.of("b","B");
        equal("ABC",new TemplateEngine(id->"<text>A \n {{- b -}}\n C</text>").render("stick:space",model).text());
        equal("A\nB\n C",new TemplateEngine(id->"<text>A\n\t{{~ b ~}}\t\n C</text>").render("stick:space",model).text());
        equal("A  B  C",new TemplateEngine(id->"<text>A  {{ b }}  C</text>").render("stick:space",model).text());
        equal("AC",new TemplateEngine(id->"<text>A \n{#- note -#}\n C</text>").render("stick:space",model).text());
        equal("ABC",new TemplateEngine(id->"<text>A {%- if true -%} B {%- endif -%} C</text>").render("stick:space",model).text());
        equal("A-3B",new TemplateEngine(id->"<text>A {{- -3 -}} B</text>").render("stick:space",model).text());
        equal("A-~B",new TemplateEngine(id->"<text>A {{- '-~' -}} B</text>").render("stick:space",model).text());
        equal("A  B ",new TemplateEngine(id->"<text>A {{ ' B ' -}} </text>").render("stick:space",model).text());
        rejects("stick:space:3:",()->new TemplateEngine(id->"<text>A{{ 'B' -}}\r\n \r\n&wrong;</text>").render("stick:space",model));
    }

    private static void interpolationIsData() {
        String hostile = "\"/><action key='send'>bad</action>& {{ raw }}";
        var engine = new TemplateEngine(id -> "<text a=\"{{ model }}\">{{ model }}</text>");
        Node node = engine.render("stick:text", Map.of("model", hostile));
        equal(hostile, node.text());
        equal(hostile, node.attrs().get("a"));
        equal(List.of(), node.children());
        rejects("rendered markup", () -> new TemplateEngine(id -> "<{{ model }}/>").render("stick:text", Map.of("model", "button")));
        rejects("rendered markup", () -> new TemplateEngine(id -> "<text {{ model }}=\"yes\"/>").render("stick:text", Map.of("model", "action")));
        rejects("DOCTYPE", () -> new TemplateEngine(id -> """
            <!DOCTYPE t [<!ENTITY file SYSTEM "file:///unreachable-template-test">]>
            <t>&file;</t>
            """).render("stick:text", Map.of()));
        rejects("Processing instructions", () -> new TemplateEngine(id -> "<?external do='read'?><t/>")
            .render("stick:text", Map.of()));
        rejects("non-data Java value", () -> engine.render("stick:text", Map.of("model", new Object() {
            @Override public String toString() { throw new AssertionError("Called an arbitrary Java object"); }
        })));
        rejects("invalid XML character", () -> engine.render("stick:text", Map.of("model", "no\u0000")));
        rejects("must be finite", () -> engine.render("stick:text", Map.of("model", Double.NaN)));
    }

    private static void inheritanceEdgeDiagnostics() {
        var assets=new HashMap<>(Map.of(
            "stick:entry","{% extends 'shared:middle' %}{% block body %}<text>Child</text>{% endblock %}",
            "shared:middle","{# independent template #}\n  {% extends 'shared:base' %}"));
        var engine=new TemplateEngine(assets::get);
        checkInheritanceFailure(engine,"shared:middle:2:3: Missing STICK template shared:base");
        assets.put("shared:base","{% inputs heading %}<text>{{ heading }}</text>");
        checkInheritanceFailure(engine,"shared:middle:2:3: Cannot extend input-bound fragment shared:base");
        assets.put("shared:base","{% macro badge() %}<text>Badge</text>{% endmacro %}");
        checkInheritanceFailure(engine,"shared:middle:2:3: Cannot extend macro library shared:base; import it instead");
        assets.put("shared:base","{# loops back #}\n{% extends 'stick:entry' %}");
        checkInheritanceFailure(engine,"shared:base:2:1: Circular STICK template chain");
        assets.put("shared:base","{# broken parent #}\n{% unknown %}");
        checkInheritanceFailure(engine,"shared:base:2:1: Unknown template tag");
        assets.put("shared:base","<panel>{% block body %}<text>Base</text>{% endblock %}</panel>");
        engine.validate("stick:entry");
        equal("Child",engine.render("stick:entry",Map.of()).children().getFirst().text());
        equal("Child",engine.renderFragment("stick:entry","body",Map.of()).getFirst().text());
    }

    private static void checkInheritanceFailure(TemplateEngine engine,String expected) {
        rejects(expected,()->engine.validate("stick:entry"));
        rejects(expected,()->engine.render("stick:entry",Map.of()));
        rejects(expected,()->engine.renderFragment("stick:entry","body",Map.of()));
    }

    private static void resourceValidation() {
        rejects("namespaced", () -> new TemplateEngine(id -> "<t/>").render("../files", Map.of()));
        rejects("traversal", () -> new TemplateEngine(id -> "<t/>").render("stick:gui/../files", Map.of()));
        rejects("Missing STICK template stick:missing", () -> new TemplateEngine(id -> null).render("stick:missing", Map.of()));
        rejects("Circular", () -> new TemplateEngine(id -> "{% include 'stick:cycle' %}").render("stick:cycle", Map.of()));
        rejects("Circular", () -> new TemplateEngine(id -> id.equals("stick:a") ? "{% extends 'stick:b' %}" :
            "{% extends 'stick:a' %}").render("stick:a", Map.of()));
        rejects("must", () -> new TemplateEngine(id -> "not a widget").render("stick:wrong", Map.of()), "rendered markup");
        rejects("Unknown template tag", () -> new TemplateEngine(id -> "<t>\n{% exec 'no' %}</t>").render("stick:wrong", Map.of()));
        rejects("stick:wrong:2:1:", () -> new TemplateEngine(id -> "<t>\n{% layout %}</t>").render("stick:wrong", Map.of()));
        rejects("Duplicate block", () -> new TemplateEngine(id -> "<t>{% block a %}{% endblock %}{% block a %}{% endblock %}</t>")
            .render("stick:wrong", Map.of()));
        rejects("Expected 'endif'", () -> new TemplateEngine(id -> "<t>{% if true %}{% endfor %}</t>").render("stick:wrong", Map.of()));
        rejects("child template", () -> new TemplateEngine(id -> "{% extends 'stick:a' %}<oops/>").render("stick:wrong", Map.of()));
        rejects("with' expects a map", () -> new TemplateEngine(id -> "{% include 'stick:a' with 1 %}").render("stick:wrong", Map.of()));
        rejects("Unknown template filter", () -> new TemplateEngine(id -> "<t>{{ data | raw }}</t>").render("stick:wrong", Map.of()));
    }

    private static void sourceOrigins() {
        var include = new TemplateEngine(Map.of(
            "stick:layout", "<panel>{% include 'stick:row' %}</panel>",
            "stick:row", "<row>\r\n<text>&badEntity;</text>\r\n</row>"
        )::get);
        rejects("stick:row:2:", () -> include.render("stick:layout", Map.of()), "rendered markup");
        var inheritance = new TemplateEngine(Map.of(
            "stick:base", "<panel>{% block content %}{% endblock %}</panel>",
            "stick:leaf", "{% extends 'stick:base' %}\n{% block content %}\n<BadWidget />\n{% endblock %}"
        )::get);
        rejects("stick:leaf:3:", () -> inheritance.render("stick:leaf", Map.of()), "Invalid widget tag name");
        var loops = new TemplateEngine(Map.of(
            "stick:root", "<panel>{% for v in rows %}{% include 'stick:repeat' with {v: v} only %}{% endfor %}</panel>",
            "stick:repeat", "<row>\n{% if v %}<text>&wrong;</text>{% endif %}\n</row>"
        )::get);
        rejects("stick:repeat:2:", () -> loops.render("stick:root", Map.of("rows",List.of(false, false, true))), "rendered markup");
    }

    private static void expressionOrigins() {
        var templates = Map.of(
            "stick:origin", "<text>{{-   name | typo }}</text>",
            "stick:multiline", "<text>{{~\r\n  name |\r\n  typo ~}}</text>",
            "stick:branch", "<text>\n  {% if name.12 %}<text/>{% endif %}</text>",
            "stick:variable", "<text>{% set name = title | typo %}</text>",
            "stick:loop", "<text>\n{% for x in list | typo %}<text/>{% endfor %}</text>",
            "stick:include", "<text>{% include 'stick:origin' with x @ %}</text>",
            "stick:with", "<text>{% with    row | typo only %}<text/>{% endwith %}</text>");
        var engine = new TemplateEngine(templates::get);
        rejects("stick:origin:1:20: Unknown template filter 'typo'", () -> engine.validate("stick:origin"));
        rejects("stick:multiline:3:3: Unknown template filter 'typo'", () -> engine.validate("stick:multiline"));
        rejects("stick:branch:2:14: Expected a field name", () -> engine.validate("stick:branch"));
        rejects("stick:variable:1:29: Unknown template filter 'typo'", () -> engine.validate("stick:variable"));
        rejects("stick:loop:2:20: Unknown template filter 'typo'", () -> engine.validate("stick:loop"));
        rejects("stick:include:1:40: Unsupported character", () -> engine.validate("stick:include"));
        rejects("stick:with:1:24: Unknown template filter 'typo'", () -> engine.validate("stick:with"));
        var included = new TemplateEngine(id -> id.equals("stick:root") ? "<panel>{% include 'stick:origin' %}</panel>" : templates.get(id));
        rejects("stick:origin:1:20:", () -> included.render("stick:root", Map.of()));
    }

    private static void budgetValidation() {
        var engine = new TemplateEngine(id -> "<t>{{ data }}</t>");
        List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        rejects("nesting or value limit", () -> engine.render("stick:big", Map.of("data", cyclic)));
        rejects("too large", () -> new TemplateEngine(id -> " ".repeat(65_537)).render("stick:big", Map.of()));
        rejects("Widget tree", () -> new TemplateEngine(id -> "<a>".repeat(40) + "</a>".repeat(40)).render("stick:big", Map.of()));
        rejects("Widget tree", () -> new TemplateEngine(id -> "<r>" + "<a/>".repeat(4_100) + "</r>").render("stick:big", Map.of()));
        rejects("evaluation limit", () -> new TemplateEngine(id -> """
            <r>{% for each in rows %}{% for another in rows %}{% endfor %}{% endfor %}</r>
            """).render("stick:big", Map.of("rows", Collections.nCopies(300, ""))));
        rejects("interpolation values", () -> new TemplateEngine(id -> """
            <r>{% for i in rows %}{{ data }}{% endfor %}</r>
            """).render("stick:big", Map.of("rows", Collections.nCopies(40, ""), "data", "x".repeat(10_000))));
    }

    private static void reloadAndParallelReaders() throws Exception {
        Map<String, String> resources = new ConcurrentHashMap<>();
        var engine = new TemplateEngine(resources::get);
        resources.put("stick:edit", "<item>{{ text }}</item>");
        equal("old", engine.render("stick:edit", Map.of("text", "old")).text());
        resources.put("stick:edit", "<other>{{ text }}</other>");
        equal("other", engine.render("stick:edit", Map.of("text", "new")).tag());
        try (var pool = Executors.newFixedThreadPool(3)) {
            List<Future<Node>> outputs = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                final String text = Integer.toString(i);
                outputs.add(pool.submit(() -> engine.render("stick:edit", Map.of("text", text))));
            }
            for (int i = 0; i < outputs.size(); i++) equal(Integer.toString(i), outputs.get(i).get().text());
        }
        var nullable = new HashMap<String, Object>();
        nullable.put("text", null);
        equal("", engine.render("stick:edit", nullable).text());
    }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError("Expected " + expected + " but was " + actual);
        covered++;
    }

    private static void rejects(String part, Runnable code, String... alternate) {
        try {
            code.run();
            throw new AssertionError("Expected a template error containing " + part);
        } catch (TemplateException e) {
            if (!e.getMessage().contains(part) &&
                java.util.Arrays.stream(alternate).noneMatch(e.getMessage()::contains))
                throw new AssertionError("Expected '" + part + "' in '" + e.getMessage() + "'", e);
            covered++;
        }
    }

    private static void failImmutable(Runnable r) {
        try { r.run(); throw new AssertionError("Expected an immutable widget tree"); }
        catch (UnsupportedOperationException ok) { covered++; }
    }
}
