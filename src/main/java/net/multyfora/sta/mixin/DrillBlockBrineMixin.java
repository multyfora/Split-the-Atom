package net.multyfora.sta.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.simibubi.create.content.kinetics.drill.DrillBlock;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.multyfora.sta.fluid.Brinelogging;
import net.multyfora.sta.fluid.StaFluids;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import net.neoforged.fml.ModLoadingContext;

@Mixin(value = DrillBlock.class, remap = false)
public abstract class DrillBlockBrineMixin implements SimpleWaterloggedBlock {

    @Inject(method = "createBlockStateDefinition", at = @At("TAIL"))
    private void sta$addBrine(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        if (getClass().equals(DrillBlock.class) && "create".equals(ModLoadingContext.get().getActiveNamespace())) {
            builder.add(Brinelogging.BRINELOGGED);
        }
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/drill/DrillBlock;registerDefaultState(Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private BlockState sta$defaultDry(BlockState state) {
        return Brinelogging.canLog(state) ? state.setValue(Brinelogging.BRINELOGGED, false) : state;
    }

    @ModifyReturnValue(method = "getStateForPlacement", at = @At("RETURN"))
    private BlockState sta$placeIntoBrine(BlockState state, BlockPlaceContext context) {
        return state != null && Brinelogging.canLog(state)
                && Brinelogging.isBrineSource(context.getLevel().getFluidState(context.getClickedPos()))
                ? Brinelogging.log(state) : state;
    }

    @ModifyReturnValue(method = "getFluidState", at = @At("RETURN"))
    private FluidState sta$drillFluid(FluidState original, BlockState state) {
        return Brinelogging.isLogged(state) && StaFluids.MINERAL_BRINE.isBound()
                ? StaFluids.MINERAL_BRINE.get().getSource(false) : original;
    }

    @ModifyExpressionValue(method = "updateShape", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/material/Fluids;WATER:Lnet/minecraft/world/level/material/FlowingFluid;"))
    private FlowingFluid sta$tickBrine(FlowingFluid water, BlockState state) {
        return Brinelogging.isLogged(state) ? StaFluids.MINERAL_BRINE.get() : water;
    }

    @Override
    public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        if (Brinelogging.canLog(state) && Brinelogging.isBrine(fluid)) {
            return !state.getValue(BlockStateProperties.WATERLOGGED);
        }
        return SimpleWaterloggedBlock.super.canPlaceLiquid(player, level, pos, state, fluid);
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        if (!Brinelogging.canLog(state) || !Brinelogging.isBrine(fluid.getType())) {
            return SimpleWaterloggedBlock.super.placeLiquid(level, pos, state, fluid);
        }
        if (state.getValue(BlockStateProperties.WATERLOGGED)) {
            return false;
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, Brinelogging.log(state), 3);
            level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
        }
        return true;
    }

    @Override
    public ItemStack pickupBlock(@Nullable Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        if (!Brinelogging.isLogged(state)) {
            return SimpleWaterloggedBlock.super.pickupBlock(player, level, pos, state);
        }
        level.setBlock(pos, Brinelogging.unlog(state), 3);
        return new ItemStack(StaFluids.MINERAL_BRINE_BUCKET.get());
    }
}
