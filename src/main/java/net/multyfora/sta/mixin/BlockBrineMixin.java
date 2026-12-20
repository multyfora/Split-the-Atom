package net.multyfora.sta.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.multyfora.sta.fluid.Brinelogging;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.neoforged.fml.ModLoadingContext;

@Mixin(value = Block.class, remap = false)
public abstract class BlockBrineMixin {

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;createBlockStateDefinition(Lnet/minecraft/world/level/block/state/StateDefinition$Builder;)V"))
    private void sta$addBrinelogged(Block block, StateDefinition.Builder<Block, BlockState> builder, Operation<Void> original) {
        original.call(block, builder);
        var properties = ((StateDefinitionBuilderAccessor) builder).sta$properties();
        if (Brinelogging.isBrineloggableNamespace(ModLoadingContext.get().getActiveNamespace())
                && properties.get(BlockStateProperties.WATERLOGGED.getName()) == BlockStateProperties.WATERLOGGED
                && !properties.containsKey(Brinelogging.BRINELOGGED.getName())) {
            builder.add(Brinelogging.BRINELOGGED);
        }
    }

    @ModifyVariable(method = "registerDefaultState", at = @At("HEAD"), argsOnly = true)
    private BlockState sta$defaultNotBrinelogged(BlockState state) {
        return state.hasProperty(Brinelogging.BRINELOGGED) ? state.setValue(Brinelogging.BRINELOGGED, false) : state;
    }
}
