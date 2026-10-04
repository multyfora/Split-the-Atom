package net.multyfora.sta.centrifuge;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.multyfora.sta.SplittheAtom;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.advancement.AllAdvancements;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class BasicCentrifugeBlockEntity extends KineticBlockEntity {

    private double angle;
    private double previousAngle;
    private double degreesPerTick;
    private float openProgress;
    private float previousOpenProgress;

    public BasicCentrifugeBlockEntity(BlockPos pos, BlockState state) {
        super(SplittheAtom.BASIC_CENTRIFUGE_ENTITY.get(), pos, state);
    }

    void clientTick() {
        if (level == null) {
            return;
        }
        float speed = 0.0F;
        if (level.getBlockEntity(worldPosition.below()) instanceof KineticBlockEntity kinetic) {
            speed = kinetic.getSpeed();
        }
        degreesPerTick = KineticBlockEntity.convertToAngular(speed);
        previousAngle = angle;
        angle += degreesPerTick;
        previousOpenProgress = openProgress;
        float target = getBlockState().getValue(BasicCentrifugeBlock.OPEN) ? 1.0F : 0.0F;
        openProgress += (target - openProgress) * 0.25F;
        if (Math.abs(openProgress - target) < 0.001F) {
            openProgress = target;
        }
    }

    float renderAngle(float partialTick) {
        return (float) ((previousAngle + (angle - previousAngle) * partialTick) % 360.0D);
    }

    float lidProgress(float partialTick) {
        return Mth.lerp(partialTick, previousOpenProgress, openProgress);
    }
}
