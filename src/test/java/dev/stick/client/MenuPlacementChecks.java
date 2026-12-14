package dev.stick.client;

import java.util.*;
import static dev.stick.client.MenuPlacements.*;

public final class MenuPlacementChecks {
    private static int assertions;
    private static final Area PANEL=new Area(22,14,190,126);
    private static void is(boolean value) {
        assertions++;
        if(!value) throw new AssertionError("Native geometry assertion "+assertions);
    }
    private static void refuses(Runnable action,String reason) {
        try {action.run();throw new AssertionError("Expected "+reason);}
        catch(IllegalArgumentException rejection) {is(rejection.getMessage().contains(reason));}
    }
    public static void main(String[] args) {
        var input=new Socket("in",new Area(30,22,18,18));
        var output=new Socket("out",new Area(48,22,18,18));
        var keys=Set.of("in","out");
        var first=prepare(keys,PANEL,List.of(input,output),List.of());
        is(first.get("in").equals(new Point(9,9)));
        is(first.get("out").equals(new Point(27,9)));
        var swapped=prepare(keys,PANEL,List.of(new Socket("out",input.box()),new Socket("in",output.box())),List.of());
        is(swapped.get("in").equals(first.get("out")));
        is(swapped.get("out").equals(first.get("in")));
        refuses(()->prepare(keys,PANEL,List.of(input),List.of()),"Missing");
        refuses(()->prepare(keys,PANEL,List.of(input,input),List.of()),"Repeated");
        refuses(()->prepare(keys,PANEL,List.of(new Socket("foreign",input.box())),List.of()),"Unbound");
        refuses(()->prepare(keys,PANEL,List.of(input,new Socket("out",new Area(47,22,18,18))),List.of()),"overlaps");
        refuses(()->prepare(keys,PANEL,List.of(input,output),List.of(new Area(65,30,4,8))),"overlaps");
        refuses(()->prepare(keys,PANEL,List.of(input,new Socket("out",new Area(20,22,18,18))),List.of()),"clipped");
        refuses(()->prepare(keys,PANEL,List.of(input,new Socket("out",new Area(49,16,17,18))),List.of()),"18x18");
        var bigger=prepare(keys,PANEL,List.of(input,new Socket("out",new Area(50,22,24,20))),List.of(new Area(71,23,2,18)));
        is(bigger.get("out").equals(new Point(32,10)));
        var random=new Random(125);
        for(int i=0;i<512;i++) {
            int dx=random.nextInt(128),dy=random.nextInt(128);
            var position=prepare(keys,new Area(PANEL.x()+dx,PANEL.y()+dy,PANEL.width(),PANEL.height()),
                List.of(new Socket("in",new Area(30+dx,22+dy,18,18)),new Socket("out",new Area(48+dx,22+dy,18,18))),List.of());
            is(position.equals(first));
        }
        System.out.println("Menu placements: "+assertions+" checks passed");
    }
}
