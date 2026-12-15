package dev.stick.tool;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.util.Comparator;

public final class LintChecks {
    public static void main(String[] args) throws Exception {
        var root=Files.createTempDirectory("stick-lint-");
        try {
            var assets=Files.createDirectories(root.resolve("sample/stick"));
            var out=new ByteArrayOutputStream();
            var err=new ByteArrayOutputStream();
            var valid=assets.resolve("valid.stick");
            Files.writeString(valid,"<panel>{% include 'sample:row' only %}</panel>");
            Files.writeString(assets.resolve("row.stick"),"<text>Hello</text>");
            Files.writeString(assets.resolve("valid.css"),"panel {color:gold;}");
            if(UiLint.lint(root,new PrintStream(out),new PrintStream(err))!=0)throw new AssertionError(err);
            Files.writeString(valid,"<panel>\n{% if false %}{% include 'sample:missing' %}{% endif %}\n</panel>");
            Files.writeString(assets.resolve("bad.css"),"panel {display:grid;}");
            err.reset();
            if(UiLint.lint(root,new PrintStream(out),new PrintStream(err))!=2)throw new AssertionError(err);
            String messages=err.toString();
            if(!messages.contains("sample:valid:2:") || !messages.contains("sample:missing") ||
                !messages.contains("sample:bad.css") || !messages.contains("unsupported property"))
                throw new AssertionError(messages);
            Files.writeString(valid,"{% extends 'sample:row' %}");
            Files.writeString(assets.resolve("row.stick"),"{% include 'sample:valid' %}");
            err.reset();
            if(UiLint.lint(root,new PrintStream(out),new PrintStream(err))<2 || !err.toString().contains("Circular STICK"))
                throw new AssertionError(err);
            Files.delete(assets.resolve("bad.css"));
            Files.delete(assets.resolve("row.stick"));
            var dep=Files.createDirectories(root.resolve("external"));
            var depAssets=Files.createDirectories(dep.resolve("other/stick"));
            Files.writeString(depAssets.resolve("base.stick"),"<panel>{% block content %}{% endblock %}</panel>");
            Files.writeString(valid,"{% extends 'other:base' %}{% block content %}<text>External</text>{% endblock %}");
            err.reset();
            if(UiLint.lint(root,new PrintStream(out),new PrintStream(err))!=1)throw new AssertionError(err);
            err.reset();
            if(UiLint.lint(java.util.List.of(root,dep),new PrintStream(out),new PrintStream(err))!=0)throw new AssertionError(err);
            var duplicate=Files.createDirectories(dep.resolve("sample/stick"));
            Files.writeString(duplicate.resolve("valid.stick"),"<panel/>");
            if(UiLint.lint(java.util.List.of(root,dep),new PrintStream(out),new PrintStream(err))!=1 ||
                !err.toString().contains("Duplicate asset"))throw new AssertionError(err);
            Files.delete(duplicate.resolve("valid.stick"));
            Files.writeString(depAssets.resolve("base.stick"),"<panel>\n{{ value | typo }}</panel>");
            out.reset();
            if(UiLint.lintJson(java.util.List.of(root,dep),new PrintStream(out))!=2)throw new AssertionError(out);
            String report=out.toString();
            if(!report.contains("\"formatVersion\":1") || !report.contains("\"asset\":\"sample:valid.stick\"")
                || !report.contains("\"source\":{\"resourceId\":\"other:base\",\"line\":2,\"column\":12}"))
                throw new AssertionError(report);
            Files.writeString(valid,"<panel>{{ value @ 'unused' }}</panel>");
            Files.delete(depAssets.resolve("base.stick"));
            out.reset();
            if(UiLint.lintJson(java.util.List.of(root),new PrintStream(out))!=1
                || !out.toString().contains("Unsupported character in expression: '@'")) throw new AssertionError(out);
            Files.writeString(valid,"<panel/>");
            Files.writeString(assets.resolve("valid.css"),"/* intro */\npanel {display:grid;}");
            out.reset();
            if(UiLint.lintJson(java.util.List.of(root),new PrintStream(out))!=1
                || !out.toString().contains("\"source\":{\"resourceId\":\"sample:valid\",\"line\":2,\"column\":8}"))
                throw new AssertionError(out);
            var empty=Files.createDirectories(root.resolve("empty"));
            out.reset();
            if(UiLint.lintJson(java.util.List.of(empty),new PrintStream(out))!=1
                || !out.toString().contains("\"kind\":\"empty\"")) throw new AssertionError(out);
            checkContracts(root, dep, out);
            checkLayouts(root.resolve("layout app"), root.resolve("layout library"), out, err);
            checkPartials(root.resolve("partials app"), root.resolve("partials library"), out);
            checkEditor(root.resolve("editor project"),root.resolve("library assets"),out,err);
            System.out.println("STICK lint checks passed: valid assets, unreachable include, bad CSS, circular includes, cross-mod dependencies, collisions and contract catalogs");
        } finally {
            try(var walk=Files.walk(root)){
                for(var path:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
            }
        }
    }

    private static void checkEditor(java.nio.file.Path root, java.nio.file.Path dep,
                                    ByteArrayOutputStream out, ByteArrayOutputStream err) throws Exception {
        var assets=Files.createDirectories(root.resolve("preview/stick"));
        var base=Files.createDirectories(dep.resolve("kit/stick"));
        var css=assets.resolve("main.css");
        var shared=base.resolve("partial.stick");
        var entry=assets.resolve("main.stick");
        Files.writeString(entry,"<panel>{% include 'kit:partial' %}</panel>");
        Files.writeString(shared,"<text>\n{{ value | typo }}</text>");
        Files.writeString(css,"/* intro */\r\npanel {display:grid;}");
        out.reset();
        err.reset();
        var roots=java.util.List.of(root,dep);
        if(UiLint.lintEditor(roots,new PrintStream(out),new PrintStream(err))!=2) throw new AssertionError(err);
        String report=err.toString();
        if(report.lines().count()!=2 || !report.contains("STICK "+shared.toAbsolutePath()+":2:12: error: Unknown template filter 'typo'")
                || !report.contains("STICK "+css.toAbsolutePath()+":2:8: error: display: unsupported property")
                || report.contains(entry.toString())) throw new AssertionError(report);
        Files.writeString(shared,"<text>Fixed</text>");
        Files.writeString(css,"panel {color:gold;}");
        err.reset();
        if(UiLint.lintEditor(roots,new PrintStream(out),new PrintStream(err))!=0 || err.size()!=0) throw new AssertionError(err);

        Files.writeString(assets.resolve("other.stick"),"<panel>{% include 'kit:partial' %}</panel>");
        var duplicate=Files.createDirectories(root.resolve("kit/stick")).resolve("partial.stick");
        Files.writeString(duplicate,"<text>{{ value | typo }}</text>");
        err.reset();
        UiLint.lintEditor(roots,new PrintStream(out),new PrintStream(err));
        report=err.toString();
        if(!report.contains("STICK error: kit:partial.stick: Duplicate asset") || report.contains(shared.toString())
                || report.contains(duplicate.toString())) throw new AssertionError(report);
    }

    private static void checkPartials(java.nio.file.Path root, java.nio.file.Path dep,
                                      ByteArrayOutputStream out) throws Exception {
        var assets=Files.createDirectories(root.resolve("app/stick"));
        var kit=Files.createDirectories(dep.resolve("kit/stick"));
        var screen=assets.resolve("page.stick");
        Files.writeString(screen,"""
            <panel>
              {% if false %}
                {% include ['kit:preferred', 'kit:label'] with { hidden: 'private-resolution' } only %}
              {% else %}
                {% compose 'kit:card' %}
                  {% fill main %}{% include 'kit:empty' ignore missing %}{% endfill %}
                {% endcompose %}
              {% endif %}
            </panel>
            """);
        Files.writeString(assets.resolve("macros.stick"),"""
            {% macro badge() %}
              {% include 'kit:label' %}
            {% endmacro %}
            """);
        Files.writeString(kit.resolve("card.stick"),
            "{% inputs %}<panel>{% slot main required %}{% endslot %}</panel>");
        var label=kit.resolve("label.stick");
        Files.writeString(label,"<text>Label</text>");
        var roots=java.util.List.of(root,dep);
        out.reset();
        if (UiLint.contractsJson(roots,new PrintStream(out))!=0) throw new AssertionError(out);
        String report=out.toString();
        int fallback=report.indexOf("{\"target\":\"kit:preferred\",\"status\":\"missing\"},{\"target\":\"kit:label\",\"status\":\"found\"}");
        if (!report.contains("\"partialReferences\":[{\"resourceId\":\"app:macros\",\"kind\":\"include\",\"line\":2,\"column\":3")
                || !report.contains("{\"resourceId\":\"app:page\",\"kind\":\"include\",\"line\":3,\"column\":5,\"only\":true") || fallback<0
                || !report.contains("\"kind\":\"compose\",\"line\":5,\"column\":5,\"only\":true,\"ignoreMissing\":false,\"fills\":[\"main\"]")
                || !report.contains("\"kind\":\"include\",\"line\":6,\"column\":22,\"only\":false,\"ignoreMissing\":true")
                || report.contains("private-resolution") || report.contains(dep.toString())) throw new AssertionError(report);
        out.reset();
        if (UiLint.contractsJson(java.util.List.of(dep,root),new PrintStream(out))!=0 || !report.equals(out.toString()))
            throw new AssertionError(out);
        out.reset();
        if (UiLint.lintJson(roots,new PrintStream(out))!=0 || out.toString().contains("\"partialReferences\""))
            throw new AssertionError(out);

        var shadow=Files.createDirectories(root.resolve("kit/stick")).resolve("label.stick");
        Files.copy(label,shadow);
        out.reset();
        if (UiLint.contractsJson(roots,new PrintStream(out))!=1
            || !out.toString().contains("{\"target\":\"kit:label\",\"status\":\"unavailable\"}")
            || out.toString().contains("{\"target\":\"kit:label\",\"status\":\"found\"}")) throw new AssertionError(out);
    }

    private static void checkLayouts(java.nio.file.Path root, java.nio.file.Path dep,
                                     ByteArrayOutputStream out, ByteArrayOutputStream err) throws Exception {
        var assets=Files.createDirectories(root.resolve("app/stick"));
        var kit=Files.createDirectories(dep.resolve("kit/stick"));
        var base=kit.resolve("base.stick");
        Files.writeString(base,"{% use 'kit:shared' %}\n<panel>{% block body %}<text>private-content</text>{% endblock %}</panel>");
        Files.writeString(kit.resolve("shared.stick"),"{% block toolbar %}<text>Shared</text>{% endblock %}");
        Files.writeString(assets.resolve("middle.stick"),"{# intermediate #}\n  {% extends 'kit:base' %}");
        var leaf=assets.resolve("leaf.stick");
        Files.writeString(leaf,"{% extends 'app:middle' %}\n{% block body %}{{ parent() }}{% endblock %}");
        var roots=java.util.List.of(root,dep);
        out.reset();
        if (UiLint.contractsJson(roots,new PrintStream(out))!=0) throw new AssertionError(out);
        String report=out.toString();
        if (!report.contains("\"layouts\":[")
                || !report.contains("{\"resourceId\":\"app:leaf\",\"parent\":{\"target\":\"app:middle\",\"line\":1,\"column\":1},\"traits\":[],\"blocks\":[{\"name\":\"body\",\"line\":2,\"column\":1}]}")
                || !report.contains("{\"resourceId\":\"app:middle\",\"parent\":{\"target\":\"kit:base\",\"line\":2,\"column\":3},\"traits\":[],\"blocks\":[]}")
                || !report.contains("{\"resourceId\":\"kit:base\",\"parent\":null,\"traits\":[{\"target\":\"kit:shared\",\"line\":1,\"column\":1}]")
                || !report.contains("{\"resourceId\":\"kit:shared\",\"parent\":null,\"traits\":[],\"blocks\":[{\"name\":\"toolbar\",\"line\":1,\"column\":1}]}")
                || report.contains("private-content")) throw new AssertionError(report);
        out.reset();
        if (UiLint.contractsJson(java.util.List.of(dep,root),new PrintStream(out))!=0 || !report.equals(out.toString()))
            throw new AssertionError(out);
        out.reset();
        if (UiLint.lintJson(roots,new PrintStream(out))!=0 || out.toString().contains("\"layouts\"")) throw new AssertionError(out);

        var shadow=Files.createDirectories(root.resolve("kit/stick")).resolve("shared.stick");
        Files.copy(kit.resolve("shared.stick"),shadow);
        out.reset();
        if (UiLint.contractsJson(roots,new PrintStream(out))!=1 || !out.toString().contains("\"layouts\":[]"))
            throw new AssertionError(out);
        Files.delete(shadow);
        Files.delete(base);
        err.reset();
        out.reset();
        if (UiLint.lintEditor(roots,new PrintStream(out),new PrintStream(err))!=1
                || !err.toString().contains(assets.resolve("middle.stick").toAbsolutePath()+":2:3: error: Missing STICK template kit:base"))
            throw new AssertionError(err);
    }

    private static void checkContracts(java.nio.file.Path root, java.nio.file.Path dep, ByteArrayOutputStream out) throws Exception {
        var assets=root.resolve("sample/stick");
        var dependency=dep.resolve("other/stick");
        Files.writeString(assets.resolve("valid.css"),"panel {color:gold;}");
        Files.writeString(assets.resolve("card.stick"),"""
            {# note #}
            {% inputs headline, accent = 'template-only' %}
            <panel>
              {% slot body required %}{% endslot %}
              {% slot footer %}<text>Footer</text>{% endslot %}
            </panel>
            """);
        Files.writeString(dependency.resolve("base.stick"),"{% inputs %}<panel/>");
        Files.writeString(dependency.resolve("macro.stick"),"""
            {# banner #}
            {% macro badge(name, role = 'private-role', ...rest) %}<text>{{ name }}</text>{% endmacro %}
            {% macro plain() %}<text>Plain</text>{% endmacro %}
            """);
        Files.writeString(assets.resolve("host.stick"),"{% component 'other:base' as registered %}<panel/>");
        Files.writeString(assets.resolve("consumer.stick"),"""
            {# imports are local to this template #}
            {% import 'other:macro' as book %}
            {% from 'other:macro' import badge as chosen, plain %}
            <panel>{{ book.badge('a') }}{{ chosen('b') }}{{ plain() }}</panel>
            """);
        Files.writeString(assets.resolve("invalid-use.stick"),"{% from 'other:macro' import imaginary as omit %}<panel/>");
        var roots=java.util.List.of(root,dep);
        out.reset();
        if(UiLint.contractsJson(roots,new PrintStream(out))!=1 || out.toString().contains("\"alias\":\"omit\"")
                || !out.toString().contains("is not exported")) throw new AssertionError(out);
        Files.delete(assets.resolve("invalid-use.stick"));
        out.reset();
        if(UiLint.contractsJson(roots,new PrintStream(out))!=0) throw new AssertionError(out);
        String report=out.toString();
        int a=report.indexOf("\"resourceId\":\"other:base\"");
        int b=report.indexOf("\"resourceId\":\"sample:card\",\"line\":2,\"column\":1");
        if(a<0 || b<=a || !report.contains("\"contracts\":[") || report.contains("template-only")
                || report.contains("\"resourceId\":\"sample:valid\"")
                || !report.contains("{\"name\":\"headline\",\"required\":true},{\"name\":\"accent\",\"required\":false}")
                || !report.contains("{\"name\":\"body\",\"required\":true,\"line\":4,\"column\":3},{\"name\":\"footer\",\"required\":false,\"line\":5,\"column\":3}")
                || !report.contains("\"macros\":[{\"resourceId\":\"other:macro\",\"name\":\"badge\",\"line\":2,")
                || !report.contains("\"variadic\":\"rest\",\"parameters\":[{\"name\":\"name\",\"required\":true},{\"name\":\"role\",\"required\":false}]")
                || !report.contains("\"componentImports\":[{\"resourceId\":\"sample:host\",\"alias\":\"registered\",\"target\":\"other:base\",\"line\":1,")
                || !report.contains("\"macroImports\":[{\"resourceId\":\"sample:consumer\",\"alias\":\"book\",\"target\":\"other:macro\",\"exported\":null,\"line\":2,\"column\":1}")
                || !report.contains("{\"resourceId\":\"sample:consumer\",\"alias\":\"chosen\",\"target\":\"other:macro\",\"exported\":\"badge\",\"line\":3,\"column\":1}")
                || !report.contains("{\"resourceId\":\"sample:consumer\",\"alias\":\"plain\",\"target\":\"other:macro\",\"exported\":\"plain\",\"line\":3,\"column\":1}")
                || report.contains("private-role"))
            throw new AssertionError(report);
        out.reset();
        if(UiLint.contractsJson(java.util.List.of(dep,root),new PrintStream(out))!=0 || !report.equals(out.toString()))
            throw new AssertionError(out);
        out.reset();
        if(UiLint.lintJson(roots,new PrintStream(out))!=0 || out.toString().contains("\"macroImports\"")) throw new AssertionError(out);
        var duplicateLibrary=Files.createDirectories(root.resolve("other/stick")).resolve("macro.stick");
        Files.copy(dependency.resolve("macro.stick"),duplicateLibrary);
        out.reset();
        if(UiLint.contractsJson(roots,new PrintStream(out))!=1
                || !out.toString().contains("\"macroImports\":[]")
                || !out.toString().contains("\"kind\":\"duplicate\"")) throw new AssertionError(out);
        Files.delete(duplicateLibrary);
        Files.writeString(dep.resolve("sample/stick/card.stick"),"{% inputs unexpected %}<panel/>");
        out.reset();
        if(UiLint.contractsJson(roots,new PrintStream(out))!=1 || !out.toString().contains("\"kind\":\"duplicate\"")
                || out.toString().contains("\"resourceId\":\"sample:card\"")) throw new AssertionError(out);
    }
}
