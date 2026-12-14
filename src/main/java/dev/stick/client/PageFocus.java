package dev.stick.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Pick plausible page destinations; Screen still decides which actions can be revealed. */
final class PageFocus {
    private PageFocus() {}
    record Position(int x,int y) {}
    private record Candidate(int index,long pageDistance,long columnDistance) {}

    static int[] order(List<Position> points,int from,int viewportHeight,boolean backwards) {
        if(viewportHeight<=0) return new int[0];
        var start=points.get(from);
        long target=(long)start.y+(backwards ? -viewportHeight : viewportHeight);
        var candidates=new ArrayList<Candidate>(points.size());
        for(int i=0;i<points.size();i++) {
            var next=points.get(i);
            if(backwards ? next.y>=start.y : next.y<=start.y) continue;
            candidates.add(new Candidate(i,Math.abs((long)next.y-target),Math.abs((long)next.x-start.x)));
        }
        // Stable ties keep authored order. X distance retains the column where possible.
        candidates.sort(Comparator.comparingLong(Candidate::pageDistance).thenComparingLong(Candidate::columnDistance));
        return candidates.stream().mapToInt(Candidate::index).toArray();
    }
}
