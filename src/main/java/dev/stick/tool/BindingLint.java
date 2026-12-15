package dev.stick.tool;

import dev.stick.validation.NativeSlotStructure;
import dev.stick.validation.RangeSpec;
import dev.stick.validation.RenderedKeys;

import dev.stick.template.TemplateEngine;
import dev.stick.template.TemplateEngine.Node;
import dev.stick.template.TemplateEngine.SourceLocation;
import dev.stick.template.TemplateExtensions;

import java.io.PrintStream;
import java.util.*;
import java.util.regex.Pattern;

/** Offline checks against explicit controller registrations and representative view snapshots. */
public final class BindingLint {
    private static final Pattern NAME=Pattern.compile("[a-zA-Z0-9_][a-zA-Z0-9_.:/-]{0,63}");
    private static final int MAX_CASES=16,MAX_NAMES=256,MAX_PROBLEMS=64;

    public enum Kind {
        ACTION("action"), INPUT("model"), WIDGET("type"), SLOT("bind");
        private final String attribute;
        Kind(String attribute) { this.attribute=attribute; }
        public String attribute() { return attribute; }
    }

    /** Derive these sets from the same registration maps passed to the live controller. */
    public record Bindings(Set<String> actions, Set<String> inputs, Set<String> widgets, Set<String> slots) {
        public Bindings {
            actions=bounded(actions); inputs=bounded(inputs); widgets=bounded(widgets); slots=bounded(slots);
        }
        private static Set<String> bounded(Set<String> names) {
            if(names.size()>MAX_NAMES) throw new IllegalArgumentException("Too many names in a STICK binding category");
            var out=new TreeSet<String>();
            for(var name:names) {
                if(name==null || !NAME.matcher(name).matches()) throw new IllegalArgumentException("Use short identifiers for checked STICK bindings");
                out.add(name);
            }
            return Collections.unmodifiableSet(out);
        }
        public Set<String> names(Kind kind) {
            return switch(kind) {
                case ACTION -> actions;
                case INPUT -> inputs;
                case WIDGET -> widgets;
                case SLOT -> slots;
            };
        }
    }

    public record Sample(String name, Map<String,?> values, TemplateExtensions helpers) {
        public Sample(String name,Map<String,?> values) { this(name,values,TemplateExtensions.none()); }
        public Sample {
            if(name==null || !NAME.matcher(name).matches()) throw new IllegalArgumentException("Use a short identifier for the sample name");
            values=Collections.unmodifiableMap(new LinkedHashMap<>(values));
            Objects.requireNonNull(helpers);
        }
    }

    public record Problem(String sample, String attribute, String widgetKey, String message, String suggestion,
                          SourceLocation source, SourceLocation definition) {}

    public record Report(String template, Bindings bindings, List<String> samples, List<Problem> problems, boolean truncated) {
        public Report {
            samples=List.copyOf(samples); problems=List.copyOf(problems);
        }
        public boolean ok() {return problems.isEmpty();}

        /** Stable, editor-neutral JSON; it never dumps sample model data or callback implementations. */
        public void writeJson(PrintStream out) {
            out.print("{\"formatVersion\":1,\"template\":"+q(template)+",\"samples\":");
            strings(out,samples);
            out.print(",\"truncated\":"+truncated+",\"completions\":{");
            boolean first=true;
            for(var kind:Kind.values()) {
                if(!first) out.print(',');
                first=false;
                out.print(q(kind.attribute)+":"); strings(out,bindings.names(kind));
            }
            out.print("},\"problems\":[");
            first=true;
            for(var issue:problems) {
                if(!first) out.print(',');
                first=false;
                out.print("{\"sample\":"+q(issue.sample)+",\"attribute\":"+q(issue.attribute)+",\"widgetKey\":"+q(issue.widgetKey)
                    +",\"message\":"+q(issue.message)+",\"suggestion\":"+q(issue.suggestion)+",\"source\":");
                location(out,issue.source);
                out.print(",\"definition\":"); location(out,issue.definition);
                out.print('}');
            }
            out.println("]}");
        }
    }

    private BindingLint() {}

    /**
     * Render and inspect the supplied sample states. This does not execute controller actions
     * or writers, but does evaluate template expressions and explicitly supplied pure helpers.
     */
    public static Report check(TemplateEngine engine,String template,Bindings bindings,List<Sample> samples) {
        return check(engine,template,bindings,samples,false);
    }

    /** In every supplied native menu state, slots must render once, unscrolled and not disabled. */
    public static Report checkMenu(TemplateEngine engine,String template,Bindings bindings,List<Sample> samples) {
        return check(engine,template,bindings,samples,true);
    }

