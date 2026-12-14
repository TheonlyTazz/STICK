package dev.stickfixture;

import dev.stickfixture.machine.ResonatorFixture;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/** Common entry point must not link any client GUI classes on a dedicated server. */
@Mod("stickfixture")
public final class FixtureEntrypoint {
    public FixtureEntrypoint(IEventBus modBus) {
        ResonatorFixture.register(modBus);
    }
}
