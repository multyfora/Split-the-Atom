package net.multyfora.sta.tank;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.fluid.SmartFluidTank;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.heat.TankHeat;
import net.multyfora.sta.heat.WaterPhysics;
import net.multyfora.sta.fluid.StaFluids;
import net.multyfora.sta.particle.BurstGlowOptions;
import net.multyfora.sta.particle.BurstParticleOptions;
import net.multyfora.sta.particle.DropletParticleOptions;
import net.multyfora.sta.particle.StaParticles;
import net.multyfora.sta.particle.SteamJetOptions;
import net.multyfora.sta.pipe.PipePressure;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

@SuppressWarnings("unchecked")
public class ReinforcedTankBlockEntity extends FluidTankBlockEntity {

    private static final String KEY_PRESSURE = "Pressure";
    private static final String KEY_TEMPERATURE = "Temperature";
    private static final String KEY_HEATER = "Heater";
    private static final String KEY_BOIL_TICKS = "BoilTicks";

    private double pressure = HeatTuning.AMBIENT_PRESSURE;
    private double temperature = HeatTuning.AMBIENT_TEMPERATURE;
    private int steamCooldown;
    private int condenseParticleCooldown;
    private int heatScanCooldown = HeatTuning.TANK_HEAT_SCAN_INTERVAL;
    private int heaterStrength = BoilerHeater.NO_HEAT;
    private int boilTicks;
    private int boilDrainCooldown;
    private int condenseOnsetTicks;
    private double condenseRemainder;
    private int ventCooldown;
    private double ventRemainder;
    private int jetCooldown;
    private int pipeBurstCooldown;
    private int ventPhase;
    private int knownTotal;
    private boolean ambientFill;
    private net.minecraft.world.level.material.Fluid offeredFluid;
    private double syncedTemperature = Double.NaN;

    public ReinforcedTankBlockEntity(BlockPos pos, BlockState state) {
        this(SplittheAtom.REINFORCED_TANK_ENTITY.get(), pos, state);
    }

