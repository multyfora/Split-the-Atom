package net.multyfora.sta.fluid;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public final class Brinelogging {

    public static final BooleanProperty BRINELOGGED = BooleanProperty.create("brinelogged");

    public static boolean isBrineloggableNamespace(String namespace) {
        return namespace.equals("minecraft") || namespace.equals("create");
    }

    public static boolean isBrine(Fluid fluid) {
        return fluid == StaFluids.MINERAL_BRINE.get();
    }

    public static boolean isBrineSource(FluidState fluid) {
        return fluid.isSource() && isBrine(fluid.getType());
    }

    public static boolean canLog(BlockState state) {
        return state.hasProperty(BRINELOGGED) && state.hasProperty(BlockStateProperties.WATERLOGGED);
    }

    public static boolean isLogged(BlockState state) {
        return canLog(state) && state.getValue(BlockStateProperties.WATERLOGGED) && state.getValue(BRINELOGGED);
    }

    public static BlockState log(BlockState state) {
        return state.setValue(BlockStateProperties.WATERLOGGED, true).setValue(BRINELOGGED, true);
    }

    public static BlockState unlog(BlockState state) {
        return state.setValue(BlockStateProperties.WATERLOGGED, false).setValue(BRINELOGGED, false);
    }

    public static BlockState dropStaleBrine(BlockState state) {
        return canLog(state) && state.getValue(BRINELOGGED) && !state.getValue(BlockStateProperties.WATERLOGGED)
                ? state.setValue(BRINELOGGED, false) : state;
    }

    public static void refreshFluidCaches() {
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            if (isLogged(state)) {
                ((BrineFluidHolder) state).sta$useBrineFluid();
            }
        }
    }

    private Brinelogging() {
    }
}
