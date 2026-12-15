package dev.stick.client;

import dev.stick.validation.RangeSpec;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Minecraft owns pointer capture and narration; STICK draws a separate value readout and exact-step track. */
final class StickRangeField extends AbstractSliderButton {
    private RangeSpec spec;
    private int index;
    private String label, model;
    private Consumer<String> change;
    Tooltip help;
    int ink = 0xff2b3028;

    StickRangeField() { super(0, 0, 9, 20, Component.empty(), 0); }

    void bind(RangeSpec spec, String label, String model, Consumer<String> change) {
        // View refreshes (including asset reloads) never publish changes to the draft.
        if (!active || !visible || this.spec != null && (!model.equals(this.model)
                || this.spec.min().compareTo(spec.min()) != 0 || this.spec.step().compareTo(spec.step()) != 0
                || this.spec.steps() != spec.steps())) dragging = false;
        this.spec = spec;
        this.label = label;
        this.model = model;
        this.change = change;
        index = spec.selected();
        value = (double) index / spec.steps();
        updateMessage();
    }

    @Override protected void setValue(double next) {
        if (active && visible && Double.isFinite(next)) choose(spec.snap(next));
    }

    @Override public void setFocused(boolean focused) {
        super.setFocused(focused);
        canChangeValue = focused;
        if (!focused) dragging = false;
    }

    void cancelPointerGesture() { dragging=false; }

    @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        if (dragging) super.onDrag(event, dx, dy);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!active || !visible || !isFocused()
                || (event.modifiers() & (GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0)
            return false;
        return switch (event.key()) {
            case GLFW.GLFW_KEY_LEFT -> { choose(index - 1); yield true; }
            case GLFW.GLFW_KEY_RIGHT -> { choose(index + 1); yield true; }
            case GLFW.GLFW_KEY_HOME -> { choose(0); yield true; }
            case GLFW.GLFW_KEY_END -> { choose(spec.steps()); yield true; }
            default -> false;
        };
    }

    private void choose(int target) {
        int bounded = Math.clamp(target, 0, spec.steps());
        if (bounded == index) return;
        index = bounded;
        value = (double) index / spec.steps();
        updateMessage();
        applyValue();
    }

    @Override protected void updateMessage() {
        setMessage(Component.translatableWithFallback("options.generic_value", "%s: %s", label, spec.number(index) + spec.suffix()));
    }

    @Override protected void applyValue() { change.accept(spec.number(index)); }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mx, int my, float tick) {
        int x = getX(), y = getY(), width = getWidth(), height = getHeight();
        var font = Minecraft.getInstance().font;
        String amount = spec.number(index) + spec.suffix();
        int right = x + width - 5;
        int textColor = active ? ink : 0xff686b63;
        if (height >= 19 && width >= 18) {
            String shownAmount = font.plainSubstrByWidth(amount, width - 10);
            int size = font.width(shownAmount);
            int labelWidth = Math.max(0, width - size - 16);
            String shownLabel = font.plainSubstrByWidth(label, labelWidth);
            int baseline = y + 2;
            graphics.text(font, shownLabel, x + 5, baseline, textColor, false);
            graphics.text(font, shownAmount, right - size, baseline, textColor, false);
        }
        // Keep the visual endpoints aligned with Minecraft's inherited pointer mapping.
        int left = x + HANDLE_WIDTH / 2, end = x + width - HANDLE_WIDTH / 2;
        int trackY = y + (height >= 19 ? height - 6 : height / 2);
        int thumb = left + (int) Math.round((end - left) * value);
        if (height >= 8) {
            graphics.fill(left, trackY - 1, end + 1, trackY + 2, active ? 0xff777b70 : 0xff999b94);
            graphics.fill(left, trackY - 1, thumb + 1, trackY + 2, active ? 0xff50764e : 0xff767d73);
            graphics.fill(thumb - 3, trackY - 4, thumb + 4, trackY + 5, active ? 0xff405d3e : 0xff757a70);
            graphics.fill(thumb - 2, trackY - 3, thumb + 3, trackY + 4, active ? 0xffe6edda : 0xffb7bab1);
        }
        if (mx >= 0) handleCursor(graphics);
    }

    @Override public void updateWidgetNarration(NarrationElementOutput out) {
        super.updateWidgetNarration(out);
        if (help != null) help.updateNarration(out);
    }
}
