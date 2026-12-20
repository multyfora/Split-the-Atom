package net.multyfora.sta.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import javax.annotation.Nullable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.multyfora.sta.fluid.BrineFluidHolder;
import net.multyfora.sta.fluid.Brinelogging;
import net.multyfora.sta.fluid.StaFluids;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

@Mixin(value = BlockBehaviour.BlockStateBase.class, remap = false)
public abstract class BlockStateBaseBrineMixin implements BrineFluidHolder {

    @Shadow
    private FluidState fluidState;

    @Shadow
    @Nullable
    protected BlockBehaviour.BlockStateBase.Cache cache;

    @Shadow
    private boolean isRandomlyTicking;

    @Shadow
    private boolean legacySolid;

    @Unique
    private BlockState sta$shapeState;

    @WrapOperation(method = {"initCache", "getOcclusionShape", "getShape", "getCollisionShape", "getBlockSupportShape",
            "getVisualShape", "getInteractionShape"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase;asState()Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState sta$shapeOfDryTwin(BlockBehaviour.BlockStateBase self, Operation<BlockState> original) {
        BlockState twin = sta$shapeState;
        if (twin == null) {
            BlockState state = original.call(self);
            twin = state.hasProperty(Brinelogging.BRINELOGGED) && state.getValue(Brinelogging.BRINELOGGED)
                    ? state.setValue(Brinelogging.BRINELOGGED, false) : state;
            sta$shapeState = twin;
        }
        return twin;
    }

    @Inject(method = "initCache", at = @At("HEAD"), cancellable = true)
    private void sta$reuseDryTwinCache(CallbackInfo ci) {
        if ((Object) this instanceof BlockState state && state.hasProperty(Brinelogging.BRINELOGGED)
                && state.getValue(Brinelogging.BRINELOGGED)) {
            ((BlockStateBaseBrineMixin) (Object) state.setValue(Brinelogging.BRINELOGGED, false)).sta$shareCacheWith(state);
            ci.cancel();
        }
    }

    @Inject(method = "initCache", at = @At("TAIL"))
    private void sta$shareCacheWithBrineTwin(CallbackInfo ci) {
        if ((Object) this instanceof BlockState state && state.hasProperty(Brinelogging.BRINELOGGED)
                && !state.getValue(Brinelogging.BRINELOGGED)) {
            sta$shareCacheWith(state.setValue(Brinelogging.BRINELOGGED, true));
        }
    }

    @Unique
    private void sta$shareCacheWith(BlockState brineTwin) {
        BlockStateBaseBrineMixin twin = (BlockStateBaseBrineMixin) (Object) brineTwin;
        twin.cache = cache;
        twin.isRandomlyTicking = isRandomlyTicking;
        twin.legacySolid = legacySolid;
        twin.fluidState = fluidState;
        if (StaFluids.MINERAL_BRINE.isBound() && Brinelogging.isLogged(brineTwin)) {
            twin.sta$useBrineFluid();
        }
    }

    @Override
    public void sta$useBrineFluid() {
        fluidState = StaFluids.MINERAL_BRINE.get().getSource(false);
    }
}
