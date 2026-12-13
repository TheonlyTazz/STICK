package dev.stick.client;

import java.util.Objects;
import java.util.HashSet;

public final class MapWidgetChecks {
    public static void main(String[] args) {
        var ids=new HashSet<String>();
        for(var shelf:ShelfMapLayout.SHELVES){
            if(!ids.add(shelf.id()))throw new AssertionError("duplicate shelf id");
            for(int[] size:new int[][]{{210,110},{142,79},{65,40}}){
                var r=ShelfMapLayout.region(shelf,size[0],size[1]);
                eq(shelf.id(),ShelfMapLayout.shelfAt(r.x()+r.width()/2,r.y()+r.height()/2,size[0],size[1]));
            }
        }
        eq(null,ShelfMapLayout.shelfAt(105,55,210,110));
        eq(null,ShelfMapLayout.shelfAt(-1,20,210,110));
        eq(null,ShelfMapLayout.shelfAt(210,20,210,110));
        eq(null,ShelfMapLayout.shelfAt(12,9,25,26));
        System.out.println("STICK map hit checks passed (22 assertions)");
    }
    private static void eq(String expected,String actual) {
        if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
    }
}
