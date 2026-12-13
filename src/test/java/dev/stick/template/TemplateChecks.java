package dev.stick.template;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import dev.stick.template.TemplateEngine.Node;
import dev.stick.template.TemplateEngine.TemplateException;

/** Dependency-free contract checks. Run with assertions independent of the JVM's -ea flag. */
public final class TemplateChecks {
    private static int covered;

    public static void main(String[] args) throws Exception {
        syntaxAndLayout();
        expressions();
        scopedComposition();
        interpolationIsData();
        resourceValidation();
        budgetValidation();
        reloadAndParallelReaders();
        System.out.println("STICK TemplateChecks: " + covered + " checks passed");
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