    private static Report check(TemplateEngine engine,String template,Bindings bindings,List<Sample> samples,
                                boolean requireExactSlots) {
        Objects.requireNonNull(engine);
        Objects.requireNonNull(bindings);
        samples=List.copyOf(samples);
        if(samples.isEmpty() || samples.size()>MAX_CASES) throw new IllegalArgumentException("Supply 1–16 distinct STICK screen samples");
        var names=new LinkedHashSet<String>();
        for(var sample:samples) {
            if(!names.add(sample.name)) throw new IllegalArgumentException("Duplicate STICK screen sample name: "+sample.name);
        }
        var issues=new ArrayList<Problem>();
        boolean truncated=false;
        for(var sample:samples) {
            if(issues.size()>=MAX_PROBLEMS) { truncated=true; break; }
            try {
                var view=engine.renderInspected(template,sample.values,sample.helpers);
                MenuSample menu=requireExactSlots?new MenuSample():null;
                var keys=new RenderedKeys();
                var submitters=new ArrayList<Node>();
                if(!checkNode(view,view.root(),bindings,sample.name,issues,menu,null,keys,submitters)) truncated=true;
                else if(!checkSubmissions(view,keys,submitters,sample.name,issues)) truncated=true;
                if(menu!=null && issues.size()<MAX_PROBLEMS) {
                    var missing=bindings.slots.stream().filter(name->!menu.usedSlots.contains(name)).toList();
                    if(!missing.isEmpty()) {
                        var preview=String.join(", ",missing.subList(0,Math.min(6,missing.size())));
                        String more=missing.size()>6?" (+"+(missing.size()-6)+" more)":"";
                        reportProblem(view,view.root(),sample.name,issues,"bind",
                            "Native slots missing from the rendered menu: "+preview+more,null);
                    }
                }
            } catch (IllegalArgumentException ex) {
                var position=ex instanceof TemplateEngine.TemplateException te
                    ? te.diagnostic().map(d->new SourceLocation(d.resourceId(),d.line(),d.column())).orElse(null):null;
                // Do not leak data- or helper-derived exception messages to generated editor files.
                issues.add(new Problem(sample.name,null,null,"Sample could not render. Check the template and sample model.",null,position,null));
            }
        }
        return new Report(template,bindings,List.copyOf(names),issues,truncated);
    }

    private static final class MenuSample {
        final Set<String> usedSlots=new HashSet<>();
        final Set<Node> reportedScrolls=Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private static boolean checkNode(TemplateEngine.InspectedView view,Node node,Bindings bindings,
                                     String sample,List<Problem> issues,MenuSample menu,Node scroll,RenderedKeys keys, List<Node> submitters) {
        if(issues.size()>=MAX_PROBLEMS) return false;
        if(node.attrs().containsKey("submit")) submitters.add(node);
        var keyIssue=keys.add(node);
        if(keyIssue!=null) {
            var first=RenderedKeys.location(view,keyIssue.first());
            var source=RenderedKeys.location(view,node);
            var def=view.sourceOf(node);
            String hint=first==null ? "" : first.equals(source)
                ? " This source rendered more than once." : " First rendered at "+first+".";
            issues.add(new Problem(sample,"key",null,keyIssue.message()+hint,null,source,
                Objects.equals(source,def)?null:def));
        }
        switch(node.tag()) {
            case "button" -> checkName(view,node,bindings,sample,issues,Kind.ACTION);
            case "text-field" -> checkName(view,node,bindings,sample,issues,Kind.INPUT);
            case "range-field" -> {
                checkName(view,node,bindings,sample,issues,Kind.INPUT);
                if (issues.size()<MAX_PROBLEMS) {
                    try {
                        RangeSpec.read(node.attrs());
                    } catch (RangeSpec.Invalid error) {
                        reportProblem(view,node,sample,issues,error.attribute(),error.getMessage(),null);
                    }
                }
            }
            case "menu-slot" -> {
                checkName(view,node,bindings,sample,issues,Kind.SLOT);
                String name=node.attrs().get("bind");
                if(menu!=null && name!=null && bindings.slots.contains(name)
                    && !menu.usedSlots.add(name) && issues.size()<MAX_PROBLEMS) {
                    reportProblem(view,node,sample,issues,"bind","Native slot '"+name+"' is rendered more than once",null);
                }
                if(menu!=null && issues.size()<MAX_PROBLEMS) {
                    var problem=NativeSlotStructure.inspect(scroll!=null,node.attrs().get("disabled"));
                    if(problem==NativeSlotStructure.Problem.SCROLLING) {
                        // One actionable warning at the outermost container, not one per repeated slot.
                        if(menu.reportedScrolls.add(scroll))
                            issues.add(new Problem(sample,problem.attribute(),safe(scroll.attrs().get("key")),
                                problem.description(),null,view.sourceOf(scroll),view.sourceOf(node)));
                    } else if(problem!=null)
                        reportProblem(view,node,sample,issues,problem.attribute(),problem.description(),null);
                }
            }
            case "widget" -> {
                checkName(view,node,bindings,sample,issues,Kind.WIDGET);
                if(node.attrs().containsKey("action")) checkName(view,node,bindings,sample,issues,Kind.ACTION);
            }
            default -> {}
        }
        Node outerScroll=scroll==null && node.tag().equals("scroll-list")?node:scroll;
        for(var child:node.children())
            if(!checkNode(view,child,bindings,sample,issues,menu,outerScroll,keys,submitters)) return false;
        return issues.size()<MAX_PROBLEMS;
    }

