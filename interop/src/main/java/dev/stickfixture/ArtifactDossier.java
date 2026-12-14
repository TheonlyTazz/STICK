package dev.stickfixture;

import dev.stick.client.StickUi;
import dev.stick.client.WindowedCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** An opt-in, offline, independently packaged content browser and reference exhibit. */
@EventBusSubscriber(modid="stickfixture", value=Dist.CLIENT)
public final class ArtifactDossier {
    private static final String ASSET="stickfixture:artifact-dossier";
    private static final int ROWS=6;
    private static final Map<String,Note> ARCHIVE=Map.of(
        "minecraft:echo_shard",new Note("DEEP DARK • ARCHIVE 01","Echo, kept in glass",
            "A dark sliver with a cold blue edge. The Archive leaves it unpolished so the broken face catches the lanternlight.",
            "Search ancient city chests. Eight shards surround a compass in the crafting grid.",
            "A recovery compass points toward your last death location while you are in the same dimension."),
        "minecraft:amethyst_shard",new Note("GEODE • ARCHIVE 02","A note in violet",
            "There are no bells in the lower Archive. A geode cluster marks the quiet hours instead.",
            "Harvest mature amethyst clusters. Keep the budding amethyst in place if you want another cluster to grow.",
            "Combine a shard with copper ingots to craft a spyglass."),
        "minecraft:ender_pearl",new Note("THE END • ARCHIVE 03","A small way through",
            "A round stone kept in a felt cradle. Catalogued by destination, never by distance.",
            "Dropped by endermen; pearls can also be obtained through some trades and barters.",
            "Throw one to teleport to its landing point, at a cost to your health.")
    );
    private static final String ECHO="minecraft:echo_shard", COPPER="minecraft:copper_ingot";
    private static final Map<String,Map<String,?>> RECIPES=Map.of(
        ECHO,Map.of("ingredients",List.of(ECHO,ECHO,ECHO,ECHO,"minecraft:compass",ECHO,ECHO,ECHO,ECHO),
                    "result","minecraft:recovery_compass"),
        "minecraft:amethyst_shard",Map.of("ingredients",List.of("","minecraft:amethyst_shard","","",COPPER,"","",COPPER,""),
                                         "result","minecraft:spyglass")
    );
    private static ArtifactDossier active;
    private enum Tab { STORY, NOTES, CATALOG }
    private record Entry(String id, String label, String search) {
        Entry(String id,String label) { this(id,label,label+" "+id); }
        Map<String,String> data() { return Map.of("id",id,"name",label); }
    }
    private record Note(String marker,String title,String story,String provenance,String usage) {}
    private record Region(int left,int top,int right,int bottom) {
        boolean contains(double x,double y) { return x>=left&&x<right&&y>=top&&y<bottom; }
    }

    private final WindowedCatalog<Entry> catalog;
    private final Map<String,Entry> registry;
    private Entry selected;
    private ItemStack selectedStack;
    private Tab tab=Tab.STORY;
    private String query="";
    private Screen screen;
    private Region wheelRegion;
    private double wheelRemainder;

