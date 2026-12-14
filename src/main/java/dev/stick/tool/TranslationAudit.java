package dev.stick.tool;

import dev.stick.template.TemplateEngine;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Read-only, model-free inventory of STICK translation references and supplied language files. */
public final class TranslationAudit {
    private static final int SCAN_LIMIT=32768, ASSET_LIMIT=4096, FILE_LIMIT=131072, REF_LIMIT=32768;
    private static final long TOTAL_LIMIT=16L*1024*1024;
    private TranslationAudit() {}

    public static void main(String[] args) {
        try {
            if(args.length<2) throw new IllegalArgumentException("Expected a locale and 1–16 asset roots");
            audit(args[0],Arrays.stream(args).skip(1).map(Path::of).toList(),System.out);
        } catch(IOException | IllegalArgumentException ex) {
            System.err.println("STICK translation audit: "+ex.getMessage());
            System.exit(1);
        }
    }

    private record Reference(String id,TemplateEngine.TranslationReference source,String coverage) {}
    private record Catalog(Path file,boolean locale) {}

    static void audit(String locale,List<Path> roots,PrintStream out) throws IOException {
        if(!locale.matches("[a-z]{2,3}_[a-z0-9]{2,8}")) throw new IllegalArgumentException("Expected a locale like de_de");
        if(roots.isEmpty() || roots.size()>16) throw new IllegalArgumentException("Expected 1–16 asset roots");
        String target=locale+".json";
        var templates=new TreeMap<String,Path>();
        var catalogs=new ArrayList<Catalog>();
        int scanned=0;
        for(var root:roots) {
            if(!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Asset root does not exist: "+root);
            try(var walk=Files.walk(root,34)) {
                var files=walk.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).limit(SCAN_LIMIT-scanned+1L)
                        .sorted().toList();
                scanned+=files.size();
                if(scanned>SCAN_LIMIT) throw new IOException("Asset scan exceeds "+SCAN_LIMIT+" files");
                for(var file:files) {
                    var path=root.relativize(file);
                    if(path.getNameCount()<3) continue;
                    String type=path.getName(1).toString(), name=path.getFileName().toString();
                    if(type.equals("stick") && name.endsWith(".stick")) {
                        var relative=path.subpath(2,path.getNameCount()).toString().replace(file.getFileSystem().getSeparator(),"/");
                        var id=path.getName(0)+":"+relative.substring(0,relative.length()-6);
                        if(templates.putIfAbsent(id,file)!=null) throw new IOException("Duplicate template: "+id);
                    } else if(type.equals("lang") && path.getNameCount()==3 && (name.equals(target) || name.equals("en_us.json"))) {
                        catalogs.add(new Catalog(file,name.equals(target)));
                    }
                    if(templates.size()+catalogs.size()>ASSET_LIMIT) throw new IOException("Asset inventory exceeds "+ASSET_LIMIT+" files");
                }
            }
        }
        if(templates.isEmpty()) throw new IOException("No templates found below assets/<namespace>/stick/");
        long[] bytes={0};
        var requested=new HashSet<String>();
        var english=new HashSet<String>();
        for(var cat:catalogs) {
            try { (cat.locale?requested:english).addAll(LanguageCatalog.nonblankKeys(read(cat.file,bytes))); }
            catch(IllegalArgumentException ex) { throw new IOException(cat.file+": "+ex.getMessage(),ex); }
        }
        var references=new ArrayList<Reference>();
        for(Map.Entry<String,Path> entry:templates.entrySet()) {
            for(var ref:TemplateEngine.translationReferences(entry.getKey(),read(entry.getValue(),bytes))) {
                if(references.size()==REF_LIMIT) throw new IOException("Translation references exceed "+REF_LIMIT);
                String coverage=ref.key()==null ? ref.kind() : requested.contains(ref.key()) ? "present"
                        : english.contains(ref.key()) ? "english_fallback" : "not_found";
                references.add(new Reference(entry.getKey(),ref,coverage));
            }
        }
        write(locale,templates.size(),references,out);
    }

    private static String read(Path file,long[] bytes) throws IOException {
        try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)) {
            byte[] data=in.readNBytes(FILE_LIMIT+1);
            if(data.length>FILE_LIMIT || (bytes[0]+=data.length)>TOTAL_LIMIT)
                throw new IOException("Translation audit file or total size limit exceeded: "+file);
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
        }
    }

    private static void write(String locale,int templates,List<Reference> refs,PrintStream out) {
        out.print("{\"formatVersion\":1,\"locale\":"+UiLint.json(locale)+",\"templates\":"+templates+",\"references\":[");
        boolean first=true;
        for(var reference:refs) {
            var ref=reference.source;
            if(!first) out.print(',');
            first=false;
            out.print("{\"resourceId\":"+UiLint.json(reference.id)+",\"line\":"+ref.line()+",\"column\":"+ref.column()
                    +",\"attribute\":"+UiLint.json(ref.attribute())+",\"key\":"+UiLint.json(ref.key())
                    +",\"status\":"+UiLint.json(reference.coverage)+"}");
        }
        out.println("]}");
    }
}
