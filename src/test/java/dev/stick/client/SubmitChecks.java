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
        for (int i=0;i<16;i++)
            expect(SubmitKeys.canActivate((i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0)==(i==15),"both controls must be visible and active");
        System.out.println("STICK submit checks passed (23 assertions)");
    }
    private static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
