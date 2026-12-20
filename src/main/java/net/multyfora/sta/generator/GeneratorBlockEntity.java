package net.multyfora.sta.generator;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.IMultiBlockEntityContainer;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;

import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaGoggles;

import net.createmod.catnip.math.VecHelper;
import net.minecraft.ChatFormatting;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import com.simibubi.create.content.kinetics.KineticNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;

public class GeneratorBlockEntity extends GeneratingKineticBlockEntity implements IMultiBlockEntityContainer, Measurable {

    private static final String KEY_CONTROLLER = "Controller";
    private static final String KEY_LAST_POS = "LastKnownPos";
    private static final String KEY_UNINITIALIZED = "Uninitialized";
    private static final String KEY_WIDTH = "Width";
    private static final String KEY_LENGTH = "Length";
    private static final String KEY_ENERGY = "Energy";
    private static final String KEY_MOTOR = "Motor";
    private static final String KEY_GENERATED = "Generated";
    private static final String KEY_OFFERED = "Offered";
    private static final String KEY_WANTED = "Wanted";
    private static final String KEY_LOAD = "Load";
    private static final String KEY_RATE = "Rate";

    @Nullable
    private BlockPos controller;
    @Nullable
    private BlockPos lastKnownPos;
    private boolean updateConnectivity;
    private boolean stateStale;
    private int width = 1;
    private int length = 1;

    private int energy;
    private double carry;
    private boolean motor;
    private float generated;
    private float offered;
    private int received;
    private double income;
    private double smoothFill;
    private double smoothShare;
    private int heldTicks;
    private float wantedSU;
    private float loadSU;
    private float impact;
    private float rateFE;
    private int restartCooldown;
    private int demandCooldown;
    private int syncCooldown;
    private int syncedEnergy = -1;
    private float syncedLoad = -1.0F;
    private boolean counted;
    @Nullable
    private List<BlockCapabilityCache<IEnergyStorage, Direction>> outputs;
    private ScrollValueBehaviour motorSpeed;
    private final IEnergyStorage access = new Access();

    public GeneratorBlockEntity(BlockPos pos, BlockState state) {
        this(SplittheAtom.ELECTRIC_GENERATOR_ENTITY.get(), pos, state);
    }

