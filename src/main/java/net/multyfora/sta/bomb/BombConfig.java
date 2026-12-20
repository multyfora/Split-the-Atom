package net.multyfora.sta.bomb;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class BombConfig {

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue ENABLED;
    private static final ModConfigSpec.BooleanValue COMPUTER_ARMING;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Nuclear bombs").push("bombs");
        ENABLED = builder.comment("When off, bombs can still be built and fitted but refuse to arm, and any bomb already armed or counting down is made safe. The /sta nuke command is not affected.")
                .define("enabled", true);
        COMPUTER_ARMING = builder.comment("When off, ComputerCraft computers can read bombs and disarm them but cannot arm them or change their fuse settings.")
                .define("computerArming", true);
        builder.pop();
        SPEC = builder.build();
    }

    private BombConfig() {
    }

    public static boolean computerArming() {
        try {
            return COMPUTER_ARMING.get();
        } catch (IllegalStateException e) {
            return COMPUTER_ARMING.getDefault();
        }
    }

    public static boolean enabled() {
        try {
            return ENABLED.get();
        } catch (IllegalStateException e) {
            return ENABLED.getDefault();
        }
    }
}
