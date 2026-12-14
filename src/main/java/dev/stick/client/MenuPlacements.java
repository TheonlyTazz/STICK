package dev.stick.client;

import java.util.*;

/** A validated geometry transaction, independent of Minecraft rendering and storage. */
final class MenuPlacements {
    static final int SOCKET = 18;
    record Area(int x, int y, int width, int height) {
        boolean covers(Area a) {
            return a.x >= x && a.y >= y && (long)a.x+a.width <= (long)x+width && (long)a.y+a.height <= (long)y+height;
        }
        boolean overlaps(Area a) {
            return width>0 && height>0 && a.width>0 && a.height>0
                && x<(long)a.x+a.width && a.x<(long)x+width && y<(long)a.y+a.height && a.y<(long)y+height;
        }
    }
    record Socket(String name, Area box) {}
    record Point(int x,int y) {}
    enum Problem { UNBOUND, REPEATED, TOO_SMALL, CLIPPED, SLOT_OVERLAP, CONTROL_OVERLAP }

    static final class InvalidSocket extends IllegalArgumentException {
        final Problem problem;
        final int socketIndex, relatedIndex;
        InvalidSocket(Problem problem, int socketIndex, int relatedIndex, String message) {
            super(message);
            this.problem=problem;
            this.socketIndex=socketIndex;
            this.relatedIndex=relatedIndex;
        }
    }

    private MenuPlacements() {}

    static Map<String,Point> prepare(Set<String> expected, Area panel, List<Socket> sockets, List<Area> controls) {
        var points = new LinkedHashMap<String,Point>();
        var footprint = new ArrayList<Area>();
        for (int i=0;i<sockets.size();i++) {
            var socket=sockets.get(i);
            if (!expected.contains(socket.name))
                throw new InvalidSocket(Problem.UNBOUND,i,-1,"Unbound menu slot: "+socket.name);
            if (points.containsKey(socket.name))
                throw new InvalidSocket(Problem.REPEATED,i,-1,"Repeated menu slot: "+socket.name);
            var box=socket.box;
            if (box.width<SOCKET || box.height<SOCKET)
                throw new InvalidSocket(Problem.TOO_SMALL,i,-1,
                    "Menu slot needs at least 18x18 GUI pixels; got "+box.width+"x"+box.height+".");
            var inside=new Area(box.x+(box.width-SOCKET)/2,box.y+(box.height-SOCKET)/2,SOCKET,SOCKET);
            if (!panel.covers(inside))
                throw new InvalidSocket(Problem.CLIPPED,i,-1,"Menu slot is clipped. Move it inside the menu panel.");
            int blocked=firstOverlap(inside,footprint);
            if (blocked>=0)
                throw new InvalidSocket(Problem.SLOT_OVERLAP,i,blocked,"Menu slot overlaps another slot.");
            blocked=firstOverlap(inside,controls);
            if (blocked>=0)
                throw new InvalidSocket(Problem.CONTROL_OVERLAP,i,blocked,"Menu slot overlaps an input control.");
            footprint.add(inside);
            points.put(socket.name,new Point(inside.x+1-panel.x,inside.y+1-panel.y));
        }
        if (points.size()!=expected.size())
            throw new IllegalArgumentException("Missing menu slot(s): "+expected.stream().filter(k->!points.containsKey(k)).sorted().toList());
        return Collections.unmodifiableMap(points);
    }

    private static int firstOverlap(Area target,List<Area> areas) {
        for(int i=0;i<areas.size();i++) if(target.overlaps(areas.get(i))) return i;
        return -1;
    }
}
