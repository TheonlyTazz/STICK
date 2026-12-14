package dev.stick.client;

/** Pixel-centre raster in logical GUI coordinates. The centre is emitted as a single band. */
final class RoundedFrame {
    private static final int CAP = 12;
    private static final int[][] INSET = new int[CAP+1][];
    static {
        for(int r=0;r<=CAP;r++) {
            INSET[r]=new int[r];
            for(int y=0;y<r;y++) {
                int dy=2*r-2*y-1, x=0;
                while(x<r) {
                    int dx=2*r-2*x-1;
                    if(dx*dx+dy*dy<=4*r*r) break;
                    x++;
                }
                INSET[r][y]=x;
            }
        }
    }
    @FunctionalInterface interface Sink { void paint(int x1,int y1,int x2,int y2,int color); }

    static int radius(int width,int height,int requested) {
        return Math.max(0,Math.min(CAP,Math.min(requested,Math.min(width,height)/2)));
    }

    private static int edge(int row,int height,int radius) {
        int near=Math.min(row,height-1-row);
        return near<radius ? INSET[radius][near] : 0;
    }

    private static int boundary(int row,int height,int radius) {
        return row<radius || row>=height-radius ? row+1 : height-radius;
    }

    static void paint(Sink sink,int x,int y,int w,int h,int radius,int border,int fill,int outline) {
        if(w<=0 || h<=0) return;
        int r=radius(w,h,radius), t=Math.clamp(border,0,Math.min(w,h));
        int innerW=w-2*t, innerH=h-2*t, innerR=radius(innerW,innerH,r-t);
        for(int row=0; row<h; ) {
            int end=boundary(row,h,r), inset=edge(row,h,r);
            int l=x+inset, right=x+w-inset;
            if(innerW<=0 || innerH<=0 || row>=h-t) {
                band(sink,l,y+row,right,y+end,outline);
            } else if(row<t) {
                end=Math.min(end,t);
                band(sink,l,y+row,right,y+end,outline);
            } else {
                int innerRow=row-t;
                end=Math.min(end,t+boundary(innerRow,innerH,innerR));
                int insetInner=t+edge(innerRow,innerH,innerR);
                int innerL=Math.min(right,Math.max(l,x+insetInner));
                int innerRight=Math.max(innerL,Math.min(right,x+w-insetInner));
                band(sink,l,y+row,innerL,y+end,outline);
                band(sink,innerL,y+row,innerRight,y+end,fill);
                band(sink,innerRight,y+row,right,y+end,outline);
            }
            row=end;
        }
    }

    private static void band(Sink sink,int x,int y,int right,int bottom,int argb) {
        if(x<right && (argb>>>24)!=0) sink.paint(x,y,right,bottom,argb);
    }
}
