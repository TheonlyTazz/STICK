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
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CheckLanternBindings {
    public static void main(String[] args) throws IOException {
        var model=new LanternState();
        var empty=new BindingLint.Sample("empty",model.snapshot());
        model.inputs().get("name").accept("Violet lantern");
        var edited=new BindingLint.Sample("edited",model.snapshot());
        var names=new BindingLint.Bindings(model.actions().keySet(),model.inputs().keySet(),Set.of(),Set.of());
        // These are the custom component props we want the HTML editor to complete.
        var aliases=Map.of("stick:action",Map.of("handler",Kind.ACTION),"stick:field",Map.of("model",Kind.INPUT));
        var report=BindingLint.check(new TemplateEngine(CheckLanternBindings::template),"stickstarter:main",names,List.of(empty,edited));
        Path reportFile=Path.of(args[0]);
        Path editorFile=Path.of(args[1]);
        Path sourceRoot=Path.of(args[2]).toAbsolutePath().normalize();
        try(var out=output(reportFile)) {
            report.writeJson(out);
            if(out.checkError()) throw new IOException("Could not write STICK report: "+reportFile);
        }
        try(var out=output(editorFile)) {
            BindingLint.writeHtmlCustomData(out,names,aliases);
            if(out.checkError()) throw new IOException("Could not write STICK completions: "+editorFile);
        }
        var emitted=new java.util.HashSet<String>();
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
        if(!report.ok()) throw new IllegalStateException("Fix the controller binding above. JSON report: "+reportFile);
        System.out.println("STICK controller bindings passed ("+report.samples().size()+" sample states)");
    }

    private static PrintStream output(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        return new PrintStream(Files.newOutputStream(file),false,StandardCharsets.UTF_8);
    }

    private static String relativeAsset(String id) {
        var parts=id.split(":",2);
        return parts[0]+"/stick/"+parts[1]+".stick";
    }

    private static String template(String id) {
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
