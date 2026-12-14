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
    private MenuPlacements() {}

    static Map<String,Point> prepare(Set<String> expected, Area panel, List<Socket> sockets, List<Area> controls) {
        var points = new LinkedHashMap<String,Point>();
        var footprint = new ArrayList<Area>();
        for (var socket : sockets) {
            if (!expected.contains(socket.name)) throw new IllegalArgumentException("Unbound menu slot: "+socket.name);
            if (points.containsKey(socket.name)) throw new IllegalArgumentException("Repeated menu slot: "+socket.name);
            var box=socket.box;
            if (box.width<SOCKET || box.height<SOCKET)
                throw new IllegalArgumentException("Menu slot needs at least 18x18 GUI pixels: "+socket.name);
            var inside=new Area(box.x+(box.width-SOCKET)/2,box.y+(box.height-SOCKET)/2,SOCKET,SOCKET);
            if (!panel.covers(inside)) throw new IllegalArgumentException("Menu slot is clipped: "+socket.name);
            if (footprint.stream().anyMatch(inside::overlaps) || controls.stream().anyMatch(inside::overlaps))
                throw new IllegalArgumentException("Menu slot overlaps another input: "+socket.name);
            footprint.add(inside);
            points.put(socket.name,new Point(inside.x+1-panel.x,inside.y+1-panel.y));
        }
        if (points.size()!=expected.size())
            throw new IllegalArgumentException("Missing menu slot(s): "+expected.stream().filter(k->!points.containsKey(k)).sorted().toList());
        return Collections.unmodifiableMap(points);
    }
}