    private ArtifactDossier() {
        List<Entry> all=BuiltInRegistries.ITEM.stream()
            .map(item->Map.entry(BuiltInRegistries.ITEM.getKey(item),item.getDefaultInstance()))
            .filter(pair->!pair.getValue().isEmpty())
            .map(pair->new Entry(pair.getKey().toString(),pair.getValue().getHoverName().getString()))
            .sorted(Comparator.comparing(Entry::label,String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id)).toList();
        registry=all.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(Entry::id,e->e));
        catalog=new WindowedCatalog<>(all,Entry::search,ROWS);
        select(registry.getOrDefault("minecraft:echo_shard",all.getFirst()));
    }

    public static void open() {
        var client=Minecraft.getInstance();
        var dossier=new ArtifactDossier();
        dossier.screen=StickUi.screen(new StickUi.Definition(Component.literal("The Resonance Archive"),ASSET,ASSET),
            new StickUi.Controller(dossier::view,Map.of("query",dossier::search),
                Map.of("tab",dossier::selectTab,"select",dossier::selectVisible,
                    "featured",dossier::selectFeatured,"prev",arg->dossier.catalog.move(-ROWS),
                    "next",arg->dossier.catalog.move(ROWS),"seek",dossier::seek),
                Map.of("stickfixture:pedestal",dossier::drawPedestal,
                       "stickfixture:catalog-track",dossier.new CatalogTrack())),client.screen);
        active=dossier;
        client.setScreen(dossier.screen);
    }

    @SubscribeEvent
    public static void wheel(ScreenEvent.MouseScrolled.Pre event) {
        var dossier=active;
        if (dossier==null || event.getScreen()!=dossier.screen || dossier.tab!=Tab.CATALOG
                || dossier.wheelRegion==null || !dossier.wheelRegion.contains(event.getMouseX(),event.getMouseY())) return;
        double delta=event.getScrollDeltaY();
        if (Double.isFinite(delta) && delta!=0 && dossier.scrollRows(delta)) {
            event.setCanceled(true);
            StickUi.refresh(dossier.screen);
        }
    }

    @SubscribeEvent
    public static void closing(ScreenEvent.Closing event) {
        if (active!=null && event.getScreen()==active.screen) active=null;
    }

    private boolean scrollRows(double delta) {
        var window=catalog.view();
        if (delta>0&&!window.canMoveBack() || delta<0&&!window.canMoveForward()) {
            wheelRemainder=0;
            return false;
        }
        wheelRemainder+=Math.clamp(delta,-12,12);
        int whole=(int)wheelRemainder;
        wheelRemainder-=whole;
        catalog.move(-whole);
        return true;
    }

    private void selectTab(String value) {
        switch(value) {
            case "story" -> tab=Tab.STORY;
            case "notes" -> tab=Tab.NOTES;
            case "catalog" -> tab=Tab.CATALOG;
            default -> { return; }
        }
        wheelRegion=null;
        wheelRemainder=0;
    }

    private void search(String value) {
        query=value;
        if (catalog.search(value)) wheelRemainder=0;
    }

    private void seek(String value) {
        if (tab!=Tab.CATALOG || value.length()>10) return;
        try {catalog.seek(Long.parseLong(value));} catch(NumberFormatException ignored) {}
    }

    private void selectFeatured(String id) { if (ARCHIVE.containsKey(id)) select(registry.get(id)); }
    private void selectVisible(String id) {
        if (tab!=Tab.CATALOG) return;
        catalog.view().rows().stream().filter(entry->entry.id.equals(id)).findFirst().ifPresent(this::select);
    }
    private void select(Entry entry) {
        if (entry==null) return;
        selected=entry;
        var id=Identifier.parse(entry.id);
        selectedStack=BuiltInRegistries.ITEM.get(id).map(h->h.value().getDefaultInstance()).orElse(ItemStack.EMPTY);
    }

    private Map<String,?> view() {
        var values=new LinkedHashMap<String,Object>();
        var note=ARCHIVE.getOrDefault(selected.id,new Note("REGISTRY • OPEN CATALOGUE",selected.label,
            "This specimen was pulled from the live item registry. There is no curated story for it.",
            "The item ID below identifies this specimen independently of its translated display name.",
            "Choose a featured artifact in Overview for a curated field note."));
        values.put("tab",tab.name().toLowerCase(Locale.ROOT));
        values.put("selected",selected.data());
        values.put("marker",note.marker);
        values.put("heading",note.title);
        values.put("story",note.story);
        values.put("provenance",note.provenance);
        values.put("usage",note.usage);
        values.put("recipe",RECIPES.get(selected.id));
        if (tab==Tab.CATALOG) {
            var page=catalog.view();
            values.put("query",query);
            values.put("rows",page.rows().stream().map(Entry::data).toList());
            values.put("first",page.total()==0?0:page.start()+1);
            values.put("end",page.end());
            values.put("total",page.total());
            values.put("back",page.canMoveBack());
            values.put("forward",page.canMoveForward());
        }
        return values;
    }

    private void drawPedestal(GuiGraphicsExtractor graphics,int x,int y,int w,int h,Map<String,String> attrs) {
        if (w<30||h<36) return;
        int cx=x+w/2, cy=y+h/2;
        int rx=Math.min(56,w/2-5), ry=Math.min(29,h/2-7);
        // Original engraved channels and phosphor points, composed in GUI pixels.
        for(int ring=0;ring<2;ring++) for(int step=0;step<64;step++) {
            double a=step*Math.PI/32;
            double radius=ring==0?1.0:.78;
            int px=cx+(int)Math.round(Math.cos(a)*rx*radius);
            int py=cy+5+(int)Math.round(Math.sin(a)*ry*radius);
            graphics.fill(px,py,px+1,py+1,step%8==0?0xffddbd87:(ring==0?0xff695b4a:0xff3d6c6d));
        }
        graphics.fill(cx-17,cy+ry+7,cx+17,cy+ry+8,0xff876f56);
        graphics.fill(cx-12,cy+ry+9,cx+12,cy+ry+10,0xff496365);
        int scale=Math.clamp((Math.min(w,h)-12)/16,1,4);
        var pose=graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(cx-8*scale,cy-8*scale);
            pose.scale(scale);
            graphics.item(selectedStack,0,0);
        } finally { pose.popMatrix(); }
    }

    private final class CatalogTrack implements StickUi.InteractiveWidget {
        @Override public String hit(int x,int y,int width,int height,Map<String,String> attrs) {
            var view=catalog.view();
            if(view.lastStart()==0||height<2) return null;
            return Long.toString(Math.round((double)y*view.lastStart()/(height-1)));
        }
        @Override public void draw(GuiGraphicsExtractor g,int x,int y,int w,int h,Map<String,String> attrs) {
            wheelRegion=new Region(Math.min(screen.width/2-24,x),y,x+w,y+h);
            if(w<4||h<6) return;
            var view=catalog.view();
            g.fill(x+1,y,x+w-1,y+h,0xff1a2929);
            if (view.lastStart()==0) return;
            int thumb=Math.clamp((int)((long)h*view.rowBudget()/view.total()),Math.min(9,h),h);
            int top=y+(view.lastStart()==0?0:(int)((long)(h-thumb)*view.start()/view.lastStart()));
            g.fill(x+1,top,x+w-1,top+thumb,0xffa8835d);
            g.fill(x+1,top,x+w-1,top+1,0xffdfb67c);
        }
    }
}
