package dev.stick.client;

import java.util.ArrayList;
import java.util.List;

public final class AuroraMotionChecks {
    private record Band(int l,int t,int r,int b,int c) {}
    public static void main(String[] args) {
        check(AuroraMotion.period(null)==8400);
        check(AuroraMotion.period("4000ms")==4000);
        check(AuroraMotion.period("20000ms")==20000);
        check(AuroraMotion.phase(10,4000,false)==AuroraMotion.phase(4010,4000,false));
        check(AuroraMotion.phase(-1,4000,false)==AuroraMotion.phase(3999,4000,false));
        check(AuroraMotion.phase(10,4000,true)==AuroraMotion.phase(2900,4000,true));
        List<Band> last=null;
        int cases=0;
        for(int i=0;i<120;i++) {
            var out=bands(358,148,i/120.0,0xff44c9e6);
            check(!out.isEmpty() && out.size()<=96);
            for(var b:out) {
                check(b.l>=22 && b.r<=356 && b.t>=32 && b.b<=156);
                check(b.r>b.l && b.b>b.t && b.c>>>24<=16);
            }
            if(i==60)check(!out.equals(last));
            if(i==0)last=out;
            cases++;
        }
        check(bands(358,148,0.125,0xff44c9e6).equals(bands(358,148,1.125,0xff44c9e6)));
        check(bands(20,40,0,0xff0000ff).isEmpty());
        check(bands(100,100,0,0x000000ff).isEmpty());
        System.out.println("STICK Aurora motion checks passed across "+cases+" phases");
    }

    private static List<Band> bands(int w,int h,double phase,int c) {
        var shapes=new ArrayList<Band>();
        AuroraMotion.paint((l,t,r,b,argb)->shapes.add(new Band(l,t,r,b,argb)),10,20,w,h,phase,c);
        return shapes;
    }
    private static void check(boolean value) {
        if(!value)throw new AssertionError("Invalid decorative motion band");
    }
}
