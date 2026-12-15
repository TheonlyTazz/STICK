package dev.stick.client;

import dev.stick.StickPreferences;

import dev.stick.validation.NativeSlotStructure;
import dev.stick.validation.RangeSpec;
import dev.stick.validation.RenderedKeys;

import dev.stick.style.StyleSheet;
import dev.stick.template.TemplateEngine.InspectedView;
import dev.stick.template.TemplateEngine.Node;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2i;
import java.util.*;
import java.util.function.Consumer;

final class StickScreen extends Screen {
    private static final Set<String> TAGS = Set.of("screen","panel","row","column","text","text-field","range-field",
            "button","item-icon","scroll-list","widget","spacer","menu-slot");
    private static final Set<String> LEAVES = Set.of("text","text-field","range-field","item-icon","spacer","widget","menu-slot");
    private static final int FOCUS = 0xffffd479;
    private static final int MAX_NODES = 1024;
    private static final int INACTIVE_POINTER=-10000;
    private final StickUi.Definition definition;
    private final StickUi.Controller controller;
    private final Screen parent;
    private final StickContainerScreen<?> menuHost;
    private Assets.Bundle deferredMenuAssets;
    private record Chrome(int title,int side,int footer,int grip,int closeWidth) {}
    private static final Chrome GLASS=new Chrome(19,3,11,10,20);
    private static final Chrome INVENTORY=new Chrome(15,3,8,8,16);
    private Chrome chrome() { return isInventory()?INVENTORY:GLASS; }
    private boolean isInventory() {
        return windowOptions!=null && windowOptions.theme()==StickUi.WindowTheme.INVENTORY;
    }
    private static final Node WINDOW_VIEWPORT=new Node("stick-window-viewport",Map.of("scrollbar","true"),List.of(),"");
    private final StickUi.WindowOptions windowOptions;
    private final boolean modal;
    private WindowGeometry.Bounds frame;
    private FrameGrab frameGrab;
    private boolean titleClickReady;
    private boolean frameDragged;
    private WidgetKey storedModalFocus;
    private record FrameGrab(WindowGeometry.Bounds initial,double x,double y,boolean resize) {}
    private final Map<WidgetKey, AbstractWidget> widgets = new LinkedHashMap<>();
    private final Map<AbstractWidget, Box> widgetBoxes = new IdentityHashMap<>();
    private record HelpText(String text,Tooltip tooltip,boolean authored) {}
    private final Map<AbstractWidget,HelpText> tooltipText = new IdentityHashMap<>();
    private AbstractWidget hoverHelp,timedHelp;
    private long helpSince;
    private boolean nativeSlotHovered;
    private HelpPlacement.Rect helpSurface;
    private static final long HELP_DELAY_MS=380;
    private final Map<WidgetKey,Integer> scroll = new HashMap<>();
    private final SubmitKeys submitKeys = new SubmitKeys();
    private boolean viewValid = true;
    private Map<WidgetKey,ScrollViewport> scrollWindows=Map.of();
    private final SequencedMap<WidgetKey,BarTarget> scrollBars=new LinkedHashMap<>();
    private BarGrab barGrab;
    private WidgetKey pendingFocus;
    private final FocusRequest focusRequest=new FocusRequest();
    private boolean manualScroll;
    private final WheelScroll wheelScroll=new WheelScroll();
    private boolean keepParentPause;
    private record ListFocus(WidgetKey key,List<WidgetKey> viewports) {
        boolean matches(ListFocus other) {
            return other!=null && key.equals(other.key) && viewports.equals(other.viewports);
        }
    }
    private boolean renderingView;
    private final Map<String, ItemStack> icons = new HashMap<>();
    // Width and language are fixed for most repeated measures within one rebuild.
    private final Map<Node,WrappedText> wrapping = new IdentityHashMap<>();
    private Assets.Bundle bundle;
    private Box root;
    private Language layoutLanguage;
    private String error = "";
    private Map<String,ReloadProbe.Digest> observed = Map.of();
    private final ReloadProbe reloadProbe;
    private boolean dirty, pending, frameDirty;
    private Node lastView;
    private InspectedView inspectionSources;
    private final StickInspector inspector=new StickInspector();
    private InspectPaint menuInspection;
    private int ticks;
    private record Rect(int x,int y,int w,int h) {
        boolean contains(double a,double b) {return a>=x && b>=y && a<x+w && b<y+h;}
        boolean encloses(Rect r) {return r.x>=x && r.y>=y && r.x+r.w<=x+w && r.y+r.h<=y+h;}
    }
    private record Box(Node node, WidgetKey key, Rect bounds, StyleSheet.Element selectors,
                       Map<String,String> css, String visualText, WrappedText wrapped, Box parent, List<Box> children) {}
    private record WrappedText(int width, int step, int reserve, int lineBox, int glyphOffset,
                               List<FormattedCharSequence> lines, List<FormattedText> logicalLines, boolean clipped) {}
    private record BarTarget(Rect track,Rect hit,ScrollBar geometry) {}
    private record BarGrab(WidgetKey key,double offsetInThumb) {}
    private record PaintState(StyleSheet style, StyleSheet.InputSelectors input,
                              Set<WidgetKey> focusWithin, List<StyleSheet.Element> path, InspectPaint inspect) {}
    private static final class InspectPaint {
        final List<StickInspector.Target> targets=new ArrayList<>();
        final Map<WidgetKey,Integer> tabOrder=new HashMap<>();
        StickInspector.Bounds clip;
        StickInspector.Target focusedControl;
        InspectPaint(int width,int height,Map<WidgetKey,AbstractWidget> widgets) {
            clip=new StickInspector.Bounds(0,0,width,height);
            int next=0;
            for(var entry:widgets.entrySet()) if(entry.getValue().active) tabOrder.put(entry.getKey(),++next);
        }
    }

    StickScreen(StickUi.Definition definition, StickUi.Controller controller, Screen parent) {
        this(definition,controller,parent,null,false);
    }

    StickScreen(StickUi.Definition definition, StickUi.Controller controller, Screen parent,
                StickUi.WindowOptions windowOptions,boolean modal) {
        this(definition,controller,parent,windowOptions,modal,null);
    }

    StickScreen(StickUi.Definition definition,StickUi.Controller controller,Screen parent,
                StickUi.WindowOptions windowOptions,boolean modal,StickContainerScreen<?> menuHost) {
        super(definition.title());
        this.definition = definition; this.controller = controller; this.parent = parent;
        this.menuHost=menuHost;
        this.windowOptions=windowOptions;
        this.modal=modal;
        this.reloadProbe=new ReloadProbe(definition.template(),definition.stylesheet());
    }

    int modalDepth() { return modal && parent instanceof StickScreen stack ? 1+stack.modalDepth() : 0; }

    void suspendForModal() {
        var box=getFocused() instanceof AbstractWidget control ? widgetBoxes.get(control) : null;
        storedModalFocus=box==null?null:box.key;
    }

    void inheritModalKeys(StickScreen previous) { submitKeys.inheritHeld(previous.submitKeys); }

    private void reactivateParent(WidgetKey preferred) {
        if (parent instanceof StickScreen stack) {
            var original=stack.storedModalFocus;
            stack.storedModalFocus=null;
            if(preferred!=null) stack.focusRequest.take();
            stack.invalidateView();
            if(stack.updateView()) ModalReturnFocus.restore(preferred,original,key->stack.viewValid && stack.focusByKey(key));
        }
    }

    private boolean focusByKey(WidgetKey key) {
        var widget=widgets.get(key);
        return widget!=null && focusChoice(widgetBoxes.get(widget));
    }

    @Override protected void init() {
        if (bundle == null) {
            var resources = Minecraft.getInstance().getResourceManager();
            Assets.Bundle attempted=null;
            try {
                attempted=Assets.load(resources,definition);
                install(attempted);
            } catch (RuntimeException e) {
                try { install(Assets.packaged(resources,definition)); }
                catch (RuntimeException ignored) { /* Render a useful error even when packaged assets are invalid. */ }
                rememberFailure(attempted,e);
            }
        } else invalidateView();
    }

    /** A host viewport/GUI scale change is geometry, not a fresh screen or a model change. */
    @Override public void resize(int width,int height) {
        if(bundle==null || lastView==null) {
            super.resize(width,height);
            return;
        }
        var focused=getFocused() instanceof AbstractWidget control && control.active && control.visible
                ? widgetBoxes.get(control) : null;
        WidgetKey restore=focused!=null && focused.key.authored() && !focusRequest.hasPending()
                && Minecraft.getInstance().screen==this ? focused.key : null;
        this.width=width;
        this.height=height;
        // A gesture begun in the previous coordinate space must not resume after resizing.
        cancelPointerGesture();
        frameDirty=true;
        if(updateView() && restore!=null && getFocused()==null) {
            var widget=widgets.get(restore);
            var target=widgetBoxes.get(widget);
            if(target!=null && widget.active) revealFocus(target,target,true);
        }
    }

    void prepareMenu() { updateView(); }

    @Override public void tick() {
        if (menuHost!=null && menuHost.deferLayout()) return;
        if(deferredMenuAssets!=null) {
            var ready=deferredMenuAssets;
            deferredMenuAssets=null;
            try {install(ready);}
            catch(RuntimeException e) {rememberFailure(ready,e);}
        }
        var language=Language.getInstance();
        if(layoutLanguage!=language) {
            layoutLanguage=language;
            invalidateView();
        }
        boolean valid=updateView();
        var requested=focusRequest.take();
        if (valid && requested != null) {
            if (requested instanceof FocusRequest.Target named) {
                var widget=widgets.get(named.widget());
                if (widget!=null && widget.active) {
                    Box target=widgetBoxes.get(widget);
                    Box region=named.region()==null ? null : focusRegion(target,named.region());
                    if (region==null || !revealFocus(target,region)) focusChoice(target);
                }
            } else if (requested==FocusRequest.FirstInvalid.FIELD) {
                focusFirstInvalidField();
            }
        }
        if (++ticks % 10 == 0 && Assets.watchEnabled() && !pending) pollReload();
    }

    private boolean updateView() {
        if (dirty && bundle != null) {
            dirty=false;
            var anchor=keyboardListFocus();
            var neighbors=anchor!=null && getFocused() instanceof ActionButton action
                    ? listActions(widgetBoxes.get(action)) : List.<WidgetKey>of();
            manualScroll=false;
            try {
                renderView(bundle);
                viewValid=true;
                if(anchor!=null && getFocused()==null) {
                    var current=widgets.get(anchor.key);
                    var box=widgetBoxes.get(current);
                    if(current!=null && current.active) {
                        if(anchor.matches(listFocus(box))) revealFocus(box,box,true);
                    } else if (ListFocusFallback.restore(neighbors,anchor.key,key->{
                        var candidate=widgets.get(key);
                        if (!(candidate instanceof ActionButton) || !candidate.active) return false;
                        var next=widgetBoxes.get(candidate);
                        var list=listFocus(next);
                        return list!=null && anchor.viewports.equals(list.viewports)
                                && revealFocus(next,next,true);
                    })) submitKeys.blockHeldForFocusHandoff();
                }
            } catch (RuntimeException e) {
                viewValid=false;
                error=compact(e);
            }
        }
        if (frameDirty && bundle!=null && lastView!=null) {
            frameDirty=false;
            manualScroll=false;
            try {rebuild(lastView,bundle.style(),inspectionSources);}
            catch (RuntimeException e) {error=compact(e);}
        }
        return viewValid && bundle!=null;
    }

