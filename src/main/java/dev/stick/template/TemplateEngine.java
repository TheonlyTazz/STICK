package dev.stick.template;

import java.io.StringReader;
import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Bounded, data-only Twig-style templates for STICK widget trees.
 * A loader is owned by the caller; this implementation never reads files itself.
 * Model values are null, booleans, finite primitive numbers, strings, lists or string-keyed maps.
 */
public final class TemplateEngine {
    private static final int MAX_SOURCE = 65_536;
    private static final int MAX_OUTPUT = 262_144;
    private static final int MAX_DATA = 32_768;
    private static final int MAX_STEPS = 65_536;
    private static final int MAX_XML_NODES = 4_096;
    private static final int MAX_DEPTH = 32;
    private static final int MAX_CHAIN = 24;
    private static final int MAX_SLOTS = 16;
    private static final int MAX_CACHE = 256;
    private static final char MARK = '\uE000', END = '\uE001';
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*");
    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern XML_NAME = Pattern.compile("[a-z][a-z0-9_.-]{0,63}");
    private static final Pattern FOR = Pattern.compile("(" + NAME.pattern() + ")(?:\\s*,\\s*(" + NAME.pattern() + "))?\\s+in\\s+(.+)", Pattern.DOTALL);
    private static final List<String> RESERVED_BINDINGS = List.of("loop","true","false","null","none","and","or","not","is","defined");
    private static final Pattern MACRO_IMPORT = Pattern.compile("(['\"])([^'\"]+)\\1\\s+as\\s+(" + NAME.pattern() + ")");
    private static final Pattern MACRO_DECL = Pattern.compile("(" + NAME.pattern() + ")\\s*\\((.*)\\)", Pattern.DOTALL);
    private static final Pattern MACRO_CALL = Pattern.compile("(" + NAME.pattern() + ")\\.(" + NAME.pattern() + ")\\s*\\((.*)\\)", Pattern.DOTALL);
    private static final Pattern COMPONENT_NAME = Pattern.compile("[a-z][a-z0-9-]{0,47}");
    private static final Pattern COMPONENT_BIND = Pattern.compile("(['\"])([^'\"]+)\\1\\s+as\\s+(" + COMPONENT_NAME.pattern() + ")");
    private static final Pattern COMPONENT_ATTRIBUTE = Pattern.compile("(:?[A-Za-z_][A-Za-z_0-9-]{0,63})\\s*=\\s*(['\"])(.*?)\\2", Pattern.DOTALL);
    private static final Set<String> FORWARDABLE = Set.of("class", "help", "help-key", "narration", "narration-key");
    private static final String MOUNT_WRAPPER = "_stick_mount";
    private static final String COMPONENT_WRAPPER = "_stick_component";
    private static final Pattern MACRO_FROM = Pattern.compile("(['\"])([^'\"]+)\\1\\s+import\\s+(.+)", Pattern.DOTALL);
    private static final Pattern MACRO_SELECTION = Pattern.compile("(" + NAME.pattern() + ")(?:\\s+as\\s+(" + NAME.pattern() + "))?");
    private static final Pattern DIRECT_MACRO_CALL = Pattern.compile("(" + NAME.pattern() + ")\\s*\\((.*)\\)", Pattern.DOTALL);
    private static final Pattern INVOKE_MACRO = Pattern.compile("(" + NAME.pattern() + ")\\s+using\\s+(.+?)\\s+with\\s+(.+)", Pattern.DOTALL);
    private static final String MACRO_WRAPPER = "_stick_macro";
    private static final Pattern RESOURCE_ARG = Pattern.compile("(['\"])([^'\"]+)\\1(?:\\s+with\\s+(.+))?", Pattern.DOTALL);

    private static final String QUOTED_ID = "(?:'[^']+'|\"[^\"]+\")";
    private static final Pattern INCLUDE_ARG = Pattern.compile("(" + QUOTED_ID
        + "|\\[[^\\]]{1,2048}\\])(?:\\s+(ignore\\s+missing))?(?:\\s+with\\s+(.+?))?(?:\\s+(only))?", Pattern.DOTALL);
    private static final Pattern INCLUDE_ID = Pattern.compile(QUOTED_ID);
    private static final int MAX_INCLUDE_CANDIDATES = 8;
    private static final Pattern WITH = Pattern.compile("(.+?)(?:\\s+(only))?", Pattern.DOTALL);
    private static final Pattern PARENT_CALL = Pattern.compile("parent\\s*\\(\\s*\\)");
    private static final Pattern SET = Pattern.compile("([A-Za-z_][A-Za-z0-9_]{0,63})\\s*=\\s*(.+)", Pattern.DOTALL);

    private final Function<String, String> loader;
    private final ConcurrentHashMap<String, Cached> cache = new ConcurrentHashMap<>();

    public TemplateEngine(Function<String, String> loader) {
        this.loader = Objects.requireNonNull(loader, "loader");
    }

    /** The returned tree is an immutable view value, not a reference to any Java object in the controller. */
    public record Node(String tag, Map<String, String> attrs, List<Node> children, String text) {
        public Node {
            Objects.requireNonNull(tag, "tag");
            attrs = Collections.unmodifiableMap(new LinkedHashMap<>(attrs));
            children = List.copyOf(children);
            Objects.requireNonNull(text, "text");
        }
    }

    /** Reuses parsed syntax when the loader returns the same source; changed source is parsed automatically. */
    public Node render(String id, Map<String, ?> values) {
        return render(id, values, TemplateExtensions.none());
    }

    /** Render with this screen's explicitly supplied, immutable Java helper registry. */
    public Node render(String id, Map<String, ?> values, TemplateExtensions extensions) {
        return renderTree(id,values,extensions,null,null);
    }

    /** Source of an authored opening tag. Synthetic or untracked nodes have no source. */
    public record SourceLocation(String template, int line, int column) {
        @Override public String toString() { return template+":"+line+":"+column; }
    }

    /** Inspect nodes by identity: repeated instances of an identical template are distinct. */
    public static final class InspectedView {
        private final Node root;
        private final Map<Node,SourceLocation> sources;
        private final Map<Node,SourceLocation> invocations;
        private InspectedView(Node root, Map<Node,SourceLocation> sources, Map<Node,SourceLocation> invocations) {
            this.root=root;
            this.sources=Collections.unmodifiableMap(sources);
            this.invocations=Collections.unmodifiableMap(invocations);
        }
        public Node root() { return root; }
        public SourceLocation sourceOf(Node node) { return sources.get(node); }
        /** Where a component was used, without changing the source of the resulting widget. */
        public SourceLocation invocationOf(Node node) { return invocations.get(node); }
    }

    /** Opt-in provenance for a developer renderer; normal rendering does not construct a node source map. */
    public InspectedView renderInspected(String id,Map<String,?> values,TemplateExtensions extensions) {
        Map<Node,SourceLocation> sources=new java.util.IdentityHashMap<>();
        Map<Node,SourceLocation> invocations=new java.util.IdentityHashMap<>();
        return new InspectedView(renderTree(id,values,extensions,sources,invocations),sources,invocations);
    }

    private Node renderTree(String id,Map<String,?> values,TemplateExtensions extensions,
                            Map<Node,SourceLocation> sources, Map<Node,SourceLocation> invocations) {
        requireId(id);
        @SuppressWarnings("unchecked")
        Map<String, Object> model = (Map<String, Object>) copy(Objects.requireNonNull(values), 0, new int[] {0, 0});
        var ctx = new RenderContext(Objects.requireNonNull(extensions));
        ctx.nodeSources=sources;
        ctx.invocationSources=invocations;
        Document entry = documentOrNull(id);
        if (entry == null) throw new TemplateException("Missing STICK template " + id);
        requireSlotFills(entry, Set.of(), new Location(id,1,1));
        Scope root = entry.inputs == null ? new Scope(model, null, ctx)
                : inputScope(entry, model, ctx, entry.inputs.loc);
        renderDocument(id, entry, root, ctx);
        return readXml(id, ctx);
    }

    /** Render one named block (including inherited overrides) as immutable widget siblings, not XML. */
    public List<Node> renderFragment(String id, String block, Map<String, ?> values) {
        return renderFragment(id,block,values,TemplateExtensions.none());
    }

    public List<Node> renderFragment(String id, String block, Map<String, ?> values,TemplateExtensions extensions) {
        requireId(id);
        if (block==null || !NAME.matcher(block).matches()) throw new IllegalArgumentException("Invalid block name");
        @SuppressWarnings("unchecked")
        Map<String, Object> model = (Map<String, Object>) copy(Objects.requireNonNull(values), 0, new int[] {0, 0});
        var ctx = new RenderContext(Objects.requireNonNull(extensions));
        var entry=documentOrNull(id);
        var loc=new Location(id,1,1);
        if (entry==null) throw loc.fail("Missing STICK template " + id);
        requireSlotFills(entry,Set.of(),loc);
        var scope=entry.inputs==null ? new Scope(model,null,ctx) : inputScope(entry,model,ctx,entry.inputs.loc);
        return readWidgets(ctx,loc,() -> renderDocument(id,entry,scope,ctx,new HashMap<>(),block)).nodes;
    }

    /**
     * Validate the grammar and static include/extends graph without rendering or exposing a model.
     * Even dependencies in unexecuted branches are checked. XML and value contracts still need render tests.
     */
    public void validate(String id) {
        validateChain(requireId(id), new ArrayDeque<>(), new HashMap<>(), null, false);
    }

    public record ContractInput(String name, boolean required) {}
    public record ContractSlot(String name, boolean required, int line, int column) {}
    public record FragmentContract(String resourceId, int line, int column, List<ContractInput> inputs, List<ContractSlot> slots) {
        public FragmentContract {
            inputs = List.copyOf(inputs);
            slots = List.copyOf(slots);
        }
    }

    /** Inspect declarations only: this does not evaluate model data, follow dependencies, or render widgets. */
    public java.util.Optional<FragmentContract> fragmentContract(String id) {
        var doc = documentOrNull(requireId(id));
        if (doc == null) throw new TemplateException("Missing STICK template " + id);
        if (doc.inputs == null) return java.util.Optional.empty();
        var inputs = doc.inputs.parameters.stream()
            .map(input -> new ContractInput(input.name, input.fallback == Missing.VALUE)).toList();
        var slots = doc.slots.values().stream()
            .map(slot -> new ContractSlot(slot.name, slot.required, slot.loc.line, slot.loc.column)).toList();
        return java.util.Optional.of(new FragmentContract(id,doc.inputs.loc.line,doc.inputs.loc.column,inputs,slots));
    }

    /** A public signature, excluding default values and private template content. */
    public record MacroContract(String resourceId, String name, int line, int column,
                                List<ContractInput> parameters, String variadic) {
        public MacroContract { parameters = List.copyOf(parameters); }
    }

    /** A template's alias registration, not a component invocation. */
    public record ComponentImport(String resourceId, String alias, String target, int line, int column) {}

    /** A local macro alias; exported is null for a whole library import. */
    public record MacroImportContract(String resourceId, String alias, String target, String exported, int line, int column) {}

    /** Deterministic author-facing catalogue metadata; requires no model and evaluates no Java helpers. */
    public record AuthoringCatalog(List<MacroContract> macros, List<ComponentImport> componentImports,
                                   List<MacroImportContract> macroImports) {
        public AuthoringCatalog(List<MacroContract> macros, List<ComponentImport> componentImports) {
            this(macros,componentImports,List.of());
        }
        public AuthoringCatalog {
            macros = List.copyOf(macros);
            componentImports = List.copyOf(componentImports);
            macroImports = List.copyOf(macroImports);
        }
    }

    public AuthoringCatalog authoringCatalog(String id) {
        var doc = documentOrNull(requireId(id));
        if (doc == null) throw new TemplateException("Missing STICK template " + id);
        var macros=new java.util.TreeMap<>(doc.macros).entrySet().stream().map(entry -> {
            var macro=entry.getValue();
            var loc=macro.inputs.loc;
            return new MacroContract(id,entry.getKey(),loc.line,loc.column,
                macro.inputs.parameters.stream().map(input -> new ContractInput(input.name, input.fallback == Missing.VALUE)).toList(),
                macro.variadic);
        }).toList();
        var components=new java.util.TreeMap<>(doc.components).entrySet().stream().map(entry -> {
            var value=entry.getValue();
            return new ComponentImport(id,entry.getKey(),value.id,value.loc.line,value.loc.column);
        }).toList();
        var macroImports=new java.util.TreeMap<>(doc.imports).entrySet().stream().map(entry -> {
            var value=entry.getValue();
            return new MacroImportContract(id,entry.getKey(),value.id,value.exported,value.loc.line,value.loc.column);
        }).toList();
        return new AuthoringCatalog(macros,components,macroImports);
    }

    public record LayoutBlock(String name, int line, int column) {}
    public record LayoutReference(String target, int line, int column) {}
    public record LayoutContract(String resourceId, LayoutReference parent,
                                 List<LayoutReference> traits, List<LayoutBlock> blocks) {
        public LayoutContract {
            traits = List.copyOf(traits);
            blocks = List.copyOf(blocks);
        }
    }

    /** Static inheritance edges and authored block locations; no rendering, scope or helper execution. */
    public java.util.Optional<LayoutContract> layoutContract(String id) {
        var doc = documentOrNull(requireId(id));
        if (doc == null) throw new TemplateException("Missing STICK template " + id);
        if (doc.parent == null && doc.traits.isEmpty() && doc.blocks.isEmpty()) return java.util.Optional.empty();
        var parent = doc.parent == null ? null : new LayoutReference(doc.parent, doc.parentLoc.line, doc.parentLoc.column);
        var traits = doc.traits.stream().map(t -> new LayoutReference(t.id, t.loc.line, t.loc.column)).toList();
        var blocks = new java.util.TreeMap<>(doc.blocks).values().stream()
            .map(b -> new LayoutBlock(b.name, b.loc.line, b.loc.column)).toList();
        return java.util.Optional.of(new LayoutContract(id, parent, traits, blocks));
    }

    /** An authored include/compose site. Candidate order is significant; no model data is exported. */
    public record PartialReference(String resourceId, String kind, List<String> candidates,
                                   boolean only, boolean ignoreMissing, List<String> fills, int line, int column) {
        public PartialReference {
            candidates = List.copyOf(candidates);
            fills = List.copyOf(fills);
        }
    }

    /** Collect direct source edges, including branches and fills, without following them or rendering. */
    public List<PartialReference> partialReferences(String id) {
        var doc = documentOrNull(requireId(id));
        if (doc == null) throw new TemplateException("Missing STICK template " + id);
        var found = new ArrayList<PartialReference>();
        collectPartials(doc.body, found);
        for (var macro : doc.macros.values()) collectPartials(macro.body, found);
        found.sort(java.util.Comparator.comparingInt(PartialReference::line).thenComparingInt(PartialReference::column));
        return List.copyOf(found);
    }

    private static void collectPartials(List<Chunk> chunks, List<PartialReference> found) {
        for (var chunk : chunks) {
            var loc = chunk.loc();
            switch (chunk) {
                case Include include -> found.add(new PartialReference(loc.id, "include", include.ids,
                    include.only, include.optional, List.of(), loc.line, loc.column));
                case Compose compose -> {
                    found.add(new PartialReference(loc.id, "compose", List.of(compose.id), true, false,
                        compose.fills.keySet().stream().sorted().toList(), loc.line, loc.column));
                    for (var fill : compose.fills.values()) collectPartials(fill.body, found);
                }
                case Capture capture -> collectPartials(capture.body, found);
                case Slot slot -> collectPartials(slot.body, found);
                case Block block -> collectPartials(block.body, found);
                case WithScope with -> collectPartials(with.body, found);
                case Loop loop -> {
                    collectPartials(loop.body, found);
                    collectPartials(loop.empty, found);
                }
                case If branch -> {
                    collectPartials(branch.yes, found);
                    collectPartials(branch.no, found);
                }
                default -> { }
            }
        }
    }

    public record TranslationReference(String attribute,String key,String kind,int line,int column) {}

    /** Inspect one source asset, including unexecuted branches; never resolves the model or the resource graph. */
    public static List<TranslationReference> translationReferences(String id,String source) {
        requireId(id);
        requireSource(id,source);
        var tokens=scan(id,source);
        // Keep a map back to authored positions after Jinja/Twig-style comments and trim controls.
        int[] lineStarts=new int[source.length()+1];
        int lineCount=1;
        for(int i=0;i<source.length();i++) {
            char c=source.charAt(i);
            if(c=='\r' && i+1<source.length() && source.charAt(i+1)=='\n') i++;
            if(c=='\r' || c=='\n') lineStarts[lineCount++]=i+1;
        }
        var flat=new StringBuilder(source.length());
        var expressions=new HashMap<Integer,Token>();
        var positions=new int[source.length()];
        for(var token:tokens) {
            int at=lineStarts[token.loc.line-1]+token.loc.column-1;
            if(token.type==TokenType.RAW) {
                for(int j=0;j<token.value.length();j++) positions[flat.length()+j]=at+j;
                flat.append(token.value);
            } else {
                positions[flat.length()]=at;
                if(token.type==TokenType.VALUE) expressions.put(flat.length(),token);
                flat.append(MARK);
            }
        }
        var refs=new ArrayList<TranslationReference>();
        for (var token : tokens) if (token.type==TokenType.COMPONENT) {
            var matcher=COMPONENT_ATTRIBUTE.matcher(token.value);
            while(matcher.find()) {
                var attr=matcher.group(1);
                boolean evaluated=attr.startsWith(":");
                if(evaluated) attr=attr.substring(1);
                if(!attr.equals("help-key") && !attr.equals("narration-key")) continue;
                var loc=advanceSource(token.loc,token.value,0,matcher.start(3));
                var keys=new java.util.LinkedHashSet<String>();
                var expr=evaluated ? expression(matcher.group(3),loc) : new LiteralText(matcher.group(3));
                if(knownTranslationKeys(expr,keys,0))
                    for(var key:keys) refs.add(new TranslationReference(attr,key,"literal",loc.line,loc.column));
                else refs.add(new TranslationReference(attr,null,"dynamic",loc.line,loc.column));
            }
        }
        for(var hit:TranslationRefs.read(flat.toString(),MARK)) {
            int at=positions[hit.at()];
            int line=Arrays.binarySearch(lineStarts,0,lineCount,at);
            if(line<0) line=-line-2;
            int column=at-lineStarts[line]+1;
            var expression=expressions.get(hit.singleExpression());
            if(expression!=null && !PARENT_CALL.matcher(expression.value).matches()) {
                var keys=new java.util.LinkedHashSet<String>();
                var tree=expression(expression.value,expression.valueLoc);
                if(knownTranslationKeys(tree,keys,0)) {
                    for(String key:keys) refs.add(new TranslationReference(hit.attribute(),key,"literal",line+1,column));
                    continue;
                }
            }
            refs.add(new TranslationReference(hit.attribute(),hit.key(),hit.kind(),line+1,column));
        }
        return List.copyOf(refs);
    }

    private static boolean knownTranslationKeys(Expression expression,Set<String> keys,int depth) {
        if(depth>8) return false;
        if(expression instanceof LiteralText text && TranslationRefs.literalKey(text.value)) {
            keys.add(text.value);
            return keys.size()<=16;
        }
        // Both result arms must be known. Never evaluate the predicate or a model-dependent arm.
        return expression instanceof ChoiceExpression choice
                && knownTranslationKeys(choice.yes,keys,depth+1)
                && knownTranslationKeys(choice.no,keys,depth+1);
    }

