package dev.stick.client;

/** Geometry only. Coordinates describe the complete tooltip, including Minecraft's frame. */
final class HelpPlacement {
    private static final int EDGE=2, GAP=3;
    static final int FRAME=12; // TooltipRenderUtil padding (3) plus sprite margin (9).

    private HelpPlacement() {}

    record Rect(int x,int y,int width,int height) {
        int right(){return x+width;}
        int bottom(){return y+height;}
        Rect union(Rect other) {
            int left=Math.min(x,other.x),top=Math.min(y,other.y);
            return new Rect(left,top,Math.max(right(),other.right())-left,Math.max(bottom(),other.bottom())-top);
        }
    }

    /** Return a text origin (inset from the frame), or no room without covering the surface. */
    static Rect outside(int screenW,int screenH,Rect surface,Rect control,int contentW,int contentH) {
        int w=contentW+FRAME*2,h=contentH+FRAME*2;
        if(w>screenW-2*EDGE || h>screenH-2*EDGE) return null;
        int alignedX=clamp(control.x,EDGE,screenW-EDGE-w);
        int centeredY=clamp(control.y+(control.height-h)/2,EDGE,screenH-EDGE-h);
        if(surface.right()+GAP+w<=screenW-EDGE)
            return text(surface.right()+GAP,centeredY,contentW,contentH);
        if(surface.x-GAP-w>=EDGE)
            return text(surface.x-GAP-w,centeredY,contentW,contentH);
        if(surface.bottom()+GAP+h<=screenH-EDGE)
            return text(alignedX,surface.bottom()+GAP,contentW,contentH);
        if(surface.y-GAP-h>=EDGE)
            return text(alignedX,surface.y-GAP-h,contentW,contentH);
        return null;
    }

    private static Rect text(int x,int y,int w,int h){return new Rect(x+FRAME,y+FRAME,w,h);}
    private static int clamp(int value,int min,int max){return Math.max(min,Math.min(max,value));}
}
