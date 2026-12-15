package dev.stick.client;

import java.util.function.BooleanSupplier;

/** The native key callback does not distinguish repeats. Keep a press latched until release. */
final class SubmitKeys {
    private static final int SPACE=4, ESCAPE=8;
    private int held;
    private int inherited;
    private static int flag(boolean keypad) { return keypad ? 2 : 1; }

    boolean tryPress(boolean keypad) {
        int flag=flag(keypad);
        if ((held&flag)!=0) return false;
        held|=flag;
        return true;
    }

    // The old screen is removed immediately after this transfer.
    void inheritHeld(SubmitKeys previous) { inherited=previous.held | previous.inherited; }

    /** Track Space without changing repeats inside an unchanged view. */
    boolean pressSpace() { held|=SPACE; return !spaceBlocked(); }
    boolean spaceBlocked() { return (inherited&SPACE)!=0; }
    boolean pressEscape() { held|=ESCAPE; return (inherited&ESCAPE)==0; }
    void blockEscapeUntilRelease() { inherited|=held&ESCAPE; }
    void releaseEscape() { held&=~ESCAPE; inherited&=~ESCAPE; }
    void releaseSpace() { held&=~SPACE; inherited&=~SPACE; }
    void blockHeldForFocusHandoff() { inherited|=held&~ESCAPE; }

    boolean refreshFocusedAction(BooleanSupplier refresh, BooleanSupplier sameEligibleAction) {
        if (refresh.getAsBoolean() && sameEligibleAction.getAsBoolean()) return true;
        blockHeldForFocusHandoff();
        return false;
    }

    boolean blockedByHandoff(boolean keypad) { return (inherited & flag(keypad))!=0; }

    void release(boolean keypad) {
        held&=~flag(keypad);
        inherited&=~flag(keypad);
    }

    void reset() { held=0; inherited=0; }

    static boolean canActivate(boolean sourceVisible, boolean sourceActive, boolean buttonVisible, boolean buttonActive) {
        return sourceVisible && sourceActive && buttonVisible && buttonActive;
    }
}