    private ListFocus keyboardListFocus() {
        var client=Minecraft.getInstance();
        if(manualScroll || frameDirty || pendingFocus!=null || focusRequest.hasPending() || !viewValid
                || client.screen!=(menuHost==null?this:menuHost) || !client.getLastInputType().isKeyboard()
                || !(getFocused() instanceof AbstractWidget control) || !control.active || !control.visible) return null;
        return listFocus(widgetBoxes.get(control));
    }

    private List<WidgetKey> listActions(Box focused) {
        Box list=containingList(focused);
        if(list==null) return List.of();
        var actions=new ArrayList<Box>();
        collectActions(list,list,actions);
        return actions.stream().map(box->box.key).filter(WidgetKey::authored).toList();
    }

    private ListFocus listFocus(Box box) {
        if(box==null || !box.key.authored()) return null;
        var viewports=new ArrayList<WidgetKey>();
        boolean inList=false;
        for(Box at=box.parent;at!=null;at=at.parent) {
            if(!scrollWindows.containsKey(at.key)) continue;
            viewports.add(at.key);
            if(at.node.tag().equals("scroll-list")) {
                if(!at.key.authored()) return null;
                inList=true;
            }
        }
        return inList?new ListFocus(box.key,List.copyOf(viewports)):null;
    }

    void invalidateView() { dirty = true; }

    boolean requestFocus(String authoredKey,String regionKey) {
        if (renderingView || !focusRequest.set(authoredKey,regionKey)) return false;
        invalidateView();
        return true;
    }

    boolean requestFirstInvalidFieldFocus() {
        if (renderingView) return false;
        focusRequest.firstInvalid();
        invalidateView();
        return true;
    }

    private void focusFirstInvalidField() {
        // Snapshot authored preorder: revealing an off-screen control can rebuild the widget map.
        for (var widget:List.copyOf(widgets.values())) {
            if (!(widget instanceof StickEditBox) || !widget.active) continue;
            Box box=widgetBoxes.get(widget);
            if (box==null || !WidgetTextKeys.hasFieldError(box.node.attrs())) continue;
            if (focusChoice(box) || !viewValid) return;
        }
    }

    private void renderView(Assets.Bundle candidate) {
        renderingView = true;
        try {
            var model=controller.view().get();
            var helpers=controller.templateExtensions();
            var traced=StickInspector.available()?candidate.templates().renderInspected(definition.template(),model,helpers):null;
            var rendered=traced==null?candidate.templates().render(definition.template(),model,helpers):traced.root();
            rebuild(rendered,candidate.style(),traced);
            inspectionSources=traced;
            lastView=rendered;
            frameDirty=false;
        } finally { renderingView = false; }
    }

    private void pollReload() {
        pending = true;
        var client=Minecraft.getInstance();
        var resources=client.getResourceManager();
        var prev=reloadProbe.keys(bundle==null ? Set.of() : bundle.requested());
        var previous=observed;
        Thread.ofVirtual().name("stick-assets").start(() -> {
            var next=Assets.fingerprint(resources,prev);
            Assets.Bundle replacement=null;
            RuntimeException problem=null;
            if (!next.equals(previous)) {
                try {replacement=Assets.load(resources,definition);}
                catch(RuntimeException e) {problem=e;}
            }
            var ready=replacement;
            var failure=problem;
            client.execute(() -> {
                pending=false;
                if (client.screen != (menuHost==null?this:menuHost) || next.equals(previous)) return;
                observed=next;
                if(failure!=null) { rememberFailure(ready,failure); return; }
                if (menuHost!=null && menuHost.deferLayout()) {deferredMenuAssets=ready;return;}
                try {install(ready);}
                catch(RuntimeException e) {rememberFailure(ready,e);}
            });
        });
    }

    void reloadAssets() {
        Assets.Bundle attempted=null;
        try {
            attempted=Assets.load(Minecraft.getInstance().getResourceManager(),definition);
            install(attempted);
        } catch(RuntimeException e) {rememberFailure(attempted,e);}
    }

    private void rememberFailure(Assets.Bundle attempted, RuntimeException error) {
        if(attempted!=null) reloadProbe.failed(attempted.requested());
        this.error=compact(error);
    }

    private void install(Assets.Bundle candidate) {
        renderView(candidate);
        bundle=candidate;
        viewValid=true;
        reloadProbe.accepted();
        if (Assets.watchEnabled()) observed=ReloadProbe.loaded(candidate.sources());
        error="";
    }

    private void validate(Node node,int[] count,RenderedKeys keys,boolean inScroll,
                          dev.stick.template.TemplateEngine.InspectedView traced) {
        try {
            validateWidget(node,count);
            if (node.tag().equals("menu-slot")) {
                var problem=NativeSlotStructure.inspect(inScroll,node.attrs().get("disabled"));
                if (problem!=null) throw new IllegalArgumentException(problem.description());
            }
        } catch(IllegalArgumentException error) {
            throw WidgetDiagnostics.at(definition.template(),node,traced==null?null:traced.sourceOf(node),
                traced==null?null:traced.invocationOf(node),error);
        }
        var issue=keys.add(node);
        if(issue!=null) throw WidgetDiagnostics.key(definition.template(),node,traced,issue);
        boolean scrollDescendant=inScroll || node.tag().equals("scroll-list");
        for(var child:node.children()) validate(child,count,keys,scrollDescendant,traced);
    }

    private void validateWidget(Node node,int[] count) {
        if (++count[0] > MAX_NODES) throw new IllegalArgumentException("Screen exceeds " + MAX_NODES + " widgets");
        if (!TAGS.contains(node.tag())) throw new IllegalArgumentException("Unknown widget: "+node.tag());
        if (LEAVES.contains(node.tag()) && !node.children().isEmpty())
            throw new IllegalArgumentException(node.tag()+" cannot contain other widgets");
        var a=node.attrs();
        WidgetTextKeys.validate(node.tag(),a,node.text(),!node.children().isEmpty());
        TextWrap.lineLimit(node.tag(),a);
        ScrollBar.enabled(node.tag(),a);
        if(node.tag().equals("menu-slot")) {
            if(menuHost==null) throw new IllegalArgumentException("menu-slot requires a StickContainerScreen.");
            WidgetDiagnostics.require(node,"bind",menuHost.slotNames(),"the native menu's slot bindings");
        }
        if (node.tag().equals("text-field") || node.tag().equals("range-field"))
            WidgetDiagnostics.require(node,"model",controller.inputs().keySet(),"Controller.inputs");
        if (node.tag().equals("range-field")) RangeSpec.read(a);
        if(a.containsKey("submit") && (!node.tag().equals("text-field")
                || a.get("submit").isBlank() || a.get("submit").length()>160))
            throw new IllegalArgumentException("'submit' on a text field must be an explicit button key");
        if(node.tag().equals("button"))
            WidgetDiagnostics.require(node,"action",controller.actions().keySet(),"Controller.actions");
        if(node.tag().equals("widget")) {
            WidgetDiagnostics.require(node,"type",controller.customWidgets().keySet(),"Controller.customWidgets");
            if(a.containsKey("action"))
                WidgetDiagnostics.require(node,"action",controller.actions().keySet(),"Controller.actions");
        }
    }

    private void rebuild(Node node, StyleSheet style, dev.stick.template.TemplateEngine.InspectedView traced) {
        validate(node,new int[]{0},new RenderedKeys(),false,traced);
        int avail=Math.max(1,width-16);
        var css=style.resolve(List.of(element(node,Set.of())));
        int w=Math.min(avail,Math.max(1,size(css,"width",avail,Math.min(352,avail))));
        var windows = new HashMap<WidgetKey,ScrollViewport>();
        Box layout;
        try {
            if (menuHost!=null) {
                if (menuHost.layoutLeft()<0 || menuHost.layoutTop()<0)
                    throw new IllegalArgumentException("Window too small for this menu; reduce Minecraft GUI scale");
                layout=place(node,style,List.of(),null,"root",menuHost.layoutLeft(),menuHost.layoutTop(),
                    menuHost.layoutWidth(),menuHost.layoutHeight(),0,windows);
            } else if (windowOptions==null) {
                int h=measure(node, style, List.of(), w, height, 0);
                layout=place(node,style,List.of(),null,"root",(width-w)/2,Math.max(8,(height-h)/2),w,h,0,windows);
            } else layout=placeInWindow(node,style,windows);
        } finally {
            wrapping.clear();
        }
        Map<String,MenuPlacements.Point> nativeLayout=null;
        if(menuHost!=null) {
            var sockets=new ArrayList<Box>();
            var controls=new ArrayList<Box>();
            collectMenuGeometry(layout,sockets,controls);
            try {
                nativeLayout=MenuPlacements.prepare(menuHost.slotNames(),menuArea(layout),
                    sockets.stream().map(box->new MenuPlacements.Socket(box.node.attrs().get("bind"),menuArea(box))).toList(),
                    controls.stream().map(StickScreen::menuArea).toList());
            } catch(MenuPlacements.InvalidSocket failure) {
                var socket=sockets.get(failure.socketIndex).node;
                Node related=switch(failure.problem) {
                    case SLOT_OVERLAP -> sockets.get(failure.relatedIndex).node;
                    case CONTROL_OVERLAP -> controls.get(failure.relatedIndex).node;
                    default -> null;
                };
                throw WidgetDiagnostics.menuGeometry(definition.template(),socket,related,traced,failure);
            }
        }
        layoutLanguage=Language.getInstance();
        scrollWindows=Map.copyOf(windows);
        scroll.keySet().retainAll(windows.keySet());
        var focus=getFocused();
        var prev = new LinkedHashMap<>(widgets);
        clearWidgets();
        widgets.clear();
        widgetBoxes.clear();
        scrollBars.clear();
        root=layout;
        installWidgets(layout,style,prev,new Rect(0,0,width,height));
        tooltipText.keySet().retainAll(widgetBoxes.keySet());
        helpSurface=frame==null?helpRect(root.bounds):new HelpPlacement.Rect(frame.x(),frame.y(),frame.width(),frame.height());
        if(!tooltipText.isEmpty()) {
            // Reserve any visible widget extending past its authored panel, too.
            for(var entry:widgetBoxes.entrySet()) if(entry.getKey().visible)
                helpSurface=helpSurface.union(helpRect(entry.getValue().bounds));
        }
        var requested = pendingFocus == null ? null : widgets.get(pendingFocus);
        pendingFocus = null;
        if (requested != null && requested.visible && requested.active) setFocused(requested);
        else if (focus instanceof AbstractWidget aw && aw.visible && aw.active && widgets.containsValue(aw)) setFocused(aw);
        else clearFocus();
        if (icons.size()>256) icons.clear();
        if(nativeLayout!=null) menuHost.commitPlacements(nativeLayout);
    }

