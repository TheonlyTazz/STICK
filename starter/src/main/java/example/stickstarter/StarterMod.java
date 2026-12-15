package example.stickstarter;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value="stickstarter",dist=Dist.CLIENT)
public final class StarterMod {
    public StarterMod(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class,
            (owner, parent) -> StarterClient.settingsScreen(parent));
    }
}
