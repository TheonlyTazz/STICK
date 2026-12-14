package example.stickstarter;

import dev.stick.client.StickUi;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import java.util.Map;

@EventBusSubscriber(modid="stickstarter",value=Dist.CLIENT)
public final class StarterClient {
    private static boolean queued;
    private String edited="";
    private String applied="Lantern";

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stickstarter").executes(context->{queued=true;return 1;}));
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!queued) return;
        queued=false;
        var demo=new StarterClient();
        StickUi.open(new StickUi.Definition(Component.literal("Lantern label"),"stickstarter:main","stick:themes/stone"),
            new StickUi.Controller(()->Map.of("draft",demo.edited,"caption",demo.applied,"canSave",!demo.edited.isBlank()),
                Map.of("name",text->demo.edited=text), Map.of("apply",arg->{
                    if (!demo.edited.isBlank()) demo.applied=demo.edited.trim();
                },"reset",arg->{demo.edited="";demo.applied="Lantern";})));
    }
}
