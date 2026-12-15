package dev.stick.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Read-only developer overlay for a STICK surface. Populate targets in paint order, not
 * event-dispatch order. Draw after the screen content and never include controller values.
 */
public final class StickInspector {
    /** All positions are in logical GUI pixels. Bounds are half-open. */
    public record Bounds(int x, int y, int width, int height) {
        public Bounds {
            if (width < 0 || height < 0) throw new IllegalArgumentException("Negative inspector bounds");
        }
        public boolean contains(double px, double py) {
            return px >= x && py >= y && px < (long)x + width && py < (long)y + height;
        }
        public Bounds intersect(Bounds other) {
            long l = Math.max(x, other.x), t = Math.max(y, other.y);
            long r = Math.min((long)x + width, (long)other.x + other.width);
            long b = Math.min((long)y + height, (long)other.y + other.height);
            return new Bounds((int)l, (int)t, (int)Math.max(0, r-l), (int)Math.max(0, b-t));
        }
    }

    /** Source is an authored resource/line, not a local filesystem path. Tab indices are one-based; 0 means no Tab stop. */
    public record Target(String label, String source, Bounds bounds, Bounds visibleBounds,
                         Map<String,String> styles, int tabIndex, boolean focused, String input) {
        public Target {
            Objects.requireNonNull(label);
            Objects.requireNonNull(source);
            Objects.requireNonNull(bounds);
            visibleBounds = bounds.intersect(Objects.requireNonNull(visibleBounds));
            styles = Map.copyOf(styles);
            Objects.requireNonNull(input);
            if (tabIndex < 0) throw new IllegalArgumentException("Negative Tab position");
        }
        public boolean clipped() { return !bounds.equals(visibleBounds); }
    }

    private boolean active, followFocus;
    private Hit current;
    private Hit pinned;
    private int page;
    private final InspectorKeys keys=new InspectorKeys();
    private boolean pointerHeld;
    private Point pinRequest;
    private record Point(double x,double y) {}

    /** Development resource watching also opts in; production does not reserve the inspector keys. */
    public static boolean available() {
        return Boolean.getBoolean("stick.inspector") || Assets.watchEnabled();
    }
    public boolean active() { return active; }

    /** Press before dispatch to other widgets; these keys are reserved only in opt-in mode. */
    public boolean keyPressed(KeyEvent event) {
        var key=inspectorKey(event.key());
        if(key==null) return false;
        var hit=keys.press(key,active,available(),(event.modifiers() & (GLFW.GLFW_MOD_SHIFT
            | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER))!=0);
        if(hit==InspectorKeys.Result.FIRED) switch(key) {
            case TOGGLE -> {
                active=!active;
                followFocus=false;
                current=null;
                pinned=null;
                page=0;
                pinRequest=null;
            }
            case PIN -> {
                pinned=pinned==null && current!=null && current.hasTarget()?current:null;
                page=0;
            }
            case PAGE -> page++;
            case FOCUS -> {
                followFocus=!followFocus;
                current=null;
                page=0;
            }
        }
        return hit!=InspectorKeys.Result.PASS;
    }

    /** Forward releases to avoid key-repeat toggles. Unmatched releases are not consumed. */
    public boolean keyReleased(KeyEvent event) { return keys.release(inspectorKey(event.key())); }

    private static InspectorKeys.Key inspectorKey(int key) {
        return switch(key) {
            case GLFW.GLFW_KEY_F8 -> InspectorKeys.Key.TOGGLE;
            case GLFW.GLFW_KEY_F9 -> InspectorKeys.Key.PIN;
            case GLFW.GLFW_KEY_F10 -> InspectorKeys.Key.PAGE;
            case GLFW.GLFW_KEY_F7 -> InspectorKeys.Key.FOCUS;
            default -> null;
        };
    }

    /** Ctrl+left click on an active overlay inspects without activating the underlying widget. */
    public boolean mouseClicked(MouseButtonEvent event) {
        if (!active || event.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT ||
            (event.modifiers() & (GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER))
                != GLFW.GLFW_MOD_CONTROL) return false;
        pointerHeld=true;
        pinRequest=new Point(event.x(),event.y());
        return true;
    }