    private static MenuPlacements.Area menuArea(Box box) {
        var r=box.bounds;
        return new MenuPlacements.Area(r.x,r.y,r.w,r.h);
    }

    private static void collectMenuGeometry(Box box,List<Box> sockets,List<Box> controls) {
        String tag=box.node.tag();
        if(tag.equals("menu-slot")) {
            sockets.add(box);
        } else if(tag.equals("text-field") || tag.equals("range-field") || tag.equals("button") || tag.equals("widget") && box.node.attrs().containsKey("action")) {
            controls.add(box);
        }
        for(var child:box.children) collectMenuGeometry(child,sockets,controls);
    }

    private Box placeInWindow(Node node,StyleSheet style,Map<WidgetKey,ScrollViewport> windows) {
        int minW=windowOptions.minWidth(),minH=windowOptions.minHeight();
        var bounds=frame==null
            ? WindowGeometry.centered(windowOptions.width(),windowOptions.height(),minW,minH,width,height)
            : WindowGeometry.fit(frame,minW,minH,width,height);
        var c=chrome();
        int x=bounds.x()+c.side,y=bounds.y()+c.title;
        int viewWidth=Math.max(1,bounds.width()-2*c.side);
        int viewHeight=Math.max(1,bounds.height()-c.title-c.footer);
        var key=WidgetKey.of(null,"window-viewport");
        int gutter=ScrollBar.gutter(true,viewWidth);
        int contentWidth=Math.max(1,viewWidth-gutter);
        WindowColumn.Plan column=windowColumn(node,style,contentWidth,viewHeight);
        int contentHeight=column==null
            ? measure(node,style,List.of(),contentWidth,viewHeight,0) : column.contentHeight();
        var scrollView=new ScrollViewport(y,viewHeight,scroll.getOrDefault(key,0),Math.max(0,contentHeight-viewHeight));
        windows.put(key,scrollView);
        if (scrollView.offset()==0) scroll.remove(key); else scroll.put(key,scrollView.offset());
        var children=new ArrayList<Box>(1);
        var shell=new Box(WINDOW_VIEWPORT,key,new Rect(x,y,viewWidth,viewHeight),
            element(WINDOW_VIEWPORT,Set.of()),Map.of(),"",null,null,children);
        children.add(place(node,style,List.of(),shell,"root",x,y-scrollView.offset(),
            contentWidth,contentHeight,0,windows,column));
        frame=bounds;
        return shell;
    }

    private WindowColumn.Plan windowColumn(Node root,StyleSheet style,int width,int viewport) {
        if(!root.tag().equals("panel")) return null;
        var ps=List.of(element(root,Set.of()));
        var css=style.resolve(ps);
        if(!css.getOrDefault("height","auto").equals("auto") || css.containsKey("max-height")) return null;
        var ns=root.children();
        int fill=-1;
        Map<String,String> fillStyle=Map.of();
        for(int i=0;i<ns.size();i++) {
            var c=ns.get(i);
            if(!c.tag().equals("scroll-list")) continue;
            var cs=style.resolve(path(ps,element(c,Set.of())));
            if(!cs.getOrDefault("height","auto").equals("fill")) continue;
            if(fill!=-1) return null; // Multiple fill lists retain ordinary natural layout.
            fill=i;
            fillStyle=cs;
        }
        if(fill==-1) return null;
        int[] p=insets(css);
        int inner=Math.max(1,width-p[1]-p[3]);
        int gap=px(css.get("gap"),0,2);
        int[] heights=new int[ns.size()];
        for(int i=0;i<ns.size();i++) {
            if(i==fill) continue;
            var c=ns.get(i);
            heights[i]=measure(c,style,ps,columnWidth(c,style,ps,inner),viewport,1);
        }
        return WindowColumn.fit(viewport,p[0]+p[2],gap,heights,fill,
            px(fillStyle.get("min-height"),viewport,20),px(fillStyle.get("max-height"),viewport,16384),
            px(css.get("min-height"),viewport,0));
    }

    private static StyleSheet.Element element(Node n, Set<String> states) {
        var attrs=n.attrs();
        var classes=new HashSet<String>();
        for(String c:attrs.getOrDefault("class","").split("\\s+")) if (!c.isEmpty()) classes.add(c);
        var all = new HashSet<>(states);
        if(flag(n,"disabled")) all.add("disabled");
        if(flag(n,"selected")) all.add("selected");
        if(flag(n,"checked")) all.add("checked");
        if(WidgetTextKeys.hasFieldError(attrs)) all.add("invalid");
        return new StyleSheet.Element(n.tag(),attrs.getOrDefault("id",""),classes,all);
    }

    private static boolean flag(Node n,String name) { return Boolean.parseBoolean(n.attrs().get(name)); }
    private static int px(String s,int scale,int fallback) {
        if(s==null || s.equals("auto")) return fallback;
        try {
            if(s.endsWith("%")) return (int)Math.round(scale*Double.parseDouble(s.substring(0,s.length()-1))/100d);
            if(s.endsWith("px")) s=s.substring(0,s.length()-2);
            return Math.max(0,Math.min(16384,(int)Math.round(Double.parseDouble(s))));
        } catch(NumberFormatException e) { return fallback; }
    }
    private static int size(Map<String,String> css,String key,int available,int fallback) {
        var declared=px(css.get(key),available,fallback);
        int min=px(css.get("min-"+key),available,0);
        int max=px(css.get("max-"+key),available,16384);
        return Math.max(min,Math.min(max,declared));
    }
    private static int color(Map<String,String> css,String key,int fallback) {
        String s=css.get(key);
        return s==null?fallback:StyleSheet.argb(s);
    }
    private static int[] insets(Map<String,String> css) {
        var p=css.getOrDefault("padding","0").split("\\s+");
        int a=px(p[0],0,0),b=p.length>1?px(p[1],0,0):a,c=p.length>2?px(p[2],0,0):a,e=p.length>3?px(p[3],0,0):b;
        return new int[]{a,b,c,e};
    }
    private static List<StyleSheet.Element> path(List<StyleSheet.Element> prefix, StyleSheet.Element e) {
        var out=new ArrayList<>(prefix);out.add(e);return out;
    }
    private static boolean horizontal(Node n) {
        return n.tag().equals("row") || n.tag().equals("button");
    }
    private int[] widths(Node n, StyleSheet style, List<StyleSheet.Element> path,int available,int gap) {
        int count=n.children().size();
        int[] preferred=new int[count], minimum=new int[count], maximum=new int[count];
        for(int i=0;i<count;i++) {
            Node c=n.children().get(i);
            var cs=style.resolve(path(path,element(c,Set.of())));
            int natural=switch(c.tag()) {
                case "item-icon" -> 16;
            case "menu-slot" -> MenuPlacements.SOCKET;
                case "text" -> {
                    if(flag(c,"wrap")) yield -1;
                    var padding=insets(cs);
                    String caption=visualText(c);
                    yield (cs.containsKey("font-family") ? font.width(styled(caption,cs)) : font.width(caption))+padding[1]+padding[3]+2;
                }
                default -> -1;
            };
            var requested=cs.get("width");
            preferred[i]=requested==null?natural:px(requested,available,natural);
            minimum[i]=px(cs.get("min-width"),available,0);
            maximum[i]=px(cs.get("max-width"),available,16384);
        }
        return RowWidths.fit(available,gap,preferred,minimum,maximum);
    }
    private static int columnWidth(Node child,StyleSheet style,List<StyleSheet.Element> path,int available) {
        var css=style.resolve(path(path,element(child,Set.of())));
        return Math.max(1,Math.min(available,size(css,"width",available,available)));
    }
    private static int scrollGutter(Node n,int width,int[] in) {
        return ScrollBar.gutter(flag(n,"scrollbar"),width-in[1]-in[3]);
    }
    private int lineStep(Map<String,String> css) {
        return Math.max(font.lineHeight,px(css.get("font-size"),0,font.lineHeight));
    }
    private WrappedText wrap(Node node,Map<String,String> css,int width,int[] in,String content) {
        int inner=width-in[1]-in[3]-2;
        int step=lineStep(css);
        var cached=wrapping.get(node);
        if(cached!=null && cached.width==inner && cached.step==step) return cached;
        var policy=TextWrap.policy(node.tag(),node.attrs());
        String bounded=TextWrap.bounded(content);
        boolean ellipsis="ellipsis".equals(css.get("text-overflow"));
        List<FormattedCharSequence> lines=List.of();
        List<FormattedText> logicalLines=List.of();
        boolean clipped=false;
        if(inner>0) {
            var value=styled(bounded,css);
            if(ellipsis) {
                var nativeLines=font.getSplitter().splitLines(value,inner,Style.EMPTY);
                logicalLines=TextWrap.capped(nativeLines,policy.limit());
                lines=Language.getInstance().getVisualOrder(logicalLines);
                clipped=nativeLines.size()>logicalLines.size() || bounded.length()<content.length();
            } else {
                lines=TextWrap.capped(font.split(value,inner),policy.limit());
            }
        }
        // Minecraft resource fonts can have glyphs that extend upward from the default line origin.
        // An authored line size reserves a full line box and leaves room above those glyphs.
        int lineBox=css.containsKey("font-family") ? step : font.lineHeight;
        int glyphOffset=(lineBox-font.lineHeight+1)/2;
        var wrapped=new WrappedText(inner,step,policy.reserve(),lineBox,glyphOffset,lines,logicalLines,clipped);
        wrapping.put(node,wrapped);
        return wrapped;
    }
    /** Make the layout's final visible line explicit without altering the resolved source text. */
    private WrappedText trimWrapped(WrappedText wrap,Map<String,String> css,int height) {
        if(wrap.logicalLines.isEmpty()) return wrap;
        int visible=TextWrap.visibleCount(wrap.lines.size(),height,wrap.step,wrap.lineBox);
        if(!TextWrap.needsEllipsis(wrap.lines.size(),visible,wrap.clipped)) return wrap;
        var marker=styled("…",css);
        int room=wrap.width-font.width(marker);
        if(room<0) return wrap;
        var logical=font.getSplitter().headByWidth(wrap.logicalLines.get(visible-1),room,Style.EMPTY);
        var marked=Language.getInstance().getVisualOrder(FormattedText.composite(logical,marker));
        var lines=new ArrayList<>(wrap.lines.subList(0,visible));
        lines.set(visible-1,marked);
        return new WrappedText(wrap.width,wrap.step,wrap.reserve,wrap.lineBox,wrap.glyphOffset,
            List.copyOf(lines),List.of(),false);
    }

