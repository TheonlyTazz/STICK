package dev.stick.client;

import java.util.ArrayList;
import java.util.List;

public final class ModalReturnFocusChecks {
    public static void main(String[] args) {
        var opener=WidgetKey.of("choose","");
        var next=WidgetKey.of("name","");
        var path=WidgetKey.of(null,"choose");
        check(next,opener,next,List.of(next),true);
        check(next,opener,opener,List.of(next,opener),true);
        check(next,opener,null,List.of(next,opener),false);
        check(null,opener,opener,List.of(opener),true);
        check(next,next,null,List.of(next),false);
        check(next,null,next,List.of(next),true);
        check(next,null,null,List.of(next),false);
        check(null,null,next,List.of(),false);
        check(null,path,path,List.of(path),true);
        check(opener,path,path,List.of(opener,path),true);
        System.out.println("STICK modal return focus checks passed (10 cases).");
    }

    private static void check(WidgetKey preferred,WidgetKey original,WidgetKey reachable,
                              List<WidgetKey> expected,boolean restored) {
        var attempts=new ArrayList<WidgetKey>();
        var ok=ModalReturnFocus.restore(preferred,original,key->{attempts.add(key);return key.equals(reachable);});
        if(ok!=restored || !attempts.equals(expected)) throw new AssertionError(attempts+" vs "+expected);
    }
}
