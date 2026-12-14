package dev.stick.client;

/** Gentle paint-only orbit. Kept independent of tick speed, layout, and game state. */
final class AuroraMotion {
    private static final double TAU=2*Math.PI;
    private static final int STRIPES=16, INSET=12;
    private static final int DEFAULT_PERIOD=8400;

    static int period(String text) {
        return text==null ? DEFAULT_PERIOD : Math.clamp(Integer.parseInt(text.substring(0,text.length()-2)),4000,20000);
    }

    static double phase(long now,int millis,boolean still) {
        return still ? 0.125 : (double)Math.floorMod(now,millis)/millis;
    }

    static void paint(RoundedFrame.Sink sink,int x,int y,int w,int h,double phase,int argb) {
        int span=w-2*INSET, height=h-2*INSET;
        if(span<12 || height<12 || (argb>>>24)==0) return;
        // Layer two bounded diffuse lobes; they never reach the panel's rounded corners.
        double angle=phase*TAU;
        lobe(sink,x+INSET,y+INSET,span,height,0.65+0.12*Math.sin(angle),0.38+0.16*Math.cos(angle),argb,1);
        lobe(sink,x+INSET,y+INSET,span,height,0.33+0.09*Math.cos(angle),0.69+0.12*Math.sin(angle),argb,0.48);
    }

    private static void lobe(RoundedFrame.Sink sink,int x,int y,int w,int h,double cx,double cy,int argb,double strength) {
        int maxAlpha=Math.min(48,(argb>>>24));
        for(int i=0;i<STRIPES;i++) {
            int top=y+i*h/STRIPES, bottom=y+(i+1)*h/STRIPES;
            if(top==bottom) continue;
            double by=((i+0.5)/STRIPES-cy)/0.70;
            if(Math.abs(by)>=1) continue;
            double reach=0.57*Math.sqrt(1-by*by);
            double center=cx*w;
            for(int j=0;j<3;j++) {
                double half=(reach*w)*(1-j*0.25);
                int left=Math.max(x,x+(int)Math.floor(center-half));
                int right=Math.min(x+w,x+(int)Math.ceil(center+half));
                int shade=(int)Math.round(maxAlpha*strength*(1-by*by)*(0.18+j*0.03));
                if(right>left && shade>0) sink.paint(left,top,right,bottom,(argb&0xffffff)|(shade<<24));
            }
        }
    }
}
