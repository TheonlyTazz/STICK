package dev.stick.client;

public final class RoundedFrameChecks {
    public static void main(String[] args) {
        final int fill=0xab224466, outline=0x9f99aacc;
        int cases=0;
        for(int w=1;w<=26;w++) for(int h=1;h<=24;h++)
            for(int requested:new int[]{0,1,3,7,12,20}) for(int stroke:new int[]{0,1,2,7,31}) {
                final int width=w,height=h;
                int[] pixels=new int[w*h];
                int r=RoundedFrame.radius(w,h,requested);
                int t=Math.min(stroke,Math.min(w,h));
                int iw=w-2*t, ih=h-2*t;
                int inner=RoundedFrame.radius(iw,ih,r-t);
                int[] calls={0};
                RoundedFrame.paint((x1,y1,x2,y2,c)->{
                    if(x1<0||y1<0||x2>width||y2>height)throw new AssertionError("out of bounds");
                    calls[0]++;
                    for(int y=y1;y<y2;y++)for(int x=x1;x<x2;x++) {
                        int at=y*width+x;
                        if(pixels[at]!=0)throw new AssertionError("overlapping translucent bands");
                        pixels[at]=c;
                    }
                },0,0,w,h,requested,stroke,fill,outline);
                if(calls[0]>175) throw new AssertionError("unbounded paint bands");
                for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                    int expected=!inside(x,y,w,h,r) ? 0
                        : inside(x-t,y-t,iw,ih,inner) ? fill : outline;
                    if(expected!=pixels[y*w+x]) throw new AssertionError(w+"x"+h+" "+requested+" "+stroke+" "+x+","+y);
                }
                cases++;
            }
        long[] calls={0};
        RoundedFrame.paint((a,b,c,d,e)->calls[0]++,0,0,1800,800,12,1,fill,outline);
        if(calls[0]>95)throw new AssertionError("large panels should not use a command per scanline");
        System.out.println("Rounded frames: "+cases+" geometry cases and large-panel paint limit passed");
    }

    private static boolean inside(int x,int y,int w,int h,int radius) {
        if(x<0||y<0||x>=w||y>=h)return false;
        int ox=Math.max(0,2*radius-1-2*Math.min(x,w-1-x));
        int oy=Math.max(0,2*radius-1-2*Math.min(y,h-1-y));
        return ox*ox+oy*oy<=4*radius*radius;
    }
}
