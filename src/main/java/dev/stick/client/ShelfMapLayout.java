package dev.stick.client;

import java.util.List;

/** Shared pure geometry for the demo renderer and its pointer hit tester. */
final class ShelfMapLayout {
    record Shelf(String id,String label,int percentX,int percentY,boolean blocked) {}
    record Region(int x,int y,int width,int height) {
        boolean contains(int px,int py) { return px>=x && px<x+width && py>=y && py<y+height; }
    }

    static final List<Shelf> SHELVES=List.of(
        new Shelf("west-north","West north",20,20,false),
        new Shelf("west-center","West center",20,50,false),
        new Shelf("west-south","West south",20,80,false),
        new Shelf("east-north","East north",80,20,false),
        new Shelf("east-center","East center",80,50,true),
        new Shelf("east-south","East south",80,80,false)
    );

    static Region region(Shelf shelf,int w,int h) {
        int half=Math.max(1,Math.min(10,Math.min(w,h)/9));
        return new Region(w*shelf.percentX/100-half,h*shelf.percentY/100-half,half*2+1,half*2+1);
    }

    static String shelfAt(int x,int y,int width,int height) {
        if(width<32 || height<32 || x<0 || y<0 || x>=width || y>=height)return null;
        for(var shelf:SHELVES) if(region(shelf,width,height).contains(x,y))return shelf.id;
        return null;
    }
}
