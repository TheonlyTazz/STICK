package example.sticktray;

import dev.stick.template.TemplateEngine;
import dev.stick.tool.BindingLint;
import dev.stick.validation.NativeSlotStructure;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CheckTrayBindings {
    public static void main(String[] args) throws IOException {
        var roots=List.of(Path.of(args[0]).toAbsolutePath().normalize(),
                          Path.of(args[1]).toAbsolutePath().normalize());
        var names=new BindingLint.Bindings(Set.of(),Set.of(),Set.of(),TraySlotContract.BINDINGS.keySet());
        var report=BindingLint.checkMenu(new TemplateEngine(id->template(roots,id)),"sticktray:tray",names,
            List.of(new BindingLint.Sample("tray",Map.of("rows",TraySlotContract.ROWS))));
        Path reportFile=Path.of(args[2]);
        Files.createDirectories(reportFile.toAbsolutePath().getParent());
        try(var out=new PrintStream(Files.newOutputStream(reportFile),false,StandardCharsets.UTF_8)) {
            report.writeJson(out);
            if(out.checkError()) throw new IOException("Could not write STICK report: "+reportFile);
        }
        Path editorFile=Path.of(args[3]);
        Files.createDirectories(editorFile.toAbsolutePath().getParent());
        try(var out=new PrintStream(Files.newOutputStream(editorFile),false,StandardCharsets.UTF_8)) {
            BindingLint.writeHtmlCustomData(out,names,Map.of());
            if(out.checkError()) throw new IOException("Could not write STICK editor data: "+editorFile);
        }
        for(var issue:report.problems()) {
            boolean scroll=NativeSlotStructure.Problem.SCROLLING.attribute().equals(issue.attribute());
            var loc=!scroll && issue.definition()!=null?issue.definition():issue.source();
            if(loc==null) loc=issue.definition();
            String where=report.template();
            var source=loc==null?null:find(roots,loc.template());
            if(source!=null) where="STICK "+source+":"+loc.line()+":"+loc.column()+": error";
            String fix=issue.suggestion()==null?"":". Did you mean '"+issue.suggestion()+"'?";
            System.err.println(where+": "+issue.message()+fix);
        }
        if(!report.ok()) throw new IllegalStateException("Fix the menu binding above. Report: "+reportFile);
        System.out.println("STICK native menu bindings passed ("+names.slots().size()+" slots in the tray sample)");
    }

    private static Path find(List<Path> roots,String id) {
        var name=id.split(":",2);
        // IDs originate from the template engine. Keep even unexpected IDs within the configured asset roots.
        if(name.length!=2) return null;
        for(var root:roots) {
            var path=root.resolve(name[0]+"/stick/"+name[1]+".stick").normalize();
            if(path.startsWith(root) && Files.isRegularFile(path)) return path;
        }
        return null;
    }

    private static String template(List<Path> roots,String id) {
        var path=find(roots,id);
        if(path==null) return null;
        try(var in=Files.newInputStream(path)) {
            byte[] data=in.readNBytes(131_073);
            if(data.length>131_072) throw new IllegalArgumentException("STICK resource exceeds 128 KiB");
            return new String(data,StandardCharsets.UTF_8);
        } catch(IOException ex) {throw new UncheckedIOException(ex);}
    }
}
