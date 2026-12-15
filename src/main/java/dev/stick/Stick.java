package dev.stick;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(Stick.ID)
public final class Stick {
    public static final String ID = "stick";

    public Stick(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT,StickPreferences.SPEC);
    }
}
