package dev.stick.client;

public final class SubmitChecks {
    public static void main(String[] args) {
        var keys=new SubmitKeys();
        expect(keys.tryPress(false),"fresh regular Enter");
        expect(!keys.tryPress(false),"regular repeat ignored");
        expect(keys.tryPress(true),"keypad is tracked separately");
        expect(!keys.tryPress(true),"keypad repeat ignored");
        keys.release(false);
        expect(keys.tryPress(false),"release rearms regular Enter");
        expect(!keys.tryPress(true),"other key still held");
        keys.reset();
        expect(keys.tryPress(true) && keys.tryPress(false),"screen removal rearms");
        var from=new SubmitKeys();
        var modal=new SubmitKeys();
        var parent=new SubmitKeys();
        expect(from.tryPress(false),"opening Enter starts fresh");
        modal.inheritHeld(from);
        from.reset();
        expect(modal.blockedByHandoff(false) && !modal.blockedByHandoff(true),"opening Enter cannot repeat in modal");
        parent.inheritHeld(modal);
        modal.reset();
        expect(parent.blockedByHandoff(false),"held Enter stays blocked across nested handoff");
        parent.release(false);
        expect(!parent.blockedByHandoff(false) && parent.tryPress(false),"release allows separate parent submit");
        expect(modal.tryPress(true),"confirming keypad Enter starts fresh");
        parent.inheritHeld(modal);
        expect(parent.blockedByHandoff(true) && !parent.blockedByHandoff(false),"confirm does not suppress other Enter");
        parent.reset();
        expect(!parent.blockedByHandoff(true),"removal drops inherited key state");
        from.reset();
        expect(from.pressSpace() && from.pressSpace(),"ordinary Space still repeats");
        modal.inheritHeld(from);
        from.reset();
        expect(modal.spaceBlocked() && !modal.pressSpace(),"Space key and paired character cannot enter a new modal");
        parent.inheritHeld(modal);
        modal.reset();
        expect(parent.spaceBlocked() && !parent.pressSpace(),"held Space cannot reopen an underlying modal");
        parent.releaseSpace();
        expect(!parent.spaceBlocked() && parent.pressSpace(),"a fresh Space can type or activate after release");
        parent.reset();
        expect(modal.pressEscape(),"first Escape dismisses the active modal");
        parent.inheritHeld(modal);
        modal.reset();
        expect(!parent.pressEscape() && !parent.pressEscape(),"held Escape cannot dismiss the underlying screen");
        expect(parent.pressSpace() && !parent.blockedByHandoff(false),"an inherited Escape does not block unrelated input");
        parent.releaseEscape();
        expect(parent.pressEscape(),"separate Escape can dismiss the next screen");
        parent.reset();
        expect(parent.pressEscape(),"screen removal clears inherited Escape");
        var drag=new SubmitKeys();
        expect(drag.pressEscape(),"first Escape cancels the gesture");
        drag.blockEscapeUntilRelease();
        expect(!drag.pressEscape(),"held Escape after drag cancel cannot close the window");
        drag.releaseEscape();
        expect(drag.pressEscape(),"deliberate Escape still closes the window");
        for (int i=0;i<16;i++)
            expect(SubmitKeys.canActivate((i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0)==(i==15),"both controls must be visible and active");
        keys.reset();
        expect(keys.tryPress(false) && keys.pressSpace() && keys.pressSpace(),"ordinary Space repeat unchanged");
        keys.blockHeldForFocusHandoff();
        expect(keys.blockedByHandoff(false) && !keys.pressSpace(),"held activators cannot reach replacement");
        expect(!keys.blockedByHandoff(true),"keypad Enter was not held");
        keys.release(false);
        keys.releaseSpace();
        expect(keys.tryPress(false) && keys.pressSpace(),"released activators work again");
        var freshAction=new SubmitKeys();
        var refreshed=new java.util.concurrent.atomic.AtomicBoolean();
        expect(freshAction.tryPress(false),"fresh key before queued render");
        expect(freshAction.refreshFocusedAction(()->{refreshed.set(true);return true;},refreshed::get),
                "render is current before checking focus and eligibility");
        expect(!freshAction.blockedByHandoff(false),"same enabled action may still run");
        expect(!freshAction.refreshFocusedAction(()->true,()->false) && freshAction.blockedByHandoff(false),
                "removed, clipped or disabled button cannot submit; repeat cannot hit fallback");
        freshAction.release(false);
        expect(freshAction.tryPress(false) && freshAction.refreshFocusedAction(()->true,()->true),
                "fresh Enter can activate highlighted replacement");
        freshAction.reset();
        expect(freshAction.pressSpace(),"fresh Space before queued render");
        expect(!freshAction.refreshFocusedAction(()->false,()->{throw new AssertionError("invalid view");})
                && freshAction.spaceBlocked() && !freshAction.pressSpace(),
                "invalid new view blocks both Space repeat and the separately delivered character");
        freshAction.releaseSpace();
        expect(freshAction.pressSpace() && freshAction.refreshFocusedAction(()->true,()->true),"repaired view allows fresh Space");
        freshAction.reset();
        expect(freshAction.tryPress(true) && !freshAction.refreshFocusedAction(()->true,()->false)
                && freshAction.blockedByHandoff(true) && !freshAction.blockedByHandoff(false),
                "keypad Enter is blocked independently after focus handoff");
        WidgetKey a=WidgetKey.of("a",""), b=WidgetKey.of("b",""), c=WidgetKey.of("c",""), d=WidgetKey.of("d","");
        var order=java.util.List.of(a,b,c,d);
        var attempts=new java.util.ArrayList<WidgetKey>();
        expect(ListFocusFallback.restore(order,b,key->{attempts.add(key);return key.equals(d);})
                && attempts.equals(java.util.List.of(c,d)),"seek next eligible actions first");
        attempts.clear();
        expect(ListFocusFallback.restore(order,b,key->{attempts.add(key);return key.equals(a);})
                && attempts.equals(java.util.List.of(c,d,a)),"fall back to nearest earlier action");
        expect(!ListFocusFallback.restore(order,WidgetKey.of("gone",""),key->true),"unknown anchor cannot handoff");
        expect(!ListFocusFallback.restore(order,b,key->false),"no eligible action leaves focus unchanged");
        var enabled=ControlPalette.forWidget(true,false,false);
        var disabled=ControlPalette.forWidget(true,false,true);
        expect(enabled.fill()!=disabled.fill() && enabled.ink()!=disabled.ink(),"unstyled disabled button is visually distinct");
        expect(ControlPalette.forWidget(false,true,false).ink()!=ControlPalette.forWidget(false,true,true).ink(),
                "unedited fields have a distinct fallback ink");
        expect(ControlPalette.forWidget(false,false,true).fill()==0,"plain content does not gain a disabled background");
        expect(contrast(disabled.ink(),disabled.fill())>4.5,"disabled labels remain readable");
        var checked=ControlPalette.forWidget(true,false,false,true);
        expect(checked.fill()!=enabled.fill() && checked.outline()!=enabled.outline(),"unstyled toggle has a checked appearance");
        expect(ControlPalette.forWidget(true,false,true,true).equals(disabled),"disabled appearance takes precedence");
        System.out.println("STICK submit and fallback paint checks passed (65 assertions)");
    }
    private static double contrast(int a,int b) {
        double x=luminance(a), y=luminance(b);
        return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }
    private static double luminance(int color) {
        return .2126*light(color>>16&255)+.7152*light(color>>8&255)+.0722*light(color&255);
    }
    private static double light(int channel) {
        double normalized=channel/255d;
        return normalized<=.04045 ? normalized/12.92 : Math.pow((normalized+.055)/1.055,2.4);
    }
    private static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