    public ReinforcedTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, SplittheAtom.REINFORCED_TANK_ENTITY.get(),
                (be, context) -> be.fluidCapability != null ? be.fluidCapability : be.getTankInventory());
    }

    @Override
    protected SmartFluidTank createInventory() {
        return new ReinforcedFluidTank(getCapacityMultiplier(), this::onFluidStackChanged);
    }

    @Override
    protected void onFluidStackChanged(FluidStack newFluidStack) {
        ReinforcedFluidTank tank = getReinforcedInventory();
        super.onFluidStackChanged(newFluidStack);
        if (tank == null) {
            return;
        }
        int total = tank.getTotalAmount();
        int added = total - knownTotal;
        knownTotal = total;
        if (added > 0 && hasLevel() && isController()) {
            absorbAddition(tank, added);
        }
        refreshOfferedFluid();
    }

    private void absorbAddition(ReinforcedFluidTank tank, int added) {
        double addedCapacity = added * HeatTuning.TANK_INCOMING_SPECIFIC_HEAT;
        double capacity = heatCapacity(tank) - addedCapacity;
        double incoming = ambientFill ? HeatTuning.AMBIENT_TEMPERATURE : temperature;
        ambientFill = false;
        temperature = Mth.clamp(TankHeat.mix(temperature, capacity, addedCapacity, incoming),
                HeatTuning.AMBIENT_TEMPERATURE, HeatTuning.MAX_TEMPERATURE);
    }

    public int fillWithAmbientWater(int amount) {
        ReinforcedTankBlockEntity vessel = vessel();
        vessel.ambientFill = true;
        ReinforcedFluidTank tank = vesselInventory();
        int taken = tank == null ? 0 : tank.fill(new FluidStack(Fluids.WATER, amount), FluidAction.EXECUTE);
        vessel.ambientFill = false;
        return taken;
    }

    private static double heatCapacity(ReinforcedFluidTank tank) {
        return TankHeat.capacity(tank.getFluidAmount(), tank.getSteamAmount(),
                HeatTuning.TANK_LIQUID_SPECIFIC_HEAT, HeatTuning.TANK_STEAM_SPECIFIC_HEAT);
    }

    private void refreshOfferedFluid() {
        if (!hasLevel() || !isController() || !(getLevel() instanceof ServerLevel level)) {
            return;
        }
        net.minecraft.world.level.material.Fluid offered = currentOfferedFluid();
        if (Objects.equals(offered, this.offeredFluid)) {
            return;
        }
        this.offeredFluid = offered;

        forEachAssemblyNeighbour(level, (neighbour, towardsPipe) -> {
            if (PipePressure.carriesFluid(level, neighbour)) {
                FluidPropagator.resetAffectedFluidNetworks(level, neighbour, towardsPipe);
            }
        });
    }

    private void forEachAssemblyNeighbour(ServerLevel level, NeighbourVisitor visitor) {
        int width = Math.max(1, getWidth());
        int height = Math.max(1, getHeight());
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    BlockPos block = worldPosition.offset(x, y, z);
                    for (Direction direction : Direction.values()) {
                        visitor.accept(block.relative(direction), direction.getOpposite());
                    }
                }
            }
        }
    }

    @FunctionalInterface
    private interface NeighbourVisitor {
        void accept(BlockPos neighbour, Direction towardsAssembly);
    }

    private net.minecraft.world.level.material.Fluid currentOfferedFluid() {
        ReinforcedFluidTank tank = getReinforcedInventory();
        if (tank == null || tank.getTotalAmount() <= 0) {
            return null;
        }
        if (tank.hasLiquid()) {
            return tank.getFluid().getFluid();
        }
        return StaFluids.STEAM.get();
    }

    @Override
    public void updateBoilerState() {
        super.updateBoilerState();
        scanHeaters();
    }

    private void scanHeaters() {
        if (getLevel() == null) {
            return;
        }
        int best = BoilerHeater.NO_HEAT;
        int width = getWidth();
        BlockPos under = worldPosition.below();
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < width; z++) {
                BlockPos pos = under.offset(x, 0, z);
                best = Math.max(best,
                        Math.round(BoilerHeater.findHeat(getLevel(), pos, getLevel().getBlockState(pos))));
            }
        }
        ReinforcedTankBlockEntity vessel = vessel();
        if (best != vessel.heaterStrength) {
            vessel.heaterStrength = best;
            vessel.touch();
        }
    }

    public double getHeaterTarget() {
        return heaterTargetFor(vessel().heaterStrength);
    }

    public static double heaterTargetFor(int strength) {
        if (strength >= 2) {
            return HeatTuning.TANK_SUPERHEATED_TEMPERATURE;
        }
        if (strength == 1) {
            return HeatTuning.TANK_HEATED_TEMPERATURE;
        }
        if (strength == BoilerHeater.PASSIVE_HEAT) {
            return HeatTuning.TANK_PASSIVE_TEMPERATURE;
        }
        return 0.0D;
    }

    public boolean isHeated() {
        return getHeaterTarget() > 0.0D;
    }

    private void updateTemperature() {
        double target = getHeaterTarget();
        if (target <= 0.0D) {
            return;
        }

        double gap = target - temperature;
        if (Math.abs(gap) < 1.0E-4D) {
            return;
        }
        double step = Math.min(Math.abs(gap), HeatTuning.TANK_HEATING_RATE);
        temperature = Mth.clamp(temperature + (gap > 0.0D ? step : -step), 0.0D, HeatTuning.MAX_TEMPERATURE);
    }

    private void tickBoiling(ServerLevel level) {
        ReinforcedFluidTank tank = vesselInventory();
        double superheat = temperature - getBoilingPoint();
        if (tank == null || !tank.hasLiquid() || superheat <= 0.0D) {
            boilTicks = 0;
            boilDrainCooldown = 0;
            return;
        }

        boilTicks++;

        if (boilTicks <= HeatTuning.TANK_BOIL_ONSET_TICKS) {
            return;
        }

        if (++boilDrainCooldown >= HeatTuning.TANK_BOIL_DRAIN_INTERVAL) {
            boilDrainCooldown = 0;
            double capacity = heatCapacity(tank);
            int budget = Math.min(boilChunk(superheat),
                    TankHeat.affordableVaporisation(temperature, capacity,
                            HeatTuning.TANK_LATENT_HEAT, HeatTuning.AMBIENT_TEMPERATURE));

            int expanded = tank.vaporiseExpanding(budget, HeatTuning.TANK_STEAM_EXPANSION);
            int squeezed = expanded < budget ? tank.vaporise(budget - expanded) : 0;
            int moved = expanded + squeezed;
            if (moved > 0) {
                temperature = TankHeat.spendLatent(temperature, capacity, moved,
                        HeatTuning.TANK_LATENT_HEAT, HeatTuning.AMBIENT_TEMPERATURE);
                if (squeezed > 0) {
                    addPressure(HeatTuning.TANK_STEAM_PRESSURE_GAIN * squeezed);
                    if (isRemoved()) {
                        return;
                    }
                }
            }
        }

        if (!tank.hasLiquid()) {
            boilTicks = 0;
            boilDrainCooldown = 0;
        }

        if (++steamCooldown < HeatTuning.TANK_STEAM_INTERVAL) {
            return;
        }
        steamCooldown = 0;
        puffSteam(level);
    }

    public double drawHeatFrom(double sourceCapacity, double sourceKelvin) {
        ReinforcedTankBlockEntity vessel = vessel();
        ReinforcedFluidTank tank = vessel.vesselInventory();
        if (tank == null || sourceCapacity <= 0.0D) {
            return 0.0D;
        }

        double capacity = heatCapacity(tank);
        if (capacity <= 0.0D) {
            return 0.0D;
        }

        double available = sourceKelvin - Math.max(vessel.temperature, getBoilingPoint());
        if (available <= 0.0D) {
            return 0.0D;
        }

        double before = vessel.temperature;
        vessel.temperature = Math.min(HeatTuning.MAX_TEMPERATURE,
                before + sourceCapacity * available / capacity);
        vessel.touch();
        return vessel.temperature - before;
    }

    private void tickCondensation(ServerLevel level) {
        ReinforcedFluidTank tank = vesselInventory();
        double supercool = getBoilingPoint() - temperature;
        if (tank == null || !tank.hasSteam() || supercool <= 0.0D) {
            condenseRemainder = 0.0D;
            condenseOnsetTicks = 0;
            return;
        }

        if (condenseOnsetTicks++ < HeatTuning.TANK_CONDENSE_ONSET_TICKS) {
            return;
        }

        condenseRemainder += HeatTuning.TANK_CONDENSE_RATE_MBT_PER_TICK * condenseDrive(supercool);
        int whole = (int) condenseRemainder;
        if (whole <= 0) {
            return;
        }
        condenseRemainder -= whole;
        tank.condense(whole);
        beadCondensation(level, tank);

        if (!tank.hasSteam()) {
            condenseRemainder = 0.0D;
            condenseOnsetTicks = 0;
        }
    }

    private void ventIntoOpenEnds(ServerLevel level) {
        ReinforcedFluidTank tank = vesselInventory();
        if (tank == null || !tank.hasSteam()) {
            ventRemainder = 0.0D;
            return;
        }

        Mouth mouth = findVentMouth(level);
        double drive = mouth == null ? 0.0D : mouth.driveSpeed();
        if (drive < HeatTuning.PUMP_MINIMUM_SPEED) {
            ventRemainder = 0.0D;
            return;
        }

        ventRemainder += HeatTuning.TANK_VENT_RATE_MBT_PER_TICK * drive
                / HeatTuning.PUMP_REFERENCE_SPEED;
        int whole = (int) ventRemainder;
        if (whole <= 0) {
            return;
        }
        ventRemainder -= whole;
        if (tank.drainSteam(whole, FluidAction.EXECUTE).isEmpty()) {
            return;
        }

        if (getPressure() > HeatTuning.STEAM_JET_PRESSURE) {
            ventCooldown = 0;
            if (++jetCooldown < HeatTuning.STEAM_JET_INTERVAL) {
                return;
            }
            jetCooldown = 0;
            steamJet(level, mouth);
            return;
        }
        jetCooldown = 0;
        if (++ventCooldown < HeatTuning.TANK_VENT_PARTICLE_INTERVAL) {
            return;
        }
        ventCooldown = 0;
        puffRising(level, mouth.pos(), mouth.face(),
                Math.max(1, (int) Math.round(drive / HeatTuning.PUMP_REFERENCE_SPEED * 4.0D)));
    }

    private void steamJet(ServerLevel level, Mouth mouth) {
        BlockPos pos = mouth.pos();
        Direction face = mouth.face();
        double x = pos.getX() + 0.5D + face.getStepX() * 0.51D;
        double y = pos.getY() + 0.5D + face.getStepY() * 0.51D;
        double z = pos.getZ() + 0.5D + face.getStepZ() * 0.51D;
        double reach = Mth.clamp(1.5D + (getPressure() - HeatTuning.STEAM_JET_PRESSURE) / 400.0D,
                2.0D, 12.0D);
        double across = Mth.clamp((getPressure() - HeatTuning.STEAM_JET_PRESSURE)
                / (HeatTuning.TANK_MAX_PRESSURE - HeatTuning.STEAM_JET_PRESSURE), 0.0D, 1.0D);
        double size = HeatTuning.STEAM_JET_SIZE_MIN
                + (HeatTuning.STEAM_JET_SIZE_MAX - HeatTuning.STEAM_JET_SIZE_MIN) * Math.sqrt(across);
        level.sendParticles(new SteamJetOptions((float) reach, (float) size, face.get3DDataValue()),
                x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.playSound(null, x, y, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS,
                0.6F * (0.7F + 0.3F * (float) size), 1.45F + level.random.nextFloat() * 0.25F);
    }

    private record Mouth(BlockPos pos, Direction face, double driveSpeed) {
    }

    private Mouth findVentMouth(ServerLevel level) {
        int width = Math.max(1, getWidth());
        int height = Math.max(1, getHeight());
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    Mouth mouth = findVentMouthFrom(level, worldPosition.offset(x, y, z));
                    if (mouth != null) {
                        return mouth;
                    }
                }
            }
        }
        return null;
    }

    private Mouth findVentMouthFrom(ServerLevel level, BlockPos origin) {
        for (Direction direction : Direction.values()) {
            BlockPos block = origin.relative(direction);
            if (level.isLoaded(block) && carriesFluid(level, block)) {
                Mouth mouth = walkForward(level, block, direction);
                if (mouth != null) {
                    return mouth;
                }
            }
        }
        return null;
    }

    private Mouth walkForward(ServerLevel level, BlockPos start, Direction forward) {
        BlockPos current = start;
        double drive = 0.0D;
        for (int i = 0; i < HeatTuning.PIPE_SCAN_BUDGET; i++) {
            drive = Math.max(drive, outwardDrive(level, current, forward));
            BlockPos next = current.relative(forward);
            if (!level.isLoaded(next)) {
                return null;
            }
            if (carriesFluid(level, next)) {
                current = next;
                continue;
            }
            return FluidPropagator.isOpenEnd(level, current, forward)
                    ? new Mouth(current, forward, drive)
                    : null;
        }
        return null;
    }

    private static double outwardDrive(ServerLevel level, BlockPos pos, Direction forward) {
        BlockState state = level.getBlockState(pos);
        boolean driven = PumpBlock.isPump(state) || state.getBlock() instanceof net.multyfora.sta.pump.IndustrialPumpBlock;
        if (!driven || state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING) != forward) {
            return 0.0D;
        }
        if (!(level.getBlockEntity(pos) instanceof KineticBlockEntity kinetic)) {
            return 0.0D;
        }
        return Math.abs(kinetic.getSpeed());
    }

    private static boolean carriesFluid(ServerLevel level, BlockPos pos) {
        return FluidPropagator.getPipe(level, pos) != null;
    }

    private void puffRising(ServerLevel level, BlockPos pipe, Direction face, int count) {
        double x = pipe.getX() + 0.5D;
        double z = pipe.getZ() + 0.5D;
        double y = switch (face) {
            case UP -> pipe.getY() + 1.0D;
            case DOWN -> pipe.getY();
            default -> pipe.getY() + 0.5D;
        };
        for (int i = 0; i < count; i++) {
            double rise = ventPhase * 0.15D + i * 0.15D;
            level.sendParticles(StaParticles.STEAM.get(),
                    x + (level.random.nextDouble() - 0.5D) * 0.3D, y + rise,
                    z + (level.random.nextDouble() - 0.5D) * 0.3D, 1, 0.02D, 0.0D, 0.02D, 0.0D);
        }
        ventPhase = (ventPhase + 1) % HeatTuning.TANK_VENT_RISE;
    }

    private void beadCondensation(ServerLevel level, ReinforcedFluidTank tank) {
        if (++condenseParticleCooldown < HeatTuning.TANK_CONDENSE_PARTICLE_INTERVAL) {
            return;
        }
        condenseParticleCooldown = 0;

        int width = getWidth();
        int height = getHeight();
        double floor = worldPosition.getY() + (tank.hasLiquid()
                ? (double) tank.getFluidAmount() / tank.getCapacity() * height
                : 0.0D);
        double ceiling = worldPosition.getY() + height;
        if (ceiling - floor < 0.25D) {
            return;
        }

        Direction[] walls = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
        for (int i = 0; i < HeatTuning.TANK_CONDENSE_WALL_BEADS; i++) {
            Direction face = walls[level.random.nextInt(walls.length)];
            double along = level.random.nextDouble() * (width - 1.0D) * 0.7D + 0.15D;
            double x;
            double z;
            double nx;
            double nz;
            if (face.getAxis() == Direction.Axis.X) {
                x = worldPosition.getX() + (face.getStepX() > 0 ? width - 0.02D : 0.02D);
                z = worldPosition.getZ() + along;
                nx = -face.getStepX();
                nz = 0.0D;
            } else {
                x = worldPosition.getX() + along;
                z = worldPosition.getZ() + (face.getStepZ() > 0 ? width - 0.02D : 0.02D);
                nx = 0.0D;
                nz = -face.getStepZ();
            }
            double y = floor + level.random.nextDouble() * (ceiling - floor);
            spawnDroplet(level, new DropletParticleOptions(nx, 0.0D, nz), x, y, z);
        }

        for (int i = 0; i < HeatTuning.TANK_CONDENSE_FREE_BEADS; i++) {
            double x = worldPosition.getX() + level.random.nextDouble() * width;
            double z = worldPosition.getZ() + level.random.nextDouble() * width;
            double y = floor + level.random.nextDouble() * (ceiling - floor);
            spawnDroplet(level, new DropletParticleOptions(DropletParticleOptions.FREE), x, y, z);
        }
    }

    private static void spawnDroplet(ServerLevel level, DropletParticleOptions options, double x, double y,
            double z) {
        level.sendParticles(options, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
    }

    private static int boilChunk(double superheat) {
        double drive = 1.0D + superheat / HeatTuning.BOIL_SUPERHEAT_SCALE;
        return Math.max(1, (int) Math.round(HeatTuning.TANK_BOIL_RATE_MBT_PER_TICK * drive));
    }

    private static double condenseDrive(double supercool) {
        return 1.0D + supercool / HeatTuning.CONDENSE_SUPERCOOL_SCALE;
    }

    private void puffSteam(ServerLevel level) {
        puffSteam(level, 0.25D);
    }

    private void puffSteam(ServerLevel level, double riseSpeed) {
        int width = getWidth();
        double x = worldPosition.getX() + level.random.nextDouble() * width;
        double z = worldPosition.getZ() + level.random.nextDouble() * width;
        double y = worldPosition.getY() + getHeight();
        level.sendParticles(StaParticles.STEAM.get(), x, y, z, 1, 0.25D, riseSpeed, 0.25D, 0.02D);
    }

    private void syncIfTemperatureMoved() {
        double rounded = Math.round(temperature / HeatTuning.TANK_SYNC_EPSILON) * HeatTuning.TANK_SYNC_EPSILON;
        if (Math.abs(rounded - syncedTemperature) < 1.0E-9D) {
            return;
        }
        syncedTemperature = rounded;
        notifyUpdate();
    }

    public ReinforcedTankBlockEntity vessel() {
        FluidTankBlockEntity controller = getControllerBE();
        return controller instanceof ReinforcedTankBlockEntity tank ? tank : this;
    }

    public double getPressure() {
        return vessel().pressure;
    }

    public void setPressure(double pressure) {
        ReinforcedTankBlockEntity vessel = vessel();
        if (pressure > HeatTuning.TANK_MAX_PRESSURE) {
            vessel.pressure = HeatTuning.TANK_MAX_PRESSURE;
            vessel.burst();
            return;
        }
        vessel.pressure = Mth.clamp(pressure, HeatTuning.TANK_MIN_PRESSURE, HeatTuning.TANK_MAX_PRESSURE);
        vessel.touch();
    }

    public double addPressure(double delta) {
        ReinforcedTankBlockEntity vessel = vessel();
        double before = vessel.pressure;
        double next = before + delta;
        if (next > HeatTuning.TANK_MAX_PRESSURE) {
            vessel.pressure = HeatTuning.TANK_MAX_PRESSURE;
            vessel.burst();
            return 0.0D;
        }
        vessel.pressure = Mth.clamp(next, HeatTuning.TANK_MIN_PRESSURE, HeatTuning.TANK_MAX_PRESSURE);
        if (vessel.pressure == before) {
            return 0.0D;
        }
        vessel.touch();
        return vessel.pressure - before;
    }

    private void burst() {
        if (isRemoved() || !(getLevel() instanceof ServerLevel level)) {
            return;
        }

        int width = Math.max(1, getWidth());
        int height = Math.max(1, getHeight());
        List<BlockPos> doomed = new ArrayList<>(width * width * height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    doomed.add(worldPosition.offset(x, y, z));
                }
            }
        }

        double centreX = worldPosition.getX() + width / 2.0D;
        double centreY = worldPosition.getY() + height / 2.0D;
        double centreZ = worldPosition.getZ() + width / 2.0D;
        float radius = (float) Mth.clamp(
                HeatTuning.TANK_BURST_RADIUS_BASE + doomed.size() * HeatTuning.TANK_BURST_RADIUS_PER_BLOCK,
                HeatTuning.TANK_BURST_RADIUS_BASE, HeatTuning.TANK_BURST_RADIUS_MAX);
        double spreadX = width / 2.0D;
        double spreadY = height / 2.0D;
        double spreadZ = width / 2.0D;

        BlockPos[] seed = new BlockPos[1];
        forEachAssemblyNeighbour(level, (neighbour, towardsAssembly) -> {
            if (seed[0] == null && PipePressure.carriesFluid(level, neighbour)) {
                seed[0] = neighbour.immutable();
            }
        });
        if (seed[0] != null) {
            PipePressure.burst(level, seed[0], HeatTuning.PIPE_SCAN_BUDGET);
        }

        BurstGlowOptions glowOptions = new BurstGlowOptions(radius, height);
        level.explode(null, Explosion.getDefaultDamageSource(level, null), null,
                centreX, centreY, centreZ, radius, false, Level.ExplosionInteraction.NONE,
                glowOptions, glowOptions, SoundEvents.GENERIC_EXPLODE);
        level.sendParticles(new BurstParticleOptions(radius, width, height),
                centreX, worldPosition.getY() + 0.5D, centreZ, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.CLOUD, centreX, centreY, centreZ,
                HeatTuning.TANK_BURST_CLOUD_PARTICLES, spreadX, spreadY, spreadZ, 0.02D);
        level.sendParticles(StaParticles.STEAM.get(), centreX, centreY, centreZ,
                HeatTuning.TANK_BURST_STEAM_PARTICLES, spreadX, spreadY, spreadZ, 0.12D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, centreX, centreY, centreZ,
                HeatTuning.TANK_BURST_SMOKE_PARTICLES, spreadX, spreadY, spreadZ, 0.02D);
        level.playSound(null, centreX, centreY, centreZ, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS,
                2.0F, 0.6F);
        level.playSound(null, centreX, centreY, centreZ, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS,
                1.0F, 0.7F);

        for (BlockPos pos : doomed) {
            if (level.getBlockState(pos).getBlock() instanceof ReinforcedTankBlock) {
                level.destroyBlock(pos, false);
            }
        }
    }

    public double getTemperature() {
        return vessel().temperature;
    }

    public void setTemperature(double temperature) {
        ReinforcedTankBlockEntity vessel = vessel();
        vessel.temperature = Mth.clamp(temperature, 0.0D, HeatTuning.MAX_TEMPERATURE);
        vessel.touch();
    }

    public double getBoilingPoint() {
        return WaterPhysics.boilingPointKelvin(getPressure());
    }

    public FluidTank getVesselTank() {
        return vessel().getTankInventory();
    }

    public ReinforcedFluidTank vesselInventory() {
        FluidTankBlockEntity controller = getControllerBE();
        return controller instanceof ReinforcedTankBlockEntity tank ? tank.getReinforcedInventory() : null;
    }

    private ReinforcedFluidTank getReinforcedInventory() {
        return tankInventory instanceof ReinforcedFluidTank tank ? tank : null;
    }

    public FluidStack getSteam() {
        ReinforcedFluidTank tank = vesselInventory();
        return tank == null ? FluidStack.EMPTY : tank.getSteam();
    }

    public int getSteamAmount() {
        ReinforcedFluidTank tank = vesselInventory();
        return tank == null ? 0 : tank.getSteamAmount();
    }

    public boolean hasSteam() {
        return getSteamAmount() > 0;
    }

    public boolean isBoiling() {
        return !isEmpty() && getTemperature() > getBoilingPoint();
    }

    public boolean isCondensing() {
        return hasSteam() && getTemperature() < getBoilingPoint();
    }

    public boolean hasWindows() {
        return window;
    }

    @Override
    public int getMaxWidth() {
        return 5;
    }

    @Override
    public void setWindows(boolean window) {
        if (width <= 3) {
            super.setWindows(window);
            return;
        }
        this.window = window;
        int a = (width - 1) / 2;
        int b = width / 2;
        for (int yOffset = 0; yOffset < height; yOffset++) {
            for (int xOffset = 0; xOffset < width; xOffset++) {
                for (int zOffset = 0; zOffset < width; zOffset++) {
                    BlockPos pos = this.worldPosition.offset(xOffset, yOffset, zOffset);
                    BlockState blockState = level.getBlockState(pos);
                    if (!FluidTankBlock.isTank(blockState)) {
                        continue;
                    }
                    FluidTankBlock.Shape shape = FluidTankBlock.Shape.PLAIN;
                    if (window) {
                        boolean edgeX = xOffset == 0 || xOffset == width - 1;
                        boolean edgeZ = zOffset == 0 || zOffset == width - 1;
                        boolean faceCentre = ((xOffset == a || xOffset == b) && edgeZ)
                                || ((zOffset == a || zOffset == b) && edgeX);
                        if (faceCentre) {
                            shape = FluidTankBlock.Shape.WINDOW;
                        }
                    }
                    level.setBlock(pos, blockState.setValue(FluidTankBlock.SHAPE, shape),
                            Block.UPDATE_CLIENTS | Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE);
                    level.getChunkSource().getLightEngine().checkBlock(pos);
                }
            }
        }
    }

    public boolean isEmpty() {
        return getVesselTank().getFluidAmount() <= 0;
    }

    @Override
    public float getFillState() {
        ReinforcedFluidTank tank = getReinforcedInventory();
        if (tank == null || tank.getCapacity() <= 0) {
            return super.getFillState();
        }
        return (float) tank.getTotalAmount() / tank.getCapacity();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getLevel() instanceof ServerLevel level) || !isController()) {
            return;
        }

        if (--heatScanCooldown <= 0) {
            heatScanCooldown = HeatTuning.TANK_HEAT_SCAN_INTERVAL;
            scanHeaters();
        }

        updateTemperature();
        tickBoiling(level);
        if (isRemoved()) {
            return;
        }
        tickCondensation(level);
        ventIntoOpenEnds(level);
        burstWeakPipes(level);
        syncIfTemperatureMoved();
    }

    private void burstWeakPipes(ServerLevel level) {
        if (++pipeBurstCooldown < HeatTuning.PIPE_BURST_INTERVAL) {
            return;
        }
        pipeBurstCooldown = 0;
        if (vessel().pressure <= HeatTuning.PIPE_MAX_PRESSURE) {
            return;
        }
        BlockPos[] seed = new BlockPos[1];
        forEachAssemblyNeighbour(level, (neighbour, towardsAssembly) -> {
            if (seed[0] == null && PipePressure.carriesFluid(level, neighbour)) {
                seed[0] = neighbour.immutable();
            }
        });
        if (seed[0] != null) {
            PipePressure.burst(level, seed[0], HeatTuning.PIPE_SCAN_BUDGET);
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        double boilingPoint = getBoilingPoint();
        double contents = getTemperature();
        ChatFormatting state = isBoiling() ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY;
        tooltip.add(Component.translatable("goggles.sta.tank_pressure", number(getPressure())).withStyle(state));
        tooltip.add(Component.translatable("goggles.sta.tank_rating", number(HeatTuning.TANK_MAX_PRESSURE))
                .withStyle(getPressure() >= HeatTuning.TANK_MAX_PRESSURE * 0.9D
                        ? ChatFormatting.RED : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("goggles.sta.tank_temperature", number(contents),
                number(contents - WaterPhysics.ZERO_CELSIUS)).withStyle(state));
        tooltip.add(Component.translatable("goggles.sta.tank_boiling", number(boilingPoint),
                number(boilingPoint - WaterPhysics.ZERO_CELSIUS)).withStyle(state));
        tooltip.add(Component.translatable("goggles.sta.tank_steam", number(getSteamAmount()))
                .withStyle(state));
        return true;
    }

    @Override
    public void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(compound, registries, clientPacket);
        ReinforcedTankBlockEntity vessel = vessel();
        compound.putDouble(KEY_PRESSURE, vessel.pressure);
        compound.putDouble(KEY_TEMPERATURE, vessel.temperature);
        compound.putInt(KEY_HEATER, vessel.heaterStrength);
        if (isController()) {
            compound.putInt(KEY_BOIL_TICKS, boilTicks);
        }
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(compound, registries, clientPacket);
        pressure = compound.contains(KEY_PRESSURE, Tag.TAG_DOUBLE)
                ? Mth.clamp(compound.getDouble(KEY_PRESSURE), HeatTuning.TANK_MIN_PRESSURE,
                        HeatTuning.TANK_MAX_PRESSURE)
                : HeatTuning.AMBIENT_PRESSURE;
        temperature = compound.contains(KEY_TEMPERATURE, Tag.TAG_DOUBLE)
                ? Mth.clamp(compound.getDouble(KEY_TEMPERATURE), 0.0D, HeatTuning.MAX_TEMPERATURE)
                : HeatTuning.AMBIENT_TEMPERATURE;
        heaterStrength = compound.contains(KEY_HEATER, Tag.TAG_ANY_NUMERIC)
                ? compound.getInt(KEY_HEATER)
                : BoilerHeater.NO_HEAT;
        if (isController()) {
            boilTicks = compound.getInt(KEY_BOIL_TICKS);
        }
        ReinforcedFluidTank tank = getReinforcedInventory();
        knownTotal = tank == null ? 0 : tank.getTotalAmount();
        boilDrainCooldown = 0;
        condenseOnsetTicks = 0;
        condenseRemainder = 0.0D;
        pipeBurstCooldown = 0;
        ventPhase = 0;
        offeredFluid = null;
        heatScanCooldown = 0;
        steamCooldown = 0;
        ventCooldown = 0;
        jetCooldown = 0;
        ventRemainder = 0.0D;
        syncedTemperature = Double.NaN;
    }

    private void touch() {
        if (getLevel() == null || isRemoved()) {
            return;
        }
        setChanged();
        notifyUpdate();
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
