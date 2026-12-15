package dev.stickfixture;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import dev.stick.client.StickUi;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

/** Opt-in real client lifecycle check, isolated from the production mod and client saves. */
@EventBusSubscriber(modid=FixtureMod.ID,value=Dist.CLIENT)
public final class FocusedActionSmoke {
    private static final boolean ENABLED=Boolean.getBoolean("stick.checkFocusedAction");
    private static final List<String> pressed=new ArrayList<>();
    private static String mode="start";
    private static Screen screen;
    private static int stage;
    private static int textLimit=8;
    private static final List<String> sliderEdits=new ArrayList<>();
    private static String sliderValue="50";
    private static String textValue="A😀Z";
    private static final List<String> edits=new ArrayList<>();

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!ENABLED || stage==20) return;
        var client=Minecraft.getInstance();
        if(stage==0) {
            if (!(client.screen instanceof TitleScreen) || client.getOverlay()!=null) return;
            StickUi.open(new StickUi.Definition(Component.literal("Focused action smoke"),
                "stickfixture:focus-smoke","stickfixture:focus-smoke"),
                new StickUi.Controller(()->{
                    if(mode.equals("invalid")) throw new IllegalStateException("Intentional fixture render error");
                    return Map.of("mode",mode);
                },Map.of(),Map.of("record",pressed::add)));
            screen=client.screen;
            focus(client,"first");
        } else if(stage==1) {
            checkFocused("Primary action");
            mode="removed";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_ENTER);
            press(GLFW.GLFW_KEY_ENTER);
            eq();
            release(GLFW.GLFW_KEY_ENTER);
            checkFocused("Fallback action");
            press(GLFW.GLFW_KEY_ENTER);
            release(GLFW.GLFW_KEY_ENTER);
            eq("fallback");
            mode="start";
            focus(client,"first");
        } else if(stage==2) {
            checkFocused("Primary action");
            mode="disabled";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_KP_ENTER);
            press(GLFW.GLFW_KEY_KP_ENTER);
            eq("fallback");
            release(GLFW.GLFW_KEY_KP_ENTER);
            mode="start";
            focus(client,"first");
        } else if(stage==3) {
            checkFocused("Primary action");
            mode="invalid";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_SPACE);
            if(!screen.charTyped(new CharacterEvent(' ')))
                throw new AssertionError("Paired character escaped an invalid-view handoff");
            press(GLFW.GLFW_KEY_SPACE);
            eq("fallback");
            release(GLFW.GLFW_KEY_SPACE);
            mode="start";
            focus(client,"first");
        } else if(stage==4) {
            checkFocused("Primary action");
            mode="fresh";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_SPACE);
            release(GLFW.GLFW_KEY_SPACE);
            eq("fallback","fresh");
            System.out.println("STICK focused-action smoke PASSED: remove, disable, failure, separate reactivation and updated argument");
            mode="start";
            focus(client,"first");
        } else if(stage==5) {
            client.setLastInputType(InputType.MOUSE);
            var position=at("Primary action");
            mode="removed";
            StickUi.refresh(screen);
            click(position);
            eq("fallback","fresh");
            var fallback=at("Fallback action");
            if(!fallback.equals(position)) throw new AssertionError("Fixture did not move fallback onto the previous target");
            click(fallback); // A separate click on the visible fallback still works.
            eq("fallback","fresh","fallback");
            mode="start";
            focus(client,"first");
        } else if(stage==6) {
            client.setLastInputType(InputType.MOUSE);
            var position=at("Primary action");
            mode="invalid";
            StickUi.refresh(screen);
            click(position);
            eq("fallback","fresh","fallback");
            mode="start";
            focus(client,"first");
        } else if(stage==7) {
            client.setLastInputType(InputType.MOUSE);
            var position=at("Primary action");
            mode="new-argument";
            StickUi.refresh(screen);
            click(position);
            eq("fallback","fresh","fallback","new-argument");
            System.out.println("STICK pointer-action smoke PASSED: no retarget, failed render, deliberate fallback and fresh argument");
            StickUi.open(new StickUi.Definition(Component.literal("Text limit smoke"),
                "stickfixture:text-limit-smoke","stickfixture:focus-smoke"),
                new StickUi.Controller(()->Map.of("cap",textLimit,"value",textValue),
                    Map.of("name",value->{edits.add(value);textValue=value;}),Map.of()));
            screen=client.screen;
            focus(client,"name");
        } else if(stage==8) {
            var field=textField();
            equal("A😀Z",field.getValue());
            field.moveCursorToEnd(false);
            field.setHighlightPos(1);
            textLimit=2;
            StickUi.refresh(screen);
        } else if(stage==9) {
            var field=textField();
            equal("A",field.getValue());
            equal(1,field.getCursorPosition());
            equal("",field.getHighlighted());
            equal(List.of(),edits);
            if(!screen.charTyped(new CharacterEvent('B'))) throw new AssertionError("Focused input rejected B");
            equal(List.of("AB"),edits);
            textValue="A😀Z";
            textLimit=4;
            StickUi.refresh(screen);
        } else if(stage==10) {
            var field=textField();
            equal("A😀Z",field.getValue());
            textLimit=3;
            StickUi.refresh(screen);
        } else if(stage==11) {
            var field=textField();
            equal("A😀",field.getValue()); // A full surrogate pair at the boundary remains.
            equal(3,field.getCursorPosition());
            equal(List.of("AB"),edits);
            System.out.println("STICK text-limit smoke PASSED: Unicode boundary, shrunken selection, continued typing and no phantom edit");
            if(!Boolean.getBoolean("stick.inspector")) {
                stage=15;
                return;
            }
            StickUi.openWindow(new StickUi.Definition(Component.literal("Pointer handoff smoke"),
                "stickfixture:pointer-smoke","stickfixture:focus-smoke"),
                new StickUi.Controller(()->Map.of("value",sliderValue),
                    Map.of("volume",value->{sliderValue=value;sliderEdits.add(value);}),Map.of()),
                StickUi.WindowOptions.inventory(188,108,136,82));
            screen=client.screen;
        } else if(stage==12) {
            client.setLastInputType(InputType.MOUSE);
            var range=range();
            var start=pointer(range.getX()+range.getWidth()/3.0,range.getY()+12,0);
            if(!screen.mouseClicked(start,false) || !screen.isDragging() || sliderEdits.isEmpty())
                throw new AssertionError("Slider down did not start its native drag");
            modalHandoff(start);
            if(screen.isDragging()) throw new AssertionError("Native drag survived modal");
            int editsBefore=sliderEdits.size();
            var end=pointer(range.getX()+range.getWidth()-6,range.getY()+12,0);
            if(screen.mouseDragged(end,50,0)) throw new AssertionError("Orphan drag consumed after modal");
            equal(editsBefore,sliderEdits.size());
        } else if(stage==13) {
            press(GLFW.GLFW_KEY_F8);
            release(GLFW.GLFW_KEY_F8);
            var range=range();
            var inspect=pointer(range.getX()+12,range.getY()+12,GLFW.GLFW_MOD_CONTROL);
            int editsBefore=sliderEdits.size();
            if(!screen.mouseClicked(inspect,false)) throw new AssertionError("Inspector did not capture Ctrl-click");
            equal(editsBefore,sliderEdits.size());
            modalHandoff(inspect);
            if(screen.mouseDragged(inspect,8,0)) throw new AssertionError("Inspector capture survived modal");
        } else if(stage==14) {
            var range=range();
            var start=pointer(range.getX()+range.getWidth()/3.0,range.getY()+12,0);
            var end=pointer(range.getX()+range.getWidth()-6,range.getY()+12,0);
            if(!screen.mouseClicked(start,false)) throw new AssertionError("Fresh drag could not start");
            int editsBefore=sliderEdits.size();
            if(!screen.mouseDragged(end,50,0) || sliderEdits.size()<=editsBefore)
                throw new AssertionError("Fresh drag did not update the slider");
            screen.mouseReleased(end);
            System.out.println("STICK modal-pointer smoke PASSED: slider cancellation, inspector cancellation and fresh drag");
        } else if(stage==15) {
            mode="nav-ready";
            StickUi.open(new StickUi.Definition(Component.literal("List navigation smoke"),
                "stickfixture:focus-smoke","stickfixture:focus-smoke"),
                new StickUi.Controller(()->{
                    if(mode.equals("invalid")) throw new IllegalStateException("Intentional fixture render error");
                    return Map.of("mode",mode);
                },Map.of(),Map.of("record",pressed::add)));
            screen=client.screen;
            focus(client,"first");
        } else if(stage==16) {
            checkFocused("Primary action");
            mode="nav-inserted";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_DOWN);
            release(GLFW.GLFW_KEY_DOWN);
            checkFocused("Inserted action");
            press(GLFW.GLFW_KEY_END);
            release(GLFW.GLFW_KEY_END);
            checkFocused("Last action");
            at("Last action");
            focus(client,"first");
        } else if(stage==17) {
            checkFocused("Primary action");
            mode="nav-removed";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_END);
            release(GLFW.GLFW_KEY_END);
            checkFocused("Fallback action");
            press(GLFW.GLFW_KEY_END);
            release(GLFW.GLFW_KEY_END);
            checkFocused("Last action");
            at("Last action");
            mode="nav-ready";
            focus(client,"first");
        } else if(stage==18) {
            checkFocused("Primary action");
            mode="invalid";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_DOWN);
            release(GLFW.GLFW_KEY_DOWN);
            checkFocused("Primary action");
            mode="nav-ready";
            StickUi.refresh(screen);
            press(GLFW.GLFW_KEY_DOWN);
            release(GLFW.GLFW_KEY_DOWN);
            checkFocused("Fallback action");
            eq("fallback","fresh","fallback","new-argument");
        } else {
            System.out.println("STICK list-navigation smoke PASSED: immediate insert, removal fallback, scroll reveal, failed view and recovery");
            client.stop();
        }
        stage++;
    }

    private static AbstractSliderButton range() {
        for(var child:screen.children()) if(child instanceof AbstractSliderButton slider && slider.visible)
            return slider;
        throw new AssertionError("Expected visible slider");
    }

    private static MouseButtonEvent pointer(double x,double y,int modifiers) {
        return new MouseButtonEvent(x,y,new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT,modifiers));
    }

    private static void modalHandoff(MouseButtonEvent release) {
        var client=Minecraft.getInstance();
        if(!StickUi.openModal(new StickUi.Definition(Component.literal("Temporary modal"),
            "stickfixture:focus-smoke","stickfixture:focus-smoke"),
            new StickUi.Controller(()->Map.of("mode","start"),Map.of(),Map.of("record",arg->{})),
            StickUi.WindowOptions.inventory(188,108,136,82))) throw new AssertionError("Modal failed to open");
        var child=client.screen;
        child.mouseReleased(release); // The physical release is delivered to the now-active child.
        if(!StickUi.close(child) || client.screen!=screen) throw new AssertionError("Modal failed to return");
    }

    private static EditBox textField() {
        if(!(screen.getFocused() instanceof EditBox field)) throw new AssertionError("Expected text field focus");
        return field;
    }

    private static void equal(Object expected,Object actual) {
        if(!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void focus(Minecraft client,String key) {
        client.setLastInputType(InputType.KEYBOARD_TAB);
        if(!StickUi.requestFocus(screen,key)) throw new AssertionError("Focus request was rejected: "+key);
    }

    private static void checkFocused(String label) {
        if(!(screen.getFocused() instanceof AbstractWidget button) || !button.getMessage().getString().equals(label))
            throw new AssertionError("Expected focus: "+label);
    }

    private static MouseButtonEvent at(String label) {
        for(var child:screen.children()) if(child instanceof AbstractWidget widget && widget.visible
                && widget.getMessage().getString().equals(label))
            return new MouseButtonEvent(widget.getX()+widget.getWidth()/2.0,widget.getY()+widget.getHeight()/2.0,
                    new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT,0));
        throw new AssertionError("Missing visible action: "+label);
    }
    private static void click(MouseButtonEvent event) {
        if(!screen.mouseClicked(event,false)) throw new AssertionError("Expected the click to be consumed");
        screen.mouseReleased(event);
    }
    private static void press(int key) {screen.keyPressed(new KeyEvent(key,0,0));}
    private static void release(int key) {screen.keyReleased(new KeyEvent(key,0,0));}
    private static void eq(String... expected) {
        if(!pressed.equals(List.of(expected))) throw new AssertionError("Unexpected actions: "+pressed);
    }
}
