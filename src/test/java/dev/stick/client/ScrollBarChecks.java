package dev.stick.client;

import java.util.Map;
import java.util.Random;

public final class ScrollBarChecks {
    public static void main(String[] args) {
        check(!ScrollBar.enabled("scroll-list",Map.of()));
        check(ScrollBar.enabled("scroll-list",Map.of("scrollbar","true")));
        check(!ScrollBar.enabled("scroll-list",Map.of("scrollbar","false")));
        invalid("row","true");
        invalid("scroll-list","yes");
        check(ScrollBar.gutter(true,9)==0);
        check(ScrollBar.gutter(true,10)==9);
        check(ScrollBar.gutter(false,30)==0);
        check(ScrollBar.of(new ScrollViewport(1,0,0,1))==null);
        check(ScrollBar.of(new ScrollViewport(1,6,0,0))==null);
        var tiny=ScrollBar.of(new ScrollViewport(0,6,0,1));
        check(tiny.thumbHeight()==1);
        var random=new Random(3812L);
        for(int i=0;i<1024;i++) {
            int height=6+random.nextInt(512), overflow=1+random.nextInt(100_000), top=random.nextInt(500)-250;
            int scroll=random.nextInt(overflow+1);
            var first=ScrollBar.of(new ScrollViewport(top,height,0,overflow));
            var last=ScrollBar.of(new ScrollViewport(top,height,overflow,overflow));
            var mid=ScrollBar.of(new ScrollViewport(top,height,scroll,overflow));
            check(first.thumbTop()==top+2);
            check(last.thumbTop()+last.thumbHeight()==top+height-2);
            check(first.thumbHeight()==last.thumbHeight() && last.thumbHeight()==mid.thumbHeight());
            check(first.thumbTop()<=mid.thumbTop() && mid.thumbTop()<=last.thumbTop());
            check(mid.onThumb(mid.thumbTop()) && !mid.onThumb(mid.thumbTop()+mid.thumbHeight()));
            check(mid.offsetAt(first.thumbTop()+3,3)==0);
            check(mid.offsetAt(last.thumbTop()+3,3)==overflow);
            check(mid.offsetAt(first.thumbTop()-999,3)==0 && mid.offsetAt(last.thumbTop()+999,3)==overflow);
            int roundtrip=mid.offsetAt(mid.thumbTop()+.5,.5);
            double quanta=(double)overflow/(mid.height()-mid.thumbHeight());
            check(Math.abs(roundtrip-scroll)<=Math.ceil(quanta/2)+1);
            check(mid.offsetAt(mid.thumbTop()+5,3)>=mid.offsetAt(mid.thumbTop()+4,3));
        }
        System.out.println("STICK scrollbar: 11 fixed checks and 1,024 round-trip cases passed");
    }
    private static void invalid(String tag,String mode) {
        try {
            ScrollBar.enabled(tag,Map.of("scrollbar",mode));
            throw new AssertionError("Wrong widget accepted a scrollbar");
        } catch(IllegalArgumentException expected) { }
    }
    private static void check(boolean pass) {
        if(!pass) throw new AssertionError("Scrollbar contract failed");
    }
}