    /**
     * Resolve references after the whole snapshot has rendered; forward references are valid.
     * Disabled controls still exist, and layout reachability belongs to the Minecraft client.
     */
    private static boolean checkSubmissions(TemplateEngine.InspectedView view,RenderedKeys keys,
                                             List<Node> submitters,String sample,List<Problem> issues) {
        for(var field:submitters) {
            if(issues.size()>=MAX_PROBLEMS) return false;
            String value=field.attrs().get("submit");
            var target=keys.firstFor(value);
            String message;
            if(!field.tag().equals("text-field"))
                message="'submit' is only supported on text fields.";
            else if(value.isBlank() || value.length()>160)
                message="'submit' must be a nonblank button key of at most 160 characters.";
            else if(target==null)
                message="The 'submit' button is not rendered in this state. Use its widget key, not its Java action name.";
            else if(!target.tag().equals("button"))
                message="'submit' refers to a widget that is not a button.";
            else continue;
            var definition=view.sourceOf(field);
            var position=RenderedKeys.location(view,field);
            issues.add(new Problem(sample,"submit",null,message,null,position,
                Objects.equals(position,definition)?null:definition));
        }
        return true;
    }

    private static void checkName(TemplateEngine.InspectedView view,Node node,Bindings bindings,String sample,
                                  List<Problem> issues,Kind kind) {
        if(issues.size()>=MAX_PROBLEMS) return;
        String found=node.attrs().get(kind.attribute);
        var allowed=bindings.names(kind);
        if(found!=null && allowed.contains(found)) return;
        String checked=safe(found);
        String msg=found==null || found.isBlank()?"Missing '"+kind.attribute+"'"
            :checked==null?"Invalid or unregistered '"+kind.attribute+"'"
            :"Unknown "+kind.attribute+" '"+checked+"'";
        reportProblem(view,node,sample,issues,kind.attribute,msg,checked==null?null:nearest(checked,allowed));
    }

    private static void reportProblem(TemplateEngine.InspectedView view,Node node,String sample,List<Problem> issues,
                                      String attribute,String message,String suggestion) {
        var def=view.sourceOf(node);
        var invocation=view.invocationOf(node);
        issues.add(new Problem(sample,attribute,safe(node.attrs().get("key")),message,suggestion,
            invocation==null?def:invocation,invocation==null?null:def));
    }

    /** Short, unique correction only; never guess between equally plausible Java names. */
    static String nearest(String name,Set<String> aliases) {
        int max=name.length()<5?1:2;
        String result=null;
        int best=max+1;
        for(String alias:aliases) {
            if(Math.abs(alias.length()-name.length())>max) continue;
            int d=distance(name,alias);
            if(d<=max && d<best) {best=d;result=alias;}
            else if(d==best) result=null;
        }
        return result;
    }

    private static int distance(String a,String b) {
        int[] old=new int[b.length()+1], previous=new int[b.length()+1], now=new int[b.length()+1];
        for(int j=0;j<=b.length();j++) previous[j]=j;
        for(int i=1;i<=a.length();i++) {
            now[0]=i;
            for(int j=1;j<=b.length();j++) {
                now[j]=Math.min(previous[j]+1,Math.min(now[j-1]+1,previous[j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1)));
                if(i>1 && j>1 && a.charAt(i-1)==b.charAt(j-2) && a.charAt(i-2)==b.charAt(j-1))
                    now[j]=Math.min(now[j],old[j-2]+1);
            }
            int[] tmp=old; old=previous; previous=now; now=tmp;
        }
        return previous[b.length()];
    }

