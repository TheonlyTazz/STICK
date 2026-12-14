package dev.stickfixture.machine;

import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class ResonatorFixture {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"stickfixture");
    public static final Supplier<MenuType<ResonatorMenu>> MENU=MENUS.register("resonator",
        ()->new MenuType<>(ResonatorMenu::new,FeatureFlags.DEFAULT_FLAGS));

    private ResonatorFixture() {}
    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
        NeoForge.EVENT_BUS.addListener(ResonatorFixture::commands);
        NeoForge.EVENT_BUS.addListener(ResonatorFixture::tick);
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("stickresonator").executes(context->{
            ServerPlayer player=context.getSource().getPlayerOrException();
            player.openMenu(new SimpleMenuProvider((id,inventory,ignored)->new ResonatorMenu(id,inventory,player),
                Component.translatable("stickfixture.resonator.title")));
            return 1;
        }));
    }

    private static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player && player.containerMenu instanceof ResonatorMenu menu)
            menu.advance(player);
    }
}
