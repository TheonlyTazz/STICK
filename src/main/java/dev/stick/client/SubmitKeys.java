package dev.stick.client;

/** The native key callback does not distinguish repeats. Keep a press latched until release. */
final class SubmitKeys {
    private int held;
    private int inherited;
    private static int flag(boolean keypad) { return keypad ? 2 : 1; }

    boolean tryPress(boolean keypad) {
        int flag=flag(keypad);
        if ((held&flag)!=0) return false;
        held|=flag;
        return true;
    }

    void inheritHeld(SubmitKeys previous) { inherited=previous.held | previous.inherited; }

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
