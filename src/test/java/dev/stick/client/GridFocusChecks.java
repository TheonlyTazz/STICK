package dev.stick.client;

import java.util.Arrays;
import java.util.List;
import static dev.stick.client.GridFocus.Direction.*;

public final class GridFocusChecks {
    private static int checked;
    public static void main(String[] args) {
        var grid=List.of(box(0,0), box(24,0), box(0,18), box(24,18), box(0,36));
        eq(new int[]{1}, GridFocus.order(grid,0,RIGHT));
        eq(new int[]{0}, GridFocus.order(grid,1,LEFT));
        eq(new int[]{3,2,4}, GridFocus.order(grid,1,DOWN));
        eq(new int[]{1,0}, GridFocus.order(grid,3,UP));
        eq(new int[]{4}, GridFocus.order(grid,3,DOWN)); // Short final row.
        eq(new int[]{}, GridFocus.order(grid,1,RIGHT));
        eq(new int[]{}, GridFocus.order(grid,4,LEFT));
        eq(new int[]{}, GridFocus.order(grid,0,UP));
        eq(new int[]{2,0,3,1}, GridFocus.order(grid,4,UP));
        var skipped=List.of(box(24,0), box(0,18), box(24,36));
        eq(new int[]{2,1}, GridFocus.order(skipped,0,DOWN)); // Keep column past a removed/disabled button.
        var unequal=List.of(new GridFocus.Bounds(0,0,10,30),new GridFocus.Bounds(20,15,20,12),
                new GridFocus.Bounds(30,0,20,0), new GridFocus.Bounds(40,30,20,10));
        eq(new int[]{1}, GridFocus.order(unequal,0,RIGHT)); // Row overlap, not equal top edge.
        var tie=List.of(box(0,0), box(24,0), box(24,0));
        eq(new int[]{1,2}, GridFocus.order(tie,0,RIGHT)); // Stable authored order for exact ties.
        eq(new int[]{}, GridFocus.order(List.of(new GridFocus.Bounds(0,0,0,8),box(8,0)),0,RIGHT));
        eq(new int[]{1}, GridFocus.order(List.of(box(Integer.MIN_VALUE,0),box(Integer.MAX_VALUE,0)),0,RIGHT));
        System.out.println("STICK grid focus: "+checked+" keyboard navigation checks passed");
    }

    private static GridFocus.Bounds box(int x,int y) { return new GridFocus.Bounds(x,y,20,14); }
    private static void eq(int[] expected,int[] actual) {
        if(!Arrays.equals(expected,actual))
            throw new AssertionError("Expected "+Arrays.toString(expected)+" but got "+Arrays.toString(actual));
        checked++;
    }
}