    /** Export optional VS Code HTML custom data without installing or modifying an editor. */
    public static void writeHtmlCustomData(PrintStream out,Bindings bindings,Map<String,Map<String,Kind>> aliases) {
        var tags=standardTags(bindings);
        if(aliases.size()>64) throw new IllegalArgumentException("Too many STICK completion aliases");
        aliases.forEach((name,attrs)->{
            if(safe(name)==null || attrs.size()>12 || attrs.keySet().stream().anyMatch(a->safe(a)==null) || tags.containsKey(name))
                throw new IllegalArgumentException("Invalid STICK completion alias");
            var converted=new TreeMap<String,EditorAttribute>();
            attrs.forEach((attr,kind)->converted.put(attr,new EditorAttribute(kind,null)));
            tags.put(name,converted);
        });
        writeEditorData(out,bindings,tags);
    }

    /**
     * Add props from the selected templates' declared component imports. The HTML editor's
     * catalogue is workspace-wide, so aliases with different targets are omitted. Controller
     * value hints are explicit and keyed by component resource, never inferred from prop names.
     */
    public static void writeHtmlCustomData(PrintStream out,Bindings bindings,TemplateEngine engine,
                                           Set<String> templates,Map<String,Map<String,Kind>> componentValues) {
        if(templates.size()>64) throw new IllegalArgumentException("Too many STICK completion templates");
        var targets=new TreeMap<String,Set<String>>();
        for(var id:templates) for(var registration:engine.authoringCatalog(id).componentImports()) {
            targets.computeIfAbsent("stick:"+registration.alias(),unused->new TreeSet<>()).add(registration.target());
            if(targets.size()>64) throw new IllegalArgumentException("Too many STICK completion aliases");
        }
        var tags=standardTags(bindings);
        var contracts=new HashMap<String,Optional<TemplateEngine.FragmentContract>>();
        targets.forEach((tag,resources)->{
            if(resources.size()!=1) return;
            String target=resources.iterator().next();
            var valueKinds=componentValues.getOrDefault(target,Map.of());
            contracts.computeIfAbsent(target,engine::fragmentContract).ifPresent(contract->{
                var attrs=new TreeMap<String,EditorAttribute>();
                for(var input:contract.inputs()) attrs.put(input.name(),
                    new EditorAttribute(valueKinds.get(input.name()),input.required()?"Required component input.":"Optional component input."));
                tags.put(tag,attrs);
            });
        });
        writeEditorData(out,bindings,tags);
    }

    private record EditorAttribute(Kind kind,String description) {}

    private static TreeMap<String,Map<String,EditorAttribute>> standardTags(Bindings bindings) {
        var tags=new TreeMap<String,Map<String,EditorAttribute>>();
        tags.put("button",Map.of("action",new EditorAttribute(Kind.ACTION,null)));
        tags.put("text-field",Map.of("model",new EditorAttribute(Kind.INPUT,null)));
        tags.put("range-field",Map.of("model",new EditorAttribute(Kind.INPUT,null)));
        tags.put("widget",Map.of("type",new EditorAttribute(Kind.WIDGET,null),"action",new EditorAttribute(Kind.ACTION,null)));
        if(!bindings.slots.isEmpty()) tags.put("menu-slot",Map.of("bind",new EditorAttribute(Kind.SLOT,null)));
        return tags;
    }

    private static void writeEditorData(PrintStream out,Bindings bindings,Map<String,Map<String,EditorAttribute>> tags) {
        out.print("{\"version\":1.1,\"tags\":[");
        boolean firstTag=true;
        for(var tag:tags.entrySet()) {
            if(!firstTag) out.print(',');
            firstTag=false;
            out.print("{\"name\":"+q(tag.getKey())+",\"attributes\":[");
            boolean firstAttr=true;
            for(var attr:new TreeMap<>(tag.getValue()).entrySet()) {
                if(!firstAttr) out.print(',');
                firstAttr=false;
                var declaration=attr.getValue();
                out.print("{\"name\":"+q(attr.getKey()));
                if(declaration.description()!=null) out.print(",\"description\":"+q(declaration.description()));
                if(declaration.kind()!=null) {
                    out.print(",\"values\":[");
                    boolean first=true;
                    for(var value:bindings.names(declaration.kind())) {
                        if(!first) out.print(',');
                        first=false;
                        out.print("{\"name\":"+q(value)+"}");
                    }
                    out.print(']');
                }
                out.print('}');
            }
            out.print("]}");
        }
        out.println("]}");
    }

    private static String safe(String value) {return value!=null && NAME.matcher(value).matches()?value:null;}
    private static String q(String value) {return UiLint.json(value);}
    private static void location(PrintStream out,SourceLocation loc) {
        if(loc==null) out.print("null");
        else out.print("{\"resourceId\":"+q(loc.template())+",\"line\":"+loc.line()+",\"column\":"+loc.column()+"}");
    }
    private static void strings(PrintStream out,Collection<String> items) {
        out.print('[');
        boolean first=true;
        for(var item:items) {
            if(!first) out.print(',');
            first=false;
            out.print(q(item));
        }
        out.print(']');
    }
}
