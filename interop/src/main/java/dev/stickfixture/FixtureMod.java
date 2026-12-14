package dev.stickfixture;

import dev.stick.client.StickUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.fml.loading.FMLPaths;
import java.util.Map;
import java.util.Collections;
import java.util.LinkedHashMap;

/** An independent mod, not part of the STICK production JAR. */
@EventBusSubscriber(modid=FixtureMod.ID,value=Dist.CLIENT)
public final class FixtureMod {
    public static final String ID="stickfixture";
    private static boolean queued, heroQueued, dossierQueued, attendantQueued;
    private static String windowsQueued;
    private static String settingsTheme;
    private static final String[] KEYS={"WEST","CENTER","EAST"};
    private static final Map<String,String> SIGNALS;
    static {
        var signals = new LinkedHashMap<String,String>();
        signals.put("WEST", "West");
        signals.put("CENTER", "Center");
        signals.put("EAST", "East");
        SIGNALS = Collections.unmodifiableMap(signals);
    }
    private FixtureMod() {}
    private String selected="CENTER";
    private int activations;

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stickinterop").executes(c->{queued=true;return 1;})
            .then(Commands.literal("settings").executes(c->{settingsTheme="stickfixture:settings";return 1;}))
            .then(Commands.literal("modern").executes(c->{settingsTheme="stickfixture:glass";return 1;}))
            .then(Commands.literal("palette").executes(c->{settingsTheme="stickfixture:modern";return 1;}))
            .then(Commands.literal("windows").executes(c->{windowsQueued="stickfixture:inventory";return 1;})
                .then(Commands.literal("glass").executes(c->{windowsQueued="stickfixture:glass";return 1;})))
            .then(Commands.literal("attendant").executes(c->{attendantQueued=true;return 1;}))
            .then(Commands.literal("dossier").executes(c->{dossierQueued=true;return 1;}))
            .then(Commands.literal("hero").executes(c->{heroQueued=true;return 1;})));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(attendantQueued) {
            attendantQueued=false;
            ArchiveAttendant.open();
        } else if(dossierQueued) {
            dossierQueued=false;
            ArtifactDossier.open();
        } else if (windowsQueued!=null) {
            String theme=windowsQueued;
            windowsQueued=null;
            openSettings(theme,true);
        } else if (heroQueued) {
            heroQueued=false;
            new StudioHero().open();
        } else if (settingsTheme!=null) {
            String theme=settingsTheme;
            settingsTheme=null;
            openSettings(theme);
        }
        else if(queued) {queued=false;new FixtureMod().open();}
    }

    static void openSettings(String stylesheet) { openSettings(stylesheet,false); }

    private static void openSettings(String stylesheet,boolean windowed) {
        var settings = new SignalSettings(FMLPaths.CONFIGDIR.get().resolve("stickfixture/signal-settings.txt"));
        boolean inventory=stylesheet.equals("stickfixture:inventory");
        String template=inventory || stylesheet.equals("stickfixture:glass") ? stylesheet : "stickfixture:settings";
        var definition=new StickUi.Definition(Component.literal("Signal Workbench"),template,stylesheet);
        var controller=new StickUi.Controller(()->{
            var view=new LinkedHashMap<String,Object>(settings.view());
            view.put("windowed",windowed);
            return view;
        },Map.of("name",settings::editName,"range",settings::editRange),
              Map.of("save", arg->settings.apply(), "discard", arg->settings.discard(),
                  "inspector",arg->openInspector(settings,inventory),
                  "review", arg->{
                      var field=settings.firstError();
                      if(!field.isEmpty()) StickUi.requestFocus(Minecraft.getInstance().screen,field,"context-"+field);
                  }),Map.of(),FixtureTemplates.STUDIO);
        if(windowed) StickUi.openWindow(definition,controller,inventory
            ? StickUi.WindowOptions.inventory(266,132,214,105) : new StickUi.WindowOptions(399,300,260,108));
        else StickUi.open(definition,controller);
    }

    private static void openInspector(SignalSettings settings,boolean inventory) {
        StickUi.openModal(new StickUi.Definition(Component.literal("Draft inspector"),inventory ? "stickfixture:inventory-inspector" : "stickfixture:inspector",
            inventory ? "stickfixture:inventory" : "stickfixture:window-dialog"),
            new StickUi.Controller(settings::view,Map.of(),
                Map.of("close",arg->StickUi.close(Minecraft.getInstance().screen),
                       "confirm",arg->openConfirmation(settings,inventory))),
            inventory ? StickUi.WindowOptions.inventory(212,112,182,89) : new StickUi.WindowOptions(256,165,190,103));
    }

    private static void openConfirmation(SignalSettings settings,boolean inventory) {
        StickUi.openModal(new StickUi.Definition(Component.literal("Confirm discard"),inventory ? "stickfixture:inventory-confirm" : "stickfixture:confirm",
            inventory ? "stickfixture:inventory" : "stickfixture:window-dialog"),
            new StickUi.Controller(settings::view,Map.of(),
                Map.of("cancel",arg->StickUi.close(Minecraft.getInstance().screen),
                       "discard",arg->{
                           settings.discard();
                           StickUi.close(Minecraft.getInstance().screen);
                       })),
            inventory ? StickUi.WindowOptions.inventory(182,93,158,80) : new StickUi.WindowOptions(205,121,170,103));
    }

    private void open() {
        StickUi.open(new StickUi.Definition(Component.literal("STICK interoperability fixture"),
            "stickfixture:console","stickfixture:console"),
            new StickUi.Controller(()->Map.of("selection",selected,"activations",activations,"signals",SIGNALS),Map.of(),
                Map.of("activate",this::activate,"reset",arg->{selected="CENTER";activations=0;}),
                Map.of("stickfixture:signal-grid",new SignalGrid())));
    }

    private void activate(String key) {
        for(String allowed:KEYS) if(allowed.equals(key)) {
            selected=key;
            activations++;
            return;
        }
    }

    private static final class SignalGrid implements StickUi.InteractiveWidget {
        private static final int[] GLOW={0xff9f9af0,0xff85c9f3,0xff89e4ba};

        @Override public String hit(int x,int y,int w,int h,Map<String,String> attrs) {
            if(w<36||h<19||x<0||x>=w||y<0||y>=h)return null;
            int index=(int)(((long)x*3)/w);
            int l=index*w/3+4,r=(index+1)*w/3-4;
            return x>=l&&x<r&&y>=6&&y<h-6?KEYS[index]:null;
        }

        @Override public void draw(GuiGraphicsExtractor g,int x,int y,int w,int h,Map<String,String> attrs) {
            if(w<36||h<19)return;
            for(int i=0;i<3;i++) {
                int l=x+i*w/3+4,r=x+(i+1)*w/3-4,top=y+6,bottom=y+h-6;
                boolean selected=KEYS[i].equals(attrs.get("selected"));
                g.fill(l,top,r,bottom,selected?0xff739ec4:0xff39546d);
                g.fill(l+1,top+1,r-1,bottom-1,selected?0xff2e5168:0xff203848);
                int mid=(l+r)/2;
                for(int bar=0;bar<3;bar++){
                    int barX=mid-9+bar*6, barHeight=5+bar*5;
                    g.fill(barX,bottom-6-barHeight,barX+4,bottom-6,GLOW[i]);
                }
            }
        }
    }
}