    private int measure(Node n,StyleSheet style,List<StyleSheet.Element> prefix,int w,int available,int depth) {
        return measure(n,style,prefix,w,available,depth,false);
    }
    private int measure(Node n,StyleSheet style,List<StyleSheet.Element> prefix,int w,int available,int depth,
                        boolean fitColumnWidth) {
        if(depth>32) throw new IllegalArgumentException("Widget layout nesting exceeds 32");
        var ps=path(prefix,element(n,Set.of()));
        var css=style.resolve(ps);
        if(fitColumnWidth) w=Math.max(1,Math.min(w,size(css,"width",w,w)));
        int[] p=insets(css);
        int asked=size(css,"height",available,-1);
        String heightRule=css.getOrDefault("height","auto");
        if (!heightRule.equals("auto") && !heightRule.equals("fill"))
            return Math.max(1,asked);
        int base=switch(n.tag()) {
            case "text" -> {
                if(!flag(n,"wrap")) yield lineStep(css);
                var wrapped=wrap(n,css,w,p,visualText(n));
                yield TextWrap.contentHeight(Math.max(wrapped.lines.size(),wrapped.reserve),wrapped.step,wrapped.lineBox);
            }
            case "item-icon" -> 16;
            case "menu-slot" -> MenuPlacements.SOCKET;
            case "button","text-field" -> 20;
            case "range-field" -> 22;
            case "widget" -> 54;
            case "spacer" -> 6;
            default -> 0;
        };
        int gap=px(css.get("gap"),0,2);
        int inner=Math.max(1,w-p[1]-p[3]-scrollGutter(n,w,p));
        if(horizontal(n)) {
            int[] ws=widths(n,style,ps,inner,gap);
            int remaining=inner;
            for(int i=0;i<ws.length && remaining>0;i++) {
                int cw=Math.min(ws[i],remaining);
                if(cw>0) base=Math.max(base,measure(n.children().get(i),style,ps,cw,available,depth+1));
                remaining-=ws[i]+gap;
            }
        } else {
            for(Node child:n.children())
                base+=measure(child,style,ps,inner,available,depth+1,true);
            base+=Math.max(0,n.children().size()-1)*gap;
        }
        if(n.tag().equals("scroll-list")) base=Math.min(base,96);
        return Math.max(1,size(css,"height",available,base+p[0]+p[2]));
    }
    private Box place(Node n,StyleSheet style,List<StyleSheet.Element> prefix,Box parent,String key,
                      int x,int y,int w,int h,int depth,Map<WidgetKey,ScrollViewport> windows) {
        return place(n,style,prefix,parent,key,x,y,w,h,depth,windows,null);
    }

    private Box place(Node n,StyleSheet style,List<StyleSheet.Element> prefix,Box parent,String key,
                      int x,int y,int w,int h,int depth,Map<WidgetKey,ScrollViewport> windows,
                      WindowColumn.Plan column) {
        var selectors=element(n,Set.of());
        var ps=path(prefix,selectors);
        var css=style.resolve(ps);
        var children=new ArrayList<Box>();
        String caption=visualText(n);
        int[] p=insets(css);
        var wrapped=flag(n,"wrap") ? trimWrapped(wrap(n,css,w,p,caption),css,h-p[0]-p[2]) : null;
        var box=new Box(n,WidgetKey.of(n.attrs().get("key"),key),new Rect(x,y,w,h),selectors,css,caption,wrapped,parent,children);
        int gx=x+p[3], gy=y+p[0], inner=Math.max(1,w-p[1]-p[3]-scrollGutter(n,w,p));
        int gap=px(css.get("gap"),0,2);
        var ns=n.children();
        if(horizontal(n)) {
            int[] ws=widths(n,style,ps,inner,gap);
            int total=Arrays.stream(ws).sum()+Math.max(0,ws.length-1)*gap;
            String justify=css.getOrDefault("justify-content","start");
            if(justify.equals("center")) gx+=Math.max(0,(inner-total)/2);
            if(justify.equals("end")||justify.equals("flex-end")) gx+=Math.max(0,inner-total);
            if(justify.equals("space-between")&&ws.length>1) gap+=Math.max(0,inner-total)/(ws.length-1);
            for(int i=0;i<ns.size();i++) {
                int cw=Math.min(ws[i],x+w-p[1]-gx);
                if(cw<=0) { gx+=ws[i]+gap; continue; }
                int ch=measure(ns.get(i),style,ps,cw,h,depth+1);
                int free=Math.max(0,h-p[0]-p[2]-ch);
                String align=css.getOrDefault("align-items",n.tag().equals("button")?"center":"start");
                int cy=gy+(align.equals("center")?free/2:align.equals("end")||align.equals("flex-end")?free:0);
                if(gx<x+w) children.add(place(ns.get(i),style,ps,box,key+"/"+i,gx,cy,cw,ch,depth+1,windows));
                gx+=ws[i]+gap;
            }
        } else {
            int[] heights=new int[ns.size()], widths=new int[ns.size()];
            int total=0;
            for(int i=0;i<ns.size();i++) {
                Node child=ns.get(i);
                widths[i]=columnWidth(child,style,ps,inner);
                heights[i]=column==null ? measure(child,style,ps,widths[i],h,depth+1) : column.height(i);
                total+=heights[i]+gap;
            }
            total=Math.max(0,total-gap);
            if(n.tag().equals("scroll-list") || parent==null && menuHost==null && h>height-16) {
                int viewH=parent==null ? Math.min(h,Math.max(0,height-16)) : h;
                int max=Math.max(0,total-viewH+p[0]+p[2]);
                var window = new ScrollViewport(y, viewH, scroll.getOrDefault(box.key,0), max);
                windows.put(box.key,window);
                if(window.offset()==0) scroll.remove(box.key); else scroll.put(box.key,window.offset());
                gy-=window.offset();
            }
            for(int i=0;i<ns.size();i++) {
                Node child=ns.get(i);
                int ch=heights[i], cw=widths[i];
                children.add(place(child,style,ps,box,key+"/"+i,gx,gy,cw,ch,depth+1,windows));
                gy+=ch+gap;
            }
        }
        return box;
    }

    private void installWidgets(Box box,StyleSheet style,Map<WidgetKey,AbstractWidget> previous,Rect clip) {
        var r=box.bounds;
        var viewport=scrollWindows.get(box.key);
        if(viewport!=null) {
            var in=insets(box.css);
            int gutter=scrollGutter(box.node,r.w,in);
            if(gutter>0) {
                var bar=ScrollBar.of(viewport);
                if(bar!=null) {
                    int edge=r.x+r.w-in[1];
                    var track=new Rect(edge-ScrollBar.TRACK_WIDTH-ScrollBar.EDGE,bar.top(),ScrollBar.TRACK_WIDTH,bar.height());
                    var hit=intersection(clip,new Rect(edge-gutter,bar.top(),gutter,bar.height()));
                    if(hit.w>0 && hit.h>0) scrollBars.put(box.key,new BarTarget(track,hit,bar));
                }
            }
            clip=intersection(clip,new Rect(r.x,viewport.top(),contentClipWidth(box,gutter,in),viewport.height()));
        }
        var a=box.node.attrs();
        boolean visible=clip.encloses(r);
        boolean disabled=flag(box.node,"disabled");
        if(box.node.tag().equals("text-field")) {
            var old=previous.get(box.key);
            var title=localized(box.node,"label-key",a.getOrDefault("label","Input"));
            var message=localized(box.node,"field-error-key",a.getOrDefault("field-error",""));
            var label=Component.literal(WidgetTextKeys.fieldNarration(title,message));
            var f=old instanceof StickEditBox e?e:new StickEditBox(font,r.x+4,r.y+4,Math.max(1,r.w-8),Math.max(1,r.h-8),label);
            f.setResponder(null);
            f.setRectangle(Math.max(1,r.w-8),Math.max(1,r.h-8),r.x+4,r.y+4);
            f.setMessage(label);
            f.hintText=localized(box.node,"placeholder-key",a.getOrDefault("placeholder",""));
            installHelp(f,box.node);
            f.setBoundedValue(a.getOrDefault("value",""),Math.max(1,Math.min(256,px(a.get("max-length"),0,96))));
            f.setBordered(false);
            f.setEditable(!disabled);
            f.setVisible(visible);
            f.active=!disabled;
            f.setResponder(text -> run(controller.inputs(),a.get("model"),text));
            widgets.put(box.key,addWidget(f));
            widgetBoxes.put(f,box);
        } else if (box.node.tag().equals("range-field")) {
            var prior = previous.get(box.key);
            var range = prior instanceof StickRangeField slider ? slider : new StickRangeField();
            range.setRectangle(r.w,r.h,r.x,r.y);
            range.visible = visible && r.w > 8;
            range.active = !disabled && r.w > 8;
            range.bind(RangeSpec.read(a), localized(box.node,"label-key",a.get("label")), a.get("model"),
                    value -> {
                        run(controller.inputs(),a.get("model"),value);
                        dirty = true; // Reconcile optimistic native feedback even if the draft writer rejected it.
                    });
            installHelp(range,box.node);
            widgets.put(box.key,addWidget(range));
            widgetBoxes.put(range,box);
        } else if(box.node.tag().equals("button") || box.node.tag().equals("widget") && a.containsKey("action")) {
            var old=previous.get(box.key);
            var button=old instanceof ActionButton b?b:new ActionButton();
            button.setRectangle(r.w,r.h,r.x,r.y);
            String label=a.get("label");
            button.setMessage(Component.literal(label==null?caption(box.node):localized(box.node,"label-key",label)));
            button.checked=a.containsKey("checked") ? flag(box.node,"checked") : null;
            button.caption=box.node.tag().equals("button") && box.children.isEmpty() ? fitButtonCaption(box) : null;
            installHelp(button,box.node,button.caption!=null && button.caption.clipped ? box.visualText : "");
            button.callback=()->run(controller.actions(),a.get("action"),a.getOrDefault("arg",""));
            button.pointer=null;
            if(box.node.tag().equals("widget") && controller.customWidgets().get(a.get("type")) instanceof StickUi.InteractiveWidget widget) {
                button.pointer=event->{
                    if(!r.contains(event.x(),event.y()))return;
                    try {
                        String arg=widget.hit((int)Math.floor(event.x()-r.x),(int)Math.floor(event.y()-r.y),r.w,r.h,a);
                        if(arg!=null) {
                            if(arg.length()>160)throw new IllegalArgumentException("Custom widget hit argument is too long");
                            run(controller.actions(),a.get("action"),arg);
                        }
                    } catch(RuntimeException e) {error=compact(e);}
                };
            }
            button.active=!disabled;button.visible=visible;
            widgets.put(box.key,addWidget(button));
            widgetBoxes.put(button,box);
        }
        for(Box child:box.children) installWidgets(child,style,previous,clip);
    }

    private record ButtonCaption(FormattedCharSequence text,int width,boolean clipped) {}

    private ButtonCaption fitButtonCaption(Box box) {
        var in=insets(box.css);
        int room=box.bounds.w-in[1]-in[3]-2;
        String full=box.visualText;
        var fitted=TextWrap.fitCaption(full,room,
            value->font.width(styled(value,box.css)),
            budget->font.substrByWidth(styled(full,box.css),budget).getString());
        var visual=Language.getInstance().getVisualOrder(styled(fitted.text(),box.css));
        return new ButtonCaption(visual,font.width(visual),fitted.clipped());
    }

    private void installHelp(AbstractWidget widget,Node n) {
        installHelp(widget,n,"");
    }