    private int validateChain(String id, ArrayDeque<String> stack, Map<String,Integer> validated, Location caller, boolean optional) {
        if (stack.contains(id)) {
            String message="Circular STICK template chain: " + stack + " -> " + id;
            throw caller==null?new TemplateException(message):caller.fail(message);
        }
        int known=validated.getOrDefault(id,0);
        if (stack.size() + Math.max(1,known) > MAX_CHAIN) {
            String message="STICK template chain is too deep: " + id;
            throw caller==null?new TemplateException(message):caller.fail(message);
        }
        if (known!=0) return known;
        if (validated.size()>=256) throw new TemplateException("STICK validation graph exceeds 256 templates");
        Document doc=documentOrNull(id);
        if(doc==null) {
            if(optional)return 0;
            throw caller==null?new TemplateException("Missing STICK template " + id):caller.fail("Missing STICK template " + id);
        }
        stack.addLast(id);
        try {
            int depth=0;
            if(doc.parent!=null) {
                checkLayoutParent(doc.parent,documentOrNull(doc.parent),doc.parentLoc);
                depth=validateChain(doc.parent,stack,validated,doc.parentLoc,false);
            }
            for(var imported:doc.imports.values()) {
                var library=requireMacroLibrary(imported.id,imported.loc);
                if(imported.exported!=null && !library.macros.containsKey(imported.exported))
                    throw imported.loc.fail("Macro '" + imported.exported + "' is not exported by " + imported.id);
                depth=Math.max(depth,validateChain(imported.id,stack,validated,imported.loc,false));
            }
            for (var trait : doc.traits) {
                requireTrait(trait);
                depth=Math.max(depth,validateChain(trait.id,stack,validated,trait.loc,false));
            }
            sharedBlocks(doc);
            for(var component:doc.components.values()) {
                var target=componentTarget(component,component.loc);
                depth=Math.max(depth,validateChain(target.id,stack,validated,component.loc,false));
            }
            for(var macro:doc.macros.values())
                depth=Math.max(depth,validateIncludes(macro.body,stack,validated));
            depth=Math.max(depth, validateIncludes(doc.body,stack,validated));
            int result=depth+1;
            validated.put(id,result);
            return result;
        } finally {stack.removeLast();}
    }

    private static void checkLayoutParent(String id,Document doc,Location edge) {
        if (doc==null) throw edge.fail("Missing STICK template " + id);
        if (doc.inputs!=null) throw edge.fail("Cannot extend input-bound fragment " + id);
        if (!doc.macros.isEmpty())
            throw edge.fail("Cannot extend macro library " + id + "; import it instead");
    }

    private int validateIncludes(List<Chunk> chunks,ArrayDeque<String> stack,Map<String,Integer> validated) {
        int depth=0;
        for(var chunk:chunks) {
            int next=switch(chunk) {
                case Include include -> validateInclude(include,stack,validated);
                case MacroCall call -> {
                    var macro=findMacro(call);
                    bindMacro(call,macro,null);
                    yield 0;
                }
                case ComponentCall call -> {
                    if (call.name != null) {
                        var target = componentTarget(call.bindings.get(call.name), call.loc);
                        checkInputKeys(target, call.props.keySet(), call.loc);
                    } else if (call.choice instanceof ChoiceExpression) {
                        validateComponentChoices(call,call.choice,new HashSet<>(),0);
                    }
                    yield 0;
                }
                case Compose compose -> {
                    Document target = documentOrNull(compose.id);
                    checkComposition(compose, target);
                    validateWithInputs(target, compose.with, compose.loc, 0);
                    int nextDepth = validateChain(compose.id, stack, validated, compose.loc, false);
                    stack.addLast(compose.id);
                    try {
                        for (Block fill : compose.fills.values())
                            nextDepth = Math.max(nextDepth, validateIncludes(fill.body, stack, validated) + 1);
                    } finally { stack.removeLast(); }
                    yield nextDepth;
                }
                case Capture capture -> validateIncludes(capture.body,stack,validated);
                case Slot slot -> validateIncludes(slot.body,stack,validated);
                case Block block -> validateIncludes(block.body,stack,validated);
                case WithScope with -> validateIncludes(with.body,stack,validated);
                case Loop loop -> Math.max(validateIncludes(loop.body,stack,validated),validateIncludes(loop.empty,stack,validated));
                case If branch -> Math.max(validateIncludes(branch.yes,stack,validated),validateIncludes(branch.no,stack,validated));
                default -> 0;
            };
            depth=Math.max(depth,next);
        }
        return depth;
    }

    /** Check known result arms only, not the predicate or any computed expression. */
    private void validateComponentChoices(ComponentCall call,Expression arm,Set<String> checked,int depth) {
        if (depth>8) return;
        if (arm instanceof LiteralText text && checked.add(text.value)) {
            var binding=call.bindings.get(text.value);
            if(binding==null) {
                String alias=COMPONENT_NAME.matcher(text.value).matches()?" '"+text.value+"'":"";
                throw call.selectorLoc.fail("Conditional component alias"+alias+" is not registered in this template");
            }
            var target=componentTarget(binding,call.selectorLoc);
            checkInputKeys(target,call.props.keySet(),call.selectorLoc);
        } else if (arm instanceof ChoiceExpression choice) {
            validateComponentChoices(call,choice.yes,checked,depth+1);
            validateComponentChoices(call,choice.no,checked,depth+1);
        }
    }

    /** Check declared input keys in known result arms; never evaluate predicates, values, or Java helpers. */
    private static void validateWithInputs(Document target,Expression with,Location call,int depth) {
        if (depth>8) return;
        if (with instanceof MapLiteral literal) {
            checkInputKeys(target,literal.fields.keySet(),depth==0?call:literal.loc);
        } else if (with instanceof ChoiceExpression choice) {
            validateWithInputs(target,choice.yes,call,depth+1);
            validateWithInputs(target,choice.no,call,depth+1);
        } else if (with==null && target.inputs.requiresMap) {
            throw call.fail("Input-bound fragment " + target.id + " requires an explicit 'with' map");
        }
    }

    private int validateInclude(Include include, ArrayDeque<String> stack, Map<String,Integer> validated) {
        int depth=0;
        for(String id:include.ids) {
            var candidate = documentOrNull(id);
            if (candidate != null) {
                if(!candidate.macros.isEmpty()) throw include.loc.fail("Macro libraries must be imported, not included");
                requireSlotFills(candidate, Set.of(), include.loc);
                if (candidate.inputs != null) {
                    validateWithInputs(candidate,include.with,include.loc,0);
                }
            }
            depth=Math.max(depth,validateChain(id,stack,validated,include.loc,true));
        }
        if(depth==0 && !include.optional) throw missingInclude(include);
        return depth;
    }

    private Document requireTrait(BlockImport ref) {
        var target=documentOrNull(ref.id);
        if (target==null || target.inputs!=null || target.parent!=null || !target.macros.isEmpty() || !target.traits.isEmpty()
                || target.blocks.isEmpty() || target.body.stream().anyMatch(c -> !(c instanceof Block) && !(c instanceof Raw r && r.value.isBlank())))
            throw ref.loc.fail("Shared block resource " + ref.id + " must contain only top-level blocks and optional component or macro imports");
        return target;
    }

    private Map<String,Block> sharedBlocks(Document doc) {
        var shared=new LinkedHashMap<String,Block>();
        for (var ref : doc.traits) for (var entry : requireTrait(ref).blocks.entrySet())
            if (shared.putIfAbsent(entry.getKey(),entry.getValue())!=null)
                throw ref.loc.fail("Multiple shared resources define block '"+entry.getKey()+"'");
        return shared;
    }

    private Document componentTarget(ComponentBinding binding, Location site) {
        if (binding == null) throw site.fail("Component name is not registered in this template");
        var target = documentOrNull(binding.id);
        if (target == null || target.inputs == null)
            throw site.fail("Component " + binding.id + " must be a standalone fragment with an inputs contract");
        requireSlotFills(target, Set.of(), site);
        return target;
    }

    private Document requireMacroLibrary(String id,Location site) {
        Document library=documentOrNull(id);
        if(library==null) throw site.fail("Missing macro library " + id);
        if(library.macros.isEmpty()) throw site.fail("Not a macro library: " + id);
        return library;
    }

    private Macro findMacro(MacroCall call) {
        var library=requireMacroLibrary(call.library,call.loc);
        var macro=library.macros.get(call.name);
        if(macro==null) throw call.loc.fail("Macro '" + call.name + "' is not exported by " + call.library);
        return macro;
    }

    /** Passing no scope checks the binding contract without ever evaluating an argument. */
    private static Map<String,Object> bindMacro(MacroCall call,Macro macro,Scope scope) {
        var params=macro.inputs.parameters;
        var positional=call.args.positional;
        var named=call.args.named;
        if(macro.variadic==null && positional.size()>params.size()) throw call.loc.fail("Too many positional arguments for macro '" + call.name + "'");
        for(String name:named.keySet()) if(!macro.inputs.allowed.contains(name))
            throw call.loc.fail("Unknown macro argument '" + name + "'");
        var bound=scope==null ? null : new LinkedHashMap<String,Object>();
        for(int i=0;i<params.size();i++) {
            var param=params.get(i);
            Expression arg=i<positional.size()?positional.get(i):named.get(param.name);
            if(i<positional.size()&&named.containsKey(param.name))
                throw call.loc.fail("Macro argument '" + param.name + "' was supplied twice");
            if(arg==null && param.fallback==Missing.VALUE)
                throw call.loc.fail("Missing macro argument '" + param.name + "'");
        }
        if(scope==null)return null;
        // Evaluate provided arguments in the caller's written order and only after checking all names.
        var rest=macro.variadic==null ? null : new ArrayList<Object>(Math.max(0,positional.size()-params.size()));
        for(int i=0;i<positional.size();i++) {
            scope.context.step(call.loc);
            var value=positional.get(i).evaluate(scope);
            if(i<params.size()) bound.put(params.get(i).name,value);
            else rest.add(value);
        }
        if(rest!=null) bound.put(macro.variadic,Collections.unmodifiableList(rest));
        for(var e:named.entrySet()) {
            scope.context.step(call.loc);
            bound.put(e.getKey(),e.getValue().evaluate(scope));
        }
        for(var param:params)
            if(!bound.containsKey(param.name))bound.put(param.name,param.fallback);
        return bound;
    }

    private static void checkComposition(Compose compose, Document target) {
        if (target == null) throw compose.loc.fail("Missing STICK template " + compose.id);
        if (target.inputs == null || target.slots.isEmpty())
            throw compose.loc.fail("Composition target " + target.id + " must declare inputs and at least one slot");
        for (Block fill : compose.fills.values())
            if (!target.slots.containsKey(fill.name))
                throw fill.loc.fail("Fragment " + target.id + " has no slot '" + fill.name + "'");
        requireSlotFills(target, compose.fills.keySet(), compose.loc);
    }

    private static void requireSlotFills(Document target, Set<String> supplied, Location call) {
        if (target.requiredSlots.isEmpty()) return;
        for (String required : target.requiredSlots)
            if (!supplied.contains(required))
                throw call.fail("Fragment " + target.id + " requires a fill for slot '" + required + "'");
    }

    private static TemplateException missingInclude(Include include) {
        return include.loc.fail(include.ids.size()==1 ? "Missing STICK template " + include.ids.getFirst()
            : "No available STICK include candidate: " + include.ids);
    }

    public void clearCache() { cache.clear(); }

    public record Diagnostic(String resourceId, int line, int column, String message) {}

    public static final class TemplateException extends IllegalArgumentException {
        private final Diagnostic diagnostic;

        public TemplateException(String message) { this(message, null, null); }
        public TemplateException(String message, Throwable cause) { this(message, cause, null); }

        private TemplateException(String message, Throwable cause, Diagnostic diagnostic) {
            super(message, cause);
            this.diagnostic = diagnostic;
        }

        /** Absent when a failure cannot be attributed to a specific source position. */
        public java.util.Optional<Diagnostic> diagnostic() {
            return java.util.Optional.ofNullable(diagnostic);
        }
    }

    private record Cached(String source, Document document) {}
    private record Document(String id, List<Chunk> body, String parent, Location parentLoc, Map<String, Block> blocks, Inputs inputs, Map<String, Slot> slots, List<String> requiredSlots,
                            Map<String, MacroImport> imports, Map<String, Macro> macros, Map<String,ComponentBinding> components, List<BlockImport> traits) {}
    private record BlockImport(Location loc,String id) {}
    private record ComponentBinding(Location loc, String id) {}
    private record ComponentCall(Location loc, String name, Expression choice, Location selectorLoc, Map<String,Expression> props,
                                 Map<String,Expression> attrs, Map<String,ComponentBinding> bindings) implements Chunk {}
    private record MacroImport(Location loc, String id, String exported) {}
    private record Macro(Inputs inputs, String variadic, List<Chunk> body) {}
    private record MacroSignature(Inputs inputs,String variadic) {}
    private record MacroArgs(List<Expression> positional, Map<String,Expression> named) {}
    private record Input(String name, Object fallback) {}
    private record Inputs(Location loc, List<Input> parameters, Set<String> allowed, boolean requiresMap) {}
    private record Location(String id, int line, int column) {
        TemplateException fail(String reason) {
            return new TemplateException(id + ":" + line + ":" + column + ": " + reason,
                null, new Diagnostic(id, line, column, reason));
        }
    }
    private sealed interface Chunk permits Raw, Value, If, Loop, Include, Block, SetValue, SetMap, ParentContent, WithScope, Compose, Slot, MacroCall, ComponentCall, Capture, Mount, DynamicMacro {
        Location loc();
    }
    private record Raw(Location loc, String value) implements Chunk {}
    private record Value(Location loc, Expression expression) implements Chunk {}
    private record If(Location loc, Expression guard, List<Chunk> yes, List<Chunk> no) implements Chunk {}
    private record Loop(Location loc, String key, String name, Expression items, List<Chunk> body, List<Chunk> empty) implements Chunk {}
    private record Include(Location loc, List<String> ids, Expression with, boolean only, boolean optional) implements Chunk {}
    private record Compose(Location loc, String id, Expression with, Map<String, Block> fills) implements Chunk {}
    private record Slot(Location loc, String name, List<Chunk> body, boolean required) implements Chunk {}
    private record MacroCall(Location loc, String library, String name, MacroArgs args) implements Chunk {}
    private record DynamicMacro(Location loc,String library,Expression selection,Expression args) implements Chunk {}
    private record Capture(Location loc,String name,List<Chunk> body) implements Chunk {}
    private record Mount(Location loc,Expression value) implements Chunk {}
    private record WidgetFragment(List<Node> nodes,int count,int depth,int chars) {}
    private record WithScope(Location loc, Expression values, boolean only, List<Chunk> body) implements Chunk {}
    private record SetValue(Location loc, String name, Expression value) implements Chunk {}
    private record MapBinding(String key, String target) {}
    private record SetMap(Location loc, List<MapBinding> bindings, Expression value) implements Chunk {}
    private record Block(Location loc, String name, List<Chunk> body) implements Chunk {}
    private record ParentContent(Location loc) implements Chunk {}
    private record BlockCursor(List<Block> chain, int index) {}


    private enum Missing { VALUE }

    private static boolean nil(Object value) { return value == null || value == Missing.VALUE; }

    private static Object binding(Map<?, ?> map, Object key) {
        return map.containsKey(key) ? map.get(key) : Missing.VALUE;
    }

    private record Scope(Map<String, Object> bindings, Scope parent, RenderContext context) {
        Object get(String key) {
            for (Scope cursor = this; cursor != null; cursor = cursor.parent) {
                if (cursor.bindings.containsKey(key)) return cursor.bindings.get(key);
            }
            return Missing.VALUE;
        }
    }
    @FunctionalInterface
    private interface Expression { Object evaluate(Scope scope); }
    private record LiteralText(String value) implements Expression {
        @Override public Object evaluate(Scope scope) { return value; }
    }
    private record ChoiceExpression(Expression test,Expression yes,Expression no) implements Expression {
        @Override public Object evaluate(Scope scope) {
            return truth(test.evaluate(scope)) ? yes.evaluate(scope) : no.evaluate(scope);
        }
    }
    private record MapLiteral(SequencedMap<String,Expression> fields, Location loc) implements Expression {
        @Override public Object evaluate(Scope scope) {
            if (fields.isEmpty()) return Map.of();
            scope.context.deriveCollection(fields.size(),loc);
            var out = new LinkedHashMap<String,Object>();
            fields.forEach((name,value) -> {
                Object evaluated=value.evaluate(scope);
                out.put(name,evaluated == Missing.VALUE ? null : evaluated);
            });
            return Collections.unmodifiableSequencedMap(out);
        }
    }

