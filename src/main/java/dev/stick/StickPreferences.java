package dev.stick;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Local presentation preferences; a connected server cannot change them. */
public final class StickPreferences {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue REDUCED_MOTION;
    private static final boolean FORCE_REDUCED_MOTION=Boolean.getBoolean("stick.reducedMotion");

    static {
        var builder=new ModConfigSpec.Builder();
        REDUCED_MOTION=builder.comment("Keep STICK's decorative backgrounds still. Does not change Minecraft settings.")
            .translation("stick.configuration.reducedMotion")
            .define("reducedMotion",false);
        SPEC=builder.build();
    }

    private StickPreferences() {}

    public static boolean reducedMotion() {
        return FORCE_REDUCED_MOTION || SPEC.isLoaded() && REDUCED_MOTION.getAsBoolean();
    }
}
