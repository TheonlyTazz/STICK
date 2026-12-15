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
        return motionForced() || storedReducedMotion();
    }

    /** Launch-level accessibility override also applies inside explicit previews. */
    public static boolean motionForced() { return FORCE_REDUCED_MOTION; }

    static boolean storedReducedMotion() {
        return SPEC.isLoaded() && REDUCED_MOTION.getAsBoolean();
    }

    static void saveReducedMotion(boolean still) {
        if(motionForced() || !SPEC.isLoaded())
            throw new IllegalStateException("The client motion preference is not editable right now");
        boolean previous=storedReducedMotion();
        REDUCED_MOTION.set(still);
        try {
            REDUCED_MOTION.save();
        } catch(RuntimeException failure) {
            REDUCED_MOTION.set(previous);
            throw failure;
        }
    }
}
