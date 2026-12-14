package dev.stickfixture.machine;

import dev.stick.client.StickContainerScreen;
import dev.stick.client.StickUi;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.Map;

@EventBusSubscriber(modid="stickfixture",value=Dist.CLIENT)
public final class ResonatorScreen extends StickContainerScreen<ResonatorMenu> {
    private static final StickUi.Definition VIEW=new StickUi.Definition(
        Component.translatable("stickfixture.resonator.title"),"stickfixture:resonator","stickfixture:resonator");
    private int paintedMode=-1;
    private boolean working;
    private static final class Draft {String name="";}

    private ResonatorScreen(ResonatorMenu menu, Inventory inventory, Component title) {
        this(menu,inventory,new Draft());
    }

    private ResonatorScreen(ResonatorMenu menu,Inventory inventory,Draft draft) {
        super(menu,inventory,VIEW,controller(menu,draft),232,212,ResonatorMenu.bindings());
    }

    private static StickUi.Controller controller(ResonatorMenu menu,Draft draft) {
        return new StickUi.Controller(()->Map.of(
            "patient",menu.mode()==ResonatorMenu.PATIENT,"quick",menu.mode()==ResonatorMenu.QUICK,
            "working",menu.progress()>0,"draft",draft.name,
            "slotRows",java.util.stream.IntStream.range(0,4)
                .mapToObj(row->java.util.stream.IntStream.range(row*9,row*9+9).mapToObj(i->"p-"+i).toList()).toList()),
            Map.of("name",v->draft.name=v),Map.of(
                "patient",arg->choose(menu,ResonatorMenu.PATIENT),"quick",arg->choose(menu,ResonatorMenu.QUICK)),
            Map.of("stickfixture:meter",(g,x,y,w,h,attrs)->{
                if(w<4||h<4)return;
                g.fill(x,y,x+w,y+h,0xff211d30);
                g.fill(x+1,y+1,x+w-1,y+h-1,0xff362f4d);
                int filled=(w-2)*Math.min(menu.duration(),Math.max(0,menu.progress()))/menu.duration();
                if(filled>0) {
                    g.fill(x+1,y+1,x+1+filled,y+h-1,0xffa272dc);
                    g.fill(x+1,y+1,x+1+filled,y+2,0xffdfbdff);
                }
            }));
    }

    private static void choose(ResonatorMenu expected,int id) {
        var client=Minecraft.getInstance();
        if(client.player!=null && client.player.containerMenu==expected && client.gameMode!=null)
            client.gameMode.handleInventoryButtonClick(expected.containerId,id);
    }

    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.<ResonatorMenu,ResonatorScreen>register(ResonatorFixture.MENU.get(),ResonatorScreen::new);
    }

    @Override protected void containerTick() {
        boolean nowWorking=menu.progress()>0;
        if (paintedMode!=menu.mode() || working!=nowWorking) {
            paintedMode=menu.mode();
            working=nowWorking;
            StickUi.refresh(this);
        }
        super.containerTick();
    }
}
