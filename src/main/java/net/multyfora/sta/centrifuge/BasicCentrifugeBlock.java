package net.multyfora.sta.centrifuge;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.kinetics.simpleRelays.ICogWheel;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;



import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.multyfora.sta.SplittheAtom;


public class BasicCentrifugeBlock extends DirectionalKineticBlock implements IBE<BasicCentrifugeBlockEntity>, ICogWheel{

    public static final MapCodec<BasicCentrifugeBlock> CODEC = simpleCodec(BasicCentrifugeBlock::new);
    public static final BooleanProperty OPEN = BooleanProperty.create("open");

    public BasicCentrifugeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(OPEN, false));
    }
    
    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OPEN);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BasicCentrifugeBlockEntity(pos, state);
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face == Direction.DOWN;
    }


    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return Direction.Axis.Y;
    }


    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> blockEntityType) {
        if (!level.isClientSide) {
            return null;
        }
        return (level1, pos, state1, blockEntity) -> {
            if (blockEntity instanceof BasicCentrifugeBlockEntity centrifuge) {
                centrifuge.clientTick();
            }
        };
    }
    @Override
    public Class<BasicCentrifugeBlockEntity> getBlockEntityClass() {
        return BasicCentrifugeBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends BasicCentrifugeBlockEntity> getBlockEntityType() {
        return SplittheAtom.BASIC_CENTRIFUGE_ENTITY.get();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hitResult) {
        state = state.cycle(OPEN);
        level.setBlock(pos, state, UPDATE_ALL);
        SoundEvent sound = state.getValue(OPEN) ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE;
        level.playSound(player, pos, sound, SoundSource.BLOCKS, 0.6F,
                1.0F + level.random.nextFloat() * 0.1F);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
