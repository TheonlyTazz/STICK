package dev.stick.tool;

import dev.stick.style.StyleSheet;
import dev.stick.template.TemplateEngine;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Offline checks for mod authors; never loads Minecraft, user configuration, or network assets. */
public final class UiLint {
    private static final long FILE_LIMIT=131_072, TOTAL_LIMIT=16*1024*1024;
    private static final int COUNT_LIMIT=4096, FILE_SCAN_LIMIT=32_768;

    private UiLint() {}

    private record Source(String resourceId, int line, int column, String message) {}

    private record Problem(String asset, String kind, String detail, Source location) {
        Problem(String asset, String kind, String detail) { this(asset, kind, detail, null); }
    }

    private record Result(int templates, int stylesheets, List<Problem> problems,
                          List<TemplateEngine.FragmentContract> contracts,
                          List<TemplateEngine.MacroContract> macros,
                          List<TemplateEngine.ComponentImport> componentImports,
                          List<TemplateEngine.MacroImportContract> macroImports,
                          List<TemplateEngine.LayoutContract> layouts,
                          List<TemplateEngine.PartialReference> partials,
                          Map<String,Path> sourceFiles) {}

    public static void main(String[] args) throws IOException {
        boolean contracts=args.length>0 && args[0].equals("--contracts");
        boolean json=contracts || args.length>0 && args[0].equals("--json");
        boolean editor=args.length>0 && args[0].equals("--editor");
        List<Path> roots;
        int errors;
        try {
            roots=Arrays.stream(args).skip(json || editor ? 1 : 0).map(Path::of).toList();
            errors=contracts ? contractsJson(roots,System.out) : json ? lintJson(roots,System.out)
                    : editor ? lintEditor(roots,System.out,System.err) : lint(roots,System.out,System.err);
        } catch (IOException | IllegalArgumentException ex) {
            if (!json && !editor) throw ex;
            if(editor) System.err.println("STICK error: "+singleLine(ex.getMessage()));
            else writeJson(new Result(0,0,List.of(new Problem(null,"scan",ex.getMessage())),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),Map.of()),System.out,contracts);
            errors=1;
        }
        if(errors!=0) {
            if(json || editor) System.exit(1);
            throw new IllegalStateException("STICK UI lint found "+errors+" problem(s)");
        }
    }

    public static int lint(Path assets,PrintStream out,PrintStream err) throws IOException {
        return lint(List.of(assets),out,err);
    }

    /** Lint a project and explicitly supplied dependency roots together; collisions are errors. */
    public static int lint(List<Path> roots,PrintStream out,PrintStream err) throws IOException {
        Result result=inspect(roots,false);
        for(Problem problem:result.problems) {
            if(problem.asset==null) err.println(problem.detail);
            else err.println(problem.asset+": "+problem.detail);
        }
        if(!result.problems.isEmpty() && result.problems.getFirst().kind.equals("empty")) return 1;
        out.println("STICK UI lint: "+result.templates+" templates, "+result.stylesheets+" stylesheets, "
                +result.problems.size()+" problem(s)");
        return result.problems.size();
    }

    /** Write a single deterministic UTF-8-ready JSON report; scan failures remain Java exceptions. */
    public static int lintJson(List<Path> roots,PrintStream out) throws IOException {
        Result result=inspect(roots,false);
        writeJson(result,out,false);
        return result.problems.size();
    }

    /** Return lint diagnostics plus a deterministic inventory of valid, explicitly declared fragments. */
    public static int contractsJson(List<Path> roots,PrintStream out) throws IOException {
        Result result=inspect(roots,true);
        writeJson(result,out,true);
        return result.problems.size();
    }

    /**
     * Emit one compiler-style diagnostic per distinct origin, suitable for IDE problem matchers.
     * Logical diagnostics without a unique physical origin are not turned into file links.
     */
    public static int lintEditor(List<Path> roots, PrintStream out, PrintStream err) throws IOException {
        Result result=inspect(roots,false);
        var lines=new LinkedHashSet<String>();
        for(var problem: result.problems) {
            var loc=problem.location;
            String message=singleLine(loc==null ? problem.detail : loc.message());
            String extension=problem.kind.equals("stylesheet") ? ".css" : ".stick";
            Path file=loc==null ? null : result.sourceFiles.get(loc.resourceId()+extension);
            if(file!=null) {
                String path=file.toString();
                if(path.equals(singleLine(path))) {
                    lines.add("STICK "+path+":"+loc.line()+":"+loc.column()+": error: "+message);
                    continue;
                }
            }
            String asset=loc!=null ? loc.resourceId()+":"+loc.line()+":"+loc.column() : problem.asset;
            lines.add("STICK error: "+(asset==null ? "" : singleLine(asset)+": ")+message);
        }
        lines.forEach(err::println);
        out.println("STICK UI lint: "+result.templates+" templates, "+result.stylesheets+" stylesheets, "
                +lines.size()+" problem(s)");
        return lines.size();
    }

    private static String singleLine(String text) {
        if(text==null) return "Unknown lint error";
        var line=new StringBuilder(text.length());
        for(int i=0;i<text.length();i++) {
            char ch=text.charAt(i);
            line.append(Character.isISOControl(ch) || ch=='\u2028' || ch=='\u2029' ? ' ' : ch);
        }
        return line.toString();
    }

    private static Result inspect(List<Path> roots,boolean catalog) throws IOException {
        if(roots.isEmpty() || roots.size()>16) throw new IllegalArgumentException("Expected 1–16 distinct asset roots");
        var templates=new TreeMap<String,String>();
        var styles=new TreeMap<String,String>();
        var failures=new TreeMap<String,Problem>();
        var sourceFiles=new TreeMap<String,Path>();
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
                    if(size>FILE_LIMIT) {failures.put(rel.toString(),new Problem(rel.toString(),"file","File exceeds 128 KiB"));continue;}
                    total+=size;
                    if(total>TOTAL_LIMIT || templates.size()+styles.size()+failures.size()>=COUNT_LIMIT)
                        throw new IOException("STICK assets exceed the lint inventory limit");
                    String contents;
                    try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)) {
                        byte[] data=in.readNBytes((int)FILE_LIMIT+1);
                        if(data.length>FILE_LIMIT) {failures.put(rel.toString(),new Problem(rel.toString(),"file","File exceeds 128 KiB"));continue;}
                        contents=new String(data,StandardCharsets.UTF_8);
                    }
                    String name=id+(template?".stick":".css");
                    if((template?templates:styles).putIfAbsent(id,contents)!=null) {
                        failures.put(name,new Problem(name,"duplicate","Duplicate asset across lint roots"));
                        sourceFiles.remove(name);
                    } else sourceFiles.put(name,file.toAbsolutePath().normalize());
                }
            }
        }
        var engine=new TemplateEngine(templates::get);
        var found=new ArrayList<TemplateEngine.FragmentContract>();
        var macros=new ArrayList<TemplateEngine.MacroContract>();
        var components=new ArrayList<TemplateEngine.ComponentImport>();
        var macroImports=new ArrayList<TemplateEngine.MacroImportContract>();
        var layouts=new java.util.TreeMap<String,TemplateEngine.LayoutContract>();
        var partials = new ArrayList<TemplateEngine.PartialReference>();
        for(String template:templates.keySet()) {
            try {
                engine.validate(template);
                if(catalog && !failures.containsKey(template+".stick")) {
                    engine.fragmentContract(template).ifPresent(found::add);
                    engine.layoutContract(template).ifPresent(layout -> layouts.put(template,layout));
                    var declarations=engine.authoringCatalog(template);
                    macros.addAll(declarations.macros());
                    components.addAll(declarations.componentImports());
                    macroImports.addAll(declarations.macroImports());
                    partials.addAll(engine.partialReferences(template));
                }
            }
            catch(IllegalArgumentException ex) {
                String name=template+".stick";
                var location=ex instanceof TemplateEngine.TemplateException te ? te.diagnostic()
                        .map(loc -> new Source(loc.resourceId(),loc.line(),loc.column(),loc.message())).orElse(null) : null;
                failures.putIfAbsent(name,new Problem(name,"template",ex.getMessage(),location));
            }
        }
        for(Map.Entry<String,String> entry:styles.entrySet()) {
            try {StyleSheet.parse(entry.getValue());}
            catch(IllegalArgumentException ex) {
                String name=entry.getKey()+".css";
                var location=ex instanceof StyleSheet.StyleException se
                        ? new Source(entry.getKey(),se.line(),se.column(),se.detail()) : null;
                failures.putIfAbsent(name,new Problem(name,"stylesheet",ex.getMessage(),location));
            }
        }
        if(templates.isEmpty()&&styles.isEmpty()&&failures.isEmpty())
            return new Result(0,0,List.of(new Problem(null,"empty","No .stick or .css files found below assets/<namespace>/stick/")),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),Map.of());
        var navigableLayouts = new ArrayList<TemplateEngine.LayoutContract>();
        var navigability = new java.util.HashMap<String,Boolean>();
        for (var layout : layouts.values()) {
            if (layoutNavigable(layout.resourceId(), layouts, failures, navigability)) navigableLayouts.add(layout);
        }
        return new Result(templates.size(),styles.size(),List.copyOf(failures.values()),List.copyOf(found),List.copyOf(macros),List.copyOf(components),
            macroImports.stream().filter(reference -> !failures.containsKey(reference.target()+".stick")).toList(),
            List.copyOf(navigableLayouts), List.copyOf(partials), Map.copyOf(sourceFiles));
    }

    // Validation already rejects cycles and bounds chain depth. A duplicate target is a separate
    // asset-scan failure; do not advertise a link through it, even several parent edges away.
    private static boolean layoutNavigable(String id, Map<String,TemplateEngine.LayoutContract> layouts,
                                           Map<String,Problem> failures, Map<String,Boolean> memo) {
        var cached = memo.get(id);
        if (cached != null) return cached;
        var layout = layouts.get(id);
        boolean valid = !failures.containsKey(id+".stick")
            && (layout == null
                || ((layout.parent() == null || layoutNavigable(layout.parent().target(), layouts, failures, memo))
                    && layout.traits().stream().allMatch(t -> layoutNavigable(t.target(), layouts, failures, memo))));
        memo.put(id,valid);
        return valid;
    }

    private static String layoutReferenceJson(TemplateEngine.LayoutReference reference) {
        if (reference == null) return "null";
        return "{\"target\":"+json(reference.target())+",\"line\":"+reference.line()+",\"column\":"+reference.column()+"}";
    }

    private static void writeJson(Result result,PrintStream out,boolean catalog) {
        out.print("{\"formatVersion\":1,\"templates\":"+result.templates+",\"stylesheets\":"+result.stylesheets+",\"problems\":[");
        boolean first=true;
        for(Problem problem:result.problems) {
            if(!first) out.print(',');
            first=false;
            out.print("{\"asset\":"+json(problem.asset)+",\"kind\":"+json(problem.kind)+",\"message\":");
            var loc=problem.location;
            out.print(json(loc==null ? problem.detail : loc.message()));
            out.print(",\"source\":");
            if(loc==null) out.print("null");
            else out.print("{\"resourceId\":"+json(loc.resourceId())+",\"line\":"+loc.line()+",\"column\":"+loc.column()+"}");
            out.print('}');
        }
        out.print(']');
        if(catalog) {
            out.print(",\"contracts\":[");
            first=true;
            for(var contract:result.contracts) {
                if(!first) out.print(',');
                first=false;
                out.print("{\"resourceId\":"+json(contract.resourceId())+",\"line\":"+contract.line()+",\"column\":"+contract.column()+",\"inputs\":[");
                boolean firstMember=true;
                for(var input:contract.inputs()) {
                    if(!firstMember) out.print(',');
                    firstMember=false;
                    out.print("{\"name\":"+json(input.name())+",\"required\":"+input.required()+"}");
                }
                out.print("],\"slots\":[");
                firstMember=true;
                for(var slot:contract.slots()) {
                    if(!firstMember) out.print(',');
                    firstMember=false;
                    out.print("{\"name\":"+json(slot.name())+",\"required\":"+slot.required()+",\"line\":"+slot.line()+",\"column\":"+slot.column()+"}");
                }
                out.print("]}");
            }
            out.print("],\"macros\":[");
            first=true;
            for(var macro:result.macros) {
                if(!first) out.print(',');
                first=false;
                out.print("{\"resourceId\":"+json(macro.resourceId())+",\"name\":"+json(macro.name())
                    +",\"line\":"+macro.line()+",\"column\":"+macro.column()+",\"variadic\":"+json(macro.variadic())+",\"parameters\":[");
                boolean firstMember=true;
                for(var param:macro.parameters()) {
                    if(!firstMember) out.print(',');
                    firstMember=false;
                    out.print("{\"name\":"+json(param.name())+",\"required\":"+param.required()+"}");
                }
                out.print("]}");
            }
            out.print("],\"componentImports\":[");
            first=true;
            for(var reference:result.componentImports) {
                if(!first) out.print(',');
                first=false;
                out.print("{\"resourceId\":"+json(reference.resourceId())+",\"alias\":"+json(reference.alias())
                    +",\"target\":"+json(reference.target())+",\"line\":"+reference.line()+",\"column\":"+reference.column()+"}");
            }
            out.print("],\"macroImports\":[");
            first=true;
            for(var reference:result.macroImports) {
                if(!first) out.print(',');
                first=false;
                out.print("{\"resourceId\":"+json(reference.resourceId())+",\"alias\":"+json(reference.alias())
                    +",\"target\":"+json(reference.target())+",\"exported\":"+json(reference.exported())
                    +",\"line\":"+reference.line()+",\"column\":"+reference.column()+"}");
            }
            out.print("],\"layouts\":[");
            first=true;
            for (var layout : result.layouts) {
                if (!first) out.print(',');
                first=false;
                out.print("{\"resourceId\":"+json(layout.resourceId())+",\"parent\":"+layoutReferenceJson(layout.parent())
                    +",\"traits\":[");
                boolean firstMember=true;
                for (var trait : layout.traits()) {
                    if (!firstMember) out.print(',');
                    firstMember=false;
                    out.print(layoutReferenceJson(trait));
                }
                out.print("],\"blocks\":[");
                firstMember=true;
                for (var block : layout.blocks()) {
                    if (!firstMember) out.print(',');
                    firstMember=false;
                    out.print("{\"name\":"+json(block.name())+",\"line\":"+block.line()+",\"column\":"+block.column()+"}");
                }
                out.print("]}");
            }
            out.print("],\"partialReferences\":[");
            first=true;
            var unavailable = result.problems.stream().map(Problem::asset)
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
            for (var reference : result.partials) {
                if (!first) out.print(',');
                first=false;
                out.print("{\"resourceId\":"+json(reference.resourceId())+",\"kind\":"+json(reference.kind())
                    +",\"line\":"+reference.line()+",\"column\":"+reference.column()+",\"only\":"+reference.only()
                    +",\"ignoreMissing\":"+reference.ignoreMissing()+",\"fills\":["
                    +reference.fills().stream().map(UiLint::json).collect(java.util.stream.Collectors.joining(","))
                    +"],\"candidates\":[");
                boolean firstMember=true;
                for (String target : reference.candidates()) {
                    if (!firstMember) out.print(',');
                    firstMember=false;
                    String asset=target+".stick";
                    String status=unavailable.contains(asset) ? "unavailable"
                        : result.sourceFiles.containsKey(asset) ? "found" : "missing";
                    out.print("{\"target\":"+json(target)+",\"status\":"+json(status)+"}");
                }
                out.print("]}");
            }
            out.print(']');
        }
        out.println('}');
    }

    static String json(String text) {
        if(text==null) return "null";
        var out=new StringBuilder(text.length()+2).append('"');
        for(int i=0;i<text.length();i++) {
            char ch=text.charAt(i);
            if(ch=='"' || ch=='\\') out.append('\\').append(ch);
            else if(ch<32 || Character.isSurrogate(ch))
                out.append("\\u").append(Character.forDigit(ch>>12,16)).append(Character.forDigit(ch>>8&15,16))
                    .append(Character.forDigit(ch>>4&15,16)).append(Character.forDigit(ch&15,16));
            else out.append(ch);
        }
        return out.append('"').toString();
    }
}
