package dev.stick.client;

import dev.stick.template.TemplateExtensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Client API. Construct/open on the Minecraft client thread. */
public final class StickUi {
    private StickUi() {}

    public record Definition(Component title, String template, String stylesheet) {
        public Definition {
            Objects.requireNonNull(title);
            Assets.id(template);
            Assets.id(stylesheet);
        }
    }

    /** Native chrome only. Widget styling still comes from the screen's stylesheet. */
    public enum WindowTheme { GLASS, INVENTORY }

    /** Sizes are logical Minecraft GUI pixels and are clamped to the viewport. */
    public record WindowOptions(int width, int height, int minWidth, int minHeight,
                                boolean movable, boolean resizable, WindowTheme theme) {
        public WindowOptions {
            Objects.requireNonNull(theme);
            if (minWidth<100 || minHeight<66 || width<minWidth || height<minHeight || width>2048 || height>2048)
                throw new IllegalArgumentException("Invalid STICK window sizes");
        }
        public WindowOptions(int width,int height,int minWidth,int minHeight,boolean movable,boolean resizable) {
            this(width,height,minWidth,minHeight,movable,resizable,WindowTheme.GLASS);
        }
        public WindowOptions(int width,int height,int minWidth,int minHeight) {
            this(width,height,minWidth,minHeight,true,true);
        }
        public static WindowOptions inventory(int width,int height,int minWidth,int minHeight) {
            return new WindowOptions(width,height,minWidth,minHeight,true,true,WindowTheme.INVENTORY);
        }
    }

    /** Values may contain only maps, lists, and scalars. Action names and writable fields are explicit. */
    public record Controller(Supplier<Map<String, ?>> view, Map<String, Consumer<String>> inputs,
                             Map<String, Consumer<String>> actions, Map<String, CustomWidget> customWidgets,
                             TemplateExtensions templateExtensions) {
        public Controller {
            Objects.requireNonNull(view);
            inputs = Map.copyOf(inputs);
            actions = Map.copyOf(actions);
            customWidgets = Map.copyOf(customWidgets);
            Objects.requireNonNull(templateExtensions);
        }
        public Controller(Supplier<Map<String, ?>> view, Map<String, Consumer<String>> inputs,
                          Map<String, Consumer<String>> actions, Map<String, CustomWidget> customWidgets) {
            this(view, inputs, actions, customWidgets, TemplateExtensions.none());
        }
        public Controller(Supplier<Map<String, ?>> view, Map<String, Consumer<String>> inputs,
                          Map<String, Consumer<String>> actions) {
            this(view, inputs, actions, Map.of());
        }
    }

    /** A mod-supplied renderer for a namespaced widget. The host retains input and layout. */
    @FunctionalInterface
    public interface CustomWidget {
        void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                  Map<String, String> attributes);
    }

    /**
     * Optional pointer hit-testing for a registered widget with a named action.
     * Coordinates are logical pixels relative to the widget, constrained to its bounds.
     * Return a data argument for the registered action, or null for a non-interactive region.
     * Keyboard activation keeps using the template's default arg.
     */
    public interface InteractiveWidget extends CustomWidget {
        String hit(int x, int y, int width, int height, Map<String, String> attributes);
    }

    public static Screen screen(Definition definition, Controller controller, Screen parent) {
        return new StickScreen(definition, controller, parent);
    }

    public static void open(Definition definition, Controller controller) {
        Minecraft client = Minecraft.getInstance();
        client.setScreen(screen(definition, controller, client.screen));
    }

    public static Screen window(Definition definition, Controller controller, Screen parent, WindowOptions options) {
        return new StickScreen(definition,controller,parent,Objects.requireNonNull(options),false);
    }

    /** A settings window for an existing menu, preserving the parent's pause request in singleplayer. */
    public static Screen settingsWindow(Definition definition, Controller controller, Screen parent, WindowOptions options) {
        return new StickScreen(definition,controller,parent,Objects.requireNonNull(options),false).keepParentPause();
    }

    /** Open an opt-in movable/resizable native screen; existing screen APIs are unchanged. */
    public static void openWindow(Definition definition, Controller controller, WindowOptions options) {
        Minecraft client=Minecraft.getInstance();
        client.setScreen(window(definition,controller,client.screen,options));
    }

    /** Stack an input-blocking window over the current STICK screen. Returns false outside STICK or at the depth cap. */
    public static boolean openModal(Definition definition, Controller controller, WindowOptions options) {
        Minecraft client=Minecraft.getInstance();
        if (client==null || !client.isSameThread() || !(client.screen instanceof StickScreen parent)
                || parent.modalDepth()>=4) return false;
        var child=new StickScreen(definition,controller,parent,Objects.requireNonNull(options),true);
        // A modal remains part of its parent screen for singleplayer pause.
        child.keepParentPause();
        parent.suspendForModal();
        child.inheritHeldEnter(parent);
        client.setScreen(child);
        return true;
    }

    /** Close only the specified screen if it is still on top. */
    public static boolean close(Screen screen) {
        var client=Minecraft.getInstance();
        if (client==null || !client.isSameThread() || client.screen!=screen || !(screen instanceof StickScreen stick))
            return false;
        stick.onClose();
        return true;
    }

    /**
     * Close the current modal and focus an authored control in its refreshed parent.
     * If the control is missing, disabled or unreachable, try the original focused control.
     * Use after a committed choice; Escape and ordinary close still return to the opener.
     * True means the modal closed, not that focus was available. Never activates the destination.
     */
    public static boolean closeModalAndFocus(Screen screen, String parentKey) {
        var client=Minecraft.getInstance();
        if (client==null || !client.isSameThread() || client.screen!=screen || !(screen instanceof StickScreen stick)
                || !FocusRequest.validKey(parentKey)) return false;
        return stick.closeModalAndFocus(WidgetKey.of(parentKey,""));
    }

    /**
     * Queue one focus/reveal by authored widget key after the current view updates.
     * Call on the client thread, typically from an explicit action. True means queued, not focused.
     * Unknown, disabled or unreachable targets are ignored. This never activates a widget.
     */
    public static boolean requestFocus(Screen screen, String authoredKey) {
        return requestFocus(screen, authoredKey, null);
    }

    /**
     * As above, preferring to reveal the named ancestor region as well as the control.
     * If the region is missing, crosses a scroll viewport, or cannot fit, reveal the control alone.
     */
    public static boolean requestFocus(Screen screen, String authoredKey, String regionKey) {
        var stick = surface(screen);
        if (stick==null) return false;
        var client=Minecraft.getInstance();
        return client!=null && client.isSameThread() && client.screen==screen && stick.requestFocus(authoredKey,regionKey);
    }

    /**
     * Queue one focus/reveal of the first reachable, enabled text field with a nonblank
     * field-error, in authored order after the view updates. Use from an explicit
     * validation action on the current client screen. True means queued, not focused.
     * With no eligible field the request expires; it never activates controls.
     */
    public static boolean requestFirstInvalidFieldFocus(Screen screen) {
        var stick = surface(screen);
        if (stick==null) return false;
        var client=Minecraft.getInstance();
        return client!=null && client.isSameThread() && client.screen==screen && stick.requestFirstInvalidFieldFocus();
    }

    /** Mark an externally updated controller dirty; call on the client thread. */
    public static void refresh(Screen screen) {
        var stick=surface(screen);
        if(stick!=null) stick.invalidateView();
    }

    private static StickScreen surface(Screen screen) {
        return screen instanceof StickScreen stick ? stick
            : screen instanceof StickContainerScreen<?> nativeMenu ? nativeMenu.surface() : null;
    }
}
