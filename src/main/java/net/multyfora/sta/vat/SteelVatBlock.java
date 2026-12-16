package net.multyfora.sta.vat;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.equipment.wrench.WrenchItem;
import com.simibubi.create.content.fluids.transfer.GenericItemEmptying;
import com.simibubi.create.content.fluids.transfer.GenericItemFilling;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.fluid.FluidHelper;
import com.simibubi.create.foundation.fluid.SmartFluidTank;
import net.createmod.catnip.data.Pair;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.multyfora.sta.SplittheAtom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import net.multyfora.sta.bomb.NuclearBombBlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

public class SteelVatBlock extends Block implements IBE<SteelVatBlockEntity>, IWrenchable {

    public static final MapCodec<SteelVatBlock> CODEC = simpleCodec(SteelVatBlock::new);
    public static final EnumProperty<SteelVatStructure.Port> PORT = EnumProperty.create("port",
            SteelVatStructure.Port.class);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public SteelVatBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PORT, SteelVatStructure.Port.NONE)
                .setValue(FACING, Direction.NORTH));
    }

    public static void registerMovementChecks() {
        BlockMovementChecks.registerMovementAllowedCheck((state, level, pos) -> {
            if (!(state.getBlock() instanceof SteelVatBlock)
                    || !(level.getBlockEntity(pos) instanceof SteelVatBlockEntity vat) || !vat.isFormed()) {
                return CheckResult.PASS;
            }
            return VatLid.isLid(level, pos) ? CheckResult.SUCCESS : CheckResult.FAIL;
        });
    }

    @Override
    public BlockState getRotatedBlockState(BlockState originalState, Direction targetedFace) {
        return originalState;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PORT, FACING);
    }

    @Override
    public MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public Class<SteelVatBlockEntity> getBlockEntityClass() {
        return SteelVatBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SteelVatBlockEntity> getBlockEntityType() {
        return SplittheAtom.STEEL_VAT_ENTITY.get();
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(this)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        SteelVatStructure.rebuild(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            if (!movedByPiston && level.getBlockEntity(pos) instanceof SteelVatBlockEntity vat) {
                vat.broken();
            }
            for (Direction direction : Direction.values()) {
                BlockPos neighbour = pos.relative(direction);
                if (SteelVatStructure.isVat(level, neighbour)) {
                    level.scheduleTick(neighbour, level.getBlockState(neighbour).getBlock(), 1);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!movedByPiston) {
            IBE.onRemove(state, level, pos, newState);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        SteelVatBlockEntity part = getBlockEntity(level, pos);
        SteelVatBlockEntity vat = part == null ? null : part.getControllerBE();
        if (vat == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        FluidStack before = vat.getTank().getFluid().copy();
        SoundEvent sound = null;
        if (emptyItemInto(level, player, hand, stack, vat)) {
            sound = FluidHelper.getEmptySound(vat.getTank().getFluid());
        } else if (fillItemFrom(level, player, hand, stack, vat)) {
            sound = FluidHelper.getFillSound(before);
        } else if (GenericItemEmptying.canItemBeEmptied(level, stack)
                || GenericItemFilling.canItemBeFilled(level, stack)) {
            return ItemInteractionResult.SUCCESS;
        } else {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (sound != null && !level.isClientSide) {
            level.playSound(null, pos, sound, SoundSource.BLOCKS, .5f, 1f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context){
       Level level = context.getLevel();
       BlockPos pos = context.getClickedPos();
       if (!level.isClientSide()){
           level.setBlock(pos, state.cycle(PORT), Block.UPDATE_ALL);
       }
       return InteractionResult.SUCCESS;
    }


    private static boolean emptyItemInto(Level level, Player player, InteractionHand hand, ItemStack stack,
            SteelVatBlockEntity vat) {
        if (!GenericItemEmptying.canItemBeEmptied(level, stack)) {
            return false;
        }
        SmartFluidTank tank = vat.getTank();
        FluidStack fluid = GenericItemEmptying.emptyItem(level, stack, true).getFirst();
        if (fluid.isEmpty() || tank.fill(fluid, FluidAction.SIMULATE) != fluid.getAmount()) {
            return false;
        }
        if (level.isClientSide) {
            return true;
        }
        ItemStack held = stack.copy();
        Pair<FluidStack, ItemStack> emptied = GenericItemEmptying.emptyItem(level, held, false);
        tank.fill(emptied.getFirst(), FluidAction.EXECUTE);
        if (!player.isCreative()) {
            if (held.isEmpty()) {
                player.setItemInHand(hand, emptied.getSecond());
            } else {
                player.setItemInHand(hand, held);
                player.getInventory().placeItemBackInInventory(emptied.getSecond());
            }
        }
        return true;
    }

    private static boolean fillItemFrom(Level level, Player player, InteractionHand hand, ItemStack stack,
            SteelVatBlockEntity vat) {
        if (!GenericItemFilling.canItemBeFilled(level, stack)) {
            return false;
        }
        FluidStack fluid = vat.getTank().getFluid();
        if (fluid.isEmpty()) {
            return false;
        }
        int required = GenericItemFilling.getRequiredAmountForItem(level, stack, fluid.copy());
        if (required == -1 || required > fluid.getAmount()) {
            return false;
        }
        if (level.isClientSide) {
            return true;
        }
        ItemStack held = player.isCreative() ? stack.copy() : stack;
        ItemStack filled = GenericItemFilling.fillItem(level, required, held, fluid.copy());
        vat.getTank().drain(fluid.copyWithAmount(required), FluidAction.EXECUTE);
        if (!player.isCreative()) {
            player.getInventory().placeItemBackInInventory(filled);
        }
        return true;
    }
}
