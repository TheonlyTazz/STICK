package dev.stick.client;

import dev.stick.client.HelpPlacement.Rect;

public final class HelpPlacementChecks {
    public static void main(String[] args) {
        var panel=new Rect(298,132,204,214);
        var button=new Rect(306,236,188,20);
        for(int[] screen:new int[][]{{800,480},{400,240},{320,240},{260,180},{200,130}}) {
            var surface=new Rect(screen[0]/4,screen[1]/4,screen[0]/2,screen[1]/2);
            var boss=new Rect(screen[0]/3,screen[1]/3,screen[0]/4,20);
            for(int w=8;w<=176;w+=8) for(int h=8;h<=98;h+=10) {
                var out=HelpPlacement.outside(screen[0],screen[1],surface,boss,w,h);
                if(out!=null) safe(out,surface,screen[0],screen[1]);
            }
        }
        var side=HelpPlacement.outside(800,480,panel,button,124,8);
        if(side==null || side.x()!=517) throw new AssertionError(side);
        var left=HelpPlacement.outside(800,480,new Rect(600,150,180,120),new Rect(620,166,140,20),120,8);
        if(left==null || left.right()+HelpPlacement.FRAME+3!=600) throw new AssertionError(left);
        var below=HelpPlacement.outside(338,260,new Rect(40,70,260,120),new Rect(45,102,250,20),100,18);
        if(below==null || below.y()!=205) throw new AssertionError(below);
        var above=HelpPlacement.outside(338,225,new Rect(40,70,260,140),new Rect(45,102,250,20),100,18);
        if(above==null || above.bottom()+HelpPlacement.FRAME+3!=70) throw new AssertionError(above);
        var blocked=HelpPlacement.outside(180,120,new Rect(4,4,172,112),new Rect(4,60,172,22),50,8);
        if(blocked!=null) throw new AssertionError(blocked);
        var occupied=panel.union(new Rect(506,245,80,20));
        var besideOverflow=HelpPlacement.outside(800,480,occupied,button,124,8);
        if(besideOverflow==null || besideOverflow.x()!=601) throw new AssertionError(besideOverflow);
        System.out.println("STICK help placement: 1,100 compact and wide cases, six explicit lane checks passed");
    }

    private static void safe(Rect text,Rect panel,int w,int h) {
        int f=HelpPlacement.FRAME;
        if(text.x()-f<2 || text.y()-f<2 || text.right()+f>w-2 || text.bottom()+f>h-2)
            throw new AssertionError("Offscreen: "+text);
        if(text.x()-f<panel.right() && text.right()+f>panel.x()
                && text.y()-f<panel.bottom() && text.bottom()+f>panel.y())
            throw new AssertionError("Covered panel: "+text);
    }
}