    public GeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, SplittheAtom.ELECTRIC_GENERATOR_ENTITY.get(),
                (be, side) -> be.access);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        motorSpeed = new GeneratorDial(Component.translatable("sta.generator.motor_speed"), this, new SpeedBox());
        motorSpeed.onlyActiveWhen(this::isTerminal);
        behaviours.add(motorSpeed);
    }

    public Axis axis() {
        return getBlockState().getValue(GeneratorBlock.HORIZONTAL_AXIS);
    }

    public boolean isDriver() {
        BlockState state = getBlockState();
        if (!GeneratorBlock.isGenerator(state) || state.getValue(GeneratorBlock.CORE) == GeneratorCore.NONE) {
            return false;
        }
        GeneratorSegment segment = state.getValue(GeneratorBlock.SEGMENT);
        return segment == GeneratorSegment.FRONT || segment == GeneratorSegment.SINGLE;
    }

    public BlockPos terminalPos() {
        BlockPos origin = getController();
        int half = width / 2;
        return axis() == Axis.X ? origin.offset(0, width - 1, half) : origin.offset(half, width - 1, 0);
    }

    public boolean isTerminal() {
        return GeneratorBlock.isGenerator(getBlockState()) && worldPosition.equals(terminalPos());
    }

    @Nullable
    private GeneratorBlockEntity terminal() {
        if (level == null) {
            return null;
        }
        BlockPos at = terminalPos();
        if (at.equals(worldPosition)) {
            return this;
        }
        return level.isLoaded(at) && level.getBlockEntity(at) instanceof GeneratorBlockEntity generator ? generator
                : null;
    }

    public int setting() {
        GeneratorBlockEntity terminal = terminal();
        return terminal == null ? GeneratorDial.DEFAULT : terminal.motorSpeed.getValue();
    }

    public void setSetting(int rpm) {
        GeneratorBlockEntity terminal = terminal();
        if (terminal != null) {
            terminal.motorSpeed.setValue(rpm);
        }
    }

    public boolean alternator() {
        return GeneratorDial.isAlternator(setting());
    }

    public BlockPos driverPos() {
        BlockPos origin = getController();
        int half = width / 2;
        return axis() == Axis.X ? origin.offset(0, half, half) : origin.offset(half, half, 0);
    }

    @Nullable
    public GeneratorBlockEntity driver() {
        if (level == null) {
            return null;
        }
        BlockPos at = driverPos();
        if (at.equals(worldPosition)) {
            return this;
        }
        return level.isLoaded(at) && level.getBlockEntity(at) instanceof GeneratorBlockEntity generator ? generator
                : null;
    }

    public GeneratorCore size() {
        return GeneratorCore.ofWidth(width);
    }

    public int blocks() {
        return width * width * length;
    }

    public double ratedSU() {
        return blocks() * GeneratorTuning.SU_PER_BLOCK;
    }

    public int energyCapacity() {
        return (int) Math.min(Integer.MAX_VALUE,
                ratedSU() * GeneratorTuning.FE_PER_SU * GeneratorTuning.BUFFER_TICKS);
    }

    private int transferLimit() {
        return (int) Math.min(Integer.MAX_VALUE,
                ratedSU() * GeneratorTuning.FE_PER_SU * GeneratorTuning.TRANSFER_TICKS);
    }

    public int energy() {
        return energy;
    }

    public void setEnergy(int amount) {
        energy = Mth.clamp(amount, 0, energyCapacity());
        setChanged();
    }

    public boolean isMotor() {
        return motor;
    }

    public float loadSU() {
        return loadSU;
    }

    public float rateFE() {
        return rateFE;
    }

    public void setMotorSpeed(int rpm) {
        motorSpeed.setValue(rpm);
    }

    public IEnergyStorage energyAccess() {
        return access;
    }

    @Override
    public void initialize() {
        super.initialize();
        if (level != null && !level.isClientSide() && !counted) {
            counted = true;
            GeneratorLoad.live++;
        }
        if (!hasSource() || getGeneratedSpeed() > getTheoreticalSpeed()) {
            updateGeneratedRotation();
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (counted) {
            counted = false;
            GeneratorLoad.live--;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide()) {
            return;
        }
        if (lastKnownPos == null) {
            lastKnownPos = worldPosition;
        } else if (!lastKnownPos.equals(worldPosition)) {
            removeController(true);
            lastKnownPos = worldPosition;
            return;
        }
        if (updateConnectivity) {
            updateConnectivity();
        }
        if (stateStale) {
            refreshState();
        }
        if (isDriver()) {
            tickDriver();
        } else if (motor || generated != 0.0F || impact != 0.0F) {
            motor = false;
            generated = 0.0F;
            impact = 0.0F;
            loadSU = 0.0F;
            wantedSU = 0.0F;
            updateGeneratedRotation();
            networkDirty = true;
        }
    }

    private void tickDriver() {
        boolean alternator = alternator();
        income += (received - income) * GeneratorTuning.MOTOR_INCOME_RATE;
        received = 0;
        smoothFill += (energy / (double) energyCapacity() - smoothFill) * GeneratorTuning.MOTOR_FILL_RATE;
        if (motor) {
            tickMotor();
        } else if (alternator && getTheoreticalSpeed() != 0.0F) {
            tickGenerating();
        } else {
            tickIdle();
        }
        if (alternator && !motor && energy > 0) {
            pushEnergy();
        }
        if (--syncCooldown <= 0) {
            syncCooldown = GeneratorTuning.SYNC_INTERVAL;
            if (energy != syncedEnergy || loadSU != syncedLoad) {
                syncedEnergy = energy;
                syncedLoad = loadSU;
                sendData();
            }
        }
    }

    private void tickGenerating() {
        double rated = ratedSU();
        double cap = rated * GeneratorDial.resistance(setting());
        double fill = energy / (double) energyCapacity();
        float wanted = (float) (cap * Mth.clamp((GeneratorTuning.FILL_HIGH - fill)
                / (GeneratorTuning.FILL_HIGH - GeneratorTuning.FILL_LOW), 0.0D, 1.0D));
        demandCooldown--;
        boolean edge = (wanted == 0.0F) != (wantedSU == 0.0F) || (wanted >= cap) != (wantedSU >= cap);
        if (edge || demandCooldown <= 0 && Math.abs(wanted - wantedSU) > rated * GeneratorTuning.DEMAND_STEP) {
            wantedSU = wanted;
            demandCooldown = GeneratorTuning.DEMAND_INTERVAL;
            networkDirty = true;
        }
        rateFE = 0.0F;
        if (isOverStressed() || loadSU <= 0.0F) {
            return;
        }
        double made = loadSU * GeneratorTuning.FE_PER_SU * size().efficiency();
        rateFE = (float) made;
        carry += made;
        int whole = (int) carry;
        carry -= whole;
        energy = Math.min(energyCapacity(), energy + whole);
        setChanged();
    }

    private void tickMotor() {
        int setting = GeneratorDial.speed(setting());
        if (setting == 0 || hasSource()) {
            stopMotor();
            return;
        }
        if (generated != setting) {
            generated = setting;
            updateGeneratedRotation();
        }
        double rated = ratedSU();
        double fed = income * size().efficiency() / (GeneratorTuning.FE_PER_SU * rated);
        double share = Mth.clamp(fed + GeneratorTuning.MOTOR_FILL_GAIN
                * (smoothFill - GeneratorTuning.MOTOR_FILL_TARGET), GeneratorTuning.MOTOR_IDLE_FRACTION, 1.0D);
        smoothShare += (share - smoothShare) * GeneratorTuning.MOTOR_SHARE_RATE;
        double drift = Math.abs(smoothShare - offered);
        boolean pinned = share >= 1.0D || share <= GeneratorTuning.MOTOR_IDLE_FRACTION;
        heldTicks = drift >= GeneratorTuning.MOTOR_DEADBAND || pinned && drift > 0.001D ? heldTicks + 1 : 0;
        if (drift >= GeneratorTuning.MOTOR_JUMP || heldTicks >= GeneratorTuning.MOTOR_HOLD_TICKS) {
            offered = (float) (pinned && Math.abs(share - smoothShare) < GeneratorTuning.MOTOR_DEADBAND ? share
                    : smoothShare);
            heldTicks = 0;
            KineticNetwork network = hasNetwork() ? getOrCreateNetwork() : null;
            if (network != null) {
                network.updateCapacityFor(this, calculateAddedStressCapacity());
            }
        }
        double perSU = GeneratorTuning.FE_PER_SU / size().efficiency();
        carry += rated * share * perSU;
        int whole = (int) carry;
        if (energy < whole) {
            carry = 0.0D;
            stopMotor();
            return;
        }
        carry -= whole;
        energy -= whole;
        loadSU = (float) (rated * offered);
        rateFE = (float) (rated * offered * perSU);
        setChanged();
    }

    private void tickIdle() {
        if (wantedSU != 0.0F || impact != 0.0F) {
            networkDirty = true;
        }
        loadSU = 0.0F;
        rateFE = 0.0F;
        wantedSU = 0.0F;
        impact = 0.0F;
        if (restartCooldown > 0) {
            restartCooldown--;
            return;
        }
        int setting = GeneratorDial.speed(setting());
        if (setting != 0 && getTheoreticalSpeed() == 0.0F
                && energy >= energyCapacity() * GeneratorTuning.MOTOR_START_FILL) {
            motor = true;
            generated = setting;
            offered = (float) GeneratorTuning.MOTOR_IDLE_FRACTION;
            smoothShare = offered;
            heldTicks = 0;
            carry = 0.0D;
            updateGeneratedRotation();
            sendData();
        }
    }

    private void stopMotor() {
        motor = false;
        generated = 0.0F;
        loadSU = 0.0F;
        rateFE = 0.0F;
        restartCooldown = GeneratorTuning.MOTOR_RESTART_DELAY;
        updateGeneratedRotation();
        sendData();
    }

    private void pushEnergy() {
        if (outputs == null) {
            outputs = collectOutputs();
        }
        int limit = transferLimit();
        for (BlockCapabilityCache<IEnergyStorage, Direction> output : outputs) {
            if (energy <= 0) {
                return;
            }
            IEnergyStorage target = output.getCapability();
            if (target == null || target instanceof Access || !target.canReceive()) {
                continue;
            }
            int sent = target.receiveEnergy(Math.min(energy, limit), false);
            if (sent > 0) {
                energy -= sent;
                setChanged();
            }
        }
    }

    private List<BlockCapabilityCache<IEnergyStorage, Direction>> collectOutputs() {
        List<BlockCapabilityCache<IEnergyStorage, Direction>> found = new ArrayList<>();
        if (!(level instanceof ServerLevel server)) {
            return found;
        }
        BlockPos origin = getController();
        Axis axis = axis();
        BlockPos far = axis == Axis.X ? origin.offset(length - 1, width - 1, width - 1)
                : origin.offset(width - 1, width - 1, length - 1);
        for (BlockPos cell : BlockPos.betweenClosed(origin, far)) {
            for (Direction side : Direction.values()) {
                BlockPos beside = cell.relative(side);
                if (beside.getX() >= origin.getX() && beside.getX() <= far.getX() && beside.getY() >= origin.getY()
                        && beside.getY() <= far.getY() && beside.getZ() >= origin.getZ()
                        && beside.getZ() <= far.getZ()) {
                    continue;
                }
                found.add(BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, server, beside.immutable(),
                        side.getOpposite()));
            }
        }
        return found;
    }

    private boolean acceptsPower() {
        return !alternator();
    }

    private int accept(int amount, boolean simulate) {
        if (level == null || level.isClientSide() || amount <= 0 || !acceptsPower()) {
            return 0;
        }
        int taken = Math.max(0, Math.min(amount, Math.min(energyCapacity() - energy, transferLimit())));
        if (!simulate) {
            if (taken > 0) {
                energy += taken;
                received += taken;
                setChanged();
            }
        }
        return taken;
    }

    private int release(int amount, boolean simulate) {
        if (level == null || level.isClientSide() || amount <= 0 || motor || !alternator()) {
            return 0;
        }
        int given = Math.min(amount, energy);
        if (!simulate && given > 0) {
            energy -= given;
            setChanged();
        }
        return given;
    }

    public boolean absorbing() {
        return !isRemoved() && !motor && wantedSU > 0.0F && getTheoreticalSpeed() != 0.0F && isDriver();
    }

    public float wantedSU() {
        return wantedSU;
    }

    public void assignLoad(float stressUnits, float appliedImpact) {
        loadSU = stressUnits;
        impact = appliedImpact;
        lastStressApplied = appliedImpact;
    }

    @Override
    public float getGeneratedSpeed() {
        return motor && isDriver() ? generated : 0.0F;
    }

    @Override
    public float calculateAddedStressCapacity() {
        float added = motor && generated != 0.0F ? (float) (ratedSU() * offered / Math.abs(generated)) : 0.0F;
        lastCapacityProvided = added;
        return added;
    }

    @Override
    public float calculateStressApplied() {
        lastStressApplied = impact;
        return impact;
    }

    public void queueConnectivityUpdate() {
        updateConnectivity = true;
    }

    protected void updateConnectivity() {
        updateConnectivity = false;
        if (level == null || level.isClientSide() || !isController()) {
            return;
        }
        ConnectivityHandler.formMulti(this);
    }

    private void refreshState() {
        stateStale = false;
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = level.getBlockState(worldPosition);
        if (!GeneratorBlock.isGenerator(state)) {
            return;
        }
        Axis axis = state.getValue(GeneratorBlock.HORIZONTAL_AXIS);
        BlockPos origin = getController();
        int half = width / 2;
        int dx = worldPosition.getX() - origin.getX();
        int dy = worldPosition.getY() - origin.getY();
        int dz = worldPosition.getZ() - origin.getZ();
        int along = axis == Axis.X ? dx : dz;
        int across = axis == Axis.X ? dz : dx;
        boolean centred = dy == half && across == half;
        BlockState wanted = state
                .setValue(GeneratorBlock.CORE, centred ? GeneratorCore.ofWidth(width) : GeneratorCore.NONE)
                .setValue(GeneratorBlock.SEGMENT, GeneratorSegment.of(along, length));
        if (wanted != state) {
            KineticBlockEntity.switchToBlockState(level, worldPosition, wanted);
        }
    }

    private void gatherEnergy() {
        GeneratorBlockEntity driver = driver();
        if (driver == null || level == null) {
            return;
        }
        BlockPos origin = getController();
        BlockPos far = axis() == Axis.X ? origin.offset(length - 1, width - 1, width - 1)
                : origin.offset(width - 1, width - 1, length - 1);
        long total = driver.energy;
        for (BlockPos cell : BlockPos.betweenClosed(origin, far)) {
            if (level.getBlockEntity(cell) instanceof GeneratorBlockEntity part && part != driver) {
                total += part.energy;
                part.energy = 0;
                part.carry = 0.0D;
            }
        }
        driver.energy = (int) Math.min(total, driver.energyCapacity());
        driver.setChanged();
    }

    private void gatherSetting() {
        GeneratorBlockEntity terminal = terminal();
        if (terminal == null || level == null) {
            return;
        }
        BlockPos origin = getController();
        BlockPos far = axis() == Axis.X ? origin.offset(length - 1, width - 1, width - 1)
                : origin.offset(width - 1, width - 1, length - 1);
        for (BlockPos cell : BlockPos.betweenClosed(origin, far)) {
            if (level.getBlockEntity(cell) instanceof GeneratorBlockEntity part && part != terminal
                    && part.motorSpeed.getValue() != GeneratorDial.DEFAULT) {
                if (terminal.motorSpeed.getValue() == GeneratorDial.DEFAULT) {
                    terminal.motorSpeed.setValue(part.motorSpeed.getValue());
                }
                part.motorSpeed.setValue(GeneratorDial.DEFAULT);
            }
        }
    }

    @Override
    public BlockPos getController() {
        return isController() ? worldPosition : controller;
    }

    @Override
    @SuppressWarnings("unchecked")
    public GeneratorBlockEntity getControllerBE() {
        if (isController()) {
            return this;
        }
        return level != null && level.getBlockEntity(controller) instanceof GeneratorBlockEntity generator ? generator
                : null;
    }

    @Override
    public boolean isController() {
        return controller == null || worldPosition.equals(controller);
    }

    @Override
    public void setController(BlockPos pos) {
        if (level == null || level.isClientSide() && !isVirtual()) {
            return;
        }
        if (pos.equals(controller)) {
            return;
        }
        controller = pos;
        outputs = null;
        setChanged();
        sendData();
    }

    @Override
    public void removeController(boolean keepContents) {
        if (level == null || level.isClientSide()) {
            return;
        }
        updateConnectivity = true;
        stateStale = true;
        controller = null;
        width = 1;
        length = 1;
        outputs = null;
        setChanged();
        sendData();
    }

    @Override
    public BlockPos getLastKnownPos() {
        return lastKnownPos;
    }

    @Override
    public void preventConnectivityUpdate() {
        updateConnectivity = false;
    }

    @Override
    public void notifyMultiUpdated() {
        if (level == null || level.isClientSide()) {
            return;
        }
        outputs = null;
        refreshState();
        if (isController()) {
            gatherEnergy();
            gatherSetting();
            GeneratorBlockEntity driver = driver();
            if (driver != null) {
                driver.outputs = null;
            }
        }
        setChanged();
        sendData();
    }

    @Override
    public Axis getMainConnectionAxis() {
        return axis();
    }

    @Override
    public int getMaxLength(Axis longAxis, int width) {
        return longAxis == Axis.Y || width % 2 == 0 ? 0 : GeneratorTuning.MAX_LENGTH;
    }

    @Override
    public int getMaxWidth() {
        return GeneratorTuning.MAX_WIDTH;
    }

    @Override
    public int getHeight() {
        return length;
    }

    @Override
    public void setHeight(int height) {
        length = height;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public void setWidth(int width) {
        this.width = width;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        GeneratorBlockEntity driver = driver();
        if (driver == null) {
            return false;
        }
        driver.describe(tooltip);
        return true;
    }

    private void describe(List<Component> tooltip) {
        StaGoggles.header(tooltip, "generator");
        float speed = getTheoreticalSpeed();
        if (motor) {
            StaGoggles.stat(tooltip, "generator_motor", ChatFormatting.GOLD, "generator_rate_of",
                    StaGoggles.whole(rateFE), StaGoggles.whole(loadSU));
        } else if (speed != 0.0F) {
            StaGoggles.stat(tooltip, "generator_output", ChatFormatting.GREEN, "generator_rate_of",
                    StaGoggles.whole(rateFE), StaGoggles.whole(loadSU));
            if (isOverStressed()) {
                StaGoggles.note(tooltip, ChatFormatting.GOLD, "generator_overstressed");
            } else if (energy >= energyCapacity() * GeneratorTuning.FILL_HIGH) {
                StaGoggles.note(tooltip, ChatFormatting.GOLD, "generator_full");
            } else if (loadSU <= 0.0F) {
                StaGoggles.note(tooltip, ChatFormatting.GOLD, "generator_no_spare");
            }
        }
        StaGoggles.stat(tooltip, "generator_stored", ChatFormatting.AQUA, "generator_stored_of",
                StaGoggles.whole(energy), StaGoggles.whole(energyCapacity()));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (updateConnectivity) {
            tag.putBoolean(KEY_UNINITIALIZED, true);
        }
        if (lastKnownPos != null) {
            tag.put(KEY_LAST_POS, NbtUtils.writeBlockPos(lastKnownPos));
        }
        if (!isController()) {
            tag.put(KEY_CONTROLLER, NbtUtils.writeBlockPos(controller));
        }
        tag.putInt(KEY_WIDTH, width);
        tag.putInt(KEY_LENGTH, length);
        tag.putInt(KEY_ENERGY, energy);
        tag.putBoolean(KEY_MOTOR, motor);
        tag.putFloat(KEY_GENERATED, generated);
        tag.putFloat(KEY_OFFERED, offered);
        tag.putFloat(KEY_WANTED, wantedSU);
        tag.putFloat(KEY_LOAD, loadSU);
        if (clientPacket) {
            tag.putFloat(KEY_RATE, rateFE);
        }
        super.write(tag, registries, clientPacket);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        updateConnectivity = tag.contains(KEY_UNINITIALIZED);
        lastKnownPos = NbtUtils.readBlockPos(tag, KEY_LAST_POS).orElse(null);
        controller = NbtUtils.readBlockPos(tag, KEY_CONTROLLER).orElse(null);
        if (lastKnownPos != null && !lastKnownPos.equals(worldPosition) && Level.isInSpawnableBounds(lastKnownPos)) {
            if (controller != null) {
                controller = controller.offset(worldPosition.subtract(lastKnownPos));
            }
            lastKnownPos = worldPosition;
        }
        width = Math.max(1, tag.getInt(KEY_WIDTH));
        length = Math.max(1, tag.getInt(KEY_LENGTH));
        energy = tag.getInt(KEY_ENERGY);
        motor = tag.getBoolean(KEY_MOTOR);
        generated = tag.getFloat(KEY_GENERATED);
        offered = tag.getFloat(KEY_OFFERED);
        wantedSU = tag.getFloat(KEY_WANTED);
        loadSU = tag.getFloat(KEY_LOAD);
        if (clientPacket) {
            rateFE = tag.getFloat(KEY_RATE);
        }
        super.read(tag, registries, clientPacket);
        impact = lastStressApplied;
    }

    private final class Access implements IEnergyStorage {

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            GeneratorBlockEntity driver = driver();
            return driver == null ? 0 : driver.accept(toReceive, simulate);
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            GeneratorBlockEntity driver = driver();
            return driver == null ? 0 : driver.release(toExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            GeneratorBlockEntity driver = driver();
            return driver == null ? 0 : driver.energy;
        }

        @Override
        public int getMaxEnergyStored() {
            GeneratorBlockEntity driver = driver();
            return driver == null ? 0 : driver.energyCapacity();
        }

        @Override
        public boolean canExtract() {
            GeneratorBlockEntity driver = driver();
            return driver != null && !driver.motor && driver.alternator();
        }

        @Override
        public boolean canReceive() {
            GeneratorBlockEntity driver = driver();
            return driver != null && driver.acceptsPower();
        }
    }

    private static final class SpeedBox extends ValueBoxTransform.Sided {

        @Override
        protected Vec3 getSouthLocation() {
            return VecHelper.voxelSpace(8, 8, 16.05D);
        }

        @Override
        protected boolean isSideActive(BlockState state, Direction direction) {
            return GeneratorBlock.isGenerator(state) && direction == Direction.UP;
        }

        @Override
        public void rotate(LevelAccessor level, BlockPos pos, BlockState state, PoseStack ms) {
            float turn = GeneratorBlock.isGenerator(state)
                    && state.getValue(GeneratorBlock.HORIZONTAL_AXIS) == Axis.X ? 90.0F : 0.0F;
            TransformStack.of(ms).rotateYDegrees(turn).rotateXDegrees(90.0F);
        }
    }
}
