package example.sticktray;

import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

@Mod("sticktray")
public final class TrayMod {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"sticktray");
    static final Supplier<MenuType<TrayMenu>> MENU=MENUS.register("tray",
        ()->new MenuType<>(TrayMenu::new,FeatureFlags.DEFAULT_FLAGS));

    public TrayMod(IEventBus modBus) {
        MENUS.register(modBus);
        NeoForge.EVENT_BUS.addListener(TrayMod::commands);
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sticktray").executes(context->{
            var player=context.getSource().getPlayerOrException();
            player.openMenu(new SimpleMenuProvider((id,inventory,ignored)->new TrayMenu(id,inventory,player),
                Component.literal("Amethyst Tray")));
            return 1;
        }));
    }
}
