package dev.stick.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.*;

/**
 * Coordinates native client slots with a STICK view. The consumer owns MenuType registration,
 * slot order, persistence, synchronization and permission checks on the logical server.
 */
public class StickContainerScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    private final StickScreen surface;
    private final Map<String,Integer> slotBindings;
    private final int originalSlotCount;
    private final Set<Integer> nativeButtons = new HashSet<>();
    private boolean layoutReady;
    private final int[] originalX, originalY;

    public StickContainerScreen(M menu, Inventory inventory, StickUi.Definition definition, StickUi.Controller controller,
                                int panelWidth, int panelHeight, Map<String,Integer> slotBindings) {
        super(menu,inventory,definition.title(),checkedSize(panelWidth),checkedSize(panelHeight));
        this.slotBindings=Map.copyOf(slotBindings);
        this.originalSlotCount=menu.slots.size();
        if (originalSlotCount>256 || this.slotBindings.size()!=originalSlotCount ||
            new HashSet<>(this.slotBindings.values()).size()!=originalSlotCount)
            throw new IllegalArgumentException("Bind each native menu slot exactly once (maximum 256)");
        this.slotBindings.forEach((key, index)->{
            if (!key.matches("[a-z][a-z0-9_-]{0,63}") || index<0 || index>=originalSlotCount)
                throw new IllegalArgumentException("Invalid menu slot binding: "+key);
        });
        this.originalX=new int[originalSlotCount]; this.originalY=new int[originalSlotCount];
        for (var slot : menu.slots) { originalX[slot.index]=slot.x; originalY[slot.index]=slot.y; }
        this.surface=new StickScreen(definition,controller,this,null,false,this);
    }

    private static int checkedSize(int size) {
        if(size<36 || size>1024) throw new IllegalArgumentException("STICK menu dimension must be 36–1024 pixels");
        return size;
    }

    Set<String> slotNames() { return slotBindings.keySet(); }
    int layoutWidth() { return imageWidth; }
    int layoutHeight() { return imageHeight; }
    int layoutLeft() { return leftPos; }
    int layoutTop() { return topPos; }
    boolean deferLayout() { return !nativeButtons.isEmpty() || isQuickCrafting; }
    StickScreen surface() { return surface; }

    void commitPlacements(Map<String,MenuPlacements.Point> candidate) {
        if(menu.slots.size()!=originalSlotCount) throw new IllegalStateException("Native slot list changed after mounting");
        candidate.forEach((name,point)->{
            var slot=menu.slots.get(slotBindings.get(name));
            slot.x=point.x(); slot.y=point.y();
        });
        hoveredSlot=null;
        layoutReady=true;
    }

    @Override protected void init() {
        super.init();
        if (deferLayout()) { // Window resize interrupts any geometrically ambiguous drag.
            nativeButtons.clear();
            isQuickCrafting=false;
            quickCraftSlots.clear();
            clearDraggingState();
        }
        hoveredSlot=null;
        layoutReady=false;
        surface.init(width,height);
        surface.prepareMenu();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {
        super.extractRenderState(graphics,mouseX,mouseY,partial);
        surface.paintMenuInspector(graphics,mouseX,mouseY);
    }

    @Override public void extractContents(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {
        surface.extractRenderState(graphics,mouseX,mouseY,partial);
        if(layoutReady) super.extractContents(graphics,mouseX,mouseY,partial);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
        // The template authors localized labels; do not paint vanilla placeholders over them.
    }

    @Override protected void containerTick() {
        surface.tick();
        surface.handleDelayedNarration();
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(!deferLayout() && layoutReady && surface.mouseClicked(event,doubleClick)) return true;
        if(!layoutReady) return true;
        surface.clearFocus();
        nativeButtons.add(event.button());
        return super.mouseClicked(event,doubleClick);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(nativeButtons.contains(event.button())) return super.mouseDragged(event,dx,dy);
        return layoutReady && surface.mouseDragged(event,dx,dy);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(nativeButtons.remove(event.button())) return super.mouseReleased(event);
        return layoutReady && surface.mouseReleased(event);
    }

    @Override public void mouseMoved(double x,double y) {
        if(layoutReady) surface.mouseMoved(x,y);
        super.mouseMoved(x,y);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(!layoutReady || deferLayout()) return false;
        return surface.mouseScrolled(x,y,horizontal,vertical) || super.mouseScrolled(x,y,horizontal,vertical);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if(!event.isEscape() && layoutReady && !deferLayout()) {
            if(surface.keyPressed(event) || surface.getFocused() instanceof net.minecraft.client.gui.components.EditBox)
                return true; // Typing the player's inventory/swap/drop key must not affect a real slot.
        }
        return super.keyPressed(event);
    }

    @Override public boolean keyReleased(KeyEvent event) {
        return surface.keyReleased(event) || super.keyReleased(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        return (layoutReady && !deferLayout() && surface.charTyped(event)) || super.charTyped(event);
    }

    @Override public void afterMouseMove() { super.afterMouseMove(); surface.afterMouseMove(); }
    @Override public void afterMouseAction() { super.afterMouseAction(); surface.afterMouseAction(); }
    @Override public void afterKeyboardAction() { super.afterKeyboardAction(); surface.afterKeyboardAction(); }

    @Override public void removed() {
        surface.removed();
        for(int i=0;i<originalSlotCount && i<menu.slots.size();i++) {
            var slot=menu.slots.get(i); slot.x=originalX[i]; slot.y=originalY[i];
        }
        super.removed();
    }
}