    private void installHelp(AbstractWidget widget,Node n,String fallback) {
        String explicit=localized(n,"help-key",n.attrs().getOrDefault("help",""));
        boolean authored=!explicit.isBlank();
        String text=authored?explicit:fallback;
        var old=tooltipText.get(widget);
        if(old==null && text.isBlank() || old!=null && old.text.equals(text) && old.authored==authored) return;
        Tooltip help=text.isBlank()?null:Tooltip.create(Component.literal(text));
        if(help==null) tooltipText.remove(widget);
        else tooltipText.put(widget,new HelpText(text,help,authored));
        if(widget instanceof StickEditBox field) field.help=help;
        else if(widget instanceof ActionButton action) action.help=authored?help:null;
        else if(widget instanceof StickRangeField range) range.help=help;
        if(widget==timedHelp) timedHelp=null;
    }

    private static String visualText(Node n) {
        return localized(n,"text-key",n.text());
    }

    private static String localized(Node n,String attribute,String fallback) {
        if(!n.attrs().containsKey(attribute)) return fallback;
        return WidgetTextKeys.resolve(n.attrs(),attribute,fallback,Language.getInstance()::getOrDefault);
    }

    private static String caption(Node n) {
        String displayed=visualText(n);
        if(!displayed.isBlank()) return displayed;
        for(Node c:n.children()) {String text=caption(c);if(!text.isBlank()) return text;}
        return "";
    }

    private void run(Map<String,Consumer<String>> handlers,String name,String value) {
        try {
            var handler=handlers.get(name);
            if(handler==null) throw new IllegalArgumentException("No registered handler for "+name);
            handler.accept(value);
            dirty=true;
        } catch (RuntimeException e) {error=compact(e);}
    }

