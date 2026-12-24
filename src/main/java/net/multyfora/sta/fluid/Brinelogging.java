package net.multyfora.sta.fluid;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.drill.DrillBlock;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

public final class Brinelogging {

    public static final BooleanProperty BRINELOGGED = BooleanProperty.create("brinelogged");

    public static boolean isBrine(Fluid fluid) {
        return fluid == StaFluids.MINERAL_BRINE.get();
    }

    public static boolean isBrineSource(FluidState fluid) {
        return fluid.isSource() && isBrine(fluid.getType());
    }

    public static boolean canLog(BlockState state) {
        return state.getBlock().getClass() == DrillBlock.class && state.hasProperty(BRINELOGGED);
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
        for (BlockState state : AllBlocks.MECHANICAL_DRILL.get().getStateDefinition().getPossibleStates()) {
            if (isLogged(state)) {
                state.initCache();
            }
        }
    }

    private Brinelogging() {
    }
}
