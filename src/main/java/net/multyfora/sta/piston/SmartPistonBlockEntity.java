package net.multyfora.sta.piston;

import java.util.List;

import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.contraptions.ContraptionCollider;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.IControlContraption;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchObservable;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaGoggles;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class SmartPistonBlockEntity extends KineticBlockEntity implements IControlContraption, ThresholdSwitchObservable {

    static final int RATING = 1200;
    private static final int STROKE = 32;
    private static final int STEPS_PER_BLOCK = 32;
    private static final int MAX_STEPS = STROKE * STEPS_PER_BLOCK;
    private static final double RPM_PER_KPA_PER_TICK = 64;

    private ControlledContraptionEntity carriage;
    private double pressure;
    private int steps;
    private int velocity;
    private int previousSteps;
    private int retryDelay;
    private boolean blocked;

    public SmartPistonBlockEntity(BlockPos pos, BlockState state) {
        super(SplittheAtom.SMART_PISTON_ENTITY.get(), pos, state);
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved() || !getBlockState().is(SplittheAtom.SMART_PISTON.get()))
            return;
        if (carriage != null && !carriage.isAlive()) {
            if (carriage.getRemovalReason() != null && carriage.getRemovalReason().shouldDestroy())
                steps = 0;
            carriage = null;
        }
        previousSteps = steps;
        if (level.isClientSide) {
            steps = Mth.clamp(steps + velocity, 0, MAX_STEPS);
            positionCarriage(steps - previousSteps);
            return;
        }

        double before = pressure;
        int oldSignal = comparatorSignal();
        int oldVelocity = velocity;
        boolean wasBlocked = blocked;
        pressure += Math.abs(getSpeed()) / RPM_PER_KPA_PER_TICK;
        int drive = SmartPistonBlock.drive(level, worldPosition, facing());
        int available = (int) pressure;
        int requested = Mth.clamp(drive, -Math.min(steps, available), Math.min(MAX_STEPS - steps, available));
        velocity = move(requested);
        pressure -= Math.abs(velocity);
        blocked = requested != 0 && velocity == 0;
        if (pressure > RATING) {
            level.destroyBlock(worldPosition, false);
            level.explode(null, worldPosition.getX() + .5, worldPosition.getY() + .5,
                    worldPosition.getZ() + .5, 1, Level.ExplosionInteraction.NONE);
            return;
        }
        boolean changed = before != pressure || velocity != 0;
        boolean signalChanged = oldSignal != comparatorSignal();
        if (signalChanged)
            setChanged();
        else if (changed)
            level.blockEntityChanged(worldPosition);
        if (oldVelocity != velocity || wasBlocked != blocked || signalChanged || (changed && level.getGameTime() % 5 == 0))
            sendData();
    }

    private int move(int requested) {
        if (requested == 0) {
            retryDelay = 0;
            positionCarriage(0);
            return 0;
        }
        if (carriage == null) {
            if (extended())
                return 0;
            if (retryDelay > 0) {
                retryDelay--;
                return 0;
            }
            if (!assemble()) {
                retryDelay = 9;
                return 0;
            }
        }
        int travel = carriage.isStalled() ? 0 : allowedTravel(requested);
        steps += travel;
        positionCarriage(travel);
        if (!extended())
            disassemble();
        return travel;
    }

    private int allowedTravel(int requested) {
        int next = steps + requested;
        boolean extending = requested > 0;
        int cell = extending ? Mth.positiveCeilDiv(next, STEPS_PER_BLOCK) : next / STEPS_PER_BLOCK;
        BlockPos target = worldPosition.relative(facing(), cell);
        Direction direction = extending ? facing() : facing().getOpposite();
        if (!level.isOutsideBuildHeight(target) && level.isLoaded(target) && level.getWorldBorder().isWithinBounds(target)
                && (extending || cell == 0 || level.getBlockState(target).canBeReplaced())
                && !ContraptionCollider.isCollidingWithWorld(level, (SmartPistonContraption) carriage.getContraption(),
                        target, direction))
            return requested;
        int limit = (cell - Integer.signum(requested)) * STEPS_PER_BLOCK;
        return Mth.clamp(limit - steps, Math.min(requested, 0), Math.max(requested, 0));
    }

    private boolean assemble() {
        SmartPistonContraption contraption = new SmartPistonContraption();
        try {
            if (!contraption.assemble(level, worldPosition))
                return false;
        } catch (AssemblyException e) {
            return false;
        }
        contraption.removeBlocksFromWorld(level, BlockPos.ZERO);
        carriage = ControlledContraptionEntity.create(level, this, contraption);
        positionCarriage(0);
        if (!level.addFreshEntity(carriage)) {
            disassemble();
            return false;
        }
        AllSoundEvents.CONTRAPTION_ASSEMBLE.playOnServer(level, worldPosition);
        return true;
    }

    private void positionCarriage(int speed) {
        if (carriage == null || !carriage.isAlive())
            return;
        Vec3 axis = Vec3.atLowerCornerOf(facing().getNormal());
        carriage.setContraptionMotion(axis.scale((double) speed / STEPS_PER_BLOCK));
        carriage.setPos(Vec3.atLowerCornerOf(worldPosition).add(axis.scale((double) steps / STEPS_PER_BLOCK)));
    }

    private void disassemble() {
        if (carriage != null) {
            carriage.disassemble();
            carriage = null;
        }
    }

    @Override
    public void remove() {
        if (!level.isClientSide)
            disassemble();
        super.remove();
    }

    @Override
    public boolean isAttachedTo(AbstractContraptionEntity entity) {
        return entity == carriage;
    }

    @Override
    public void attach(ControlledContraptionEntity entity) {
        carriage = entity;
        positionCarriage(0);
    }

    @Override
    public void onStall() {
        sendData();
    }

    @Override
    public boolean isValid() {
        return !isRemoved();
    }

    @Override
    public BlockPos getBlockPosition() {
        return worldPosition;
    }

    Direction facing() {
        return getBlockState().getValue(SmartPistonBlock.FACING);
    }

    boolean extended() {
        return steps != 0;
    }

    float extension(float partialTicks) {
        return Mth.lerp(partialTicks, previousSteps, steps) / STEPS_PER_BLOCK;
    }

    int comparatorSignal() {
        return Mth.ceil(pressure * 15 / RATING);
    }

    @Override
    public int getMinValue() {
        return 0;
    }

    @Override
    public int getMaxValue() {
        return RATING;
    }

    @Override
    public int getCurrentValue() {
        return (int) pressure;
    }
    
    public int getSteps() {
        return steps;
    }
    
    @Override
    public MutableComponent format(int value) {
        return Component.translatable("sta.smart_piston.kpa", value);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        StaGoggles.header(tooltip, "smart_piston");
        StaGoggles.stat(tooltip, "pressure", StaGoggles.pressureColor(pressure, RATING),
                "pressure_of", getCurrentValue(), RATING);
        StaGoggles.stat(tooltip, "extension", ChatFormatting.AQUA, "extension_value",
                steps / STEPS_PER_BLOCK, (steps % STEPS_PER_BLOCK) / 2.0);
        if (blocked)
            StaGoggles.note(tooltip, ChatFormatting.GOLD, "piston_blocked");
        super.addToGoggleTooltip(tooltip, sneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble("Pressure", pressure);
        tag.putInt("Steps", steps);
        if (clientPacket) {
            tag.putInt("Velocity", velocity);
            tag.putBoolean("Blocked", blocked);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        pressure = Math.max(0, tag.getDouble("Pressure"));
        steps = Mth.clamp(tag.getInt("Steps"), 0, MAX_STEPS);
        previousSteps = steps;
        velocity = tag.getInt("Velocity");
        blocked = tag.getBoolean("Blocked");
    }
}