    private static Rect intersection(Rect a, Rect b) {
        int x=Math.max(a.x,b.x),y=Math.max(a.y,b.y);
        return new Rect(x,y,Math.max(0,Math.min(a.x+a.w,b.x+b.w)-x),Math.max(0,Math.min(a.y+a.h,b.y+b.h)-y));
    }
    private static String compact(Throwable error) {
        if(error instanceof WidgetDiagnostics.ComponentBindingError binding) return binding.banner();
        if(error instanceof WidgetDiagnostics.MenuGeometryError || error instanceof WidgetDiagnostics.KeyError)
            return error.getMessage();
        String s=Objects.toString(error.getMessage(),error.getClass().getSimpleName()).replaceAll("[\\r\\n]+"," ");
        return s.substring(0,Math.min(s.length(),260));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {
        // Pointer movement reflows the most recently rendered tree without re-running controller helpers.
        if (frameDirty && !dirty) updateView();
        if (modal && parent instanceof StickScreen behind) {
            if (behind.width!=width || behind.height!=height) {
                behind.resize(width,height);
                behind.updateView();
            }
            behind.extractRenderState(graphics,INACTIVE_POINTER,INACTIVE_POINTER,partial);
            graphics.nextStratum();
        }
        int backdrop=modal?0x80090c18:root==null?0x990c0912
            : color(windowOptions==null?root.css:root.children.getFirst().css,"backdrop-color",0x990c0912);
        if((backdrop>>>24)!=0) graphics.fill(0,0,width,height,backdrop);
        if(frame!=null) paintWindow(graphics,mouseX,mouseY);
        hoverHelp=null;
        nativeSlotHovered=false;
        InspectPaint inspection=inspector.active() && mouseX!=INACTIVE_POINTER
            ? new InspectPaint(width,height,widgets) : null;
        if(root!=null) {
            graphics.enableScissor(0,0,width,height);
            var style=bundle==null?null:bundle.style();
            PaintState state=null;
            if(style!=null) {
                var input=style.inputSelectors();
                Set<WidgetKey> within=Set.of();
                if(input.focusWithin() && getFocused() instanceof AbstractWidget button) {
                    var current=widgetBoxes.get(button);
                    if(current!=null && button.active && button.visible) {
                        within=new HashSet<>();
                        for(Box at=current;at!=null;at=at.parent)within.add(at.key);
                    }
                }
                state=new PaintState(style,input,within,input.ancestorDependent()?new ArrayList<>():null,inspection);
            }
            if(frame==null) paint(graphics,root,mouseX,mouseY,partial,state,false);
            else paintChildren(graphics,root,mouseX,mouseY,partial,state,false);
            graphics.disableScissor();
        }
        if(!error.isBlank()) paintDiagnostic(graphics);
        paintHelp(graphics,mouseX,mouseY);
        if(menuHost!=null) menuInspection=inspection;
        else if(inspection!=null) inspector.paint(graphics,font,width,height,mouseX,mouseY,inspection.targets,inspection.focusedControl);
    }

    private static HelpPlacement.Rect helpRect(Rect rectangle) {
        return new HelpPlacement.Rect(rectangle.x,rectangle.y,rectangle.w,rectangle.h);
    }

    private void paintHelp(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
        if(mouseX==INACTIVE_POINTER || nativeSlotHovered || root==null || !error.isBlank()
                || menuHost!=null && menuHost.deferLayout()) {
            timedHelp=null;
            return;
        }
        var client=Minecraft.getInstance();
        var target=hoverHelp;
        if(client.getLastInputType().isKeyboard() && getFocused() instanceof AbstractWidget control) {
            // A stationary pointer on another row must not win over current tab focus.
            target=control.visible && control.active && tooltipText.containsKey(control)?control:null;
        }
        if(target!=timedHelp) {
            timedHelp=target;
            helpSince=net.minecraft.util.Util.getMillis();
        }
        if(target==null || net.minecraft.util.Util.getMillis()-helpSince<HELP_DELAY_MS) return;
        var box=widgetBoxes.get(target);
        var help=tooltipText.get(target);
        if(box==null || help==null) return;
        var surface=helpSurface;
        var anchor=helpRect(box.bounds);
        var lines=help.tooltip.toCharSequence(client);
        // Vanilla plain-text tooltip lines use ten pixels, with a two-pixel single-line adjustment.
        // Look for a lane before submitting so a very small window never shows an overlay on its controls.
        int lineWidth=0;
        for(var line:lines) lineWidth=Math.max(lineWidth,font.width(line));
        int lineHeight=lines.size()*10-(lines.size()==1?2:0);
        var planned=HelpPlacement.outside(width,height,surface,anchor,lineWidth,lineHeight);
        if(planned==null || lines.isEmpty()) return;
        graphics.setTooltipForNextFrame(font,lines,(w,h,x,y,contentW,contentH)->{
            var at=HelpPlacement.outside(w,h,surface,anchor,contentW,contentH);
            // Do not cover controls even if a third-party tooltip hook changes its size.
            return at==null?new Vector2i(w+HelpPlacement.FRAME,h+HelpPlacement.FRAME):new Vector2i(at.x(),at.y());
        },mouseX,mouseY,false);
    }

    void paintMenuInspector(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
        if(menuInspection!=null) inspector.paint(graphics,font,width,height,mouseX,mouseY,menuInspection.targets,menuInspection.focusedControl);
    }

    private void paintWindow(GuiGraphicsExtractor graphics,int mx,int my) {
        var f=frame;
        int x=f.x(),y=f.y(),w=f.width(),h=f.height();
        var c=chrome();
        if (isInventory()) {
            // Original pixel bevel, no bundled inventory texture or resource-pack dependency.
            RoundedFrame.paint(graphics::fill,x,y,w,h,3,1,0xffc6c6c6,0xff242424);
            if (w<30 || h<c.title) return;
            graphics.fill(x+3,y+1,x+w-3,y+2,0xfff9f9f9);
            graphics.fill(x+1,y+3,x+2,y+h-3,0xffeeeeee);
            graphics.fill(x+3,y+h-2,x+w-3,y+h-1,0xff555555);
            graphics.fill(x+w-2,y+3,x+w-1,y+h-3,0xff707070);
            graphics.fill(x+3,y+c.title-1,x+w-3,y+c.title,0xff8a8a8a);
            graphics.text(font,font.plainSubstrByWidth(getTitle().getString(),w-23),x+6,y+4,0xff383838,false);
            if (closeHit(mx,my)) graphics.fill(x+w-15,y+2,x+w-2,y+13,0xffe6ae90);
            graphics.text(font,"×",x+w-11,y+4,0xff383838,false);
            if(windowOptions.resizable() && h>=c.title+c.footer)
                for(int i=0;i<3;i++) graphics.fill(x+w-7+i*2,y+h-3-i*2,x+w-6+i*2,y+h-2,0xff5d5d5d);
            return;
        }
        RoundedFrame.paint(graphics::fill,x,y,w,h,7,1,0xf4142033,modal?0xff94d3c8:0xff67869e);
        if(w<30 || h<c.title) return;
        graphics.fill(x+2,y+c.title-1,x+w-2,y+c.title,0xff49647d);
        graphics.text(font,font.plainSubstrByWidth(getTitle().getString(),w-29),x+8,y+5,0xffe6f4ff,false);
        if (closeHit(mx,my)) graphics.fill(x+w-18,y+3,x+w-3,y+16,0xff73435e);
        graphics.text(font,"×",x+w-13,y+5,0xffecf3ff,false);
        if(windowOptions.resizable() && h>=c.title+c.footer)
            for(int i=0;i<3;i++) graphics.fill(x+w-10+i*2,y+h-3-i*2,x+w-8+i*2,y+h-1,0xffa4cdd5);
    }

    private boolean closeHit(double x,double y) {
        var c=chrome();
        return frame!=null && frame.width()>=30 && frame.height()>=c.title
            && x>=frame.x()+frame.width()-c.closeWidth && x<frame.x()+frame.width()
            && y>=frame.y() && y<frame.y()+c.title;
    }

    private void paintDiagnostic(GuiGraphicsExtractor graphics) {
        int pad=8, boxWidth=Math.min(440,Math.max(1,width-2*pad)), x=(width-boxWidth)/2;
        String title=root==null?"STICK · Screen could not load":"STICK · Showing the last valid screen";
        var body=new ArrayList<FormattedCharSequence>();
        for(String paragraph:error.split("\\n",3)) {
            body.addAll(font.split(Component.literal(paragraph),Math.max(1,boxWidth-18)));
        }
        int limit=error.indexOf('\n')>=0?7:4;
        int lines=Math.min(body.size(),Math.min(limit,Math.max(1,(height-28)/(font.lineHeight+2))));
        int h=22+lines*(font.lineHeight+2);
        int y=Math.max(2,height-h-5);
        graphics.fill(x,y,x+boxWidth,y+h,0xf2291826);
        graphics.fill(x,y,x+3,y+h,0xffff927f);
        graphics.text(font,font.plainSubstrByWidth(title,Math.max(1,boxWidth-18)),x+9,y+6,0xffffb29d,false);
        for(int i=0;i<lines;i++) {
            graphics.text(font,body.get(i),x+9,y+19+i*(font.lineHeight+2),0xfffce9f0,false);
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float dt) { }
    private void paint(GuiGraphicsExtractor g,Box b,int mx,int my,float dt,PaintState state,boolean activeAncestor) {
        Rect r=b.bounds;
        if(r.y>=height||r.y+r.h<=0||r.x>=width||r.x+r.w<=0) return;
        var controls=widgets.get(b.key);
        boolean hover = r.contains(mx,my) && g.containsPointInScissor(mx,my);
        boolean focus = controls!=null && controls.isFocused();
        var css=b.css;
        boolean activeHere=false;
        if(state!=null) {
            boolean styleHover=hover && state.input.hover();
            boolean styleFocus=focus && state.input.focus();
            boolean styleWithin=state.focusWithin.contains(b.key);
            activeHere=styleHover||styleFocus||styleWithin;
            var selected=b.selectors;
            if(activeHere) {
                var flags=new HashSet<>(selected.states());
                if(styleHover)flags.add("hover");
                if(styleFocus)flags.add("focus");
                if(styleWithin)flags.add("focus-within");
                selected=new StyleSheet.Element(selected.tag(),selected.id(),selected.classes(),flags);
            }
            if(state.path!=null) {
                state.path.add(selected);
                if(activeHere||activeAncestor)css=state.style.resolve(state.path);
            } else if(activeHere) {
                var path=new ArrayList<StyleSheet.Element>();
                path.add(selected);
                for(Box at=b.parent;at!=null;at=at.parent) if(at.node!=WINDOW_VIEWPORT)path.add(at.selectors);
                Collections.reverse(path);
                css=state.style.resolve(path);
            }
        }
        if(state!=null && state.inspect!=null) captureInspection(state.inspect,b,css,focus);
        var a=b.node.attrs();
        var tag=b.node.tag();
        boolean activator=tag.equals("button")||tag.equals("widget")&&a.containsKey("action");
        ControlPalette palette=ControlPalette.forWidget(activator,tag.equals("text-field"),
                flag(b.node,"disabled"),flag(b.node,"checked"));
        int bg=color(css,"background-color",palette.fill());
        // Preserve the focus ring separately from the outer error border.
        boolean invalid=b.selectors.states().contains("invalid");
        int outline=color(css,"border-color",invalid ? 0xffe6a093 : focus ? FOCUS : palette.outline());
        int border=px(css.get("border-width"),0,activator||tag.equals("text-field")?1:0);
        if(focus && border==0 && controls!=null)border=1;
        int radius=RoundedFrame.radius(r.w,r.h,px(css.get("border-radius"),0,0));
        if(radius>0) RoundedFrame.paint(g::fill,r.x,r.y,r.w,r.h,radius,border,bg,outline);
        else {
            if(bg!=0)g.fill(r.x,r.y,r.x+r.w,r.y+r.h,bg);
            if(border>0) drawOutline(g,r,Math.min(border,Math.min(r.w,r.h)),outline);
        }
        if("aurora".equals(css.get("background-motion"))) {
            int period=AuroraMotion.period(css.get("motion-period"));
            double phase=AuroraMotion.phase(System.nanoTime()/1_000_000L,period,StickPreferences.reducedMotion());
            AuroraMotion.paint(g::fill,r.x,r.y,r.w,r.h,phase,color(css,"motion-color",0x4562ddd6));
        }
        if(focus && controls!=null && !(controls instanceof StickRangeField) && r.w>4 && r.h>4) {
            int ring=color(css,"focus-ring-color",brightness(bg)>=135?0xff312639:FOCUS);
            if(radius>0) RoundedFrame.paint(g::fill,r.x+1,r.y+1,r.w-2,r.h-2,radius-1,1,0,ring);
            else drawOutline(g,new Rect(r.x+1,r.y+1,r.w-2,r.h-2),1,ring);
        }
        int c=color(css,"color",palette.ink());
        boolean shadow=!"none".equals(css.get("text-shadow"));
        if(b.wrapped!=null) {
            var wrapped=b.wrapped;
            int[] in=insets(b.css);
            int count=TextWrap.visibleCount(wrapped.lines.size(),r.h-in[0]-in[2],wrapped.step,wrapped.lineBox);
            if(count>0) {
                int x=r.x+in[3], y=r.y+in[0];
                g.enableScissor(x,y,x+wrapped.width,r.y+r.h-in[2]);
                for(int i=0;i<count;i++) g.text(font,wrapped.lines.get(i),x,y+wrapped.glyphOffset+i*wrapped.step,c,shadow);
                g.disableScissor();
            }
        } else if(controls instanceof ActionButton button && button.caption!=null) {
            var caption=button.caption;
            g.text(font,caption.text,r.x+(r.w-caption.width)/2,r.y+(r.h-font.lineHeight)/2,c,
                !b.css.containsKey("font-family") && shadow && brightness(c)>100);
        } else if(tag.equals("text")) {
            int[] in=insets(css);
            int max=Math.max(1,r.w-in[1]-in[3]-2);
            int sy=r.y+(r.h-font.lineHeight)/2;
            if(b.css.containsKey("font-family")) {
                var text=font.substrByWidth(styled(b.visualText,b.css),max);
                var content=Language.getInstance().getVisualOrder(text);
                g.text(font,content,r.x+in[3],sy,c,false);
            } else {
                String content=font.plainSubstrByWidth(b.visualText,max);
                g.text(font,content,r.x+in[3],sy,c,shadow);
            }
        } else if(tag.equals("item-icon")) {
            var stack=icons.computeIfAbsent(a.getOrDefault("item",""),StickScreen::makeStack);
            if(!stack.isEmpty()) {
                g.item(stack,r.x+Math.max(0,(r.w-16)/2),r.y+Math.max(0,(r.h-16)/2));
                if(hover && flag(b.node,"tooltip")) g.setTooltipForNextFrame(font,stack,mx,my);
            }
        } else if(tag.equals("widget")) {
            g.enableScissor(r.x,r.y,r.x+r.w,r.y+r.h);
            try {controller.customWidgets().get(a.get("type")).draw(g,r.x,r.y,r.w,r.h,a);}
            catch(RuntimeException e) {error=compact(e);}
            finally {g.disableScissor();}
        }
        if(hover && tag.equals("menu-slot")) nativeSlotHovered=true;
        if(hover && controls!=null && controls.visible && tooltipText.containsKey(controls)) hoverHelp=controls;
        if(controls instanceof StickEditBox field && field.visible) {
            // Editable glyphs use the same live cascade as the field's frame; no geometry changes.
            field.setTextColor(c);
            field.setTextColorUneditable(c);
            // Same cascade as the field, while Minecraft owns hint visibility, selection and IME.
            field.updateHint(css.get("placeholder-color"));
            if (mx==INACTIVE_POINTER) field.extractWidgetRenderState(g,mx,my,dt);
            else field.extractRenderState(g,mx,my,dt);
        } else if (controls instanceof StickRangeField range && range.visible) {
            range.ink = color(css,"color",0xff2b3028);
            if (mx == INACTIVE_POINTER) range.extractWidgetRenderState(g,mx,my,dt);
            else range.extractRenderState(g,mx,my,dt);
            if (focus && r.w > 4 && r.h > 4)
                drawOutline(g,new Rect(r.x+1,r.y+1,r.w-2,r.h-2),1,color(css,"focus-ring-color",outline));
        } else if(mx!=INACTIVE_POINTER && controls instanceof ActionButton action && action.visible && tooltipText.containsKey(action)) {
            // The native button keeps its cursor feedback; STICK positions help separately.
            action.extractRenderState(g,mx,my,dt);
        }
        paintChildren(g,b,mx,my,dt,state,activeAncestor||activeHere);
        if(state!=null && state.path!=null)state.path.removeLast();
    }

    private void captureInspection(InspectPaint inspection,Box b,Map<String,String> css,boolean focused) {
        var raw=b.bounds;
        var bounds=new StickInspector.Bounds(raw.x,raw.y,raw.w,raw.h);
        var source=inspectionSources==null?null:inspectionSources.sourceOf(b.node);
        String label=b.node.tag()+(b.key.authored()?" ["+b.key.value()+"]":" ("+b.key.value()+")");
        Box receiver=b;
        var control=widgets.get(receiver.key);
        while(control==null && receiver.parent!=null) {
            receiver=receiver.parent;
            control=widgets.get(receiver.key);
        }
        String input=b.node.tag().equals("menu-slot")?"Native inventory slot: "+b.node.attrs().get("bind")
            :control==null?"Display only":!control.active?"Disabled"
            :!control.visible?"Hidden from input by clipping":"Input enabled";
        if(control!=null && receiver!=b) input+=" via "+receiver.node.tag();
        var target=new StickInspector.Target(label,source==null?definition.template():source.toString(),
            bounds,inspection.clip,css,inspection.tabOrder.getOrDefault(receiver.key,0),
            control==null?focused:control.isFocused(),input);
        inspection.targets.add(target);
        // Descendants can report their receiver's state on hover, but keyboard inspection targets
        // the actual native control rather than decorative text or item icons inside it.
        if (receiver==b && control!=null && control.active && control.visible && control==getFocused())
            inspection.focusedControl=target;
    }

    private void paintChildren(GuiGraphicsExtractor g,Box b,int mx,int my,float dt,PaintState state,boolean activeAncestor) {
        var r=b.bounds;
        var viewport=scrollWindows.get(b.key);
        var inspect=state==null?null:state.inspect;
        var previousClip=inspect==null?null:inspect.clip;
        if(viewport!=null) {
            var in=insets(b.css);
            int contentWidth=contentClipWidth(b,scrollGutter(b.node,r.w,in),in);
            g.enableScissor(r.x,viewport.top(),r.x+contentWidth,viewport.top()+viewport.height());
            if(inspect!=null) inspect.clip=previousClip.intersect(
                new StickInspector.Bounds(r.x,viewport.top(),contentWidth,viewport.height()));
        }
        for(var child:b.children) paint(g,child,mx,my,dt,state,activeAncestor);
        if(viewport!=null) {
            if(inspect!=null) inspect.clip=previousClip;
            g.disableScissor();
            var target=scrollBars.get(b.key);
            if(target!=null) {
                var t=target.track;
                var bar=target.geometry;
                boolean active=barGrab!=null && barGrab.key.equals(b.key) || target.hit.contains(mx,my);
                g.fill(t.x,t.y,t.x+t.w,t.y+t.h,isInventory()?0xffa6a6a6:0xff3d3b49);
                int thumb=isInventory() ? (active?0xff454545:0xff636363) : (active?0xffffd78f:0xffae9d80);
                g.fill(t.x,bar.thumbTop(),t.x+t.w,bar.thumbTop()+bar.thumbHeight(),thumb);
            }
        }
    }
    private static ItemStack makeStack(String item) {
        var id=Identifier.tryParse(item);
        return id==null?ItemStack.EMPTY:BuiltInRegistries.ITEM.get(id).map(h->new ItemStack(h.value())).orElse(ItemStack.EMPTY);
    }

    private static Component styled(String text,Map<String,String> css) {
        var family=css.get("font-family");
        var component=Component.literal(text);
        if(family==null) return component;
        return component.withStyle(s->s.withFont(new net.minecraft.network.chat.FontDescription.Resource(Identifier.parse(family))));
    }

    private static void drawOutline(GuiGraphicsExtractor g,Rect r,int t,int color) {
        g.fill(r.x,r.y,r.x+r.w,r.y+t,color);
        g.fill(r.x,r.y+r.h-t,r.x+r.w,r.y+r.h,color);
        g.fill(r.x,r.y,r.x+t,r.y+r.h,color);
        g.fill(r.x+r.w-t,r.y,r.x+r.w,r.y+r.h,color);
    }

    private static int brightness(int argb) {
        return ((argb>>16&255)*299+(argb>>8&255)*587+(argb&255)*114)/1000;
    }

    private static int contentClipWidth(Box box,int gutter,int[] in) {
        return gutter==0 ? box.bounds.w : box.bounds.w-in[1]-gutter;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        final boolean secondTitleClick=doubleClick && titleClickReady;
        titleClickReady=false;
        if(inspector.mouseClicked(event)) return true;
        if(event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            var spotted=actionAt(event);
            boolean valid=updateView();
            var current=actionAt(event);
            // A refresh may move another action under a pointer aimed at the previous view.
            // Never dispatch that press, or invoke an action retained from a failed render.
            if (spotted!=current || (!valid && current!=null)) return true;
            if(frame!=null) {
                if(closeHit(event.x(),event.y())) {onClose();return true;}
                boolean inside=event.x()>=frame.x() && event.x()<frame.x()+frame.width()
                    && event.y()>=frame.y() && event.y()<frame.y()+frame.height();
                if(inside) {
                    var c=chrome();
                    boolean grip=windowOptions.resizable()
                        && event.x()>=frame.x()+frame.width()-c.grip && event.y()>=frame.y()+frame.height()-c.grip;
                    boolean title=windowOptions.movable() && event.y()<frame.y()+c.title;
                    if(title && !grip && secondTitleClick) {
                        restoreFrame();
                        return true;
                    }
                    if(grip||title) {
                        frameGrab=new FrameGrab(frame,event.x(),event.y(),grip);
                        frameDragged=false;
                        return true;
                    }
                } else if (modal) return true;
            }
            if(valid) for(var entry:scrollBars.reversed().entrySet()) {
                var target=entry.getValue();
                if(!target.hit.contains(event.x(),event.y())) continue;
                var bar=target.geometry;
                double grab=bar.onThumb(event.y()) ? event.y()-bar.thumbTop() : bar.thumbHeight()/2.0;
                barGrab=new BarGrab(entry.getKey(),grab);
                if(!bar.onThumb(event.y())) moveBar(event.y());
                return true; // Gutter clicks can never reach an action underneath.
            }
        }
        return super.mouseClicked(event,doubleClick);
    }

    private ActionButton actionAt(MouseButtonEvent event) {
        for(var child:children()) {
            if(child instanceof AbstractWidget control && control.isMouseOver(event.x(),event.y()))
                return control instanceof ActionButton action ? action : null;
        }
        return null;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(inspector.blocksPointerDrag()) return true;
        if(event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && frameGrab!=null) {
            if (Math.abs(event.x()-frameGrab.x)>=2 || Math.abs(event.y()-frameGrab.y)>=2) frameDragged=true;
            if (Double.isFinite(event.x()) && Double.isFinite(event.y()))
                adjustFrame(frameGrab.initial,(int)Math.round(event.x()-frameGrab.x),
                    (int)Math.round(event.y()-frameGrab.y),frameGrab.resize);
            return true;
        }
        if(event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && barGrab!=null) {
            if(dy!=0) moveBar(event.y());
            return true;
        }
        return super.mouseDragged(event,dx,dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(inspector.mouseReleased(event)) return true;
        if(event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && frameGrab!=null) {
            titleClickReady=!frameGrab.resize && !frameDragged;
            frameGrab=null;
            return true;
        }
        if(event.button()==GLFW.GLFW_MOUSE_BUTTON_LEFT && barGrab!=null) {
            barGrab=null;
            return true;
        }
        return super.mouseReleased(event);
    }

    private boolean adjustFrame(WindowGeometry.Bounds start,int dx,int dy,boolean resize) {
        int mw=windowOptions.minWidth(),mh=windowOptions.minHeight();
        var next=resize?WindowGeometry.resize(start,dx,dy,mw,mh,width,height)
                       :WindowGeometry.move(start,dx,dy,mw,mh,width,height);
        if (next.equals(frame)) return false;
        frame=next;
        frameDirty=true;
        return true;
    }

    private void restoreFrame() {
        var next=WindowGeometry.restore(frame,windowOptions.width(),windowOptions.height(),
            windowOptions.minWidth(),windowOptions.minHeight(),width,height,
            windowOptions.movable(),windowOptions.resizable());
        // A geometry shortcut must never keep a stale drag anchor.
        frameGrab=null;
        barGrab=null;
        titleClickReady=false;
        if(next.equals(frame)) return;
        var focused=getFocused() instanceof AbstractWidget control ? widgetBoxes.get(control) : null;
        frame=next;
        frameDirty=true;
        if(focused!=null && updateView() && getFocused()==null) focusByKey(focused.key);
    }

    private void resizeFromKeyboard(int dx,int dy) {
        var focused=getFocused() instanceof AbstractWidget control ? widgetBoxes.get(control) : null;
        if(!adjustFrame(frame,dx,dy,true) || focused==null) return;
        // Only a keyboard resize follows focus. A mouse drag or wheel scroll should
        // never pull the content back while the player is moving it by hand.
        if(updateView() && getFocused()==null) focusByKey(focused.key);
    }

    private void moveBar(double y) {
        if(!Double.isFinite(y) || !updateView() || barGrab==null) return;
        var target=scrollBars.get(barGrab.key);
        if(target==null) return; // Filter/resize can remove the dragged list; hold capture until release.
        int wanted=target.geometry.offsetAt(y,barGrab.offsetInThumb);
        if(wanted==scroll.getOrDefault(barGrab.key,0)) return;
        wheelScroll.reset();
        scrollTo(barGrab.key,wanted);
    }

    private void scrollTo(WidgetKey key,int offset) {
        scroll.put(key,offset);
        manualScroll=true;
        // Scroll is geometry, not a model change: reuse the last rendered tree.
        frameDirty=true;
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (vertical == 0 || !Double.isFinite(vertical)) return super.mouseScrolled(x,y,horizontal,vertical);
        if(dirty) updateView();
        Box deepest = root==null ? null : atPoint(root,x,y);
        int direction=vertical<0 ? 1 : -1, remaining=0;
        boolean handled=false;
        for(Box at=deepest;at!=null;at=at.parent) {
            var window=scrollWindows.get(at.key);
            if(window==null) continue;
            // Another wheel callback may have updated this value before the next layout.
            int current=Math.clamp(scroll.getOrDefault(at.key,window.offset()),0,window.maxOffset());
            if(direction>0 ? current==window.maxOffset() : current==0) continue;
            if(!handled) {
                remaining=wheelScroll.pixels(at.key,vertical);
                handled=true;
            }
            if(remaining==0) break;
            int next=ScrollViewport.stepFrom(current,remaining,window.maxOffset());
            scrollTo(at.key,next);
            remaining-=next-current; // Give only unused movement to an enclosing viewport.
            if(remaining==0) break;
        }
        if(handled) return true;
        wheelScroll.reset();
        return super.mouseScrolled(x,y,horizontal,vertical);
    }

    private static Box atPoint(Box b,double x,double y) {
        if(!b.bounds.contains(x,y))return null;
        for(int i=b.children.size()-1;i>=0;i--){
            Box child=atPoint(b.children.get(i),x,y);
            if(child!=null)return child;
        }
        return b;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if(inspector.keyPressed(event)) return true;
        int key=event.key();
        if(key==GLFW.GLFW_KEY_ESCAPE && !submitKeys.pressEscape()) return true;
        if(key==GLFW.GLFW_KEY_ESCAPE && frameGrab!=null) {
            frame=frameGrab.initial;
            frameGrab=null;
            titleClickReady=false;
            submitKeys.blockEscapeUntilRelease();
            frameDirty=true;
            return true;
        }
        if(frame!=null && (event.modifiers() & (GLFW.GLFW_MOD_ALT|GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_SUPER))==GLFW.GLFW_MOD_ALT) {
            int dx=key==GLFW.GLFW_KEY_LEFT?-8:key==GLFW.GLFW_KEY_RIGHT?8:0;
            int dy=key==GLFW.GLFW_KEY_UP?-8:key==GLFW.GLFW_KEY_DOWN?8:0;
            boolean resize=(event.modifiers() & GLFW.GLFW_MOD_SHIFT)!=0;
            if(key==GLFW.GLFW_KEY_HOME && !resize && (windowOptions.movable() || windowOptions.resizable())) {
                restoreFrame();
                return true;
            }
            if((dx!=0||dy!=0) && (resize?windowOptions.resizable():windowOptions.movable())) {
                if(resize) resizeFromKeyboard(dx,dy);
                else adjustFrame(frame,dx,dy,false);
                return true;
            }
        }
        if (key==GLFW.GLFW_KEY_SPACE && !submitKeys.pressSpace()) return true;
        if (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) {
            boolean keypad=key==GLFW.GLFW_KEY_KP_ENTER;
            if(submitKeys.blockedByHandoff(keypad)) return true;
            boolean fresh=submitKeys.tryPress(keypad);
            if ((event.modifiers() & (GLFW.GLFW_MOD_SHIFT|GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_ALT|GLFW.GLFW_MOD_SUPER))==0
                    && getFocused() instanceof EditBox field && submitField(field,fresh,event))
                return true;
        }
        // A controller update can queue a rerender between native key callbacks.
        // Confirm only against the newest view without retargeting the key to fallback focus.
        if ((key==GLFW.GLFW_KEY_SPACE || key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)
                && getFocused() instanceof ActionButton action
                && !submitKeys.refreshFocusedAction(this::updateView,
                    () -> getFocused()==action && action.visible && action.active && !focusRequest.hasPending()))
            return true;
        if(key==GLFW.GLFW_KEY_TAB
                && (event.modifiers() & (GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_ALT|GLFW.GLFW_MOD_SUPER))==0
                && updateView() && moveTab((event.modifiers() & GLFW.GLFW_MOD_SHIFT)!=0)) return true;
        boolean navigation=key==GLFW.GLFW_KEY_LEFT||key==GLFW.GLFW_KEY_RIGHT
                ||key==GLFW.GLFW_KEY_UP||key==GLFW.GLFW_KEY_DOWN||key==GLFW.GLFW_KEY_HOME||key==GLFW.GLFW_KEY_END
                ||key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN;
        boolean plain=(event.modifiers() & (GLFW.GLFW_MOD_SHIFT|GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_ALT|GLFW.GLFW_MOD_SUPER))==0;
        if(navigation && getFocused() instanceof ActionButton action && root!=null
                && acceptsListNavigation(containingList(widgetBoxes.get(action)),key,plain)) {
            // Resolve directions against the same snapshot that will be shown, not stale rows.
            // If refresh restored a different focus, let this press end at that fallback.
            if(!updateView() || getFocused()!=action || !action.active || focusRequest.hasPending()) return true;
            if(moveInsideList(action,key,plain)) return true;
        }
        return super.keyPressed(event);
    }

    private boolean submitField(EditBox field,boolean fresh,KeyEvent event) {
        var focused=widgetBoxes.get(field);
        if (focused==null || !focused.node.attrs().containsKey("submit")) return false;
        // Render the last edit before using button eligibility, and never submit from a failed render.
        if (!fresh || !updateView() || getFocused()!=field) return true;
        var current=widgetBoxes.get(field);
        if (current==null) return true;
        String target=current.node.attrs().get("submit");
        if (target==null) return true;
        if (widgets.get(WidgetKey.of(target,"")) instanceof ActionButton action
                && widgetBoxes.get(action).node.tag().equals("button")
                && SubmitKeys.canActivate(field.visible,field.active,action.visible,action.active))
            action.onPress(event);
        return true;
    }

    @Override public boolean charTyped(CharacterEvent event) {
        // GLFW emits the character separately, after Space has opened the next screen.
        if(event.codepoint()==' ' && submitKeys.spaceBlocked()) return true;
        return super.charTyped(event);
    }

    @Override public boolean keyReleased(KeyEvent event) {
        if(inspector.keyReleased(event)) return true;
        int key=event.key();
        if (key==GLFW.GLFW_KEY_SPACE) submitKeys.releaseSpace();
        if (key==GLFW.GLFW_KEY_ESCAPE) submitKeys.releaseEscape();
        if (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)
            submitKeys.release(key==GLFW.GLFW_KEY_KP_ENTER);
        return super.keyReleased(event);
    }

    @Override public void removed() {
        submitKeys.reset();
        focusRequest.take();
        cancelPointerGesture();
        super.removed();
    }

    private void cancelPointerGesture() {
        setDragging(false);
        frameGrab=null;
        barGrab=null;
        titleClickReady=false;
        wheelScroll.reset();
        inspector.cancelPointerGesture();
        if(getFocused() instanceof StickRangeField range) range.cancelPointerGesture();
    }

    private static Box containingList(Box box) {
        for(Box at=box==null?null:box.parent;at!=null;at=at.parent)
            if("scroll-list".equals(at.node.tag())) return at;
        return null;
    }

    private static boolean acceptsListNavigation(Box list,int key,boolean plain) {
        if(list==null) return false;
        if("grid".equals(list.node.attrs().get("navigation"))) return plain;
        return key!=GLFW.GLFW_KEY_LEFT && key!=GLFW.GLFW_KEY_RIGHT;
    }

    private boolean moveInsideList(ActionButton current,int key,boolean plain) {
        var active=widgetBoxes.get(current);
        Box list=containingList(active);
        if(!acceptsListNavigation(list,key,plain)) return false;
        boolean grid="grid".equals(list.node.attrs().get("navigation"));
        var choices=new ArrayList<Box>();
        collectActions(list,list,choices);
        int start=0;
        while(start<choices.size() && choices.get(start)!=active) start++;
        if(start==choices.size())return false;
        if(grid) {
            var direction=switch(key) {
                case GLFW.GLFW_KEY_LEFT -> GridFocus.Direction.LEFT;
                case GLFW.GLFW_KEY_RIGHT -> GridFocus.Direction.RIGHT;
                case GLFW.GLFW_KEY_UP -> GridFocus.Direction.UP;
                case GLFW.GLFW_KEY_DOWN -> GridFocus.Direction.DOWN;
                default -> null;
            };
            if(direction!=null) {
                var boxes=new ArrayList<GridFocus.Bounds>(choices.size());
                for(Box choice:choices) {
                    var r=choice.bounds;
                    boxes.add(new GridFocus.Bounds(r.x,r.y,r.w,r.h));
                }
                for(int i:GridFocus.order(boxes,start,direction)) if(focusChoice(choices.get(i))) break;
                return true; // Keep arrows inside this grid even at an edge.
            }
        }
        switch(key) {
            case GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_PAGE_DOWN -> {
                var viewport=scrollWindows.get(list.key);
                if(viewport==null) return false;
                var positions=new ArrayList<PageFocus.Position>(choices.size());
                for(Box choice:choices) {
                    var r=choice.bounds;
                    positions.add(new PageFocus.Position(r.x+r.w/2,r.y));
                }
                for(int i:PageFocus.order(positions,start,viewport.height(),key==GLFW.GLFW_KEY_PAGE_UP))
                    if(focusChoice(choices.get(i))) break;
            }
            case GLFW.GLFW_KEY_HOME -> {
                for(int i=0;i<start;i++) if(focusChoice(choices.get(i))) break;
            }
            case GLFW.GLFW_KEY_END -> {
                for(int i=choices.size()-1;i>start;i--) if(focusChoice(choices.get(i))) break;
            }
            case GLFW.GLFW_KEY_UP -> {
                for(int i=start-1;i>=0;i--) if(focusChoice(choices.get(i))) break;
            }
            default -> {
                for(int i=start+1;i<choices.size();i++) if(focusChoice(choices.get(i))) break;
            }
        }
        return true;
    }

    private boolean moveTab(boolean backwards) {
        // Widget insertion is the authored preorder, including expanded partials and loops.
        var order=new ArrayList<>(widgets.values());
        var focused=getFocused();
        int start=order.indexOf(focused);
        int size=order.size(), direction=backwards?-1:1;
        if(start<0 && backwards) start=0;
        for(int i=1;i<=size;i++) {
            var next=order.get(Math.floorMod(start+direction*i,size));
            if(next.active && focusChoice(widgetBoxes.get(next))) return true;
        }
        return false;
    }

    private Box focusRegion(Box target,WidgetKey key) {
        if (target==null) return null;
        for (Box at=target.parent; at!=null; at=at.parent) {
            // Moving an ancestor containing another viewport does not reveal the child inside it.
            if (scrollWindows.containsKey(at.key)) break;
            if (at.key.equals(key)) return at.bounds.encloses(target.bounds) ? at : null;
        }
        return null;
    }

    private boolean focusChoice(Box next) {
        if(next==null) return false;
        var widget=widgets.get(next.key);
        if(widget==null || !widget.active) return false;
        if(widget.visible) {setFocused(widget); return true;}
        return revealFocus(next,next);
    }

    private boolean revealFocus(Box target,Box region) {
        return revealFocus(target,region,false);
    }

    private boolean revealFocus(Box target,Box region,boolean useRenderedModel) {
        var widget=widgets.get(target.key);
        if(widget==null || !widget.active) return false;
        var r=region.bounds;
        if(r.w<=0 || r.x<0 || (long)r.x+r.w>width) return false;
        var keys=new ArrayList<WidgetKey>();
        var windows=new ArrayList<ScrollViewport>();
        for(Box at=region.parent;at!=null;at=at.parent) {
            var viewport=scrollWindows.get(at.key);
            if(viewport==null) continue;
            var in=insets(at.css);
            int gutter=scrollGutter(at.node,at.bounds.w,in);
            int contentWidth=contentClipWidth(at,gutter,in);
            if(r.x<at.bounds.x || (long)r.x+r.w>(long)at.bounds.x+contentWidth) return false;
            keys.add(at.key);
            windows.add(viewport);
        }
        int[] plan=FocusReveal.offsets(r.y,r.h,height,windows);
        if(plan==null) return false;
        boolean changed=false;
        for(int i=0;i<plan.length;i++) if(plan[i]!=windows.get(i).offset()) {changed=true;break;}
        if(!changed) {
            if(!widget.visible) return false;
            setFocused(widget);
            return true;
        }
        // Apply only a complete plan. Never activate a widget from navigation.
        for(int i=0;i<plan.length;i++) scroll.put(keys.get(i),plan[i]);
        pendingFocus=target.key;
        if(useRenderedModel) frameDirty=true;
        else invalidateView();
        try {
            updateView(); // Finish before the next key event in this frame, including Enter.
            return getFocused()==widget && widget.visible && widget.active;
        } finally {
            pendingFocus=null;
        }
    }

    private void collectActions(Box at,Box list,List<Box> out) {
        if(at!=list && at.node.tag().equals("scroll-list")) return;
        if(widgets.get(at.key) instanceof ActionButton action && action.active) out.add(at);
        for(Box child:at.children) collectActions(child,list,out);
    }

    boolean closeModalAndFocus(WidgetKey key) {
        if(!modal) return false;
        return closeScreen(key);
    }

    StickScreen keepParentPause() {
        keepParentPause=true;
        return this;
    }

    @Override public boolean isPauseScreen() {return keepParentPause && parent!=null && parent.isPauseScreen();}
    @Override public void onClose() {
        if(menuHost!=null) {menuHost.onClose();return;}
        closeScreen(null);
    }

    private boolean closeScreen(WidgetKey preferred) {
        var client=Minecraft.getInstance();
        if (client.screen!=this) return false;
        if (modal && parent instanceof StickScreen stack) stack.inheritModalKeys(this);
        client.setScreen(parent);
        if (modal) reactivateParent(preferred);
        return true;
    }
    private static final class StickEditBox extends EditBox {
        private final Font fieldFont;
        private String hintText="";
        private String shownText,shownColor;
        private int shownWidth=-1;
        private Tooltip help;

        @Override public void updateWidgetNarration(NarrationElementOutput output) {
            super.updateWidgetNarration(output);
            if(help!=null) help.updateNarration(output);
        }

        StickEditBox(Font font,int x,int y,int width,int height,Component label) {
            super(font,x,y,width,height,label);
            fieldFont=font;
        }

        void setBoundedValue(String authored,int limit) {
            int end=Math.min(authored.length(),limit);
            if(end<authored.length() && end>0 && Character.isHighSurrogate(authored.charAt(end-1))
                    && Character.isLowSurrogate(authored.charAt(end))) end--;
            String value=authored.substring(0,end);
            // The native setter truncates in place without moving the caret. Replace first
            // when shrinking, so the caret/selection and scroll position follow the new text.
            if(getValue().length()>limit) setValue(value);
            setMaxLength(limit);
            if(!getValue().equals(value)) setValue(value);
        }

        void updateHint(String color) {
            int width=getInnerWidth();
            if(width==shownWidth && hintText.equals(shownText) && Objects.equals(color,shownColor)) return;
            shownWidth=width;
            shownText=hintText;
            shownColor=color;
            var hint=Component.literal(fieldFont.plainSubstrByWidth(hintText,Math.max(0,width)));
            // Native text styles support RGB here. The stylesheet forbids translucent hint colors.
            if(color!=null) hint.withColor(StyleSheet.argb(color)&0xffffff);
            setHint(hint);
        }
    }

    private static final class ActionButton extends Button {
        Runnable callback=()->{};
        Consumer<MouseButtonEvent> pointer;
        Boolean checked;
        ButtonCaption caption;
        Tooltip help;
        @Override public void updateWidgetNarration(NarrationElementOutput output) {
            super.updateWidgetNarration(output);
            if(help!=null) help.updateNarration(output);
        }
        ActionButton(){super(0,0,1,1,Component.empty(),b->((ActionButton)b).callback.run(),DEFAULT_NARRATION);}
        @Override protected net.minecraft.network.chat.MutableComponent createNarrationMessage() {
            if (checked==null) return super.createNarrationMessage();
            return wrapDefaultNarrationMessage(net.minecraft.network.chat.CommonComponents.optionStatus(getMessage(),checked));
        }
        @Override public void onClick(MouseButtonEvent event,boolean doubleClick) {
            if(pointer==null)super.onClick(event,doubleClick); else pointer.accept(event);
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float dt) {}
    }
}
