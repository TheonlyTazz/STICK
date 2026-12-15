package dev.stickfixture;

import java.util.Map;
import dev.stick.StickPreferences;
import dev.stick.client.StickUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Purely visual hero companion; the deliberate actions still live on the Java controller. */
final class StudioHero {
    private final boolean reduced=StickPreferences.reducedMotion();
    private boolean motion=true;

    void open() {
        StickUi.open(new StickUi.Definition(Component.literal("Signal Studio"),"stickfixture:hero","stickfixture:hero"),
            new StickUi.Controller(()->Map.of("motion",motion,"reduced",reduced),Map.of(),
                Map.of("settings",arg->FixtureMod.openSettings("stickfixture:glass"),
                    "motion",arg->{if(!reduced) motion=!motion;}),
                Map.of("stickfixture:prism",StudioHero::prism)));
    }

    private static void prism(GuiGraphicsExtractor g,int x,int y,int w,int h,Map<String,String> attrs) {
        int cx=x+w/2, cy=y+h/2;
        int span=Math.min(w,h);
        if(span<52)return;
        // Faceted beacon, with gold horizon and two cool orbital tracks. The image is native paint.
        int r=Math.min(53,span*43/100);
        for(int ring=0;ring<2;ring++) {
            double ratio=ring==0?0.98:0.73;
            for(int step=0;step<64;step++) {
                double a=step*Math.PI/32.0-0.18;
                int dx=(int)Math.round(Math.cos(a)*r*ratio);
                int dy=(int)Math.round(Math.sin(a)*r*ratio*(ring==0?0.62:0.90)-dx*0.20);
                pixel(g,cx+dx,cy+dy,1,ring==0?0x966ddbdc:0x738aabff);
            }
        }
        for(int dy=-34;dy<=34;dy++) {
            int abs=Math.abs(dy);
            int k=21-(abs*21/35);
            if(k<1)continue;
            int edge=dy<0?0xffcdfdf3:0xff83e4f0;
            g.fill(cx-k,cy+dy,cx+k+1,cy+dy+1,edge);
            if(k>2) {
                g.fill(cx-k+1,cy+dy,cx,cy+dy+1,dy<0?0xff73e4e6:0xff326e9d);
                g.fill(cx,cy+dy,cx+k,cy+dy+1,dy<0?0xffa4f5ea:0xff408eaf);
            }
        }
        g.fill(cx-11,cy-1,cx+12,cy+1,0xffe6fff7);
        g.fill(cx,cy-16,cx+1,cy+19,0xffe6fff7);
        for(int i=0;i<3;i++) {
            int px=cx-r+i*(r-5), py=cy+r/2-(i%2)*r;
            pixel(g,px,py,2,0xffffefb8);
        }
        for(int i=0;i<5;i++) {
            int py=cy+r/2+7+i*3;
            if(py>=y+h)break;
            int half=11+i*5;
            g.fill(cx-half,py,cx+half,py+1,0x443fe8dc);
        }
    }

    private static void pixel(GuiGraphicsExtractor g,int x,int y,int size,int c) {g.fill(x,y,x+size,y+size,c);}
}
