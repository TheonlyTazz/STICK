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
    private enum Open { NORMAL, PREVIEW }
    private static Open queued;

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        var command=Commands.literal("stickstarter").executes(context->{queued=Open.NORMAL;return 1;});
        if(Boolean.getBoolean("stickstarter.preview")) {
            command.then(Commands.literal("preview").executes(context->{queued=Open.PREVIEW;return 1;}));
        }
        event.getDispatcher().register(command);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (queued==null) return;
        boolean preview=queued==Open.PREVIEW;
        queued=null;
        var demo=new LanternState(preview);
        StickUi.open(new StickUi.Definition(Component.literal("Lantern label"),"stickstarter:main","stick:themes/stone"),
            new StickUi.Controller(demo::snapshot,demo.inputs(),demo.actions()));
    }
}
