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
            System.out.println("STICK lint checks passed: valid assets, unreachable include, bad CSS, circular includes");
        } finally {
            try(var walk=Files.walk(root)){
                for(var path:walk.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
            }
        }
    }
}
