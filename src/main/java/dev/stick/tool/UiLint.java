package dev.stick.tool;

import dev.stick.style.StyleSheet;
import dev.stick.template.TemplateEngine;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Offline checks for mod authors; never loads Minecraft, user configuration, or network assets. */
public final class UiLint {
    private static final long FILE_LIMIT=131_072, TOTAL_LIMIT=16*1024*1024;
    private static final int COUNT_LIMIT=4096, FILE_SCAN_LIMIT=32_768;

    private UiLint() {}

    public static void main(String[] args) throws IOException {
        if(args.length==0) throw new IllegalArgumentException("Usage: UiLint <assets directory> [dependency assets directory ...]");
        int errors=lint(Arrays.stream(args).map(Path::of).toList(),System.out,System.err);
        if(errors!=0)throw new IllegalStateException("STICK UI lint found "+errors+" problem(s)");
    }

    public static int lint(Path assets,PrintStream out,PrintStream err) throws IOException {
        return lint(List.of(assets),out,err);
    }

    /** Lint a project and explicitly supplied dependency roots together; collisions are errors. */
    public static int lint(List<Path> roots,PrintStream out,PrintStream err) throws IOException {
        if(roots.isEmpty() || roots.size()>16) throw new IllegalArgumentException("Expected 1–16 distinct asset roots");
        var templates=new TreeMap<String,String>();
        var styles=new TreeMap<String,String>();
        var failures=new TreeMap<String,String>();
        long total=0;
        int scanned=0;
        for (Path assets: roots) {
            if(!Files.isDirectory(assets,LinkOption.NOFOLLOW_LINKS))throw new IOException("STICK assets directory does not exist: "+assets);

            try(var stream=Files.walk(assets,34)) {
                var candidates=stream.filter(p->Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
                    .limit(FILE_SCAN_LIMIT+1L).toList();
                scanned+=candidates.size();
                if(scanned>FILE_SCAN_LIMIT)throw new IOException("STICK assets scan exceeds "+FILE_SCAN_LIMIT+" files");
                for(Path file:candidates) {
                    Path rel=assets.relativize(file);
                    if(rel.getNameCount()<3 || !rel.getName(1).toString().equals("stick"))continue;
                    String asset=rel.subpath(2,rel.getNameCount()).toString().replace(file.getFileSystem().getSeparator(),"/");
                    boolean template=asset.endsWith(".stick");
                    if(!template&&!asset.endsWith(".css"))continue;
                    String id=rel.getName(0)+":"+asset.substring(0,asset.lastIndexOf('.'));
                    long size=Files.size(file);
                    if(size>FILE_LIMIT) {failures.put(rel.toString(),"File exceeds 128 KiB");continue;}
                    total+=size;
                    if(total>TOTAL_LIMIT || templates.size()+styles.size()+failures.size()>=COUNT_LIMIT)
                        throw new IOException("STICK assets exceed the lint inventory limit");
                    String contents;
                    try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)) {
                        byte[] data=in.readNBytes((int)FILE_LIMIT+1);
                        if(data.length>FILE_LIMIT) {failures.put(rel.toString(),"File exceeds 128 KiB");continue;}
                        contents=new String(data,StandardCharsets.UTF_8);
                    }
                    if((template?templates:styles).putIfAbsent(id,contents)!=null)
                        failures.put(id+(template?".stick":".css"),"Duplicate asset across lint roots");
                }
            }
        }
        var engine=new TemplateEngine(templates::get);
        for(String template:templates.keySet()) {
            try {engine.validate(template);}
            catch(IllegalArgumentException ex) {failures.put(template+".stick",ex.getMessage());}
        }
        for(Map.Entry<String,String> entry:styles.entrySet()) {
            try {StyleSheet.parse(entry.getValue());}
            catch(IllegalArgumentException ex) {failures.put(entry.getKey()+".css",ex.getMessage());}
        }
        failures.forEach((name,why)->err.println(name+": "+why));
        if(templates.isEmpty()&&styles.isEmpty()&&failures.isEmpty()){
            err.println("No .stick or .css files found below assets/<namespace>/stick/");
            return 1;
        }
        out.println("STICK UI lint: "+templates.size()+" templates, "+styles.size()+" stylesheets, "+failures.size()+" problem(s)");
        return failures.size();
    }
}
