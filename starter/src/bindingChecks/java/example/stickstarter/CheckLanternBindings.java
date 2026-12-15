package example.stickstarter;

import dev.stick.template.TemplateEngine;
import dev.stick.tool.BindingLint;
import dev.stick.tool.BindingLint.Kind;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.stream.Stream;
import java.util.Map;
import java.util.Set;

public final class CheckLanternBindings {
    public static void main(String[] args) throws IOException {
        var engine=new TemplateEngine(CheckLanternBindings::template);
        var ordinary=check(engine,false);
        var preview=check(engine,true);
        var names=preview.bindings();
        // Declare which props carry controller names; the templates supply the actual prop inventory.
        var componentValues=Map.of("stick:widgets/stone-button",Map.of("handler",Kind.ACTION),
            "stick:widgets/stone-field",Map.of("model",Kind.INPUT));
        var problems=Stream.concat(ordinary.problems().stream(),preview.problems().stream()).limit(64).toList();
        var report=new BindingLint.Report(ordinary.template(),names,
            Stream.concat(ordinary.samples().stream(),preview.samples().stream()).toList(),problems,
            ordinary.truncated() || preview.truncated() || ordinary.problems().size()+preview.problems().size()>64);
        Path reportFile=Path.of(args[0]);
        Path pickerFile=Path.of(args[1]);
        Path editorFile=Path.of(args[2]);
        Path sourceRoot=Path.of(args[3]).toAbsolutePath().normalize();
        var standalone=checkPicker(engine,false);
        var modal=checkPicker(engine,true);
        var pickerProblems=Stream.concat(standalone.problems().stream(),modal.problems().stream()).limit(64).toList();
        var picker=new BindingLint.Report(standalone.template(),modal.bindings(),
            Stream.concat(standalone.samples().stream(),modal.samples().stream()).toList(),pickerProblems,
            standalone.truncated() || modal.truncated() || standalone.problems().size()+modal.problems().size()>64);
        writeReport(reportFile,report);
        writeReport(pickerFile,picker);
        // Editor hints may list names across screens. Verification above used each controller's own map.
        var editorBindings=new BindingLint.Bindings(
            union(names.actions(),picker.bindings().actions()),union(names.inputs(),picker.bindings().inputs()),Set.of(),Set.of());
        try(var out=output(editorFile)) {
            BindingLint.writeHtmlCustomData(out,editorBindings,engine,Set.of(report.template(),picker.template()),componentValues);
            if(out.checkError()) throw new IOException("Could not write STICK completions: "+editorFile);
        }
        printIssues(report,sourceRoot);
        printIssues(picker,sourceRoot);
        if(!report.ok() || !picker.ok()) throw new IllegalStateException("Fix the STICK authoring problem above. Reports: "+reportFile+", "+pickerFile);
        System.out.println("STICK controller bindings passed ("+report.samples().size()+" form states, "+picker.samples().size()+" picker states)");
    }

    private static Set<String> union(Set<String> first,Set<String> second) {
        var merged=new HashSet<>(first);
        merged.addAll(second);
        return merged;
    }

    private static void writeReport(Path file,BindingLint.Report report) throws IOException {
        try(var out=output(file)) {
            report.writeJson(out);
            if(out.checkError()) throw new IOException("Could not write STICK report: "+file);
        }
    }

    private static void printIssues(BindingLint.Report report,Path sourceRoot) {
        var emitted=new HashSet<String>();
        for(var problem:report.problems()) {
            String fix=problem.suggestion()==null?"":". Did you mean '"+problem.suggestion()+"'?";
            String key=problem.widgetKey()==null?"":" ["+problem.widgetKey()+"]";
            var loc=problem.source();
            String message=problem.message()+fix+key
                +(problem.definition()==null?"":" (widget defined at "+problem.definition()+")");
            var editorPath=loc==null?null:sourceRoot.resolve(relativeAsset(loc.template())).normalize();
            String line=(editorPath!=null && editorPath.startsWith(sourceRoot) && Files.isRegularFile(editorPath))
                ?"STICK "+editorPath+":"+loc.line()+":"+loc.column()+": error: "+message
                :(loc==null?report.template():loc)+": "+message;
            if(emitted.add(line)) System.err.println(line);
        }
    }

    private static BindingLint.Report check(TemplateEngine engine,boolean preview) {
        var state=new LanternState(preview);
        var samples=new ArrayList<BindingLint.Sample>();
        for(var preset:LanternState.Sample.values()) {
            state.loadSample(preset);
            samples.add(new BindingLint.Sample(preview?"preview-"+preset.id:preset.id,state.snapshot()));
        }
        var names=new BindingLint.Bindings(state.actions().keySet(),state.inputs().keySet(),Set.of(),Set.of());
        return BindingLint.check(engine,"stickstarter:main",names,samples);
    }

    private static BindingLint.Report checkPicker(TemplateEngine engine,boolean modal) {
        var state=modal?new PickerState("minecraft:glowstone",ignored->{},()->{}):new PickerState();
        String prefix=modal?"modal-":"";
        var populated=new BindingLint.Sample(prefix+"all-lights",state.snapshot());
        state.inputs().get("query").accept("soul");
        var filtered=new BindingLint.Sample(prefix+"filtered-lights",state.snapshot());
        state.inputs().get("query").accept("no-match");
        var empty=new BindingLint.Sample(prefix+"no-matches",state.snapshot());
        var names=new BindingLint.Bindings(state.actions().keySet(),state.inputs().keySet(),Set.of(),Set.of());
        return BindingLint.check(engine,"stickstarter:picker/main",names,List.of(populated,filtered,empty));
    }

    private static PrintStream output(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        return new PrintStream(Files.newOutputStream(file),false,StandardCharsets.UTF_8);
    }

    private static String relativeAsset(String id) {
        var parts=id.split(":",2);
        return parts[0]+"/stick/"+parts[1]+".stick";
    }

    static String template(String id) {
        // TemplateEngine has already checked the resource ID. Resolve only bundled assets, never a URL.
        String resource="/assets/"+relativeAsset(id);
        try(var in=CheckLanternBindings.class.getResourceAsStream(resource)) {
            if(in==null) return null;
            byte[] data=in.readNBytes(131_073);
            if(data.length>131_072) throw new IllegalArgumentException("STICK resource exceeds 128 KiB");
            return new String(data,StandardCharsets.UTF_8);
        } catch(IOException ex) {throw new UncheckedIOException(ex);}
    }
}
