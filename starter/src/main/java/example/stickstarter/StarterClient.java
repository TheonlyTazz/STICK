package example.stickstarter;

import dev.stick.client.StickUi;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

@EventBusSubscriber(modid="stickstarter",value=Dist.CLIENT)
public final class StarterClient {
    private static boolean queued;

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stickstarter").executes(context->{queued=true;return 1;}));
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!queued) return;
        queued=false;
        var demo=new LanternState();
        StickUi.open(new StickUi.Definition(Component.literal("Lantern label"),"stickstarter:main","stick:themes/stone"),
            new StickUi.Controller(demo::snapshot,demo.inputs(),demo.actions()));
    }
}
