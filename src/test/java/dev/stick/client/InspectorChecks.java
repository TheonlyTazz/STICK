package dev.stick.client;

import dev.stick.client.StickInspector.Bounds;
import dev.stick.client.StickInspector.Target;
import dev.stick.client.InspectorKeys.Key;
import dev.stick.client.InspectorKeys.Result;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class InspectorChecks {
    private static int checks;
    public static void main(String[] args) {
        var b=new Bounds(0,0,20,20);
        var clip=new Bounds(4,4,10,10);
        var far=new Bounds(40,40,1,1);
        require(b.contains(0,0) && !b.contains(20,19), "bounds half-open");
        require(!b.contains(Double.NaN,0), "invalid pointer");
        require(b.intersect(clip).equals(clip), "exact interior clip");
        require(!b.intersect(far).contains(40,40), "disjoint clip");
        require(new Bounds(Integer.MAX_VALUE,0,2,1).contains((double)Integer.MAX_VALUE+1,0),"overflow-safe");
        var style=new HashMap<>(Map.of("color","#ffeedd"));
        var panel=new Target("Panel","demo:menu:1:1",b,b,style,0,false,"Display only");
        style.clear();
        require(panel.styles().size()==1,"frozen CSS");
        var control=new Target("Choice","demo:menu:4:2",b,clip,Map.of(),3,true,"Input enabled");
        var disjoint=new Target("Other","",far,b,Map.of(),0,false,"Disabled");
        require(control.clipped() && !panel.clipped() && disjoint.clipped(),"visible frame state");
        require(StickInspector.hit(List.of(panel,control),5,5).target()==control,"top painted target wins");
        var clipped=StickInspector.hit(List.of(panel,control),1,1);
        require(clipped.target()==panel && clipped.clippedAbove()==control,"reports shadowed clipped content");
        require(StickInspector.hit(List.of(control),1,1).target()==null,"clipped target is not a hit");
        require(StickInspector.hit(List.of(panel),20,20).target()==null,"nothing outside");
        require(StickInspector.inspectSelection(List.of(panel,control),1,1,true,control).target()==control,
            "keyboard selection ignores mouse and chooses the actual control supplied by the surface");
        require(!StickInspector.inspectSelection(List.of(panel,control),5,5,true,null).hasTarget(),
            "focus mode does not silently substitute mouse hover");
        require(!StickInspector.inspectSelection(List.of(panel,control),5,5,true,panel).hasTarget(),
            "display-only target cannot become a focused widget");
        require(StickInspector.inspectSelection(List.of(panel,control),1,1,false,control).target()==panel,
            "pointer mode is unaffected by keyboard focus");
        var hiddenFocus=new Target("Clipped","demo:menu:8:2",far,b,Map.of(),2,true,"Clipped");
        require(!StickInspector.inspectSelection(List.of(hiddenFocus),1,1,true,hiddenFocus).hasTarget(),
            "off-screen stale focus is not shown");
        try {
            new Bounds(0,0,-1,1);
            throw new AssertionError("accepted negative bounds");
        } catch (IllegalArgumentException expected) { checks++; }
        require(StickInspector.panelY(240,84,new Bounds(80,30,100,20))==152,
            "focus inspector stays clear of a top control");
        require(StickInspector.panelY(240,84,new Bounds(80,180,100,20))==4,
            "focus inspector stays clear of a bottom control");
        require(StickInspector.panelY(110,100,new Bounds(80,18,100,12))==4,
            "ties do not jump around constrained viewports");
        require(StickInspector.panelY(240,84,null)==4,"ordinary mouse overlay stays at the top");
        var keys=new InspectorKeys();
        require(keys.press(Key.TOGGLE,false,false,false)==Result.PASS,"disabled by default");
        require(keys.press(Key.TOGGLE,false,true,true)==Result.PASS,"modified chord passes through");
        require(keys.press(Key.TOGGLE,false,true,false)==Result.FIRED,"fresh explicit inspector opt-in");
        require(keys.press(Key.TOGGLE,true,true,false)==Result.HELD,"key repeat does not toggle");
        require(keys.release(Key.TOGGLE) && keys.press(Key.TOGGLE,true,true,false)==Result.FIRED,"release allows toggle");
        require(keys.press(Key.PIN,false,true,false)==Result.PASS,"pin only captures inside inspection");
        require(keys.press(Key.PIN,true,true,false)==Result.FIRED,"active overlay can pin");
        require(keys.press(Key.PAGE,true,true,false)==Result.FIRED,"page key has an independent latch");
        require(keys.press(Key.FOCUS,false,true,false)==Result.PASS,"focus mode shortcut is free with inspector closed");
        require(keys.press(Key.FOCUS,true,false,false)==Result.PASS,"focus mode shortcut requires opt-in");
        require(keys.press(Key.FOCUS,true,true,false)==Result.FIRED,"focus mode toggles explicitly");
        require(keys.press(Key.FOCUS,true,true,false)==Result.HELD,"repeat does not toggle focus mode");
        require(keys.release(Key.FOCUS),"focus mode key releases independently");
        require(!keys.release(null),"unrelated releases are not consumed");
        System.out.println("STICK InspectorChecks: "+checks+" checks passed");
    }
    private static void require(boolean value,String detail) {
        if(!value)throw new AssertionError(detail);
        checks++;
    }
}
