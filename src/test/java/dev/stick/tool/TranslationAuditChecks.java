package dev.stick.tool;

import dev.stick.template.TemplateEngine;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;

public final class TranslationAuditChecks {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var refs=TemplateEngine.translationReferences("example:workbench",
            "<panel>\r\n<!-- <text text-key='demo.comment'/> -->\r\n"
            +"{# <text text-key='demo.template_comment'/> #}\r\n"
            +"  <text id=\"text-key='demo.quoted'\"\r\n    text-key='demo.first'>First</text>\r\n"
            +"{% if false %}<text text-key='demo.branch'>Branch</text>{% endif %}\r\n"
            +"<text text-key=\"{{ model.id }}\">Fallback</text>\r\n"
            +"<text-field label-key='demo.label' placeholder-key='demo.placeholder'/>\r\n"
            +"<![CDATA[<text text-key='demo.cdata'/>]]>\r\n"
            +"<text text-key='demo.&#97;'>A</text>{#- join -#}\r\n"
            +"<text text-{# splice #}key='demo.splice'>Splice</text>\r\n"
            +"{% if true %}<text {% if enabled %}id='enabled'{% endif %} text-key='demo.optional'>here</text>{% endif %}</panel>");
        expect(refs.size()==8);
        expect(refs.get(0).key().equals("demo.first"));
        expect(refs.get(0).line()==5 && refs.get(0).column()==5);
        expect(refs.get(1).key().equals("demo.branch"));
        expect(refs.get(2).kind().equals("dynamic") && refs.get(2).key()==null);
        expect(refs.get(3).attribute().equals("label-key"));
        expect(refs.get(4).attribute().equals("placeholder-key"));
        expect(refs.get(5).kind().equals("unsupported"));
        expect(refs.get(6).key().equals("demo.splice") && refs.get(6).line()==11);
        expect(refs.get(7).key().equals("demo.optional"));
        expect(TemplateEngine.translationReferences("m:widget","<panel>\r<text text-key='demo.cr'>X</text></panel>").getFirst().line()==2);
        var choices=TemplateEngine.translationReferences("demo:choices","""
                <panel>
                <text text-key="{{ logins == 1 ? 'demo.one' : 'demo.many' }}">Count</text>
                <text text-key="{{ choose ? (detail ? 'demo.a' : 'demo.b') : 'demo.b' }}">Choices</text>
                <text text-key="{{ choose ? 'demo.known' : model.dynamic }}">Mixed</text>
                <text text-key="{{ 'demo.constant' }}">Constant</text>
                <text text-key="demo.{{ suffix }}">Prefix</text>
                <text text-key="{{ 'invalid key' }}">Invalid</text>
                </panel>
                """);
        expect(choices.size()==8);
        expect(choices.get(0).key().equals("demo.one") && choices.get(1).key().equals("demo.many"));
        expect(choices.get(0).line()==2 && choices.get(1).column()==7);
        expect(choices.get(2).key().equals("demo.a") && choices.get(3).key().equals("demo.b"));
        expect(choices.get(4).kind().equals("dynamic"));
        expect(choices.get(5).key().equals("demo.constant"));
        expect(choices.get(6).kind().equals("dynamic") && choices.get(7).kind().equals("dynamic"));
        String deep="'demo.key'";
        for(int i=0;i<10;i++) deep="flag ? ("+deep+") : 'demo.other'";
        expect(TemplateEngine.translationReferences("demo:limit","<text text-key=\"{{ "+deep+" }}\">Key</text>")
                .getFirst().kind().equals("dynamic"));
        expect(LanguageCatalog.nonblankKeys("{\"a\":\"\\u2605\", \"blank\":\" \\t\"}").equals(java.util.Set.of("a")));
        rejects(()->LanguageCatalog.nonblankKeys("{\"a\":\"A\",\"a\":\"B\"}"));
        rejects(()->LanguageCatalog.nonblankKeys("{\"a\":1}"));
        rejects(()->LanguageCatalog.nonblankKeys("{\"a\":\"\\uａａａａ\"}"));
        rejects(()->LanguageCatalog.nonblankKeys("{\"a\":\"A\",}"));
        rejects(()->LanguageCatalog.nonblankKeys("{} trailing"));

        var field=TemplateEngine.translationReferences("demo:field", "<text-field field-error-key='demo.bad_range'/>");
        expect(field.size()==1 && field.getFirst().attribute().equals("field-error-key") && field.getFirst().key().equals("demo.bad_range"));
        var root=Files.createTempDirectory("stick-translations");
        try {
            var assets=Files.createDirectories(root.resolve("assets"));
            var primary=Files.createDirectories(assets.resolve("sample/stick"));
            var lang=Files.createDirectories(assets.resolve("sample/lang"));
            Files.writeString(primary.resolve("main.stick"),"""
                    <panel>
                    <text text-key="sample.found">A</text>
                    <text text-key="other.fallback">B</text>
                    <text text-key="sample.missing">C</text>
                    <text text-key="{{ chosen.id }}">D</text>
                    <button help="Tooltip" help-key="sample.found">Go</button>
                    </panel>
                    """);
            Files.writeString(lang.resolve("de_de.json"),"{\"sample.found\":\"Gefunden\",\"other.fallback\":\" \"}");
            var dep=Files.createDirectories(root.resolve("dependency"));
            var depLang=Files.createDirectories(dep.resolve("other/lang"));
            Files.writeString(depLang.resolve("en_us.json"),"{\"other.fallback\":\"English\"}");
            var out=new ByteArrayOutputStream();
            var stream=new PrintStream(out,true,StandardCharsets.UTF_8);
            TranslationAudit.audit("de_de",List.of(assets,dep),stream);
            var report=out.toString(StandardCharsets.UTF_8);
            expect(report.startsWith("{\"formatVersion\":1,\"locale\":\"de_de\",\"templates\":1"));
            expect(report.contains("\"line\":2,\"column\":7"));
            expect(report.contains("\"key\":\"sample.found\",\"status\":\"present\""));
            expect(report.contains("\"key\":\"other.fallback\",\"status\":\"english_fallback\""));
            expect(report.contains("\"key\":\"sample.missing\",\"status\":\"not_found\""));
            expect(report.contains("\"key\":null,\"status\":\"dynamic\""));
            expect(report.contains("\"attribute\":\"help-key\",\"key\":\"sample.found\",\"status\":\"present\""));
            out.reset();
            TranslationAudit.audit("en_us",List.of(assets,dep),stream);
            expect(out.toString(StandardCharsets.UTF_8).contains("\"key\":\"other.fallback\",\"status\":\"present\""));
            rejects(()->TranslationAudit.audit("../de_de",List.of(assets),stream));
            rejects(()->TranslationAudit.audit("de_de",List.of(assets,assets),stream));
            Files.writeString(lang.resolve("de_de.json"),"{\"sample.found\":null}");
            rejects(()->TranslationAudit.audit("de_de",List.of(assets),stream));
        } finally {
            try(var files=Files.walk(root)) {
                for(var file:files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
        System.out.println("STICK translation audit: "+checks+" checks passed");
    }
    private static void expect(boolean pass) {
        if(!pass) throw new AssertionError("Translation audit contract "+(checks+1)+" failed");
        checks++;
    }
    private static void rejects(Checked job) throws Exception {
        try {
            job.run();
            throw new AssertionError("Expected translation audit to reject invalid input");
        } catch(IOException | IllegalArgumentException expected) { checks++; }
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
}
