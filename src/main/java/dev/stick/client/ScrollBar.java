package dev.stick.client;

import java.util.Map;

/** Native scrollbar geometry in logical GUI coordinates, independent of input and rendering. */
record ScrollBar(int top,int height,int thumbTop,int thumbHeight,int maxOffset) {
    static final int GUTTER=9, TRACK_WIDTH=4, EDGE=2, MIN_THUMB=8;

    static boolean enabled(String tag,Map<String,String> attrs) {
        String mode=attrs.get("scrollbar");
        if(mode==null) return false;
        if(!tag.equals("scroll-list") || !mode.equals("true") && !mode.equals("false"))
            throw new IllegalArgumentException("'scrollbar' requires true or false on a scroll-list");
        return mode.equals("true");
    }

    static int gutter(boolean enabled,int contentWidth) {
        return enabled && contentWidth>GUTTER ? GUTTER : 0;
    }

    static ScrollBar of(ScrollViewport view) {
        int height=view.height()-2*EDGE;
        if(height<2 || view.maxOffset()==0) return null;
        long total=(long)view.height()+view.maxOffset();
        int min=Math.min(MIN_THUMB,height-1);
        int thumb=(int)Math.clamp((height*(long)view.height()+total/2)/total,min,height-1);
        int travel=height-thumb;
        int offset=(int)((travel*(long)view.offset()+view.maxOffset()/2L)/view.maxOffset());
        int top=view.top()+EDGE;
        return new ScrollBar(top,height,top+offset,thumb,view.maxOffset());
    }

    boolean onThumb(double y) { return y>=thumbTop && y<thumbTop+thumbHeight; }

    int offsetAt(double y,double grab) {
        double ratio=(y-grab-top)/(height-thumbHeight);
        if(!Double.isFinite(ratio)) return 0;
        return (int)Math.round(Math.clamp(ratio,0.0,1.0)*maxOffset);
    }
}
