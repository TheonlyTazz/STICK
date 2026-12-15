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
        for (int i=0;i<16;i++)
            expect(SubmitKeys.canActivate((i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0)==(i==15),"both controls must be visible and active");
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
        System.out.println("STICK submit and fallback paint checks passed (36 assertions)");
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
