package dev.stick.demo;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

public final class CatalogPagerChecks {
    private static int checked;
    public static void main(String[] args) {
        var catalog=IntStream.rangeClosed(1,63).mapToObj(i->i % 3 == 0 ? "bell brass "+i : "iron slab "+i).toList();
        var scans=new AtomicInteger();
        var pager=new CatalogPager<>(catalog,item->{scans.incrementAndGet();return item;},12);
        equal(0,scans.get());
        equal(63,pager.view().total());
        equal(6,pager.view().pages());
        equal(1,pager.view().first());
        equal(12,pager.view().last());
        equal(false,pager.view().hasPrevious());
        equal(true,pager.view().hasNext());
        pager.move(-1);
        equal(0L,pager.view().revision());
        pager.search(" IRON   slab ");
        equal(63,scans.get());
        equal(42,pager.view().total());
        equal(4,pager.view().pages());
        equal("iron slab 1",pager.view().rows().getFirst());
        for(int i=0;i<100;i++)pager.view();
        pager.search("iron slab");
        equal(63,scans.get());
        var combined=new java.util.ArrayList<String>();
        for (int i=0;i<4;i++) {
            combined.addAll(pager.view().rows());
            pager.move(1);
        }
        equal(catalog.stream().filter(s->s.contains("slab")).toList(),combined);
        equal(37,pager.view().first());
        equal(42,pager.view().last());
        equal(false,pager.view().hasNext());
        equal(true,pager.view().hasPrevious());
        long end=pager.view().revision();
        pager.move(1);pager.move(50);
        equal(end,pager.view().revision());
        pager.move(-1);
        equal(3,pager.view().number());
        pager.search("bell brass");
        equal(126,scans.get());
        equal(1,pager.view().number());
        equal(21,pager.view().total());
        equal(true,pager.view().revision()>end);
        pager.search("not anywhere");
        equal(List.of(),pager.view().rows());
        equal(0,pager.view().total());
        equal(0,pager.view().first());
        equal(false,pager.view().hasNext());
        pager.search(" ");
        equal(63,pager.view().total());
        equal(189,scans.get());
        System.out.println("STICK catalog pager checks passed ("+checked+" assertions)");
    }
    private static void equal(Object expected,Object actual) {
        if(!Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+"; got "+actual);
        checked++;
    }
}