    private static Object copy(Object value, int depth, int[] count) {
        if (depth > MAX_DEPTH || ++count[0] > MAX_DATA)
            throw new TemplateException("Template model exceeds its nesting or value limit");
        if (value == null || value instanceof Boolean) return value;
        if (value instanceof String text) {
            checkText(text);
            if ((count[1] += text.length()) > MAX_OUTPUT) throw new TemplateException("Template model text exceeds its size limit");
            return text;
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long)
            return BigDecimal.valueOf(((Number) value).longValue());
        if (value instanceof Float || value instanceof Double) {
            double n = ((Number) value).doubleValue();
            if (!Double.isFinite(n)) throw new TemplateException("Template numbers must be finite");
            return BigDecimal.valueOf(n);
        }
        if (value.getClass() == BigDecimal.class) {
            BigDecimal n = (BigDecimal) value;
            if (n.precision() > 128 || Math.abs((long) n.scale()) > 128)
                throw new TemplateException("Template decimal exceeds its precision limit");
            return n;
        }
        if (value instanceof Map<?, ?> map) {
            if (map.size() > MAX_DATA) throw new TemplateException("Template map is too large");
            var fields = new LinkedHashMap<String,Object>();
            for (var entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key) || key.length() > 256)
                    throw new TemplateException("Template map keys must be short strings");
                checkText(key);
                if ((count[1] += key.length()) > MAX_OUTPUT) throw new TemplateException("Template model text exceeds its size limit");
                fields.put(key, copy(entry.getValue(), depth + 1, count));
            }
            return Collections.unmodifiableSequencedMap(fields);
        }
        if (value instanceof List<?> list) {
            if (list.size() > MAX_DATA) throw new TemplateException("Template list is too large");
            List<Object> copied = new ArrayList<>();
            for (Object e : list) copied.add(copy(e, depth + 1, count));
            return Collections.unmodifiableList(copied);
        }
        throw new TemplateException("Template model contains a non-data Java value");
    }

    private static void checkText(String text) {
        if (text.length() > MAX_SOURCE) throw new TemplateException("Template text value exceeds its size limit");
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (cp < 32 && cp != 9 && cp != 10 && cp != 13
                || cp >= 0xD800 && cp <= 0xDFFF || cp == 0xFFFE || cp == 0xFFFF)
                throw new TemplateException("Template text contains an invalid XML character");
            i += Character.charCount(cp);
        }
    }

    private static String requireId(String id) {
        if (id == null || id.length() > 256 || !ID.matcher(id).matches())
            throw new TemplateException("Expected a namespaced STICK template resource ID");
        for (String segment : id.substring(id.indexOf(':') + 1).split("/")) {
            if (segment.equals(".") || segment.equals("..")) throw new TemplateException("Template resource path traversal is not allowed");
        }
        return id;
    }

    private static void requireSource(String id,String source) {
        if (source.length() > MAX_SOURCE) throw new TemplateException("STICK template is too large: " + id);
        if (source.indexOf(MARK) >= 0 || source.indexOf(END) >= 0)
            throw new TemplateException("Reserved interpolation marker in STICK template " + id);
    }

    private Document documentOrNull(String id) {
        String source = loader.apply(id);
        if (source == null) return null;
        requireSource(id,source);
        Cached previous = cache.get(id);
        if (previous != null && previous.source.equals(source)) return previous.document;
        Document parsed = new TemplateParser(id, source).parse();
        if (previous != null || cache.size() < MAX_CACHE) cache.put(id, new Cached(source, parsed));
        return parsed;
    }

    private record SourceSpan(int start, Location origin, boolean raw) {}

    private static final class RenderContext {
        private StringBuilder output = new StringBuilder();
        private List<SourceSpan> spans = new ArrayList<>();
        private Map<Node,SourceLocation> nodeSources;
        private Map<Node,SourceLocation> invocationSources;
        private int markupWork;
        final TemplateExtensions extensions;
        int helperCalls;
        int formatCalls;
        final int[] helperOutput = {0, 0};

        RenderContext(TemplateExtensions extensions) { this.extensions = extensions; }

        private final List<String> values = new ArrayList<>();
        private Map<String,Map<String,String>> componentGuards = new HashMap<>();
        private Set<String> macroGuards = new HashSet<>();
        private Map<String,WidgetFragment> mountGuards = new HashMap<>();
        private final ArrayDeque<String> active = new ArrayDeque<>();
        private int steps;
        private int valueChars;
        private int collectionEntries;
        private int derivedChars;
        private int replacementWork;
        private int chunkDepth;

        void step(Location location) {
            if (++steps > MAX_STEPS) throw location.fail("Template render exceeds its evaluation limit");
        }
        void deriveCollection(int size, Location loc) {
            if (size > MAX_DATA - collectionEntries)
                throw loc.fail("Template render exceeds its derived collection limit");
            collectionEntries += size;
        }
        void scanReplacements(int work, Location loc) {
            if (work > 1_048_576 - replacementWork)
                throw loc.fail("Template render exceeds its replacement work limit");
            replacementWork += work;
        }

        void deriveText(int size, Location loc) {
            if (size > MAX_OUTPUT - derivedChars)
                throw loc.fail("Template render exceeds its derived text limit");
            derivedChars += size;
        }
        void append(String text, Location location, boolean raw) {
            if (text.length() > MAX_OUTPUT - markupWork) throw location.fail("Rendered template exceeds its size limit");
            markupWork += text.length();
            if (text.isEmpty()) return;
            spans.add(new SourceSpan(output.length(), location, raw));
            output.append(text);
        }
        Location sourceAt(int line, int column) {
            if (spans.isEmpty() || line < 1 || column < 1) return null;
            int offset = 0;
            for (int l = 1; l < line && offset < output.length();) {
                char c = output.charAt(offset++);
                if (c == '\n' || c == '\r') {
                    if (c == '\r' && offset < output.length() && output.charAt(offset) == '\n') offset++;
                    l++;
                }
            }
            offset = Math.min(output.length() - 1, offset + column - 1);
            return sourceAtOffset(offset,null);
        }
        Location sourceAtOffset(int offset,int[] starts) {
            int lo = 0, hi = spans.size();
            while (lo + 1 < hi) {
                int mid = (lo + hi) / 2;
                if (spans.get(mid).start <= offset) lo = mid; else hi = mid;
            }
            SourceSpan span = spans.get(lo);
            if (!span.raw) return span.origin;
            int originLine = span.origin.line, originColumn = span.origin.column;
            if(starts!=null) {
                int first=lineAt(starts,span.start), last=lineAt(starts,offset);
                return new Location(span.origin.id,originLine+last-first,
                    first==last?originColumn+offset-span.start:1+offset-starts[last]);
            }
            for (int j = span.start; j < offset; j++) {
                char c = output.charAt(j);
                if (c == '\r' || c == '\n') {
                    if (c == '\r' && j + 1 < offset && output.charAt(j + 1) == '\n') j++;
                    originLine++;
                    originColumn = 1;
                } else originColumn++;
            }
            return new Location(span.origin.id, originLine, originColumn);
        }
        void interpolate(String text, Location location) {
            if ((valueChars += text.length()) > MAX_OUTPUT) throw location.fail("Rendered interpolation values exceed their size limit");
            append(String.valueOf(MARK) + values.size() + END, location, false);
            values.add(text);
        }
        void mount(WidgetFragment fragment,Location loc) {
            String guard=String.valueOf(MARK)+values.size()+END;
            values.add("");
            mountGuards.put(guard,fragment);
            append("<"+MOUNT_WRAPPER+" guard=\""+guard+"\"/>",loc,false);
        }

        void openComponent(Location loc, Map<String,String> attrs) {
            String guard=String.valueOf(MARK)+values.size()+END;
            values.add("");
            componentGuards.put(guard,attrs);
            append("<"+COMPONENT_WRAPPER+" guard=\""+guard+"\">",loc,false);
        }

        void openMacro(Location loc) {
            String guard=String.valueOf(MARK)+values.size()+END;
            values.add("");
            macroGuards.add(guard);
            append("<"+MACRO_WRAPPER+" guard=\""+guard+"\">",loc,false);
        }

        void enter(String id) { enter(id,null); }

        void enter(String id, Location edge) {
            String reason=null;
            if (active.contains(id)) reason="Circular STICK template chain: " + active + " -> " + id;
            else if (active.size() >= MAX_CHAIN) reason="STICK template chain is too deep: " + id;
            if (reason!=null) throw edge==null ? new TemplateException(reason) : edge.fail(reason);
            active.addLast(id);
        }
    }

    private void renderDocument(String id, Document known, Scope scope, RenderContext ctx) {
        renderDocument(id, known, scope, ctx, new HashMap<>());
    }

    private void renderDocument(String id, Document known, Scope scope, RenderContext ctx,
                                Map<String, List<Block>> overrides) {
        renderDocument(id,known,scope,ctx,overrides,null);
    }

    private void renderDocument(String id, Document known, Scope scope, RenderContext ctx,
                                Map<String,List<Block>> overrides,String selectedBlock) {
        int originalDepth = ctx.active.size();
        try {
            Location edge=null;
            for (String current = id; ; ) {
                ctx.enter(current,edge);
                Document doc = known == null ? documentOrNull(current) : known;
                known = null;
                if (edge!=null) checkLayoutParent(current,doc,edge);
                else {
                    if (doc==null) throw new TemplateException("Missing STICK template " + current);
                    if (!doc.macros.isEmpty()) throw new Location(current,1,1).fail("Macro libraries must be imported, not rendered");
                }
                var shared=sharedBlocks(doc);
                if (doc.parent!=null || selectedBlock!=null)
                    doc.blocks.forEach((name,block)->{
                        if (!shared.containsKey(name) || !TemplateParser.onlyWhitespace(block.body))
                            overrides.computeIfAbsent(name,ignored->new ArrayList<>()).add(block);
                    });
                shared.forEach((name,block)->{
                    if (doc.parent!=null || selectedBlock!=null || !doc.blocks.containsKey(name)
                            || TemplateParser.onlyWhitespace(doc.blocks.get(name).body))
                        overrides.computeIfAbsent(name,ignored->new ArrayList<>()).add(block);
                });
                if (doc.parent == null) {
                    if (selectedBlock==null) renderChunks(doc.body,scope,ctx,overrides,null);
                    else {
                        var chain=overrides.get(selectedBlock);
                        if (chain==null) throw new Location(id,1,1).fail("Unknown fragment block '"+selectedBlock+"'");
                        renderChunks(chain.getFirst().body,scope,ctx,overrides,new BlockCursor(chain,0));
                    }
                    return;
                }
                edge = doc.parentLoc;
                current = doc.parent;
            }
        } finally {
            while (ctx.active.size() > originalDepth) ctx.active.removeLast();
        }
    }

    /** Marker for engine-created iteration metadata; a model map cannot impersonate it. */
    private static final class IterationInfo extends java.util.AbstractMap<String,Object> {
        private final Map<String,Object> fields;
        private IterationInfo(Map<String,Object> fields) { this.fields=fields; }
        @Override public Object get(Object key) { return fields.get(key); }
        @Override public boolean containsKey(Object key) { return fields.containsKey(key); }
        @Override public int size() { return fields.size(); }
        @Override public Set<Entry<String,Object>> entrySet() { return fields.entrySet(); }
    }

    private void renderIteration(Loop loop, Object key, Object value, int i, int length, Scope scope,
                                 RenderContext ctx, Map<String, List<Block>> overrides, BlockCursor cursor) {
        ctx.step(loop.loc);
        Map<String, Object> bindings = new HashMap<>(4);
        if (loop.key != null) bindings.put(loop.key, key);
        bindings.put(loop.name, value);
        Map<String,Object> metadata = Map.of(
            "index", BigDecimal.valueOf(i + 1),
            "index0", BigDecimal.valueOf(i),
            "revindex", BigDecimal.valueOf(length - i),
            "revindex0", BigDecimal.valueOf(length - i - 1),
            "length", BigDecimal.valueOf(length),
            "first", i == 0,
            "last", i + 1 == length
        );
        // Expose only loop metadata, not arbitrary surrounding variables.
        Object outer = scope.get("loop");
        if (outer instanceof IterationInfo parent) {
            var nested = new LinkedHashMap<>(metadata);
            nested.put("parent",Map.of("loop",parent));
            metadata = Collections.unmodifiableMap(nested);
        }
        bindings.put("loop", new IterationInfo(metadata));
        renderChunks(loop.body, new Scope(bindings, scope, ctx), ctx, overrides, cursor);
    }

    private static Scope scoped(Scope caller, Expression values, boolean only, Location loc, String operation) {
        if (values == null) return only ? new Scope(Map.of(), null, caller.context) : caller;
        Object data = values.evaluate(caller);
        if (!(data instanceof Map<?, ?>)) throw loc.fail(operation + " expects a map");
        @SuppressWarnings("unchecked")
        Map<String, Object> bindings = (Map<String, Object>) data;
        return new Scope(bindings, only ? null : caller, caller.context);
    }

    private static void checkInputKeys(Document fragment, Set<?> keys, Location call) {
        for (Input parameter : fragment.inputs.parameters)
            if (parameter.fallback == Missing.VALUE && !keys.contains(parameter.name))
                throw call.fail("Fragment " + fragment.id + " is missing input '" + parameter.name + "'");
        // No more than 16 declared keys can be visited before finding a mismatch.
        for (Object key : keys)
            if (!fragment.inputs.allowed.contains(key))
                throw call.fail("Fragment " + fragment.id + " has undeclared input '" + key + "'");
    }

    private static Scope inputScope(Document fragment, Object data, RenderContext ctx, Location call) {
        if (!(data instanceof Map<?, ?> map))
            throw call.fail("Input-bound fragment " + fragment.id + " expects an explicit 'with' map");
        checkInputKeys(fragment,map.keySet(),call);
        @SuppressWarnings("unchecked")
        Map<String,Object> bindings = (Map<String,Object>) map;
        if (map.size() == fragment.inputs.parameters.size()) return new Scope(bindings,null,ctx);
        var withDefaults = new LinkedHashMap<String,Object>(bindings);
        for (Input parameter : fragment.inputs.parameters)
            if (!map.containsKey(parameter.name)) withDefaults.put(parameter.name,parameter.fallback);
        return new Scope(withDefaults,null,ctx);
    }

    private void renderChunks(List<Chunk> chunks, Scope inherited, RenderContext ctx, Map<String, List<Block>> overrides, BlockCursor cursor) {
        // Most fragments have no assignments. Create a lexical frame only on the first write.
        Map<String,Object> locals = null;
        Scope scope = inherited;
        if (ctx.chunkDepth >= MAX_DEPTH * 2) throw new TemplateException("Template rendering exceeds its nesting limit");
        ctx.chunkDepth++;
        try {
            for (Chunk chunk : chunks) {
                Location loc = chunk.loc();
                ctx.step(loc);
                switch (chunk) {
                    case Raw raw -> ctx.append(raw.value, loc, true);
                    case SetValue assignment -> {
                        if (locals == null) {
                            locals = new LinkedHashMap<>();
                            scope = new Scope(locals, inherited, ctx);
                        }
                        Object assigned=assignment.value.evaluate(scope);
                        locals.put(assignment.name, assigned == Missing.VALUE ? null : assigned);
                    }
                    case SetMap assignment -> {
                        if (!(assignment.value.evaluate(scope) instanceof Map<?, ?> map))
                            throw loc.fail("Map assignment expects a map");
                        if (locals == null) {
                            locals = new LinkedHashMap<>();
                            scope = new Scope(locals, inherited, ctx);
                        }
                        for (var field : assignment.bindings) {
                            ctx.step(loc);
                            // An absent key becomes a defined null, like a simple set from a missing value.
                            locals.put(field.target, map.get(field.key));
                        }
                    }
                    case Capture capture -> {
                        if (locals==null) { locals=new LinkedHashMap<>(); scope=new Scope(locals,inherited,ctx); }
                        Scope capturedScope=scope;
                        var fragment=readWidgets(ctx,loc,() -> renderChunks(capture.body,capturedScope,ctx,overrides,cursor));
                        locals.put(capture.name,fragment);
                    }
                    case Mount mount -> {
                        if (!(mount.value.evaluate(scope) instanceof WidgetFragment fragment))
                            throw loc.fail("mount expects a captured widget fragment");
                        ctx.mount(fragment,loc);
                    }
                    case Value value -> ctx.interpolate(string(value.expression.evaluate(scope), loc), loc);
                    case If branch -> renderChunks(truth(branch.guard.evaluate(scope)) ? branch.yes : branch.no, scope, ctx, overrides, cursor);
                    case Loop loop -> {
                        Object items = loop.items.evaluate(scope);
                        switch (items) {
                            case List<?> list -> {
                                if (list.isEmpty()) renderChunks(loop.empty, scope, ctx, overrides, cursor);
                                for (int i = 0; i < list.size(); i++) {
                                    Object key = loop.key == null ? null : BigDecimal.valueOf(i);
                                    renderIteration(loop, key, list.get(i), i, list.size(), scope, ctx, overrides, cursor);
                                }
                            }
                            case Map<?, ?> map -> {
                                if (map.isEmpty()) renderChunks(loop.empty, scope, ctx, overrides, cursor);
                                int i = 0;
                                for (var entry : map.entrySet()) {
                                    renderIteration(loop, entry.getKey(), entry.getValue(), i++, map.size(), scope, ctx, overrides, cursor);
                                }
                            }
                            case String text -> {
                                ctx.deriveText(text.length(),loc);
                                int count=text.codePointCount(0,text.length());
                                ctx.deriveCollection(count,loc);
                                if (count==0) renderChunks(loop.empty,scope,ctx,overrides,cursor);
                                for (int i=0, start=0; i<count; i++) {
                                    int end=start+Character.charCount(text.codePointAt(start));
                                    Object key=loop.key==null ? null : BigDecimal.valueOf(i);
                                    renderIteration(loop,key,text.substring(start,end),i,count,scope,ctx,overrides,cursor);
                                    start=end;
                                }
                            }
                            case null -> renderChunks(loop.empty, scope, ctx, overrides, cursor);
                            default -> {
                                if (!nil(items)) throw loc.fail("'for' expects text, a list, or a map");
                                renderChunks(loop.empty, scope, ctx, overrides, cursor);
                            }
                        }
                    }
                    case Include include -> {
                        Document target=null;
                        for(String id:include.ids) {
                            ctx.step(loc);
                            target=documentOrNull(id);
                            if(target!=null)break;
                        }
                        if(target!=null) {
                            requireSlotFills(target, Set.of(), loc);
                            Scope bindings = target.inputs == null
                                    ? scoped(scope, include.with, include.only, loc, "Include 'with'")
                                    : inputScope(target, include.with != null ? include.with.evaluate(scope)
                                            : target.inputs.requiresMap ? null : Map.of(), ctx, loc);
                            renderDocument(target.id, target, bindings, ctx);
                        } else if(!include.optional) throw missingInclude(include);
                    }
                    case ComponentCall call -> {
                        var selected = call.name != null ? call.name : call.choice.evaluate(scope);
                        if (!(selected instanceof String name))
                            throw loc.fail("Dynamic component selection must yield a registered name");
                        var target = componentTarget(call.bindings.get(name),loc);
                        checkInputKeys(target,call.props.keySet(),loc);
                        var inputs = new LinkedHashMap<String,Object>();
                        for (var prop : call.props.entrySet()) {
                            var value=prop.getValue().evaluate(scope);
                            if (value!=Missing.VALUE) inputs.put(prop.getKey(),value);
                        }
                        var attrs = new LinkedHashMap<String,String>();
                        for (var attr : call.attrs.entrySet()) {
                            var value = attr.getValue().evaluate(scope);
                            if (!nil(value)) {
                                var text = string(value,loc);
                                if (text.length() > 1024) throw loc.fail("Component forwarded attribute is too long");
                                ctx.deriveText(text.length(),loc);
                                attrs.put(attr.getKey(),text);
                            }
                        }
                        ctx.openComponent(loc,attrs);
                        renderDocument(target.id,target,inputScope(target,inputs,ctx,loc),ctx);
                        ctx.append("</"+COMPONENT_WRAPPER+">",loc,false);
                    }
                    case Compose compose -> {
                        Document target = documentOrNull(compose.id);
                        checkComposition(compose, target);
                        Scope bindings = inputScope(target, compose.with == null ? Map.of() : compose.with.evaluate(scope), ctx, loc);
                        Map<String,List<Block>> fills = new HashMap<>();
                        compose.fills.forEach((name, fill) -> fills.put("slot:" + name, List.of(fill)));
                        renderDocument(target.id, target, bindings, ctx, fills);
                    }
                    case Slot slot -> {
                        List<Block> fill = overrides.get("slot:" + slot.name);
                        // Slot contents execute in the fragment's lexical scope, not the caller's model.
                        renderChunks(fill == null ? slot.body : fill.getFirst().body, scope, ctx, overrides, null);
                    }
                    case MacroCall call -> renderMacro(call,scope,ctx);
                    case DynamicMacro call -> {
                        if (!(call.selection.evaluate(scope) instanceof String name) || !NAME.matcher(name).matches())
                            throw loc.fail("A macro selector must yield an exported identifier");
                        Object supplied=call.args.evaluate(scope);
                        if (!(supplied instanceof List<?> list) || list.size()>16)
                            throw loc.fail("Dynamic macro arguments must be a list of at most 16 values");
                        var args=new ArrayList<Expression>();
                        for (var value:list) args.add(ignored -> value);
                        renderMacro(new MacroCall(loc,call.library,name,new MacroArgs(args,Map.of())),scope,ctx);
                    }
                    case WithScope with -> renderChunks(with.body,
                        scoped(scope, with.values, with.only, loc, "'with'"), ctx, overrides, cursor);
                    case Block block -> {
                        List<Block> inheritedBlocks=overrides.get(block.name);
                        List<Block> chain;
                        if(inheritedBlocks==null) chain=List.of(block);
                        else if(inheritedBlocks.stream().anyMatch(known->known==block)) chain=inheritedBlocks;
                        else {
                            chain=new ArrayList<>(inheritedBlocks);
                            chain.add(block);
                        }
                        renderChunks(chain.getFirst().body,scope,ctx,overrides,new BlockCursor(chain,0));
                    }
                    case ParentContent inheritedBlock -> {
                        if(cursor==null||cursor.index+1>=cursor.chain.size())
                            throw loc.fail("No parent block exists for parent()");
                        int next=cursor.index+1;
                        renderChunks(cursor.chain.get(next).body,scope,ctx,overrides,new BlockCursor(cursor.chain,next));
                    }
                }
            }
        } finally {
            ctx.chunkDepth--;
        }
    }

    private void renderMacro(MacroCall call,Scope scope,RenderContext ctx) {
        var macro=findMacro(call);
        var bindings=bindMacro(call,macro,scope);
        ctx.enter(call.library);
        try {
            ctx.openMacro(call.loc);
            renderChunks(macro.body,new Scope(bindings,null,ctx),ctx,Map.of(),null);
            ctx.append("</"+MACRO_WRAPPER+">",call.loc,false);
        } finally {ctx.active.removeLast();}
    }

    private static boolean isEmpty(Object value) {
        return switch (value) {
            case null -> true;
            case Missing ignored -> true;
            case Boolean b -> !b;
            case String text -> text.isEmpty();
            case Map<?, ?> map -> map.isEmpty();
            case List<?> list -> list.isEmpty();
            default -> false;
        };
    }

    private static boolean truth(Object value) {
        return switch (value) {
            case null -> false;
            case Boolean b -> b;
            case String s -> !s.isEmpty();
            case BigDecimal n -> n.signum() != 0;
            case Map<?, ?> m -> !m.isEmpty();
            case List<?> l -> !l.isEmpty();
            default -> false;
        };
    }

    private static String string(Object value, Location loc) {
        if (value == Missing.VALUE) return "";
        return switch (value) {
            case null -> "";
            case String s -> s;
            case Boolean b -> b.toString();
            case BigDecimal n -> n.stripTrailingZeros().toPlainString();
            default -> throw loc.fail("Interpolation expects a string, number or boolean; select a field from the collection");
        };
    }

    private static WidgetFragment readWidgets(RenderContext ctx,Location loc,Runnable render) {
        var original=ctx.output;
        var spans=ctx.spans;
        var macros=ctx.macroGuards;
        var components=ctx.componentGuards;
        var mounts=ctx.mountGuards;
        ctx.output=new StringBuilder(); ctx.spans=new ArrayList<>();
        ctx.macroGuards=new HashSet<>(); ctx.componentGuards=new HashMap<>(); ctx.mountGuards=new HashMap<>();
        try {
            ctx.append("<panel>",loc,false);
            render.run();
            ctx.append("</panel>",loc,false);
            var wrapper=readXml(loc.id,ctx);
            if (!wrapper.text.isBlank()) throw loc.fail("A widget fragment cannot emit loose text");
            int[] totals={0,0,0};
            for (var node : wrapper.children) measureFragment(node,1,totals);
            return new WidgetFragment(wrapper.children,totals[0],totals[1],totals[2]);
        } finally {
            ctx.output=original; ctx.spans=spans;
            ctx.macroGuards=macros; ctx.componentGuards=components; ctx.mountGuards=mounts;
        }
    }

    private static void measureFragment(Node node,int depth,int[] totals) {
        totals[0]++;
        totals[1]=Math.max(totals[1],depth);
        totals[2]+=node.text.length();
        for (var attr : node.attrs.values()) totals[2]+=attr.length();
        for (var child : node.children) measureFragment(child,depth+1,totals);
    }

    private static Node readXml(String id, RenderContext ctx) {
        var handler = new TreeHandler(ctx);
        try {
            var factory = SAXParserFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setXIncludeAware(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            var parser = factory.newSAXParser();
            parser.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            parser.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            parser.parse(new InputSource(new StringReader(ctx.output.toString())), handler);
            if (!handler.macroGuards.isEmpty()) throw new TemplateException("A macro call must occur inside a widget's child content");
            if (!handler.componentGuards.isEmpty() || !handler.mountGuards.isEmpty())
                throw new TemplateException("Components and mounts must occur in widget content");
            if (handler.root == null) throw new TemplateException("Template " + id + " must produce one root widget");
            return handler.root;
        } catch (SAXParseException e) {
            throw markupException(id, ctx, e.getLineNumber(), e.getColumnNumber(), e);
        } catch (SAXException e) {
            int line = handler.locator == null ? -1 : handler.locator.getLineNumber();
            int col = handler.locator == null ? -1 : handler.locator.getColumnNumber();
            throw markupException(id, ctx, line, col, e);
        } catch (TemplateException e) {
            throw e;
        } catch (Exception e) {
            throw new TemplateException(id + ": cannot read the rendered widget markup: " + e.getMessage(), e);
        }
    }

    private static TemplateException markupException(String entry, RenderContext ctx, int line, int col, SAXException e) {
        Location source = ctx.sourceAt(line, col);
        String where = source == null ? entry : source.id + ":" + source.line + ":" + source.column;
        String rendered = line < 1 ? "rendered markup" : "rendered markup " + line + ":" + col;
        return new TemplateException(where + " (" + rendered + "): " + e.getMessage(), e,
            source == null ? null : new Diagnostic(source.id, source.line, source.column, e.getMessage()));
    }

    private static final class TreeHandler extends DefaultHandler {
        private final List<String> values;
        private final Set<String> macroGuards;
        private final Map<String,Map<String,String>> componentGuards;
        private final Map<String,WidgetFragment> mountGuards;
        private final ArrayDeque<TreeFrame> stack = new ArrayDeque<>();
        private Node root;
        private int nodes;
        private int decodedChars;
        private Locator locator;
        private final RenderContext context;
        private final int[] starts;
        TreeHandler(RenderContext ctx) {
            this.context=ctx;
            this.starts=ctx.nodeSources==null?null:lineStarts(ctx.output);
            this.values = ctx.values;
            this.componentGuards = new HashMap<>(ctx.componentGuards);
            this.mountGuards = new HashMap<>(ctx.mountGuards);
            this.macroGuards = ctx.macroGuards.isEmpty() ? Collections.emptySet() : new HashSet<>(ctx.macroGuards);
        }

        private SourceLocation openingSource() {
            if(starts==null || locator==null) return null;
            int line=locator.getLineNumber(), column=locator.getColumnNumber();
            if(line<1 || line>starts.length || column<1) return null;
            // SAX reports the position just after the opening tag. Literal '<' cannot occur in
            // any well-formed attribute, and interpolations are still opaque markers here.
            var output=context.output;
            int after=starts[line-1]+column-1;
            int open=output.lastIndexOf("<",Math.min(output.length()-1,after-1));
            if(open<0) return null;
            var loc=context.sourceAtOffset(open,starts);
            return new SourceLocation(loc.id,loc.line,loc.column);
        }

        @Override public void setDocumentLocator(Locator locator) { this.locator = locator; }
        @Override public InputSource resolveEntity(String publicId, String systemId) throws SAXException { throw new SAXException("External entities are forbidden"); }
        @Override public void error(SAXParseException e) throws SAXException { throw e; }
        @Override public void fatalError(SAXParseException e) throws SAXException { throw e; }
        @Override public void processingInstruction(String target, String data) throws SAXException { throw new SAXException("Processing instructions are forbidden"); }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes attributes) throws SAXException {
            if (stack.size() >= MAX_DEPTH || ++nodes > MAX_XML_NODES) throw new SAXException("Widget tree exceeds its depth or node limit");
            if (qName.equals(MOUNT_WRAPPER)) {
                var fragment=attributes.getLength()==1?mountGuards.remove(attributes.getValue("guard")):null;
                if (fragment==null || stack.isEmpty() || stack.peekLast().tag.equals(MOUNT_WRAPPER))
                    throw new SAXException("A mount must occur in a widget's child content");
                if ((nodes+=fragment.count)>MAX_XML_NODES || stack.size()+fragment.depth>MAX_DEPTH
                    || (decodedChars+=fragment.chars)>MAX_OUTPUT)
                    throw new SAXException("Mounted widgets exceed the tree limit");
                stack.addLast(new TreeFrame(qName,Map.of(),new ArrayList<>(fragment.nodes),new StringBuilder(),null));
                return;
            }
            if (!stack.isEmpty() && stack.peekLast().tag.equals(MOUNT_WRAPPER))
                throw new SAXException("Invalid mount content");
            if (qName.equals(COMPONENT_WRAPPER)) {
                Map<String,String> attrs = attributes.getLength() == 1 ? componentGuards.remove(attributes.getValue("guard")) : null;
                if (attrs == null) throw new SAXException("Invalid component expansion");
                stack.addLast(new TreeFrame(qName,attrs,new ArrayList<>(),new StringBuilder(),openingSource()));
                return;
            }
            if (qName.equals(MACRO_WRAPPER)) {
                if(stack.isEmpty() || attributes.getLength()!=1 || !macroGuards.remove(attributes.getValue("guard")))
                    throw new SAXException("A macro call must occur inside a widget's child content");
                stack.addLast(new TreeFrame(qName,Map.of(),new ArrayList<>(),new StringBuilder(),null));
                return;
            }
            if (!XML_NAME.matcher(qName).matches()) throw new SAXException("Invalid widget tag name");
            if (attributes.getLength() > 64) throw new SAXException("Widget has too many attributes");
            Map<String, String> attrs = new LinkedHashMap<>();
            for (int i = 0; i < attributes.getLength(); i++) {
                String name = attributes.getQName(i);
                if (!XML_NAME.matcher(name).matches()) throw new SAXException("Invalid widget attribute name");
                attrs.put(name, decode(attributes.getValue(i)));
            }
            stack.addLast(new TreeFrame(qName, attrs, new ArrayList<>(), new StringBuilder(), openingSource()));
        }

        @Override public void characters(char[] ch, int start, int length) {
            if (!stack.isEmpty()) stack.peekLast().text.append(ch, start, length);
        }

        @Override
        public void endElement(String uri, String localName, String qName) throws SAXException {
            TreeFrame frame = stack.removeLast();
            if (frame.tag.equals(MOUNT_WRAPPER)) {
                if (!frame.text.isEmpty()) throw new SAXException("Invalid mount content");
                stack.peekLast().children.addAll(frame.children);
                return;
            }
            if(frame.tag.equals(MACRO_WRAPPER)) {
                if(!decode(frame.text.toString()).isBlank())
                    throw new SAXException("A macro must emit widgets, not loose text");
                stack.peekLast().children.addAll(frame.children);
                return;
            }
            Node node;
            if (frame.tag.equals(COMPONENT_WRAPPER)) {
                if (frame.children.size()!=1 || !decode(frame.text.toString()).isBlank())
                    throw new SAXException("A component must emit exactly one root widget and no loose text");
                var original = frame.children.getFirst();
                var attrs = new LinkedHashMap<>(original.attrs);
                frame.attrs.forEach((key,value) -> {
                    if (key.equals("class")) {
                        var tokens = new java.util.LinkedHashSet<String>();
                        for (String token : (attrs.getOrDefault("class","")+" "+value).split("\\s+"))
                            if (!token.isEmpty()) tokens.add(token);
                        attrs.put("class",String.join(" ",tokens));
                    } else {
                        // Translatable and literal forms are mutually exclusive.
                        attrs.remove(key.endsWith("-key") ? key.substring(0,key.length()-4) : key+"-key");
                        attrs.put(key,value);
                    }
                });
                if (attrs.size()>64) throw new SAXException("Component widget has too many attributes");
                node = new Node(original.tag,attrs,original.children,original.text);
                if(starts!=null) {
                    var origin=context.nodeSources.get(original);
                    if(origin!=null) context.nodeSources.put(node,origin);
                    if(frame.source!=null) context.invocationSources.put(node,frame.source);
                }
            } else {
                node = new Node(frame.tag, frame.attrs, frame.children, decode(frame.text.toString().strip()));
                if(frame.source!=null) context.nodeSources.put(node,frame.source);
                if(starts!=null) {
                    var parents=stack.descendingIterator();
                    while(parents.hasNext()) {
                        var ancestor=parents.next();
                        if(ancestor.tag.equals(COMPONENT_WRAPPER) && ancestor.source!=null) {
                            context.invocationSources.put(node,ancestor.source);
                            break;
                        }
                    }
                }
            }
            if (stack.isEmpty()) root = node;
            else stack.peekLast().children.add(node);
        }

        private String decode(String text) throws SAXException {
            // Interpolations are substituted *after* parsing, so even quotes and tag-looking strings are only data.
            StringBuilder result = new StringBuilder(text.length());
            for (int offset = 0; offset < text.length(); ) {
                int begin = text.indexOf(MARK, offset);
                if (begin < 0) { result.append(text, offset, text.length()); break; }
                int end = text.indexOf(END, begin + 1);
                if (end < 0 || end - begin > 8) throw new SAXException("Malformed interpolation marker");
                result.append(text, offset, begin);
                int number;
                try { number = Integer.parseInt(text.substring(begin + 1, end)); }
                catch (NumberFormatException e) { throw new SAXException("Malformed interpolation marker", e); }
                if (number < 0 || number >= values.size()) throw new SAXException("Malformed interpolation marker");
                result.append(values.get(number));
                if (result.length() > MAX_OUTPUT) throw new SAXException("Decoded interpolation exceeds its size limit");
                offset = end + 1;
            }
            if ((decodedChars += result.length()) > MAX_OUTPUT) throw new SAXException("Decoded widget tree exceeds its text limit");
            return result.toString();
        }
    }
    private record TreeFrame(String tag, Map<String, String> attrs, List<Node> children, StringBuilder text,
                             SourceLocation source) {}

    private static int[] lineStarts(CharSequence markup) {
        var lines=new ArrayList<Integer>();
        lines.add(0);
        for(int i=0;i<markup.length();i++) {
            char c=markup.charAt(i);
            if(c=='\r' && i+1<markup.length() && markup.charAt(i+1)=='\n')i++;
            if(c=='\r' || c=='\n')lines.add(i+1);
        }
        return lines.stream().mapToInt(Integer::intValue).toArray();
    }

    private static int lineAt(int[] starts,int offset) {
        int i=java.util.Arrays.binarySearch(starts,offset);
        return i>=0?i:-i-2;
    }

    private enum TokenType { RAW, VALUE, TAG, COMPONENT }
    private record Token(TokenType type, Location loc, String value, Location valueLoc) {
        Token(TokenType type, Location loc, String value) { this(type, loc, value, loc); }
        String command() {
            int i = 0;
            while (i < value.length() && !Character.isWhitespace(value.charAt(i))) i++;
            return value.substring(0, i);
        }
        private int argumentStart() {
            int offset = command().length();
            while (offset < value.length() && Character.isWhitespace(value.charAt(offset))) offset++;
            return offset;
        }
        String arguments() { return value.substring(argumentStart()); }
        Location argumentLoc(int offset) { return advanceSource(valueLoc, value, 0, argumentStart() + offset); }
    }

    private static final class TemplateParser {
        private final String id;
        private final List<Token> tokens;
        private final Map<String, Block> blocks = new LinkedHashMap<>();
        private int index;
        private int blockLevel;
        private int slotOrFillLevel;
        private final Map<String,Slot> slots = new LinkedHashMap<>();
        private final Map<String,MacroImport> imports = new LinkedHashMap<>();
        private final Map<String,Macro> macros = new LinkedHashMap<>();
        private final Map<String,ComponentBinding> components = new LinkedHashMap<>();
        private final List<BlockImport> traits = new ArrayList<>();
        private boolean insideMacro;
        private String parent;
        private Location parentLoc;
        private Inputs inputs;

        TemplateParser(String id, String source) {
            this.id = id;
            this.tokens = scan(id, source);
        }

        Document parse() {
            List<Chunk> body = sequence(0);
            if (index < tokens.size()) {
                Token t = tokens.get(index);
                throw t.loc.fail("Unexpected template tag '" + t.command() + "'");
            }
            if (parent != null) {
                for (Chunk c : body) {
                    if (!(c instanceof Block) && !(c instanceof Raw r && r.value.isBlank()))
                        throw c.loc().fail("A child template may only declare blocks outside its parent layout");
                }
            }
            if(!macros.isEmpty() && (parent!=null || inputs!=null || !onlyWhitespace(body)))
                throw new Location(id,1,1).fail("A macro library may contain only imports and macro declarations");
            return new Document(id, List.copyOf(body), parent, parentLoc, Map.copyOf(blocks), inputs, Collections.unmodifiableMap(new LinkedHashMap<>(slots)),
                slots.values().stream().filter(Slot::required).map(Slot::name).toList(),
                Collections.unmodifiableMap(new LinkedHashMap<>(imports)), Collections.unmodifiableMap(new LinkedHashMap<>(macros)), Map.copyOf(components), List.copyOf(traits));
        }

        private List<Chunk> sequence(int depth) {
            if (depth > MAX_DEPTH) throw token().loc.fail("Template tags are nested too deeply");
            List<Chunk> body = new ArrayList<>();
            while (index < tokens.size()) {
                Token t = tokens.get(index++);
                switch (t.type) {
                    case RAW -> body.add(new Raw(t.loc, t.value));
                    case COMPONENT -> body.add(componentCall(t));
                    case VALUE -> {
                        if(PARENT_CALL.matcher(t.value).matches()) {
                            if(parent==null || blockLevel==0 || slotOrFillLevel!=0)
                                throw t.loc.fail("parent() is allowed only inside an overriding block");
                            body.add(new ParentContent(t.loc));
                        } else {
                            var match=MACRO_CALL.matcher(t.value);
                            if(match.matches()) {
                                var imported=imports.get(match.group(1));
                                if(imported==null || imported.exported!=null) throw t.loc.fail("Unknown macro import '" + match.group(1) + "'");
                                var loc=advanceSource(t.valueLoc,t.value,0,match.start(3));
                                body.add(new MacroCall(t.loc,imported.id,match.group(2),new ExpressionParser(match.group(3),loc).macroArgs()));
                            } else {
                                var direct=DIRECT_MACRO_CALL.matcher(t.value);
                                var imported=direct.matches()?imports.get(direct.group(1)):null;
                                if(imported!=null && imported.exported!=null) {
                                    var loc=advanceSource(t.valueLoc,t.value,0,direct.start(2));
                                    body.add(new MacroCall(t.loc,imported.id,imported.exported,new ExpressionParser(direct.group(2),loc).macroArgs()));
                                } else body.add(new Value(t.loc, expression(t.value, t.valueLoc)));
                            }
                        }
                    }
                    case TAG -> {
                        String args = t.arguments();
                        switch (t.command()) {
                            case "inputs" -> {
                                if (depth != 0 || inputs != null || parent != null
                                        || body.stream().anyMatch(c -> !(c instanceof Raw r && r.value.isBlank())))
                                    throw t.loc.fail("'inputs' is allowed once at the start of a standalone fragment");
                                inputs = new ExpressionParser(args,t.argumentLoc(0)).inputContract(t.loc);
                            }
                            case "import" -> {
                                Matcher m=MACRO_IMPORT.matcher(args);
                                if(depth!=0 || !onlyWhitespace(body) || !m.matches())
                                    throw t.loc.fail("Expected: top-level import 'namespace:path' as alias before markup");
                                addMacroImport(m.group(3),new MacroImport(t.loc,resource(m.group(2),t.loc),null));
                            }
                            case "from" -> {
                                var m=MACRO_FROM.matcher(args);
                                if(depth!=0 || !onlyWhitespace(body) || !m.matches())
                                    throw t.loc.fail("Expected: top-level from 'namespace:path' import name [as alias], ... before markup");
                                var target=resource(m.group(2),t.loc);
                                for(var item:m.group(3).split(",",17)) {
                                    var selection=MACRO_SELECTION.matcher(item.strip());
                                    if(!selection.matches()) throw t.loc.fail("Expected a macro name [as alias] in selective import");
                                    String exported=selection.group(1);
                                    String alias=selection.group(2)==null?exported:selection.group(2);
                                    if(RESERVED_BINDINGS.contains(alias) || alias.equals("parent"))
                                        throw t.loc.fail("Reserved direct macro alias '" + alias + "'");
                                    addMacroImport(alias,new MacroImport(t.loc,target,exported));
                                }
                            }
                            case "use" -> {
                                var match=RESOURCE_ARG.matcher(args);
                                if (depth!=0 || !onlyWhitespace(body) || !match.matches() || match.group(3)!=null)
                                    throw t.loc.fail("Expected: top-level use 'namespace:block-library' before markup");
                                if (traits.size()>=8) throw t.loc.fail("A template supports at most eight shared block resources");
                                traits.add(new BlockImport(t.loc,resource(match.group(2),t.loc)));
                            }
                            case "invoke" -> {
                                var match=INVOKE_MACRO.matcher(args);
                                if (!match.matches()) throw t.loc.fail("Expected: invoke libraryAlias using selector with argumentList");
                                var book=imports.get(match.group(1));
                                if (book==null || book.exported!=null) throw t.loc.fail("Dynamic invocation requires an imported library alias");
                                body.add(new DynamicMacro(t.loc,book.id,
                                    expression(match.group(2),t.argumentLoc(match.start(2))),
                                    expression(match.group(3),t.argumentLoc(match.start(3)))));
                            }
                            case "capture" -> {
                                if (!NAME.matcher(args).matches() || RESERVED_BINDINGS.contains(args))
                                    throw t.loc.fail("Expected: capture variableName");
                                var inner=sequence(depth+1);
                                closer("endcapture",t.loc);
                                body.add(new Capture(t.loc,args,inner));
                            }
                            case "mount" -> body.add(new Mount(t.loc,expression(args,t.argumentLoc(0))));
                            case "component" -> {
                                var match=COMPONENT_BIND.matcher(args);
                                if (depth!=0 || !onlyWhitespace(body) || !match.matches() || match.group(3).equals("component"))
                                    throw t.loc.fail("Expected: top-level component 'namespace:path' as lowercase-name before markup");
                                if (components.size()>=16) throw t.loc.fail("A template supports at most 16 component bindings");
                                if (components.putIfAbsent(match.group(3),new ComponentBinding(t.loc,resource(match.group(2),t.loc)))!=null)
                                    throw t.loc.fail("Duplicate component binding '" + match.group(3) + "'");
                            }
                            case "macro" -> {
                                var m=MACRO_DECL.matcher(args);
                                if(depth!=0 || parent!=null || inputs!=null || !onlyWhitespace(body) || !m.matches())
                                    throw t.loc.fail("Expected: top-level macro name(arguments) in a macro library");
                                if(macros.size()>=32) throw t.loc.fail("A library supports at most 32 macros");
                                var signature=new ExpressionParser(m.group(2),t.argumentLoc(m.start(2))).macroSignature(t.loc);
                                List<Chunk> inner;
                                insideMacro=true;
                                try {inner=sequence(depth+1);} finally {insideMacro=false;}
                                closer("endmacro",t.loc);
                                if(macros.putIfAbsent(m.group(1),new Macro(signature.inputs,signature.variadic,inner))!=null)
                                    throw t.loc.fail("Duplicate macro '" + m.group(1) + "'");
                            }
                            case "if" -> body.add(branch(t, depth + 1));
                            case "for" -> {
                                Matcher m = FOR.matcher(args);
                                if (!m.matches()) throw t.loc.fail("Expected: for [key,] name in expression");
                                String key = m.group(2) == null ? null : m.group(1);
                                String name = m.group(2) == null ? m.group(1) : m.group(2);
                                if (RESERVED_BINDINGS.contains(name) || key != null && (key.equals(name) || RESERVED_BINDINGS.contains(key)))
                                    throw t.loc.fail("Loop bindings must be distinct, non-reserved names");
                                Expression items = expression(m.group(3), t.argumentLoc(m.start(3)));
                                List<Chunk> inner = sequence(depth + 1);
                                List<Chunk> empty = closeOrElse("endfor", depth + 1, t.loc);
                                body.add(new Loop(t.loc, key, name, items, inner, empty));
                            }
                            case "include" -> {
                                Matcher m = INCLUDE_ARG.matcher(args);
                                if (!m.matches()) throw t.loc.fail("Expected: include resource or literal list [ignore missing] [with expression] [only]");
                                List<String> paths = includeIds(m.group(1), t.loc);
                                var with = m.group(3) == null ? null : expression(m.group(3), t.argumentLoc(m.start(3)));
                                body.add(new Include(t.loc, paths, with, m.group(4) != null, m.group(2) != null));
                            }
                            case "compose" -> body.add(composition(t, depth + 1));
                            case "slot" -> {
                                String[] parts = args.split("\\s+");
                                boolean required = parts.length == 2 && parts[1].equals("required");
                                String name = parts[0];
                                if (inputs == null || slotOrFillLevel != 0 || !NAME.matcher(name).matches()
                                        || parts.length != 1 && !required)
                                    throw t.loc.fail("Expected 'slot name [required]' in an input-bound fragment, outside other slots and fills");
                                if (slots.containsKey(name)) throw t.loc.fail("Duplicate slot '" + name + "'");
                                if (slots.size() >= MAX_SLOTS) throw t.loc.fail("A fragment supports at most " + MAX_SLOTS + " slots");
                                slotOrFillLevel++;
                                List<Chunk> fallback;
                                try { fallback=sequence(depth + 1); }
                                finally { slotOrFillLevel--; }
                                closer("endslot", t.loc);
                                if (required && fallback.stream().anyMatch(c -> !(c instanceof Raw r && r.value.isBlank())))
                                    throw t.loc.fail("Required slot '" + name + "' cannot declare default content");
                                Slot slot = new Slot(t.loc,name,fallback,required);
                                slots.put(name,slot);
                                body.add(slot);
                            }
                            case "with" -> {
                                Expression values = null;
                                boolean only = args.equals("only");
                                if (!args.isEmpty() && !only) {
                                    Matcher m = WITH.matcher(args);
                                    if (!m.matches()) throw t.loc.fail("Expected: with [map expression] [only]");
                                    values = expression(m.group(1), t.argumentLoc(m.start(1)));
                                    only = m.group(2) != null;
                                }
                                List<Chunk> inner = sequence(depth + 1);
                                closer("endwith", t.loc);
                                body.add(new WithScope(t.loc, values, only, inner));
                            }
                            case "set" -> {
                                if (args.startsWith("{")) {
                                    body.add(new ExpressionParser(args,t.argumentLoc(0)).mapAssignment(t.loc));
                                    break;
                                }

                                Matcher m = SET.matcher(args);
                                if (!m.matches() || RESERVED_BINDINGS.contains(m.group(1)))
                                    throw t.loc.fail("Expected: set name = expression");
                                body.add(new SetValue(t.loc, m.group(1), expression(m.group(2), t.argumentLoc(m.start(2)))));
                            }
                            case "extends" -> {
                                Matcher m = RESOURCE_ARG.matcher(args);
                                if (depth != 0 || parent != null || inputs != null || !m.matches() || m.group(3) != null
                                    || body.stream().anyMatch(c -> !(c instanceof Raw r && r.value.isBlank())))
                                    throw t.loc.fail("Expected one 'extends \"namespace:path\"' at the start of the template");
                                parent = resource(m.group(2), t.loc);
                                parentLoc = t.loc;
                            }
                            case "block" -> {
                                if (insideMacro || slotOrFillLevel != 0 || !NAME.matcher(args).matches()) throw t.loc.fail("Expected 'block name' outside macros, slots and fills");
                                List<Chunk> inner;
                                blockLevel++;
                                try { inner = sequence(depth + 1); }
                                finally { blockLevel--; }
                                closer("endblock", t.loc);
                                var block = new Block(t.loc, args, inner);
                                if (blocks.putIfAbsent(args, block) != null) throw t.loc.fail("Duplicate block '" + args + "'");
                                body.add(block);
                            }
                            case "else", "elseif", "endif", "endfor", "endblock", "endwith", "endfill", "endslot", "endmacro", "endcapture" -> {
                                index--;
                                return List.copyOf(body);
                            }
                            default -> throw t.loc.fail("Unknown template tag '" + t.command() + "'");
                        }
                    }
                }
            }
            return List.copyOf(body);
        }

        private ComponentCall componentCall(Token t) {
            String tag=t.value;
            int end=tag.length()-2, i=7;
            while (i<end && !Character.isWhitespace(tag.charAt(i))) i++;
            String name=tag.substring(7,i);
            boolean dynamic=name.equals("component");
            if (!dynamic && !components.containsKey(name))
                throw t.loc.fail("Unknown component '" + name + "'");
            if (components.isEmpty()) throw t.loc.fail("No component names are registered");
            Expression choice=null;
            Location selectorLoc=t.loc;
            var props=new LinkedHashMap<String,Expression>();
            var attrs=new LinkedHashMap<String,Expression>();
            var matcher=COMPONENT_ATTRIBUTE.matcher(tag);
            while(i<end) {
                if (!Character.isWhitespace(tag.charAt(i))) throw t.loc.fail("Separate component attributes with whitespace");
                while (i<end && Character.isWhitespace(tag.charAt(i))) i++;
                if (i==end) break;
                matcher.region(i,end);
                if (!matcher.lookingAt()) throw t.loc.fail("Component attributes require quoted values");
                String attr=matcher.group(1);
                boolean evaluated=attr.startsWith(":");
                if (evaluated) attr=attr.substring(1);
                String value=matcher.group(3);
                var valueLoc=advanceSource(t.loc,tag,0,matcher.start(3));
                Expression expr=evaluated ? expression(value,valueLoc) : new LiteralText(value);
                if (attr.equals("is") && dynamic) {
                    if (choice!=null) throw valueLoc.fail("Duplicate dynamic component selector");
                    choice=expr;
                    selectorLoc=valueLoc;
                } else {
                    var dest=FORWARDABLE.contains(attr) ? attrs : props;
                    if (dest.putIfAbsent(attr,expr)!=null) throw valueLoc.fail("Duplicate component attribute '"+attr+"'");
                    if (props.size()>16) throw t.loc.fail("A component supports at most 16 props");
                    String alternate=attr.endsWith("-key") ? attr.substring(0,attr.length()-4) : attr+"-key";
                    if (dest==attrs && attrs.containsKey(alternate))
                        throw valueLoc.fail("Use only one literal or translated form for '"+attr+"'");
                }
                i=matcher.end();
            }
            if (dynamic && choice==null) throw t.loc.fail("Dynamic component requires an is or :is selector");
            if (choice instanceof LiteralText text) {
                name=text.value;
                if (!components.containsKey(name)) throw t.loc.fail("Unknown component '"+name+"'");
                dynamic=false;
            }
            return new ComponentCall(t.loc,dynamic?null:name,choice,selectorLoc,Collections.unmodifiableMap(props),
                Collections.unmodifiableMap(attrs),Map.copyOf(components));
        }

        private void addMacroImport(String alias,MacroImport macroImport) {
            if(imports.size()>=16) throw macroImport.loc.fail("A template supports at most 16 imports");
            if(imports.putIfAbsent(alias,macroImport)!=null)
                throw macroImport.loc.fail("Duplicate macro import '" + alias + "'");
        }

        private static boolean onlyWhitespace(List<Chunk> body) {
            return body.stream().allMatch(c -> c instanceof Raw r && r.value.isBlank());
        }

        private Compose composition(Token opening, int depth) {
            if (depth > MAX_DEPTH) throw opening.loc.fail("Template tags are nested too deeply");
            Matcher m = RESOURCE_ARG.matcher(opening.arguments());
            if (!m.matches()) throw opening.loc.fail("Expected: compose quoted resource [with map expression]");
            String path = resource(m.group(2), opening.loc);
            Expression with = m.group(3) == null ? null : expression(m.group(3), opening.argumentLoc(m.start(3)));
            Map<String,Block> fills = new LinkedHashMap<>();
            while (index < tokens.size()) {
                Token t = tokens.get(index);
                if (t.type == TokenType.RAW && t.value.isBlank()) { index++; continue; }
                if (t.type == TokenType.TAG && t.command().equals("endcompose")) break;
                if (t.type != TokenType.TAG || !t.command().equals("fill") || !NAME.matcher(t.arguments()).matches())
                    throw t.loc.fail("A composition body may only contain named fills");
                if (fills.containsKey(t.arguments())) throw t.loc.fail("Duplicate fill '" + t.arguments() + "'");
                if (fills.size() >= MAX_SLOTS) throw t.loc.fail("A composition supports at most " + MAX_SLOTS + " fills");
                index++;
                slotOrFillLevel++;
                List<Chunk> replacement;
                try { replacement = sequence(depth + 1); }
                finally { slotOrFillLevel--; }
                closer("endfill", t.loc);
                fills.put(t.arguments(), new Block(t.loc, t.arguments(), replacement));
            }
            closer("endcompose", opening.loc);
            return new Compose(opening.loc, path, with, Collections.unmodifiableMap(fills));
        }

        private If branch(Token t, int depth) {
            if (depth > MAX_DEPTH) throw t.loc.fail("Too many nested conditional branches");
            Expression guard = expression(t.arguments(), t.argumentLoc(0));
            List<Chunk> yes = sequence(depth);
            if (index < tokens.size() && token().command().equals("elseif")) {
                Token elseIf = tokens.get(index++);
                return new If(t.loc, guard, yes, List.of(branch(elseIf, depth + 1)));
            }
            return new If(t.loc, guard, yes, closeOrElse("endif", depth, t.loc));
        }

        private List<Chunk> closeOrElse(String end, int depth, Location opening) {
            List<Chunk> fallback = List.of();
            if (index < tokens.size() && token().command().equals("else")) {
                Token otherwise = tokens.get(index++);
                if (!otherwise.arguments().isEmpty()) throw otherwise.loc.fail("'else' takes no arguments");
                fallback = sequence(depth);
            }
            closer(end, opening);
            return fallback;
        }

        private void closer(String expected, Location opening) {
            if (index >= tokens.size()) throw opening.fail("Unclosed template tag; expected '" + expected + "'");
            Token t = tokens.get(index++);
            if (t.type != TokenType.TAG || !t.command().equals(expected) || !t.arguments().isEmpty())
                throw t.loc.fail("Expected '" + expected + "'");
        }

        private Token token() { return tokens.get(Math.min(index, tokens.size() - 1)); }

        private static List<String> includeIds(String selection, Location loc) {
            if(!selection.startsWith("["))return List.of(resource(selection.substring(1,selection.length()-1),loc));
            String[] options=selection.substring(1,selection.length()-1).split(",",-1);
            if(options.length>MAX_INCLUDE_CANDIDATES)throw loc.fail("Include supports at most " + MAX_INCLUDE_CANDIDATES + " candidates");
            var ids=new ArrayList<String>(options.length);
            for(String option:options) {
                String literal=option.strip();
                if(!INCLUDE_ID.matcher(literal).matches())throw loc.fail("Include candidates must be quoted resource IDs");
                String id=resource(literal.substring(1,literal.length()-1),loc);
                if(ids.contains(id))throw loc.fail("Duplicate include candidate '" + id + "'");
                ids.add(id);
            }
            return List.copyOf(ids);
        }

        private static String resource(String id, Location loc) {
            try { return requireId(id); }
            catch (TemplateException e) { throw loc.fail(e.getMessage()); }
        }
    }

    private static List<Token> scan(String id, String source) {
        List<Token> tokens = new ArrayList<>();
        int i = 0, line = 1, column = 1;
        char trimRight = 0;
        var xml = new ComponentMarkup();
        while (i < source.length()) {
            Location location = new Location(id, line, column);
            int start = i;
            char sigil = delimiter(source, i);
            if (xml.componentAt(source,i)) {
                i = componentEnd(source,i,location);
                tokens.add(new Token(TokenType.COMPONENT,location,source.substring(start,i)));
                trimRight=0;
            } else if (sigil == 0) {
                do { xml.consume(source,i++); }
                while (i < source.length() && delimiter(source, i) == 0 && !xml.componentAt(source,i));
                int content = start;
                while (content < i && removable(source.charAt(content),trimRight)) content++;
                trimRight = 0;
                if (content < i) {
                    var origin=advanceSource(location,source,start,content);
                    tokens.add(new Token(TokenType.RAW,origin,source.substring(content,i)));
                }
            } else {
                char closing = sigil == '{' ? '}' : sigil;
                int body = i+2;
                trimRight = 0;
                if(body<source.length() && trimMarker(source.charAt(body))) {
                    trimPrevious(tokens,source.charAt(body));
                    body++;
                }
                int close = -1;
                char quote = 0;
                int maps = 0;
                for (i=body; i + 1 < source.length(); i++) {
                    char ch = source.charAt(i);
                    if (quote != 0) {
                        if (ch == '\\') i++;
                        else if (ch == quote) quote = 0;
                    } else if (sigil == '{' && ch == '{') {
                        maps++;
                    } else if (sigil == '{' && ch == '}' && maps > 0) {
                        maps--;
                    } else if (ch == closing && source.charAt(i + 1) == '}') {
                        close = i;
                        i += 2;
                        break;
                    } else if (sigil != '#' && (ch == '\'' || ch == '"')) quote = ch;
                }
                if (close == -1) throw location.fail("Unclosed template directive");
                if(close>body && trimMarker(source.charAt(close-1))) trimRight=source.charAt(--close);
                if (sigil != '#') {
                    while (body < close && Character.isWhitespace(source.charAt(body))) body++;
                    tokens.add(new Token(sigil == '{' ? TokenType.VALUE : TokenType.TAG,
                        location, source.substring(body, close).stripTrailing(), advanceSource(location, source, start, body)));
                }
            }
            Location after=advanceSource(location,source,start,i);
            line=after.line;
            column=after.column;
            if (tokens.size() > 8192) throw location.fail("Template exceeds its token limit");
        }
        return List.copyOf(tokens);
    }

    private static int componentEnd(String source,int start,Location loc) {
        char quote=0;
        for (int i=start+7;i<source.length() && i-start<=8192;i++) {
            char ch=source.charAt(i);
            if (quote!=0) { if (ch==quote) quote=0; }
            else if (ch=='\'' || ch=='"') quote=ch;
            else if (ch=='>') {
                if (source.charAt(i-1)!='/') throw loc.fail("Component tags must be self-closing");
                return i+1;
            } else if (ch=='<') throw loc.fail("Unclosed component tag");
        }
        throw loc.fail("Unclosed or oversized component tag");
    }

    // Only scan component calls in authored element content, never in quoted attributes, comments or CDATA.
    private static final class ComponentMarkup {
        private boolean inside;
        private char quote;
        private int opaqueUntil;
        boolean componentAt(String source,int i) {
            return !inside && i>=opaqueUntil && source.startsWith("<stick:",i);
        }
        void consume(String source,int i) {
            if (i<opaqueUntil) return;
            char ch=source.charAt(i);
            if (!inside) {
                if (ch!='<') return;
                String close = source.startsWith("<!--",i) ? "-->" : source.startsWith("<![CDATA[",i) ? "]]>" : null;
                if (close!=null) {
                    int end=source.indexOf(close,i+4);
                    opaqueUntil=end<0?source.length():end+close.length();
                } else inside=true;
            } else if (quote!=0) {
                if (ch==quote) quote=0;
            } else if (ch=='\'' || ch=='"') quote=ch;
            else if (ch=='>') inside=false;
        }
    }

    private static Location advanceSource(Location origin,String source,int start,int end) {
        int line=origin.line, column=origin.column;
        for(int i=start;i<end;i++) {
            char c=source.charAt(i);
            if(c=='\r' || c=='\n') {
                if(c!='\n' || i==0 || source.charAt(i-1)!='\r') line++;
                column=1;
            } else column++;
        }
        return new Location(origin.id,line,column);
    }

    private static boolean trimMarker(char c) { return c=='-' || c=='~'; }

    private static boolean removable(char c,char marker) {
        return marker=='-' ? Character.isWhitespace(c) : marker=='~' && (c==' ' || c=='\t');
    }

    private static void trimPrevious(List<Token> tokens,char marker) {
        if(tokens.isEmpty())return;
        Token previous=tokens.getLast();
        if(previous.type!=TokenType.RAW)return;
        int end=previous.value.length();
        while(end>0 && removable(previous.value.charAt(end-1),marker))end--;
        if(end==0)tokens.removeLast();
        else if(end<previous.value.length())tokens.set(tokens.size()-1,new Token(TokenType.RAW,previous.loc,previous.value.substring(0,end)));
    }

    private static char delimiter(String s, int index) {
        if (index + 1 >= s.length() || s.charAt(index) != '{') return 0;
        char next = s.charAt(index + 1);
        return next == '{' || next == '%' || next == '#' ? next : 0;
    }

    private enum ExprKind { WORD, TEXT, NUMBER, SYMBOL, END }
    private record ExprToken(ExprKind kind, String text, Object value, int offset) {}

    private static Expression expression(String input, Location loc) {
        if (input.isBlank()) throw loc.fail("Expected an expression");
        return new ExpressionParser(input, loc).parse();
    }

    private static final class ExpressionParser {
        private final Location loc;
        private final List<ExprToken> tokens;
        private final String input;
        private int index;
        private int quantifiedDepth;

        ExpressionParser(String input, Location loc) {
            this.loc = loc;
            this.input = input;
            if (input.length() > 4096) throw loc.fail("Expression is too long");
            this.tokens = lex(input);
        }

        Inputs inputContract(Location directive) {
            return signature(directive,false).inputs;
        }

        MacroSignature macroSignature(Location directive) {
            return signature(directive,true);
        }

        private MacroSignature signature(Location directive,boolean macro) {
            var parameters = new ArrayList<Input>();
            var names = new java.util.LinkedHashSet<String>();
            String kind=macro?"Macro parameter":"Fragment input";
            boolean requiresMap = false;
            String variadic=null;
            while(head().kind != ExprKind.END) {
                boolean rest=macro && accept("...");
                ExprToken name = head();
                if (name.kind != ExprKind.WORD || RESERVED_BINDINGS.contains(name.text))
                    throw error(name.offset,kind + " must be a non-reserved name");
                index++;
                if (!names.add(name.text))
                    throw error(name.offset,"Duplicate " + kind.toLowerCase(Locale.ROOT) + " '" + name.text + "'");
                if (names.size() > 16) throw error(name.offset,kind + " list supports at most 16 names");
                if(rest) {
                    if(head().kind!=ExprKind.END)
                        throw error(head().offset,"Variadic macro parameter must be last and cannot have a default");
                    variadic=name.text;
                    break;
                }
                Object fallback = Missing.VALUE;
                if (accept("=")) {
                    ExprToken literal = head();
                    fallback = switch (literal.kind) {
                        case TEXT, NUMBER -> literal.value;
                        case WORD -> switch (literal.text) {
                            case "true" -> true;
                            case "false" -> false;
                            case "null", "none" -> null;
                            default -> throw error(literal.offset,kind + " defaults must be scalar literals");
                        };
                        default -> throw error(literal.offset,kind + " defaults must be scalar literals");
                    };
                    index++;
                } else requiresMap = true;
                parameters.add(new Input(name.text,fallback));
                if (head().kind == ExprKind.END) break;
                need(",");
                if(head().kind==ExprKind.END) throw error(head().offset,kind + " must follow ','");
            }
            if(variadic!=null) names.remove(variadic);
            return new MacroSignature(new Inputs(directive,List.copyOf(parameters),Set.copyOf(names),requiresMap),variadic);
        }

        MacroArgs macroArgs() {
            List<Expression> positional=new ArrayList<>();
            Map<String,Expression> named=new LinkedHashMap<>();
            while(head().kind!=ExprKind.END) {
                if(positional.size()+named.size()>=16) throw error(head().offset,"Macro calls support at most 16 arguments");
                if(head().kind==ExprKind.WORD && tokens.get(index+1).text.equals(":")) {
                    var name=head();
                    index+=2;
                    if(named.putIfAbsent(name.text,conditional())!=null)
                        throw error(name.offset,"Duplicate macro argument '" + name.text + "'");
                } else {
                    if(!named.isEmpty()) throw error(head().offset,"Positional macro arguments must precede named arguments");
                    positional.add(conditional());
                }
                if(head().kind!=ExprKind.END) need(",");
            }
            return new MacroArgs(List.copyOf(positional),Collections.unmodifiableMap(named));
        }

        SetMap mapAssignment(Location directive) {
            need("{");
            var bindings = new ArrayList<MapBinding>();
            var targets = new HashSet<String>();
            do {
                ExprToken key = head();
                if (bindings.size() >= 16) throw error(key.offset, "Map assignment supports at most 16 targets");
                if (key.kind != ExprKind.WORD && key.kind != ExprKind.TEXT)
                    throw error(key.offset, "Expected a map key in assignment");
                index++;
                ExprToken target = key;
                if (accept(":")) {
                    target = head();
                    if (target.kind != ExprKind.WORD)
                        throw error(target.offset, "Expected a binding name after ':'");
                    index++;
                } else if (key.kind == ExprKind.TEXT) {
                    throw error(key.offset, "A quoted map key needs an explicit binding name");
                }
                if (RESERVED_BINDINGS.contains(target.text))
                    throw error(target.offset, "Map assignment target must be a non-reserved name");
                if (!targets.add(target.text))
                    throw error(target.offset, "Duplicate map assignment target '" + target.text + "'");
                String field = key.kind == ExprKind.TEXT ? (String) key.value : key.text;
                bindings.add(new MapBinding(field, target.text));
            } while (accept(","));
            need("}");
            need("=");
            return new SetMap(directive, List.copyOf(bindings), parse());
        }

        Expression parse() {
            Expression expr = conditional();
            if (head().kind != ExprKind.END) throw error(head().offset, "Unexpected expression token '" + head().text + "'");
            return expr;
        }

        // A complete conditional binds below coalescing. Consecutive expressions associate left.
        private Expression conditional() {
            Expression expr = coalesce();
            while (accept("?")) {
                Expression guard = expr;
                Expression yes = conditional();
                need(":");
                Expression no = coalesce();
                expr = new ChoiceExpression(guard,yes,no);
            }
            return expr;
        }

        // Follows the documented lower (Twig 4-style) precedence; binds after boolean OR.
        private Expression coalesce() {
            Expression left = or();
            if (!accept("??")) return left;
            Expression right = coalesce();
            return s -> {
                Object value = left.evaluate(s);
                return nil(value) ? right.evaluate(s) : value;
            };
        }

        private Expression or() {
            Expression e = and();
            while (accept("or")) {
                Expression left = e, right = and();
                e = s -> truth(left.evaluate(s)) || truth(right.evaluate(s));
            }
            return e;
        }

        private Expression and() {
            Expression e = not();
            while (accept("and")) {
                Expression left = e, right = not();
                e = s -> truth(left.evaluate(s)) && truth(right.evaluate(s));
            }
            return e;
        }

        private Expression not() {
            if (!accept("not")) return comparison();
            Expression e = not();
            return s -> !truth(e.evaluate(s));
        }

        private Expression comparison() {
            Expression left = concat();
            if (accept("is")) {
                boolean invert = accept("not");
                ExprToken test = head();
                if (test.kind != ExprKind.WORD) throw error(test.offset, "Expected a template test after 'is'");
                index++;
                if (accept("::")) {
                    var call = extension(TemplateExtensions.Kind.TEST, test, left, false);
                    return scope -> (Boolean) call.evaluate(scope) != invert;
                }
                return switch (test.text) {
                    case "defined" -> s -> (left.evaluate(s) != Missing.VALUE) != invert;
                    case "empty" -> s -> isEmpty(left.evaluate(s)) != invert;
                    case "same" -> {
                        need("as");
                        need("(");
                        Expression right = conditional();
                        need(")");
                        yield scope -> sameValue(left.evaluate(scope), right.evaluate(scope)) != invert;
                    }
                    case "iterable" -> s -> {
                        Object value = left.evaluate(s);
                        return (value instanceof List<?> || value instanceof Map<?, ?>) != invert;
                    };
                    default -> throw error(test.offset, "Unknown template test '" + test.text + "'");
                };
            }
            if (head().kind == ExprKind.WORD && (head().text.equals("starts") || head().text.equals("ends"))) {
                boolean prefix = accept("starts");
                if (!prefix) need("ends");
                need("with");
                Expression right = concat();
                return scope -> textEdge(left.evaluate(scope), right.evaluate(scope), prefix);
            }
            if (head().kind == ExprKind.WORD && head().text.equals("has")) {
                Location source = advanceSource(loc, input, 0, head().offset);
                index++;
                boolean every = accept("every");
                if (!every && !accept("some"))
                    throw error(head().offset, "Expected 'some' or 'every' after 'has'");
                if (quantifiedDepth >= 32) throw source.fail("Collection predicate nesting exceeds 32");
                CollectionArrow arrow;
                quantifiedDepth++;
                try {
                    arrow = parseCollectionArrow();
                } finally {
                    quantifiedDepth--;
                }
                return scope -> quantifyCollection(left.evaluate(scope), arrow, every, scope, source);
            }
            if (accept("in")) {
                Expression right = concat();
                return scope -> contains(left.evaluate(scope), right.evaluate(scope), scope.context, loc);
            }
            if (accept("not")) {
                need("in");
                Expression right = concat();
                return scope -> !contains(left.evaluate(scope), right.evaluate(scope), scope.context, loc);
            }
            String operator = head().text;
            if (head().kind != ExprKind.SYMBOL
                || !List.of("==", "!=", "===", "!==", "<", ">", "<=", ">=").contains(operator)) return left;
            index++;
            Expression right = concat();
            if (operator.equals("===") || operator.equals("!=="))
                return s -> sameValue(left.evaluate(s), right.evaluate(s)) == operator.equals("===");
            return s -> compare(left.evaluate(s), right.evaluate(s), operator, loc);
        }

        private Expression concat() {
            Expression first = filter();
            if (head().kind != ExprKind.SYMBOL || !head().text.equals("~")) return first;
            Location operation = advanceSource(loc, input, 0, head().offset);
            var pieces = new ArrayList<Expression>();
            pieces.add(first);
            while (accept("~")) pieces.add(filter());
            List<Expression> parts = List.copyOf(pieces);
            return scope -> {
                var out = new StringBuilder();
                for (Expression part : parts) {
                    scope.context.step(operation);
                    String text = string(part.evaluate(scope), operation);
                    scope.context.deriveText(text.length(),operation);
                    out.append(text);
                }
                return out.toString();
            };
        }

        private Expression filter() {
            Expression e = postfix();
            while (accept("|")) {
                ExprToken name = head();
                if (name.kind != ExprKind.WORD) throw error(name.offset, "Expected filter name");
                index++;
                Expression base = e;
                if (accept("::")) {
                    e = extension(TemplateExtensions.Kind.FILTER, name, base, false);
                } else if (name.text.equals("default")) {
                    need("(");
                    Expression fallback = conditional();
                    need(")");
                    e = s -> {
                        Object value = base.evaluate(s);
                        return nil(value) ? fallback.evaluate(s) : value;
                    };
                } else if (name.text.equals("filter") || name.text.equals("map")) {
                    var arrow=collectionArrow();
                    boolean mapping=name.text.equals("map");
                    Location source=advanceSource(loc,input,0,name.offset);
                    e=scope->transformCollection(base.evaluate(scope),arrow,mapping,scope,source);
                } else if (name.text.equals("find")) {
                    var arrow = collectionArrow();
                    Location source = advanceSource(loc, input, 0, name.offset);
                    e = scope -> findCollection(base.evaluate(scope), arrow, scope, source);
                } else if (name.text.equals("reduce")) {
                    need("(");
                    need("(");
                    var accumulator = arrowParameter();
                    need(",");
                    var item = arrowParameter();
                    String key = accept(",") ? arrowParameter() : null;
                    if (accumulator.equals(item) || accumulator.equals(key) || item.equals(key))
                        throw error(head().offset, "Reduce parameters must have different names");
                    need(")");
                    need("=>");
                    var body = conditional();
                    need(",");
                    var initial = conditional();
                    need(")");
                    var source = advanceSource(loc, input, 0, name.offset);
                    e = scope -> reduceCollection(base.evaluate(scope), accumulator, item, key, body,
                                                  initial, scope, source);
                } else if (name.text.equals("trim")) {
                    Expression characters = null, side = null;
                    if (accept("(") && !accept(")")) {
                        characters = conditional();
                        if (accept(",")) side = conditional();
                        need(")");
                    }
                    var mask = characters;
                    var direction = side;
                    var source = advanceSource(loc, input, 0, name.offset);
                    e = scope -> trim(base.evaluate(scope),
                            mask == null ? null : mask.evaluate(scope),
                            direction == null ? "both" : direction.evaluate(scope),
                            scope.context, source);
                } else if (name.text.equals("round")) {
                    Expression precision = null, method = null;
                    if (accept("(") && !accept(")")) {
                        precision = conditional();
                        if (accept(",")) method = conditional();
                        need(")");
                    }
                    var digits = precision;
                    var direction = method;
                    var source = advanceSource(loc, input, 0, name.offset);
                    e = scope -> round(base.evaluate(scope),
                            digits == null ? BigDecimal.ZERO : digits.evaluate(scope),
                            direction == null ? "common" : direction.evaluate(scope),
                            scope.context, source);
                } else if (name.text.equals("format_number") || name.text.equals("format_date")) {
                    Expression setting = null, locale = null;
                    if (accept("(") && !accept(")")) {
                        setting = conditional();
                        if (accept(",")) locale = conditional();
                        need(")");
                    }
                    var first = setting;
                    var second = locale;
                    boolean numeric = name.text.equals("format_number");
                    var source = advanceSource(loc, input, 0, name.offset);
                    e = scope -> formatValue(numeric, base.evaluate(scope),
                            first == null ? Missing.VALUE : first.evaluate(scope),
                            second == null ? Missing.VALUE : second.evaluate(scope), scope.context, source);
                } else if (name.text.equals("sort") || name.text.equals("sort_by")) {
                    CollectionArrow projection=null;
                    if(name.text.equals("sort_by")) projection=collectionArrow();
                    else if(accept("(")) need(")");
                    var key=projection;
                    var source=advanceSource(loc,input,0,name.offset);
                    e=scope->sortCollection(base.evaluate(scope),key,scope,source);
                } else if (name.text.equals("merge")) {
                    need("(");
                    Expression right = conditional();
                    need(")");
                    e = s -> mergeCollections(base.evaluate(s), right.evaluate(s), s.context, loc);
                } else if (name.text.equals("replace")) {
                    need("(");
                    Expression replacements = conditional();
                    need(")");
                    e = scope -> replace(base.evaluate(scope), replacements.evaluate(scope), scope.context, loc);
                } else if (name.text.equals("batch")) {
                    need("(");
                    var width=conditional();
                    Expression fill=accept(",")?conditional():null;
                    Expression keepKeys=fill!=null && accept(",")?conditional():null;
                    need(")");
                    var source=advanceSource(loc,input,0,name.offset);
                    e=scope->batch(base.evaluate(scope),width.evaluate(scope),
                            fill==null?Missing.VALUE:normalizeCollectionValue(fill.evaluate(scope)),
                            keepKeys==null?true:keepKeys.evaluate(scope),scope.context,source);
                } else if (name.text.equals("column")) {
                    need("(");
                    Expression field = conditional();
                    need(")");
                    var source = advanceSource(loc, input, 0, name.offset);
                    e = scope -> column(base.evaluate(scope), field.evaluate(scope), scope.context, source);
                } else if (name.text.equals("split")) {
                    need("(");
                    Expression delimiter = conditional();
                    Expression limit = accept(",") ? conditional() : null;
                    need(")");
                    var source = advanceSource(loc, input, 0, name.offset);
                    e = scope -> split(base.evaluate(scope), delimiter.evaluate(scope),
                            limit == null ? null : splitLimit(limit.evaluate(scope), source), scope.context, source);
                } else if (name.text.equals("slice")) {
                    need("(");
                    Expression start = conditional();
                    Expression length = accept(",") ? conditional() : null;
                    need(")");
                    e = scope -> slice(base.evaluate(scope), start.evaluate(scope),
                            length == null ? null : length.evaluate(scope), scope.context, loc);
                } else if (name.text.equals("join")) {
                    Expression separator = null, last = null;
                    if (accept("(") && !accept(")")) {
                        separator = conditional();
                        if (accept(",")) last = conditional();
                        need(")");
                    }
                    Expression glue = separator, customLast = last;
                    e = s -> {
                        Object values = base.evaluate(s);
                        String between = glue == null ? "" : joinSeparator(glue.evaluate(s), loc);
                        String closing = customLast == null ? between : joinSeparator(customLast.evaluate(s), loc);
                        return join(values, between, closing, s.context, loc);
                    };
                } else {
                    if (!List.of("upper", "lower", "length", "keys", "first", "last", "reverse").contains(name.text))
                        throw error(name.offset, "Unknown template filter '" + name.text + "'");
                    // Optional empty parentheses are accepted for non-argument filters.
                    if (accept("(")) need(")");
                    var source = advanceSource(loc, input, 0, name.offset);
                    e = s -> unaryFilter(name.text, base.evaluate(s), s.context, source);
                }
            }
            return e;
        }

        private Expression extension(TemplateExtensions.Kind kind, ExprToken prefix, Expression base, boolean parenthesesRequired) {
            var part = head();
            if (part.kind != ExprKind.WORD) throw error(part.offset, "Expected a qualified helper name");
            index++;
            String name = prefix.text + "::" + part.text;
            if (!TemplateExtensions.validName(name)) throw error(prefix.offset, "Invalid qualified helper name");
            var arguments = new ArrayList<Expression>();
            if (parenthesesRequired || head().text.equals("(")) {
                need("(");
                if (!accept(")")) {
                    do {
                        if (arguments.size() >= TemplateExtensions.MAX_ARGS)
                            throw error(head().offset, "Too many template helper arguments");
                        arguments.add(conditional());
                    } while (accept(","));
                    need(")");
                }
            }
            Location source = advanceSource(loc, input, 0, prefix.offset);
            List<Expression> args = List.copyOf(arguments);
            return scope -> invokeExtension(kind, name, base, args, scope, source);
        }

        private CollectionArrow collectionArrow() {
            need("(");
            CollectionArrow arrow = parseCollectionArrow();
            need(")");
            return arrow;
        }

        private CollectionArrow parseCollectionArrow() {
            boolean grouped=accept("(");
            var value=arrowParameter();
            String key=null;
            if(grouped) {
                if(accept(",")) {
                    var keyToken=head();
                    key=arrowParameter();
                    if(key.equals(value)) throw error(keyToken.offset,"Collection arrow parameters must have different names");
                }
                need(")");
            }
            need("=>");
            return new CollectionArrow(value,key,conditional());
        }

        private String arrowParameter() {
            var name=head();
            if(name.kind!=ExprKind.WORD || RESERVED_BINDINGS.contains(name.text))
                throw error(name.offset,"Expected a non-reserved collection parameter");
            index++;
            return name.text;
        }

        private Expression postfix() {
            Expression e = primary();
            while (true) {
                Expression base = e;
                if (accept(".")) {
                    ExprToken field = head();
                    if (field.kind != ExprKind.WORD) throw error(field.offset, "Expected a field name after '.'");
                    index++;
                    e = s -> {
                        Object obj = base.evaluate(s);
                        return obj instanceof Map<?, ?> map ? binding(map, field.text) : Missing.VALUE;
                    };
                } else if (accept("[")) {
                    Expression selector = conditional();
                    need("]");
                    e = s -> {
                        Object obj = base.evaluate(s), key = selector.evaluate(s);
                        if (obj instanceof Map<?, ?> map && key instanceof String str) return binding(map, str);
                        if (obj instanceof List<?> list && key instanceof BigDecimal n) {
                            try {
                                int i = n.intValueExact();
                                return i >= 0 && i < list.size() ? list.get(i) : Missing.VALUE;
                            } catch (ArithmeticException ignored) { return Missing.VALUE; }
                        }
                        return Missing.VALUE;
                    };
                } else break;
            }
            return e;
        }

        private Expression primary() {
            if (accept("{")) return mapLiteral(advanceSource(loc,input,0,tokens.get(index-1).offset));
            if (accept("[")) return listLiteral();
            if (accept("(")) {
                Expression inner = conditional();
                need(")");
                return inner;
            }
            ExprToken t = head();
            if (t.kind == ExprKind.END) throw error(t.offset, "Expected an expression value");
            index++;
            if (t.kind == ExprKind.WORD && accept("::"))
                return extension(TemplateExtensions.Kind.FUNCTION, t, null, true);
            return switch (t.kind) {
                case NUMBER -> ignored -> t.value;
                case TEXT -> new LiteralText((String)t.value);
                case WORD -> switch (t.text) {
                    case "true" -> ignored -> true;
                    case "false" -> ignored -> false;
                    case "null", "none" -> ignored -> null;
                    case "min", "max" -> {
                        if (!accept("(")) yield scope -> scope.get(t.text);
                        var args = new ArrayList<Expression>();
                        do {
                            if (args.size() == 64) throw error(head().offset, "min/max accept at most 64 arguments");
                            args.add(conditional());
                        } while (accept(","));
                        need(")");
                        var source = advanceSource(loc, input, 0, t.offset);
                        var operands = List.copyOf(args);
                        boolean greatest = t.text.equals("max");
                        yield scope -> extremum(operands, greatest, scope, source);
                    }
                    case "cycle" -> {
                        if (!accept("(")) yield scope -> scope.get("cycle");
                        Expression values = conditional();
                        need(",");
                        Expression position = conditional();
                        need(")");
                        yield scope -> cycle(values.evaluate(scope), position.evaluate(scope), loc);
                    }
                    case "not", "and", "or", "is", "defined" -> throw error(t.offset, "Expected an expression value, not '" + t.text + "'");
                    default -> s -> s.get(t.text);
                };
                default -> throw error(t.offset, "Expected an expression value, not '" + t.text + "'");
            };
        }

        private Expression listLiteral() {
            var entries = new ArrayList<Expression>();
            if (!accept("]")) {
                while (true) {
                    if (entries.size()==64) throw error(head().offset, "List literal supports at most 64 items");
                    entries.add(conditional());
                    if (accept("]")) break;
                    need(",");
                    if (accept("]")) break;
                }
            }
            return scope -> {
                scope.context.deriveCollection(entries.size(),loc);
                if (entries.isEmpty()) return List.of();
                var out = new ArrayList<Object>(entries.size());
                for (Expression entry:entries) {
                    Object value=entry.evaluate(scope);
                    out.add(value==Missing.VALUE?null:value);
                }
                return Collections.unmodifiableList(out);
            };
        }

        private Expression mapLiteral(Location opening) {
            var fields = new LinkedHashMap<String,Expression>();
            if (!accept("}")) {
                while (true) {
                    var key = head();
                    if (key.kind != ExprKind.WORD && key.kind != ExprKind.TEXT)
                        throw error(key.offset, "Expected a text key in map literal");
                    index++;
                    String name = key.kind == ExprKind.TEXT ? (String) key.value : key.text;
                    if (name.length() > 256) throw error(key.offset, "Map key is too long");
                    need(":");
                    if (fields.putIfAbsent(name, conditional()) != null) throw error(key.offset, "Duplicate map key '" + name + "'");
                    if (accept("}")) break;
                    need(",");
                    if (accept("}")) break;
                }
            }
            return new MapLiteral(Collections.unmodifiableSequencedMap(fields),opening);
        }

        private TemplateException error(int offset, String reason) {
            return advanceSource(loc, input, 0, offset).fail(reason);
        }

        private ExprToken head() { return tokens.get(index); }
        private void need(String value) { if (!accept(value)) throw error(head().offset, "Expected '" + value + "' in expression"); }
        private boolean accept(String value) {
            ExprToken t = head();
            if ((t.kind == ExprKind.WORD || t.kind == ExprKind.SYMBOL) && t.text.equals(value)) {
                index++;
                return true;
            }
            return false;
        }

        private List<ExprToken> lex(String text) {
            List<ExprToken> out = new ArrayList<>();
            for (int i = 0; i < text.length();) {
                char ch = text.charAt(i);
                int start = i++;
                if (Character.isWhitespace(ch)) continue;
                if (ch == '"' || ch == '\'') {
                    StringBuilder value = new StringBuilder();
                    boolean closed = false;
                    while (i < text.length()) {
                        char c = text.charAt(i++);
                        if (c == ch) { closed = true; break; }
                        if (c == '\\') {
                            if (i == text.length()) throw error(i - 1, "Unclosed string escape");
                            c = switch (text.charAt(i++)) {
                                case 'n' -> '\n';
                                case 'r' -> '\r';
                                case 't' -> '\t';
                                case '\\' -> '\\';
                                case '\'' -> '\'';
                                case '"' -> '"';
                                default -> throw error(i - 1, "Unsupported string escape");
                            };
                        }
                        value.append(c);
                    }
                    if (!closed) throw error(start, "Unclosed expression string");
                    try { checkText(value.toString()); }
                    catch (TemplateException ex) { throw error(start, ex.getMessage()); }
                    out.add(new ExprToken(ExprKind.TEXT, "(string)", value.toString(), start));
                } else if (digit(ch) || ch == '-' && i < text.length() && digit(text.charAt(i))) {
                    while (i < text.length() && digit(text.charAt(i))) i++;
                    if (i + 1 < text.length() && text.charAt(i) == '.' && digit(text.charAt(i + 1))) {
                        i++;
                        while (i < text.length() && digit(text.charAt(i))) i++;
                    }
                    String raw = text.substring(start, i);
                    if (raw.length() > 65) throw error(start, "Number literal is too long");
                    out.add(new ExprToken(ExprKind.NUMBER, raw, new BigDecimal(raw), start));
                } else if (ch == '_' || ch >= 'A' && ch <= 'Z' || ch >= 'a' && ch <= 'z') {
                    while (i < text.length()) {
                        char c = text.charAt(i);
                        if (c != '_' && !(c >= 'A' && c <= 'Z') && !(c >= 'a' && c <= 'z') && !digit(c)) break;
                        i++;
                    }
                    String name = text.substring(start, i);
                    if (name.length() > 64) throw error(start, "Expression name is too long");
                    out.add(new ExprToken(ExprKind.WORD, name, null, start));
                } else if (text.startsWith("...", start)) {
                    i = start + 3;
                    out.add(new ExprToken(ExprKind.SYMBOL, "...", null, start));
                } else if (ch == '?' && i < text.length() && text.charAt(i) == '?') {
                    i++;
                    out.add(new ExprToken(ExprKind.SYMBOL, "??", null, start));
                } else if (ch==':' && i<text.length() && text.charAt(i)==':') {
                    i++;
                    out.add(new ExprToken(ExprKind.SYMBOL,"::",null,start));
                } else if (ch=='=' && i<text.length() && text.charAt(i)=='>') {
                    i++;
                    out.add(new ExprToken(ExprKind.SYMBOL,"=>",null,start));
                } else if ("()[]{}:,.!=<>|?~".indexOf(ch) >= 0) {
                    if ("!=<>".indexOf(ch) >= 0 && i < text.length() && text.charAt(i) == '=') {
                        i++;
                        if ((ch == '!' || ch == '=') && i < text.length() && text.charAt(i) == '=') i++;
                    }
                    out.add(new ExprToken(ExprKind.SYMBOL, text.substring(start, i), null, start));
                } else throw error(start, "Unsupported character in expression: '" + ch + "'");
                if (out.size() > 192) throw error(start, "Expression exceeds its token limit");
            }
            out.add(new ExprToken(ExprKind.END, "(end)", null, text.length()));
            return List.copyOf(out);
        }

        private static boolean digit(char c) { return c >= '0' && c <= '9'; }
    }

    private static Object invokeExtension(TemplateExtensions.Kind kind, String name, Expression base,
                                          List<Expression> arguments, Scope scope, Location source) {
        var ctx = scope.context;
        var entry = ctx.extensions.lookup(kind, name);
        if (entry == null) throw source.fail("Unregistered template " + kind.name().toLowerCase(java.util.Locale.ROOT) + " '" + name + "'");
        if (entry.arity() != arguments.size())
            throw source.fail("Template helper '" + name + "' expects " + entry.arity() + " explicit arguments");
        if (++ctx.helperCalls > 1_024) throw source.fail("Template render exceeds its Java helper call limit");
        ctx.step(source);
        var values = new ArrayList<Object>(arguments.size() + 1);
        if (base != null) values.add(normalizeCollectionValue(base.evaluate(scope)));
        for (var arg : arguments) values.add(normalizeCollectionValue(arg.evaluate(scope)));
        Object result;
        try { result = entry.helper().call(Collections.unmodifiableList(values)); }
        catch (RuntimeException ex) { throw source.fail("Template helper '" + name + "' failed"); }
        if (kind == TemplateExtensions.Kind.TEST && !(result instanceof Boolean))
            throw source.fail("Template test '" + name + "' must return a boolean");
        try { return copy(result, 0, ctx.helperOutput); }
        catch (RuntimeException ex) { throw source.fail("Template helper '" + name + "' returned invalid or excessive data"); }
    }

    private static Object normalizeCollectionValue(Object result) {
        return result==Missing.VALUE?null:result;
    }

    private static List<?> batch(Object input,Object widthValue,Object fill,Object keepKeys,
                                 RenderContext ctx,Location source) {
        int width=0;
        if(widthValue instanceof BigDecimal n) {
            try { width=n.intValueExact(); }
            catch(ArithmeticException ignored) { /* Report the range at the filter. */ }
        }
        if(width<1 || width>64) throw source.fail("'batch' size must be a whole number from 1 to 64");
        if(!(keepKeys instanceof Boolean preserve)) throw source.fail("'batch' preserve-keys argument must be boolean");
        if(!(input instanceof Map<?,?> || input instanceof List<?>))
            throw source.fail("'batch' expects a list or a map");
        Map<?,?> map=input instanceof Map<?,?> m?m:null;
        var values=map==null?(List<?>)input:map.values();
        int size=values.size();
        if(size==0) return List.of();

        int groups=(size+width-1)/width;
        int filled=fill==Missing.VALUE?size:groups*width;
        boolean keyed=map!=null && preserve;
        if(keyed && size!=filled) throw source.fail("'batch' cannot pad a key-preserving map; omit fill or reset keys");
        ctx.deriveCollection(groups+filled,source);
        var rows=new ArrayList<>(groups);
        if(keyed) {
            var entries=map.entrySet().iterator();
            for(int start=0;start<size;start+=width) {
                var row=new LinkedHashMap<String,Object>();
                for(int i=0;i<width && entries.hasNext();i++) {
                    var entry=entries.next();
                    row.put((String)entry.getKey(),entry.getValue());
                }
                rows.add(Collections.unmodifiableSequencedMap(row));
            }
        } else {
            var items=values.iterator();
            for(int start=0;start<size;start+=width) {
                int count=Math.min(width,filled-start);
                var row=new ArrayList<>(count);
                for(int i=0;i<count;i++) row.add(items.hasNext()?items.next():fill);
                rows.add(Collections.unmodifiableList(row));
            }
        }
        return Collections.unmodifiableList(rows);
    }

    /** Arrow syntax belongs to collection filters and tests, not generic callable values or host methods. */
    private record CollectionArrow(String value,String key,Expression body) {
        Object evaluate(Map<String,Object> bindings,Scope child,Object item,Object index,Location source) {
            child.context.step(source);
            bindings.put(value,item);
            if(key!=null) bindings.put(key,index);
            return body.evaluate(child);
        }
    }

    private static Object extremum(List<Expression> args, boolean greatest, Scope scope, Location source) {
        var ctx = scope.context;
        Object best = Missing.VALUE;
        if (args.size() == 1) {
            Object value = args.getFirst().evaluate(scope);
            Iterable<?> values;
            if (value instanceof List<?> list) values = list;
            else if (value instanceof Map<?,?> map) values = map.values();
            else return betterExtremum(best, value, greatest, ctx, source);
            for (Object candidate : values) best = betterExtremum(best, candidate, greatest, ctx, source);
        } else {
            for (Expression arg : args) best = betterExtremum(best, arg.evaluate(scope), greatest, ctx, source);
        }
        return best;
    }

    private static Object betterExtremum(Object best, Object candidate, boolean greatest,
                                         RenderContext ctx, Location source) {
        ctx.step(source);
        if (!(candidate instanceof String || candidate instanceof BigDecimal)
                || best != Missing.VALUE && best.getClass() != candidate.getClass())
            throw source.fail("min/max expect all numbers or all text");
        if (best == Missing.VALUE) return candidate;
        int order;
        if (candidate instanceof String text) {
            String other = (String) best;
            ctx.deriveText(Math.min(text.length(), other.length()), source);
            order = text.compareTo(other);
        } else {
            order = ((BigDecimal) candidate).compareTo((BigDecimal) best);
        }
        return (greatest ? order > 0 : order < 0) ? candidate : best;
    }

    private record SortItem(String mapKey,Object value,Object order) {}

    /** Evaluate a bounded key once per row rather than calling template code in the comparator. */
    private static Object sortCollection(Object input,CollectionArrow projection,Scope scope,Location source) {
        if(!(input instanceof List<?> || input instanceof Map<?,?>))
            throw source.fail("Sorting expects a list or a map");
        boolean isMap=input instanceof Map<?,?>;
        var entries=isMap ? ((Map<?,?>)input).entrySet().iterator() : null;
        var list=isMap ? null : (List<?>)input;
        int count=isMap ? ((Map<?,?>)input).size() : list.size();
        if(count>512) throw source.fail("Sorting accepts at most 512 entries");
        if(count==0) return input;
        var context=scope.context;
        context.deriveCollection(count,source);
        var parameters=projection==null ? null : new HashMap<String,Object>();
        var child=projection==null ? null : new Scope(parameters,scope,context);
        var rows=new ArrayList<SortItem>(count);
        Class<?> keyType=null;
        for(int i=0;i<count;i++) {
            var entry=isMap ? entries.next() : null;
            String name=entry==null ? null : (String)entry.getKey();
            Object value=entry==null ? list.get(i) : entry.getValue();
            Object index=projection==null || projection.key==null ? null : isMap ? name : BigDecimal.valueOf(i);
            Object key=projection==null ? value : projection.evaluate(parameters,child,value,index,source);
            if(nil(key)) key=null;
            if(key!=null) {
                if(!(key instanceof String || key instanceof BigDecimal) || keyType!=null && key.getClass()!=keyType)
                    throw source.fail("Sort keys must be all numbers or all text (nulls go last)");
                keyType=key.getClass();
            }
            rows.add(new SortItem(name,value,key));
        }
        rows.sort((a,b)->{
            context.step(source);
            Object left=a.order,right=b.order;
            if(left==null) return right==null ? 0 : 1;
            if(right==null) return -1;
            if(left instanceof String text) {
                // Charge a conservative character-work bound before comparing long common prefixes.
                String other=(String)right;
                context.deriveText(Math.min(text.length(),other.length()),source);
                return text.compareTo(other);
            }
            return ((BigDecimal)left).compareTo((BigDecimal)right);
        });
        if(isMap) {
            var ordered=new LinkedHashMap<String,Object>();
            for(var row:rows) ordered.put(row.mapKey,row.value);
            return Collections.unmodifiableSequencedMap(ordered);
        }
        var ordered=new ArrayList<>(count);
        for(var row:rows) ordered.add(row.value);
        return Collections.unmodifiableList(ordered);
    }

    private static boolean quantifyCollection(Object input, CollectionArrow arrow, boolean every,
                                              Scope scope, Location source) {
        if (!(input instanceof List<?> || input instanceof Map<?,?>))
            throw source.fail("Collection predicate expects a list or a map");
        var parameters = new HashMap<String,Object>();
        var child = new Scope(parameters, scope, scope.context);
        if (input instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++)
                if (truth(arrow.evaluate(parameters, child, list.get(i),
                        arrow.key == null ? null : BigDecimal.valueOf(i), source)) != every)
                    return !every;
        } else if (input instanceof Map<?,?> map) {
            for (var entry : map.entrySet())
                if (truth(arrow.evaluate(parameters, child, entry.getValue(), entry.getKey(), source)) != every)
                    return !every;
        }
        return every;
    }

    private static Object findCollection(Object input, CollectionArrow arrow, Scope scope, Location source) {
        var parameters = new HashMap<String,Object>();
        var child = new Scope(parameters, scope, scope.context);
        if (input instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                Object item = list.get(i);
                if (truth(arrow.evaluate(parameters, child, item, arrow.key == null ? null : BigDecimal.valueOf(i), source)))
                    return item;
            }
        } else if (input instanceof Map<?,?> map) {
            for (var entry : map.entrySet())
                if (truth(arrow.evaluate(parameters, child, entry.getValue(), entry.getKey(), source)))
                    return entry.getValue();
        } else throw source.fail("'find' expects a list or a map");
        return Missing.VALUE;
    }

    private static Object reduceCollection(Object input, String accumulator, String item, String key,
                                           Expression body, Expression initial, Scope scope, Location source) {
        if (!(input instanceof List<?> || input instanceof Map<?,?>))
            throw source.fail("'reduce' expects a list or a map");
        Object result = initial.evaluate(scope);
        var parameters = new HashMap<String,Object>();
        var child = new Scope(parameters, scope, scope.context);
        var values = input instanceof List<?> list ? list : ((Map<?,?>) input).values();
        var keys = key != null && input instanceof Map<?,?> map ? map.keySet().iterator() : null;
        int index = 0;
        for (Object value : values) {
            scope.context.step(source);
            parameters.put(accumulator, result);
            parameters.put(item, value);
            if (key != null) parameters.put(key, keys != null ? keys.next() : BigDecimal.valueOf(index));
            result = body.evaluate(child);
            index++;
        }
        return result;
    }

    private static BigDecimal round(Object value, Object precision, Object method,
                                    RenderContext ctx, Location source) {
        ctx.step(source);
        if (!(value instanceof BigDecimal number)) throw source.fail("'round' expects a number");
        int scale = Integer.MIN_VALUE;
        if (precision instanceof BigDecimal digits) {
            try { scale = digits.intValueExact(); }
            catch (ArithmeticException ignored) { /* validation below */ }
        }
        if (scale < -12 || scale > 12)
            throw source.fail("'round' precision must be a whole number from -12 to 12");
        if (!(method instanceof String name))
            throw source.fail("'round' method must be common, ceil or floor");
        var mode = switch (name) {
            case "common" -> java.math.RoundingMode.HALF_UP;
            case "ceil" -> java.math.RoundingMode.CEILING;
            case "floor" -> java.math.RoundingMode.FLOOR;
            default -> throw source.fail("'round' method must be common, ceil or floor");
        };
        return number.scale() <= scale ? number : number.setScale(scale, mode);
    }

    private static String formatValue(boolean numeric, Object value, Object setting, Object localeArg,
                                      RenderContext ctx, Location source) {
        if (++ctx.formatCalls > 1_024) throw source.fail("Template render exceeds its format call limit");
        var locale = java.util.Locale.ROOT;
        if (localeArg != Missing.VALUE) {
            if (!(localeArg instanceof String tag) || tag.length() > 35
                || !tag.matches("[a-zA-Z]{2,3}(?:-[a-zA-Z]{4})?(?:-(?:[a-zA-Z]{2}|[0-9]{3}))?"))
                throw source.fail("Expected a language tag such as 'de-DE'");
            locale = java.util.Locale.forLanguageTag(tag);
        }
        String text;
        if (numeric) {
            if (!(value instanceof BigDecimal number)) throw source.fail("'format_number' expects a number");
            int digits = 0;
            if (setting instanceof BigDecimal count) {
                try { digits = count.intValueExact(); }
                catch (ArithmeticException ex) { digits = -1; }
            } else if (setting != Missing.VALUE) digits = -1;
            if (digits < 0 || digits > 12) throw source.fail("'format_number' expects 0–12 fraction digits");
            var formatter = java.text.NumberFormat.getNumberInstance(locale);
            formatter.setRoundingMode(java.math.RoundingMode.HALF_UP);
            formatter.setMinimumFractionDigits(digits);
            formatter.setMaximumFractionDigits(digits);
            text = formatter.format(number);
        } else {
            if (!(value instanceof String input) || !input.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
                throw source.fail("'format_date' expects a calendar date in YYYY-MM-DD form");
            if (setting != Missing.VALUE && !(setting instanceof String))
                throw source.fail("'format_date' expects a text style name");
            String style = setting == Missing.VALUE ? "iso" : (String) setting;
            var format = switch (style) {
                case "iso" -> java.time.format.DateTimeFormatter.ISO_LOCAL_DATE;
                case "short" -> java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT);
                case "medium" -> java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);
                case "long" -> java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG);
                default -> throw source.fail("'format_date' style must be iso, short, medium or long");
            };
            try { text = format.withLocale(locale).format(java.time.LocalDate.parse(input)); }
            catch (java.time.DateTimeException ex) { throw source.fail("'format_date' expects a valid calendar date"); }
        }
        ctx.deriveText(text.length(), source);
        return text;
    }

    private static Object transformCollection(Object input,CollectionArrow arrow,boolean mapping,Scope scope,Location source) {
        if(!(input instanceof List<?> || input instanceof Map<?,?>))
            throw source.fail((mapping?"'map'":"'filter'")+" expects a list or a map");
        var parameters=new HashMap<String,Object>();
        var child=new Scope(parameters,scope,scope.context);
        if(input instanceof List<?> list) {
            if(list.isEmpty()) return List.of();
            var out=new ArrayList<>();
            for(int i=0;i<list.size();i++) {
                Object item=list.get(i);
                Object result=arrow.evaluate(parameters,child,item,arrow.key==null?null:BigDecimal.valueOf(i),source);
                if(!mapping && !truth(result)) continue;
                scope.context.deriveCollection(1,source);
                out.add(mapping?normalizeCollectionValue(result):item);
            }
            return Collections.unmodifiableList(out);
        }
        var map=(Map<?,?>)input;
        if(map.isEmpty()) return Map.of();
        var out=new LinkedHashMap<String,Object>();
        for(var entry:map.entrySet()) {
            String key=(String)entry.getKey(); // All model and engine maps have text keys.
            Object item=entry.getValue();
            Object result=arrow.evaluate(parameters,child,item,key,source);
            if(!mapping && !truth(result)) continue;
            scope.context.deriveCollection(1,source);
            out.put(key,mapping?normalizeCollectionValue(result):item);
        }
        return Collections.unmodifiableSequencedMap(out);
    }

    private static boolean textEdge(Object input, Object edge, boolean prefix) {
        return input instanceof String text && edge instanceof String fragment
                && (prefix ? text.startsWith(fragment) : text.endsWith(fragment));
    }

    private static boolean contains(Object needle, Object haystack, RenderContext ctx, Location loc) {
        if (needle == Missing.VALUE || nil(haystack)) return false;
        if (haystack instanceof String text) {
            if (!(needle instanceof String fragment)) return false;
            if (fragment.isEmpty()) return true;
            if (fragment.length() > text.length()) return false;
            // Keep this a bounded literal search, not an author-provided regex.
            if (text.length() > 4096) throw loc.fail("'in' text input exceeds 4096 characters");
            ctx.deriveText(text.length(),loc);
            return text.contains(fragment);
        }
        Collection<?> entries = switch (haystack) {
            case List<?> list -> list;
            case Map<?,?> map -> map.values();
            default -> throw loc.fail("'in' expects text, a list, or a map on the right");
        };
        for (Object candidate : entries) {
            ctx.step(loc);
            if (sameValue(needle,candidate)) return true;
        }
        return false;
    }

    private static boolean sameValue(Object a, Object b) {
        if (a == b) return true;
        if (a instanceof BigDecimal first && b instanceof BigDecimal second)
            return first.compareTo(second) == 0;
        if (a instanceof Map<?,?> || b instanceof Map<?,?> || a instanceof List<?> || b instanceof List<?>)
            return false; // Collections use render-local identity, not recursively compared data.
        return Objects.equals(a,b);
    }

    private static boolean compare(Object a, Object b, String op, Location loc) {
        if (a == Missing.VALUE) a = null;
        if (b == Missing.VALUE) b = null;
        if (op.equals("==") || op.equals("!=")) {
            return op.equals("==") == sameValue(a,b);
        }
        if (a == null || b == null) return false;
        int n;
        if (a instanceof BigDecimal an && b instanceof BigDecimal bn) n = an.compareTo(bn);
        else if (a instanceof String as && b instanceof String bs) n = as.compareTo(bs);
        else throw loc.fail("Order comparison expects two numbers or two strings");
        return switch (op) {
            case "<" -> n < 0;
            case ">" -> n > 0;
            case "<=" -> n <= 0;
            case ">=" -> n >= 0;
            default -> throw new IllegalStateException("Unknown comparison");
        };
    }

    private static Object mergeCollections(Object left, Object right, RenderContext ctx, Location loc) {
        if (left instanceof List<?> a && right instanceof List<?> b) {
            int size = a.size() + b.size();
            ctx.deriveCollection(size, loc);
            var result = new ArrayList<Object>(size);
            result.addAll(a);
            result.addAll(b);
            return Collections.unmodifiableList(result);
        }
        if (left instanceof Map<?, ?> a && right instanceof Map<?, ?> b) {
            // Charge for both inputs before copying, even if right-hand keys overwrite existing ones.
            ctx.deriveCollection(a.size() + b.size(), loc);
            var result = new LinkedHashMap<Object, Object>(a);
            result.putAll(b);
            return Collections.unmodifiableSequencedMap(result);
        }
        throw loc.fail("'merge' expects two lists or two maps");
    }

    private static List<?> keys(Object value, RenderContext ctx, Location loc) {
        if (value instanceof Map<?, ?> map) {
            ctx.deriveCollection(map.size(), loc);
            return List.copyOf(map.keySet());
        }
        if (value instanceof List<?> list) {
            ctx.deriveCollection(list.size(), loc);
            var result = new ArrayList<BigDecimal>(list.size());
            for (int i = 0; i < list.size(); i++) result.add(BigDecimal.valueOf(i));
            return Collections.unmodifiableList(result);
        }
        throw loc.fail("'keys' expects a list or map");
    }

    private static Object cycle(Object values, Object position, Location loc) {
        if (!(values instanceof List<?> list) || list.isEmpty())
            throw loc.fail("'cycle' expects a nonempty list");
        if (!(position instanceof BigDecimal index))
            throw loc.fail("'cycle' position must be a nonnegative whole number");
        try {
            long i=index.longValueExact();
            if(i>=0)return list.get((int)(i%list.size()));
        } catch(ArithmeticException ignored) {
            // Fractions and values outside the supported index range are not positions.
        }
        throw loc.fail("'cycle' position must be a nonnegative whole number");
    }

    private record Replacement(String from, String to) {}

    private static String replace(Object input, Object mapping, RenderContext ctx, Location loc) {
        if (!(input instanceof String source)) throw loc.fail("'replace' expects text");
        if (!(mapping instanceof Map<?, ?> map)) throw loc.fail("'replace' expects a map of placeholders");
        if (source.length() > 4096) throw loc.fail("'replace' input exceeds 4096 characters");
        if (map.size() > 32) throw loc.fail("'replace' supports at most 32 placeholders");
        if (map.isEmpty()) return source;
        var entries = new ArrayList<Replacement>(map.size());
        for (var entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String from) || from.isEmpty() || from.length() > 64)
                throw loc.fail("'replace' placeholders must be 1–64 characters");
            Object to = entry.getValue();
            if (!(nil(to) || to instanceof String || to instanceof Boolean || to instanceof BigDecimal))
                throw loc.fail("'replace' values must be scalar");
            entries.add(new Replacement(from, string(to, loc)));
        }
        // Literal, single pass. Try longer overlapping needles first; never scan emitted text.
        entries.sort((a, b) -> Integer.compare(b.from.length(), a.from.length()));
        var rules = entries.toArray(Replacement[]::new);
        StringBuilder out = null;
        int unchanged = 0;
        for (int i = 0; i < source.length();) {
            Replacement match = null;
            for (Replacement rule : rules) {
                ctx.scanReplacements(1, loc);
                if (rule.from.charAt(0) != source.charAt(i)) continue;
                ctx.scanReplacements(rule.from.length(), loc);
                if (source.startsWith(rule.from, i)) {
                    match = rule;
                    break;
                }
            }
            if (match == null) {
                i++;
                continue;
            }
            ctx.deriveText(i - unchanged + match.to.length(), loc);
            if (out == null) out = new StringBuilder(source.length());
            out.append(source, unchanged, i).append(match.to);
            i += match.from.length();
            unchanged = i;
        }
        if (out == null) return source;
        ctx.deriveText(source.length() - unchanged, loc);
        return out.append(source, unchanged, source.length()).toString();
    }

    private static String joinSeparator(Object value, Location loc) {
        if (value instanceof String text) return text;
        throw loc.fail("'join' separators must be text");
    }

    private static String join(Object data, String separator, String closing, RenderContext ctx, Location loc) {
        if (nil(data)) return "";
        Collection<?> entries = switch (data) {
            case List<?> list -> list;
            case Map<?, ?> map -> map.values();
            default -> List.of(data);
        };
        ctx.deriveCollection(entries.size(), loc);
        var out = new StringBuilder();
        var values = entries.iterator();
        int remaining = entries.size();
        while (values.hasNext()) {
            String text = string(values.next(), loc);
            ctx.deriveText(text.length(), loc);
            out.append(text);
            if (values.hasNext()) {
                // Next item is the final one when this separator follows the second-to-last item.
                String glue = --remaining == 1 ? closing : separator;
                ctx.deriveText(glue.length(), loc);
                out.append(glue);
            }
        }
        return out.toString();
    }

    private static int splitLimit(Object value, Location loc) {
        if (value instanceof BigDecimal number) {
            try { return number.intValueExact(); }
            catch (ArithmeticException ignored) { /* issue a source-located validation error below */ }
        }
        throw loc.fail("'split' limit must be a 32-bit whole number");
    }

    private static List<String> split(Object input, Object separator, Integer limit, RenderContext ctx, Location loc) {
        if (!(separator instanceof String delimiter) || delimiter.length() > 64)
            throw loc.fail("'split' delimiter must be text of at most 64 UTF-16 units");
        if (delimiter.isEmpty() && limit != null && limit < 1)
            throw loc.fail("'split' chunk size must be positive for an empty delimiter");
        if (nil(input)) return List.of();
        if (!(input instanceof String text)) throw loc.fail("'split' expects text");
        ctx.deriveText(text.length(), loc);
        var parts = new ArrayList<String>();
        if (delimiter.isEmpty()) {
            int width = limit == null ? 1 : limit;
            int remaining = text.codePointCount(0, text.length());
            for (int at = 0; remaining > 0;) {
                int count = Math.min(width, remaining);
                ctx.deriveCollection(1, loc);
                int end = text.offsetByCodePoints(at, count);
                parts.add(text.substring(at, end));
                at = end;
                remaining -= count;
            }
        } else {
            int maxParts = limit == null || limit < 0 ? Integer.MAX_VALUE : Math.max(1, limit);
            int at = 0;
            while (parts.size() < maxParts - 1) {
                int next = text.indexOf(delimiter, at);
                if (next < 0) break;
                ctx.deriveCollection(1, loc);
                parts.add(text.substring(at, next));
                at = next + delimiter.length();
            }
            ctx.deriveCollection(1, loc);
            parts.add(text.substring(at));
            if (limit != null && limit < 0) {
                int end = Math.max(0, parts.size() + limit);
                parts.subList(end, parts.size()).clear();
            }
        }
        return Collections.unmodifiableList(parts);
    }

    private static Object slice(Object input, Object startValue, Object lengthValue, RenderContext ctx, Location loc) {
        int start = sliceIndex(startValue,"start",loc);
        Integer length = lengthValue == null ? null : sliceIndex(lengthValue,"length",loc);
        if (nil(input)) return List.of();
        int size = switch (input) {
            case List<?> list -> list.size();
            case Map<?,?> map -> map.size();
            case String text -> {
                ctx.deriveText(text.length(),loc);
                yield text.codePointCount(0,text.length());
            }
            default -> throw loc.fail("'slice' expects text, a list, or a map");
        };
        int from = start < 0 ? Math.max(0,size+start) : Math.min(size,start);
        int to = length == null ? size : length < 0 ? Math.max(from,size+length)
                : from+(int)Math.min((long)size-from,(long)length);
        if (input instanceof String text) {
            int begin = text.offsetByCodePoints(0,from);
            return text.substring(begin,text.offsetByCodePoints(begin,to-from));
        }
        ctx.deriveCollection(to-from,loc);
        if (input instanceof List<?> list) {
            if (from==to) return List.of();
            return Collections.unmodifiableList(new ArrayList<>(list.subList(from,to)));
        }
        if (from==to) return Map.of();
        var result = new LinkedHashMap<>();
        int at = 0;
        var entries = ((Map<?,?>)input).entrySet().iterator();
        while (at < to && entries.hasNext()) {
            ctx.step(loc);
            var entry = entries.next();
            if (at++>=from) result.put(entry.getKey(),entry.getValue());
        }
        return Collections.unmodifiableSequencedMap(result);
    }

    private static int sliceIndex(Object value, String argument, Location loc) {
        if (value instanceof BigDecimal number) {
            try { return number.intValueExact(); }
            catch (ArithmeticException ignored) { /* issue a source-located validation error below */ }
        }
        throw loc.fail("'slice' "+argument+" must be a 32-bit whole number");
    }

    private static Object endpoint(String name, Object data, RenderContext ctx, Location loc) {
        boolean first = name.equals("first");
        if (nil(data)) return Missing.VALUE;
        return switch (data) {
            case List<?> list -> list.isEmpty() ? Missing.VALUE : first ? list.getFirst() : list.getLast();
            case SequencedMap<?, ?> map -> {
                var entry = first ? map.firstEntry() : map.lastEntry();
                yield entry == null ? Missing.VALUE : entry.getValue();
            }
            case Map<?, ?> map -> {
                // Some engine-authored metadata is small and not sequenced; bound its tail scan.
                if (map.isEmpty()) yield Missing.VALUE;
                var values = map.values();
                if (first) yield values.iterator().next();
                ctx.deriveCollection(values.size(), loc);
                Object last = Missing.VALUE;
                for (Object value : values) last = value;
                yield last;
            }
            case String text -> {
                if (text.isEmpty()) yield Missing.VALUE;
                int cp = first ? text.codePointAt(0) : text.codePointBefore(text.length());
                yield Character.toString(cp);
            }
            default -> throw loc.fail("'" + name + "' expects text, a list, or a map");
        };
    }

    private static List<Object> column(Object input, Object field, RenderContext ctx, Location loc) {
        if (!(field instanceof String name) || name.length() > 256)
            throw loc.fail("'column' expects a field name of at most 256 characters");
        if (nil(input)) return List.of();
        Collection<?> rows = switch (input) {
            case List<?> list -> list;
            case Map<?, ?> map -> map.values();
            default -> throw loc.fail("'column' expects a list or a map of rows");
        };
        var out = new ArrayList<Object>();
        for (Object value : rows) {
            ctx.step(loc);
            if (!(value instanceof Map<?, ?> row) || !row.containsKey(name)) continue;
            ctx.deriveCollection(1, loc);
            out.add(row.get(name));
        }
        // List.copyOf rejects explicit nulls, which must survive projection.
        return Collections.unmodifiableList(out);
    }

    private static Object reverse(Object data, RenderContext ctx, Location loc) {
        if (nil(data)) return Missing.VALUE;
        return switch (data) {
            case List<?> list -> {
                ctx.deriveCollection(list.size(), loc);
                yield Collections.unmodifiableList(new ArrayList<>(list.reversed()));
            }
            case SequencedMap<?, ?> map -> {
                ctx.deriveCollection(map.size(), loc);
                yield Collections.unmodifiableSequencedMap(new LinkedHashMap<>(map.reversed()));
            }
            case Map<?, ?> map -> {
                // Small engine-authored maps may not implement SequencedMap.
                ctx.deriveCollection(2 * map.size(), loc);
                yield Collections.unmodifiableSequencedMap(
                        new LinkedHashMap<>(new LinkedHashMap<>(map).reversed()));
            }
            case String text -> {
                ctx.deriveText(text.length(), loc);
                yield new StringBuilder(text).reverse().toString();
            }
            default -> throw loc.fail("'reverse' expects text, a list, or a map");
        };
    }

    private static String trim(Object data, Object mask, Object side, RenderContext ctx, Location loc) {
        String input = string(data == Missing.VALUE ? null : data, loc);
        if (input.length() > 4096) throw loc.fail("Text exceeds the filter input limit");
        if (!(side instanceof String direction) || !List.of("both", "left", "right").contains(direction))
            throw loc.fail("'trim' side must be 'both', 'left', or 'right'");
        String characters = null;
        if (mask != null) {
            if (!(mask instanceof String text) || text.length() > 64)
                throw loc.fail("'trim' character set must be null or text of at most 64 UTF-16 units");
            characters = text;
        }
        ctx.deriveText(input.length(), loc);
        int start = 0, end = input.length();
        if (!direction.equals("right")) {
            while (start < end) {
                int cp = input.codePointAt(start);
                if (!shouldTrim(cp, characters)) break;
                start += Character.charCount(cp);
            }
        }
        if (!direction.equals("left")) {
            while (end > start) {
                int cp = input.codePointBefore(end);
                if (!shouldTrim(cp, characters)) break;
                end -= Character.charCount(cp);
            }
        }
        return input.substring(start, end);
    }

    private static boolean shouldTrim(int codePoint, String characters) {
        return characters == null ? Character.isWhitespace(codePoint) : characters.indexOf(codePoint) >= 0;
    }

    private static Object unaryFilter(String name, Object data, RenderContext ctx, Location loc) {
        if (name.equals("keys")) return keys(data, ctx, loc);
        if (name.equals("first") || name.equals("last")) return endpoint(name, data, ctx, loc);
        if (name.equals("reverse")) return reverse(data, ctx, loc);
        if (data == Missing.VALUE) data = null;
        if (name.equals("length")) {
            int size = switch (data) {
                case null -> 0;
                case String s -> {
                    ctx.deriveText(s.length(), loc);
                    yield s.codePointCount(0, s.length());
                }
                case Map<?, ?> map -> map.size();
                case List<?> list -> list.size();
                default -> throw loc.fail("'length' expects text or a collection");
            };
            return BigDecimal.valueOf(size);
        }
        String s = string(data, loc);
        if (s.length() > 4096) throw loc.fail("Text exceeds the filter input limit");
        return switch (name) {
            case "upper" -> s.toUpperCase(Locale.ROOT);
            case "lower" -> s.toLowerCase(Locale.ROOT);
            default -> throw new IllegalStateException("Unknown filter");
        };
    }
}
