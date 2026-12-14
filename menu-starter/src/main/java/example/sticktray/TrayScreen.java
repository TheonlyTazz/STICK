package example.sticktray;

import dev.stick.client.StickContainerScreen;
import dev.stick.client.StickUi;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

import java.util.Map;

@EventBusSubscriber(modid="sticktray",value=Dist.CLIENT)
public final class TrayScreen extends StickContainerScreen<TrayMenu> {
    private TrayScreen(TrayMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,new StickUi.Definition(title,"sticktray:tray","sticktray:tray"),
            new StickUi.Controller(()->Map.of("rows",TraySlotContract.ROWS),Map.of(),Map.of()),
            190,158,TraySlotContract.BINDINGS);
    }

    @SubscribeEvent public static void onScreens(RegisterMenuScreensEvent event) {
        event.<TrayMenu,TrayScreen>register(TrayMod.MENU.get(),TrayScreen::new);
    }
}
