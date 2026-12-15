package dev.stick.client;

/** Small, platform-independent latch; native key repeats must not toggle the diagnostic overlay. */
final class InspectorKeys {
    enum Key { TOGGLE, PIN, PAGE, FOCUS }
    enum Result { PASS, HELD, FIRED }
    private int held;
    private static int mask(Key key) { return 1 << key.ordinal(); }

    Result press(Key key,boolean active,boolean available,boolean modified) {
        if(key==null || !available || modified || (!active && key!=Key.TOGGLE)) return Result.PASS;
        int bit=mask(key);
        if((held&bit)!=0) return Result.HELD;
        held|=bit;
        return Result.FIRED;
    }

    boolean release(Key key) {
        if(key==null) return false;
        int bit=mask(key);
        boolean wasHeld=(held&bit)!=0;
        held&=~bit;
        return wasHeld;
    }
}
