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
    private enum Open { NORMAL, PREVIEW, PICKER }
    private static Open queued;

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        var command=Commands.literal("stickstarter").executes(context->{queued=Open.NORMAL;return 1;})
            .then(Commands.literal("picker").executes(context->{queued=Open.PICKER;return 1;}));
        if(Boolean.getBoolean("stickstarter.preview")) {
            command.then(Commands.literal("preview").executes(context->{queued=Open.PREVIEW;return 1;}));
        }
        event.getDispatcher().register(command);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (queued==null) return;
        var requested=queued;
        queued=null;
        if(requested==Open.PICKER) {
            var picker=new PickerState();
            StickUi.open(new StickUi.Definition(Component.literal("Light picker"),"stickstarter:picker/main","stick:themes/stone"),
                new StickUi.Controller(picker::snapshot,picker.inputs(),picker.actions()));
            return;
        }
        var demo=new LanternState(requested==Open.PREVIEW);
        StickUi.open(new StickUi.Definition(Component.literal("Lantern label"),"stickstarter:main","stick:themes/stone"),
            new StickUi.Controller(demo::snapshot,demo.inputs(),demo.actions()));
    }
}
