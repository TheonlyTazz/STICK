package dev.stick.client;

import java.util.List;

/** A full-visibility scroll plan, without mutating any viewport on failure. */
final class FocusReveal {
    private FocusReveal() {}

    // Windows are in innermost-to-outermost order, with coordinates from the current layout.
    static int[] offsets(int top,int height,int screenHeight,List<ScrollViewport> windows) {
        if(height<=0 || height>screenHeight) return null;
        int n=windows.size();
        var allowedLow=new long[n];
        var allowedHigh=new long[n];
        long low=0, high=screenHeight-height;
        // Project what the outer clips can expose back through each possible scroll range.
        for(int i=n-1;i>=0;i--) {
            var viewport=windows.get(i);
            low=Math.max(low,viewport.top());
            high=Math.min(high,(long)viewport.top()+viewport.height()-height);
            if(low>high) return null;
            allowedLow[i]=low;
            allowedHigh[i]=high;
            low-=viewport.offset(); // Minimum reachable input uses offset zero.
            high+=(long)viewport.maxOffset()-viewport.offset();
        }
        if(top<low || top>high) return null;

        var offsets=new int[n];
        long y=top;
        for(int i=0;i<n;i++) {
            var viewport=windows.get(i);
            long revealed=Math.clamp(y,allowedLow[i],allowedHigh[i]);
            offsets[i]=Math.toIntExact(viewport.offset()+y-revealed);
            y=revealed;
        }
        return offsets;
    }
}
