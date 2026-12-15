package dev.stick;

import dev.stick.client.StickUi;
import dev.stick.client.StickMotionPreview;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value=Stick.ID,dist=Dist.CLIENT)
public final class StickClientConfig {
    public StickClientConfig(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (owner,parent)->screen(parent));
    }

    private static Screen screen(Screen parent) {
        var draft=new MotionDraft(StickPreferences.storedReducedMotion(),StickPreferences.motionForced());
        return StickUi.settingsWindow(
            new StickUi.Definition(Component.translatable("stick.settings.title"),"stick:settings/client","stick:themes/stone"),
            new StickUi.Controller(draft::snapshot,Map.of(),Map.of(
                "animated",ignored->draft.choose(false),
                "still",ignored->draft.choose(true),
                "preview",ignored->{
                    if(!StickMotionPreview.open(draft.previewStill())) throw new IllegalStateException("Could not open motion preview");
                },
                "cancel",ignored->close(),
                "apply",ignored->{if(draft.apply(StickPreferences::saveReducedMotion)) close();}
            )),
            parent,StickUi.WindowOptions.inventory(226,148,174,124));
    }

    private static void close() {
        StickUi.close(Minecraft.getInstance().screen);
    }
}
