package dev.stick;

import java.util.Map;
import java.util.function.Consumer;

/** Keep choices local to a single screen until the player explicitly applies them. */
final class MotionDraft {
    private final boolean original;
    private final boolean forced;
    private boolean draft;

    MotionDraft(boolean original,boolean forced) {
        this.original=original;
        this.forced=forced;
        draft=original;
    }

    void choose(boolean still) {
        if(!forced) draft=still;
    }

    boolean apply(Consumer<Boolean> save) {
        if(!changed()) return false;
        save.accept(draft);
        return true;
    }

    Map<String,?> snapshot() {
        return Map.of("still",previewStill(),"forced",forced,"changed",changed());
    }

    boolean previewStill() { return forced || draft; }

    private boolean changed() { return !forced && draft!=original; }
}
