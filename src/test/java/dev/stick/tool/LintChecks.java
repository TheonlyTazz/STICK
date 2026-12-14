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
            System.out.println("STICK lint checks passed: valid assets, unreachable include, bad CSS, circular includes, cross-mod dependencies, collisions and contract catalogs");
        } finally {
            try(var walk=Files.walk(root)){
                for(var path:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
            }
        }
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
            """);
        Files.writeString(assets.resolve("host.stick"),"{% component 'sample:card' as registered %}<panel/>");
        var roots=java.util.List.of(root,dep);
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
                || !report.contains("\"componentImports\":[{\"resourceId\":\"sample:host\",\"alias\":\"registered\",\"target\":\"sample:card\",\"line\":1,")
                || report.contains("private-role"))
            throw new AssertionError(report);
        out.reset();
        if(UiLint.contractsJson(java.util.List.of(dep,root),new PrintStream(out))!=0 || !report.equals(out.toString()))
            throw new AssertionError(out);
        Files.writeString(dep.resolve("sample/stick/card.stick"),"{% inputs unexpected %}<panel/>");
        out.reset();
        if(UiLint.contractsJson(roots,new PrintStream(out))!=1 || !out.toString().contains("\"kind\":\"duplicate\"")
                || out.toString().contains("\"resourceId\":\"sample:card\"")) throw new AssertionError(out);
    }
}
