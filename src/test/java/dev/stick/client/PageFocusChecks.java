package dev.stick.client;

import java.util.Arrays;
import java.util.List;

public final class PageFocusChecks {
    public static void main(String[] args) {
        var grid=List.of(p(5,0),p(25,0),p(5,20),p(25,20),p(5,40),p(25,40),p(5,60),p(25,60));
        eq(new int[]{5,4,3,7,2,6},PageFocus.order(grid,1,40,false));
        eq(new int[]{1,0,3,2},PageFocus.order(grid,5,50,true));
        eq(new int[]{6,7},PageFocus.order(grid,4,999,false));
        eq(new int[]{},PageFocus.order(grid,7,40,false));
        eq(new int[]{},PageFocus.order(grid,0,40,true));
        eq(new int[]{},PageFocus.order(grid,0,0,false));
        eq(new int[]{2,1},PageFocus.order(List.of(p(5,0),p(0,20),p(4,20)),0,20,false));
        eq(new int[]{1,2},PageFocus.order(List.of(p(5,0),p(4,20),p(6,20)),0,20,false));
        eq(new int[]{2,1},PageFocus.order(List.of(p(5,0),p(5,14),p(50,35)),0,35,false));
        eq(new int[]{1},PageFocus.order(List.of(p(Integer.MIN_VALUE,Integer.MIN_VALUE),
                p(Integer.MAX_VALUE,Integer.MAX_VALUE)),0,Integer.MAX_VALUE,false));
        System.out.println("STICK page focus: 10 keyboard navigation checks passed");
    }
    private static PageFocus.Position p(int x,int y) { return new PageFocus.Position(x,y); }
    private static void eq(int[] expected,int[] actual) {
        if(!Arrays.equals(expected,actual))
            throw new AssertionError("Expected "+Arrays.toString(expected)+" but got "+Arrays.toString(actual));
    }
}
