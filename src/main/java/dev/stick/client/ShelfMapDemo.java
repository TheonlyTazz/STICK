package dev.stick.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.List;
import java.util.Map;

/** Client-only demonstration using sample data; does not inspect or modify BEER or the world. */
final class ShelfMapDemo {
    private static final String DEFAULT="west-north";
    private static final List<Map<String,Object>> MODEL=ShelfMapLayout.SHELVES.stream()
        .map(row->Map.<String,Object>of("id",row.id(),"label",row.label(),"blocked",row.blocked())).toList();
    private String selected=DEFAULT;
    private boolean blockedOnly;

    static void open() {
        var demo=new ShelfMapDemo();
        StickUi.open(new StickUi.Definition(Component.literal("STICK | Shelf map"),
                "stick:demo/map","stick:demo/map"),
            new StickUi.Controller(demo::view,Map.of(),
                Map.of("selectShelf",demo::select,"reset",ignored->demo.selected=DEFAULT,
                        "toggleBlocked",ignored->demo.blockedOnly=!demo.blockedOnly),
                Map.of("stick:shelf-map",new MapWidget())));
    }

    private void select(String id) {
        for(var shelf:ShelfMapLayout.SHELVES) if(shelf.id().equals(id)) {selected=id;return;}
    }
    private Map<String,?> view() {
        var current=MODEL.stream().filter(s->s.get("id").equals(selected)).findFirst().orElseThrow();
        return Map.of("shelves",MODEL,"selected",current,"activeCount",5,"blockedCount",1,"blockedOnly",blockedOnly);
    }

    private static final class MapWidget implements StickUi.InteractiveWidget {
        private final ItemStack shelf=new ItemStack(Items.BOOKSHELF);
        private final ItemStack table=new ItemStack(Items.ENCHANTING_TABLE);
        private final ItemStack blocker=new ItemStack(Items.AMETHYST_BLOCK);

        @Override public String hit(int x,int y,int w,int h,Map<String,String> attrs) {
            return ShelfMapLayout.shelfAt(x,y,w,h);
        }

        @Override public void draw(GuiGraphicsExtractor g,int x,int y,int w,int h,Map<String,String> attrs) {
            if(w<32||h<32)return;
            for(int i=14;i<w-8;i+=14)g.fill(x+i,y+4,x+i+1,y+h-4,0xff293a35);
            for(int i=14;i<h-8;i+=14)g.fill(x+4,y+i,x+w-4,y+i+1,0xff293a35);
            int centerY=y+h/2;
            for(int i=w/2+12;i<w*80/100-12;i+=5)g.fill(x+i,centerY,x+i+2,centerY+1,0xffffba7b);
            g.item(table,x+w/2-8,centerY-8);
            if(w>=118)g.item(blocker,x+w*65/100-8,centerY-8);
            String current=attrs.get("selected");
            for(var at:ShelfMapLayout.SHELVES) {
                var cell=ShelfMapLayout.region(at,w,h);
                int l=x+cell.x(),t=y+cell.y(),r=l+cell.width(),b=t+cell.height();
                int border=at.id().equals(current)?0xffffd78f:at.blocked()?0xffd69a72:0xff629779;
                g.fill(l,t,r,b,border);
                g.fill(l+1,t+1,r-1,b-1,at.blocked()?0xff47332e:0xff21362c);
                g.item(shelf,(l+r)/2-8,(t+b)/2-8);
                if(at.blocked())g.fill(r-5,t+2,r-2,t+5,0xffffba7b);
            }
        }
    }
}
