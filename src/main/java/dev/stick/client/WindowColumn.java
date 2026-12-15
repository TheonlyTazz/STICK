package dev.stick.client;

/** Height budget for header, one scrolling body, and footer in a native window. */
final class WindowColumn {
    static Plan fit(int viewport,int padding,int gap,int[] heights,int fill,int min,int max,int panelMin) {
        int fixed=padding+Math.max(0,heights.length-1)*gap;
        for(int i=0;i<heights.length;i++) if(i!=fill) fixed+=heights[i];
        var sized=heights.clone();
        sized[fill]=Math.max(Math.max(1,min),Math.min(max,viewport-fixed));
        return new Plan(sized,Math.max(panelMin,Math.max(viewport,fixed+sized[fill])));
    }

    record Plan(int[] heights,int contentHeight) {
        int height(int index) { return heights[index]; }
    }
}
