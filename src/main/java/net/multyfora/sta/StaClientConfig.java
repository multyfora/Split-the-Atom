package net.multyfora.sta;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class StaClientConfig {

    public enum Quality {
        LOW(0.35F, 0.40F),
        MEDIUM(0.65F, 0.70F),
        HIGH(1.00F, 1.00F),
        CINEMATIC(1.45F, 1.35F);

        private final float puffScale;
        private final float debrisScale;

        Quality(float puffScale, float debrisScale) {
            this.puffScale = puffScale;
            this.debrisScale = debrisScale;
        }

        public float puffScale() {
            return puffScale;
        }

        public float debrisScale() {
            return debrisScale;
        }
    }

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Quality> QUALITY;
    public static final ModConfigSpec.BooleanValue CAMERA_SHAKE;
    public static final ModConfigSpec.BooleanValue SHADERS;
    public static final ModConfigSpec.BooleanValue LEGACY_STEAM_RENDERING;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Visual and cinematic effects configuration for Split the Atom")
                .push("visuals");

        QUALITY = builder
                .comment("Visual quality preset for high-pressure steam plumes and vessel explosions (LOW, MEDIUM, HIGH, CINEMATIC).")
                .defineEnum("quality", Quality.CINEMATIC);

        CAMERA_SHAKE = builder
                .comment("Enable distance-attenuated camera shake, FOV punch, and overexposure flash during tank explosions.")
                .define("cameraShake", true);

        SHADERS = builder
                .comment("Enable custom volumetric & soft-particle shaders when no external shader pack (Iris/Oculus) is active.")
                .define("shaders", true);

        LEGACY_STEAM_RENDERING = builder
                .comment("Render steam jets and tank explosions with the original simple particle effects instead of the new volumetric ones.")
                .define("legacySteamRendering", false);

        builder.pop();
        SPEC = builder.build();
    }

    private StaClientConfig() {
    }

    public static Quality quality() {
        try {
            return QUALITY.get();
        } catch (IllegalStateException e) {
            return Quality.CINEMATIC;
        }
    }

    public static boolean cameraShake() {
        try {
            return CAMERA_SHAKE.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static boolean shaders() {
        try {
            return SHADERS.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static boolean legacySteamRendering() {
        try {
            return LEGACY_STEAM_RENDERING.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
