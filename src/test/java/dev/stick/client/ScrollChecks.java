package dev.stick.client;

/** Standalone contracts for native scroll geometry. */
public final class ScrollChecks {
    public static void main(String[] args) {
        var middle=new ScrollViewport(40,100,60,220);
        eq(60,middle.reveal(58,25),"visible row never jumps");
        eq(85,middle.reveal(140,25),"offscreen lower row is revealed");
        eq(40,middle.reveal(20,25),"offscreen upper row is revealed");
        eq(0,middle.reveal(-900,25),"top clamps");
        eq(220,middle.reveal(900,25),"bottom clamps");
        eq(80,middle.reveal(60,200),"tall row aligns top");
        eq(220,middle.step(Integer.MAX_VALUE),"step does not overflow");
        eq(0,middle.step(Integer.MIN_VALUE),"negative step does not overflow");
        eq(220,new ScrollViewport(40,100,400,220).offset(),"shorter content clamps retained scroll");
        eq(0,new ScrollViewport(40,0,50,0).reveal(80,40),"empty viewport stays at origin");
        System.out.println("STICK scroll checks passed (10 assertions)");
    }
    private static void eq(int expected,int actual,String name) {
        if(expected!=actual)throw new AssertionError(name+": expected "+expected+", got "+actual);
    }
}
