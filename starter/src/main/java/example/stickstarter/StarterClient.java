package example.stickstarter;

import dev.stick.client.StickUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

@EventBusSubscriber(modid="stickstarter",value=Dist.CLIENT)
public final class StarterClient {
    private enum Open { NORMAL, PREVIEW, PICKER, SETTINGS }
    private static Open queued;
    private static ExplorerSettings.Values explorer=ExplorerSettings.DEFAULTS;

    @SubscribeEvent public static void register(RegisterClientCommandsEvent event) {
        var command=Commands.literal("stickstarter").executes(context->{queued=Open.NORMAL;return 1;})
            .then(Commands.literal("picker").executes(context->{queued=Open.PICKER;return 1;}))
            .then(Commands.literal("settings").executes(context->{queued=Open.SETTINGS;return 1;}));
        if(Boolean.getBoolean("stickstarter.preview")) {
            command.then(Commands.literal("preview").executes(context->{queued=Open.PREVIEW;return 1;}));
        }
        event.getDispatcher().register(command);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (queued==null) return;
        var requested=queued;
        queued=null;
        if(requested==Open.SETTINGS) {
            var client=Minecraft.getInstance();
            client.setScreen(settingsScreen(client.screen));
            return;
        }
        if(requested==Open.PICKER) {
            var picker=new PickerState(PickerState.DEFAULT_LIGHT,null,null,StarterClient::focusPickerSearch);
            StickUi.open(pickerView(),pickerController(picker));
            focusPickerSearch();
            return;
        }
        var demo=new LanternState(requested==Open.PREVIEW,StarterClient::openPicker,
            ()->StickUi.requestFirstInvalidFieldFocus(Minecraft.getInstance().screen));
        StickUi.open(new StickUi.Definition(Component.literal("Lantern label"),"stickstarter:main","stick:themes/stone"),
            new StickUi.Controller(demo::snapshot,demo.inputs(),demo.actions()));
    }

    static Screen settingsScreen(Screen parent) {
        var settings=new ExplorerSettings(explorer,values->{
            explorer=values;
            StickUi.close(Minecraft.getInstance().screen);
        },()->StickUi.close(Minecraft.getInstance().screen),StarterClient::previewSettings);
        return StickUi.settingsWindow(new StickUi.Definition(Component.literal("Explorer settings"),"stickstarter:settings/main","stick:themes/stone"),
            new StickUi.Controller(settings::snapshot,settings.inputs(),settings.actions()),
            parent,StickUi.WindowOptions.inventory(242,192,185,122));
    }

    private static void previewSettings(ExplorerSettings.Values draft) {
        var sample=ExplorerSettings.preview(draft);
        var definition=new StickUi.Definition(Component.literal("Marker preview"),"stickstarter:settings/preview","stick:themes/stone");
        if(StickUi.openModal(definition,new StickUi.Controller(()->sample,java.util.Map.of(),
            java.util.Map.of("back",ignored->StickUi.close(Minecraft.getInstance().screen))),
            StickUi.WindowOptions.inventory(211,144,185,121))) {
            StickUi.requestFocus(Minecraft.getInstance().screen,"back");
        }
    }

    private static void openPicker(LanternState parent) {
        // The modal owns the pending choice. Only Use light returns a value to the same parent state.
        Runnable cancel=StarterClient::closePicker;
        var picker=new PickerState(parent.lightId(),id->{
            parent.useLight(id);
            StickUi.closeModalAndFocus(Minecraft.getInstance().screen,"name");
        },cancel,StarterClient::focusPickerSearch);
        var bounds=StickUi.WindowOptions.inventory(225,194,180,148);
        if(StickUi.openModal(pickerView(),pickerController(picker),bounds)) {
            focusPickerSearch();
        }
    }

    private static void focusPickerSearch() {
        StickUi.requestFocus(Minecraft.getInstance().screen,"light-query");
    }

    private static void closePicker() {
        StickUi.close(Minecraft.getInstance().screen);
    }

    private static StickUi.Definition pickerView() {
        return new StickUi.Definition(Component.literal("Light picker"),"stickstarter:picker/main","stick:themes/stone");
    }

    private static StickUi.Controller pickerController(PickerState picker) {
        return new StickUi.Controller(picker::snapshot,picker.inputs(),picker.actions());
    }
}