    /** Pair with mouseClicked so the inspected control never receives only half of a gesture. */
    public boolean mouseReleased(MouseButtonEvent event) {
        if(!pointerHeld || event.button()!=GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        pointerHeld=false;
        return true;
    }

    public boolean blocksPointerDrag() { return pointerHeld; }

    /** A release may arrive on a modal or in a changed viewport. Abandon the old gesture. */
    void cancelPointerGesture() {
        pointerHeld=false;
        pinRequest=null;
    }

    record Hit(Target target, Target clippedAbove) {
        boolean hasTarget() { return target!=null || clippedAbove!=null; }
    }

    static Hit inspectSelection(List<Target> targets,double x,double y,boolean followFocus,Target focus) {
        if (!followFocus) return hit(targets,x,y);
        return new Hit(focus!=null && focus.focused && focus.tabIndex>0
            && focus.visibleBounds.width>0 && focus.visibleBounds.height>0 ? focus : null,null);
    }
    static Hit hit(List<Target> targets, double mouseX, double mouseY) {
        Target clipped = null;
        for (int i=targets.size()-1;i>=0;i--) {
            var target=targets.get(i);
            if (!target.bounds.contains(mouseX,mouseY)) continue;
            if (target.visibleBounds.contains(mouseX,mouseY)) return new Hit(target,clipped);
            if (clipped==null) clipped=target;
        }
        return new Hit(null,clipped);
    }

    /**
     * Draw without creating a focusable widget or changing mouse routing. An F9 pin is a
     * deliberate snapshot; unpin to inspect newer state.
     */
    public void paint(GuiGraphicsExtractor graphics, Font font, int width, int height,
                      int mouseX, int mouseY, List<Target> targets) {
        paint(graphics,font,width,height,mouseX,mouseY,targets,null);
    }

    void paint(GuiGraphicsExtractor graphics, Font font, int width, int height,
               int mouseX, int mouseY, List<Target> targets, Target focus) {
        if (!active || width < 24 || height < 20) return;
        current=inspectSelection(targets,mouseX,mouseY,followFocus,focus);
        if(pinRequest!=null) {
            var selected=hit(targets,pinRequest.x,pinRequest.y);
            pinned=selected.target==null && selected.clippedAbove==null?null:selected;
            page=0;
            pinRequest=null;
        }
        var hit=pinned!=null?pinned:current;
        var target=hit.target!=null?hit.target:hit.clippedAbove;
        graphics.nextStratum();
        if (target!=null) {
            var view=new Bounds(0,0,width,height);
            outline(graphics,target.bounds.intersect(view),target.clipped()?0xffffb16e:0xff69eac7);
            if (target.clipped()) outline(graphics,target.visibleBounds.intersect(view),0xff69eac7);
        }
        int panelWidth=Math.min(265,width-8), line=font.lineHeight+2;
        int lineLimit=Math.max(1,(height-11)/line);
        var lines=new ArrayList<String>();
        lines.add(pinned!=null ? "STICK INSPECTOR  [PINNED]" : "STICK INSPECTOR");
        lines.add((followFocus?"F7 focus":"F7 pointer")+" | Ctrl+click inspect | F8 close");
        lines.add("F9 toggle pin | F10 styles");
        if (target!=null) {
            lines.add(target.label);
            lines.add(target.source.isBlank()?"Source unavailable":target.source);
            lines.add("Box "+bounds(target.bounds));
            if (target.clipped()) lines.add("Clip "+bounds(target.visibleBounds));
            if (hit.clippedAbove!=null) lines.add("Clipped here: "+hit.clippedAbove.label);
            lines.add(target.input+(target.tabIndex>0?" | Tab #"+target.tabIndex:"")+(target.focused?" | focused":""));
            var css=target.styles.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList();
            int capacity=Math.min(6,lineLimit-lines.size()-1);
            if (capacity>0 && !css.isEmpty()) {
                int pages=(css.size()+capacity-1)/capacity;
                int index=Math.floorMod(page,pages+(followFocus?1:0))-(followFocus?1:0);
                if(index>=0) {
                    lines.add("Resolved CSS "+(index+1)+"/"+pages);
                    for (int i=index*capacity;i<Math.min((index+1)*capacity,css.size());i++)
                        lines.add(css.get(i).getKey()+": "+css.get(i).getValue());
                }
            } else if (css.isEmpty()) lines.add("No authored styles");
        } else lines.add(followFocus?"Tab to a control":"Point at a widget");
        int count=Math.min(lineLimit,lines.size());
        int x=mouseX<width/2?width-panelWidth-4:4;
        int panelHeight=count*line+7;
        int y=panelY(height,panelHeight,followFocus && target!=null ? target.visibleBounds : null);
        int end=y+panelHeight;
        graphics.fill(x,y,x+panelWidth,end,0xf0152029);
        graphics.fill(x,y,x+2,end,0xff69eac7);
        for (int i=0;i<count;i++) graphics.text(font,font.plainSubstrByWidth(lines.get(i),panelWidth-10),
            x+6,y+4+i*line,i==0?0xff94f9da:0xffe6eef7,false);
    }

    static int panelY(int height,int panelHeight,Bounds focus) {
        final int top=4, bottom=Math.max(top,height-panelHeight-4);
        if(focus==null) return top;
        return verticalOverlap(bottom,panelHeight,focus)<verticalOverlap(top,panelHeight,focus) ? bottom : top;
    }

    private static long verticalOverlap(int y,int height,Bounds b) {
        return Math.max(0,Math.min((long)y+height,(long)b.y+b.height)-Math.max(y,b.y));
    }

    private static String bounds(Bounds b) {
        return b.x+","+b.y+"  "+b.width+"x"+b.height;
    }

    private static void outline(GuiGraphicsExtractor g, Bounds b, int color) {
        if (b.height==0 || b.width==0) return;
        int r=b.x+b.width, bottom=b.y+b.height;
        g.fill(b.x,b.y,r,b.y+1,color);
        g.fill(b.x,bottom-1,r,bottom,color);
        g.fill(b.x,b.y,b.x+1,bottom,color);
        g.fill(r-1,b.y,r,bottom,color);
    }
}
