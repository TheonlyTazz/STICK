package dev.stick.client;

import dev.stick.StickPreferences;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Map;

/** STICK's own settings sample. The preference override does not apply to other widgets or screens. */
public final class StickMotionPreview {
    private StickMotionPreview() {}

    public static boolean open(boolean selectedStill) {
        boolean still = selectedStill || StickPreferences.motionForced();
        var definition = new StickUi.Definition(Component.translatable("stick.settings.preview.title"),
            "stick:settings/motion-preview", "stick:themes/stone");
        var controller = new StickUi.Controller(() -> Map.of("still", still), Map.of(),
            Map.of("back", ignored -> StickUi.close(Minecraft.getInstance().screen)),
            Map.of("stick:motion-sample", (g,x,y,w,h,attrs) -> {
                RoundedFrame.paint(g::fill,x,y,w,h,4,1,0xff14283b,0xff61787e);
                double phase = AuroraMotion.phase(System.nanoTime()/1_000_000L,AuroraMotion.period(null),still);
                AuroraMotion.paint(g::fill,x,y,w,h,phase,0xff65e6c8);
            }));
        if (!StickUi.openModal(definition,controller,StickUi.WindowOptions.inventory(212,154,172,118))) return false;
        StickUi.requestFocus(Minecraft.getInstance().screen,"back");
        return true;
    }
}
