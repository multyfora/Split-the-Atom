package net.multyfora.sta.tank;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.annotation.Nullable;

import it.unimi.dsi.fastutil.HashCommon;

import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.fluid.SmartFluidTank;

import net.minecraft.world.phys.Vec3;
import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaAdvancements;
import net.multyfora.sta.StaGoggles;
import net.multyfora.sta.burns.SteamBurns;
import net.multyfora.sta.compat.sable.SableCompat;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.heat.SteamThrust;
import net.multyfora.sta.heat.SteamSink;
import net.multyfora.sta.pipe.SteamVents;
import net.multyfora.sta.heat.TankHeat;
import net.multyfora.sta.heat.WaterPhysics;
import net.multyfora.sta.fluid.StaFluids;
import net.multyfora.sta.particle.BurstGlowOptions;
import net.multyfora.sta.particle.BurstParticleOptions;
import net.multyfora.sta.particle.DropletParticleOptions;
import net.multyfora.sta.particle.StaParticles;
import net.multyfora.sta.particle.SteamJetOptions;
import net.multyfora.sta.pipe.PipePressure;
import net.multyfora.sta.reactor.HeatPipeNetwork;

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
public class ReinforcedTankBlockEntity extends FluidTankBlockEntity implements SteamSink, Measurable {

    private static final String KEY_PRESSURE = "Pressure";
    private static final String KEY_TEMPERATURE = "Temperature";
    private static final String KEY_HEATER = "Heater";
    private static final String KEY_HEATER_COLUMNS = "HeaterColumns";
    private static final String KEY_STEAM_GENERATOR = "SteamGenerator";
    private static final String KEY_BOIL_TICKS = "BoilTicks";
    private static final String KEY_PRIMARY_LOOP = "PrimaryLoop";
    private static final int LOOP_REPORT_TICKS = 3 * 20 + 20;
    private static final int FLUID_UPDATE_INTERVAL = 5;
    private static final int VENT_SEARCH_INTERVAL = 10;


    private double pressure = HeatTuning.AMBIENT_PRESSURE;
    private double temperature = HeatTuning.AMBIENT_TEMPERATURE;
    private int steamCooldown;
    private int condenseParticleCooldown;
    private int heatScanCooldown = HeatTuning.TANK_HEAT_SCAN_INTERVAL;
    private int heaterStrength = BoilerHeater.NO_HEAT;
    private int heaterColumns;
    private int boilTicks;
    private int boilDrainCooldown;
    private int exchangerFedTicks;
    private boolean steamGenerator;
    private HeatPipeNetwork.LoopStatus primaryLoop = HeatPipeNetwork.LoopStatus.NONE;
    private long primaryLoopAt;
    private double boilFraction;
    private int condenseOnsetTicks;
    private double condenseRemainder;
    private int ventCooldown;
    private boolean fluidUpdatePending;
    @Nullable
    private List<SteamVents.Mouth> ventMouths;
    private int fluidUpdateCooldown;
    private double ventRemainder;
    private int jetCooldown;
    private int precursorCooldown;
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
        ReinforcedFluidTank tank = new ReinforcedFluidTank(getCapacityMultiplier(), this::onContentsChanged);
        tank.setSteamDrainListener(this::onSteamDrained);
        tank.setSteamFillListener(this::onSteamAdded);
        tank.setSteamSqueezeListener(this::onSteamSqueezed);
        return tank;
    }

    private void onSteamDrained(int amount) {
        relieveSteamPressure(amount, HeatTuning.TANK_MIN_PRESSURE);
    }

    private void onSteamAdded(int amount) {
        if (amount <= 0 || !hasLevel() || !isController()) {
            return;
        }
        addPressure(amount * HeatTuning.TANK_STEAM_FILL_PRESSURE_GAIN);
    }

    private void onSteamSqueezed(int amount) {
        if (amount <= 0 || !hasLevel() || !isController()) {
            return;
        }
        addPressure(amount * HeatTuning.TANK_STEAM_PRESSURE_GAIN);
    }

    private void relieveSteamPressure(int amount, double floor) {
        if (amount <= 0 || !hasLevel() || !isController()) {
            return;
        }
        ReinforcedFluidTank tank = getReinforcedInventory();
        if (tank == null) {
            return;
        }
        int after = tank.getSteamAmount();
        int before = after + amount;
        if (before <= 0 || pressure <= floor) {
            return;
        }
        double next = pressure * (after / (double) before);
        pressure = Mth.clamp(next, floor, HeatTuning.TANK_MAX_PRESSURE);
        touch();
    }

    private void onContentsChanged(FluidStack newFluidStack) {
        if (level instanceof ServerLevel server) {
            fluidUpdatePending = true;
            server.blockEntityChanged(worldPosition);
            settleContents(getReinforcedInventory());
        } else {
            onFluidStackChanged(newFluidStack);
        }
    }

    private void flushContentsChange() {
        if (fluidUpdateCooldown > 0) {
            fluidUpdateCooldown--;
        }
        if (fluidUpdatePending && fluidUpdateCooldown <= 0) {
            fluidUpdatePending = false;
            fluidUpdateCooldown = FLUID_UPDATE_INTERVAL;
            super.onFluidStackChanged(tankInventory.getFluid());
        }
    }

    @Override
    protected void onFluidStackChanged(FluidStack newFluidStack) {
        super.onFluidStackChanged(newFluidStack);
        settleContents(getReinforcedInventory());
    }

    private void settleContents(@Nullable ReinforcedFluidTank tank) {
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
        int columns = 0;
        int width = getWidth();
        BlockPos under = worldPosition.below();
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < width; z++) {
                BlockPos pos = under.offset(x, 0, z);
                int heat = Math.round(BoilerHeater.findHeat(getLevel(), pos, getLevel().getBlockState(pos)));
                if (heat > BoilerHeater.NO_HEAT) {
                    columns++;
                }
                best = Math.max(best, heat);
            }
        }
        ReinforcedTankBlockEntity vessel = vessel();
        boolean tubed = getLevel() instanceof ServerLevel server ? hasHeatPipe(server) : vessel.steamGenerator;
        if (best != vessel.heaterStrength || columns != vessel.heaterColumns || tubed != vessel.steamGenerator) {
            vessel.heaterStrength = best;
            vessel.heaterColumns = columns;
            vessel.steamGenerator = tubed;
            vessel.touch();
        }
    }

    private boolean hasHeatPipe(ServerLevel level) {
        boolean[] found = { false };
        forEachAssemblyNeighbour(level, (neighbour, towardsAssembly) -> {
            if (!found[0] && HeatPipeNetwork.isHeatPipe(level, neighbour)) {
                found[0] = true;
            }
        });
        return found[0];
    }

    public boolean isSteamGenerator() {
        return vessel().steamGenerator;
    }

    public void notePrimaryLoop(HeatPipeNetwork.LoopStatus status, long now) {
        ReinforcedTankBlockEntity vessel = vessel();
        vessel.primaryLoopAt = now;
        if (vessel.primaryLoop != status) {
            vessel.primaryLoop = status;
            vessel.touch();
        }
    }

    public HeatPipeNetwork.LoopStatus getPrimaryLoop() {
        return vessel().primaryLoop;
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

    public static double boilWeightFor(int strength) {
        if (strength >= 2) {
            return HeatTuning.TANK_BOIL_WEIGHT_SUPERHEATED;
        }
        return strength == 1 ? HeatTuning.TANK_BOIL_WEIGHT_HEATED : 1.0D;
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
        if (tank == null || !tank.hasLiquid() || !tank.getFluid().getFluid().isSame(Fluids.WATER)
                || superheat <= 0.0D) {
            boilTicks = 0;
            boilDrainCooldown = 0;
            return;
        }

        boilTicks++;

        if (boilTicks <= HeatTuning.TANK_BOIL_ONSET_TICKS && exchangerFedTicks <= 0) {
            return;
        }

        if (++boilDrainCooldown >= HeatTuning.TANK_BOIL_DRAIN_INTERVAL) {
            boilDrainCooldown = 0;
            double capacity = heatCapacity(tank);
            int moved;
            int squeezed;
            if (exchangerFedTicks > 0) {
                double boilingPoint = getBoilingPoint();
                double paidFor = flashAmount(tank, capacity,
                        Math.max(0.0D, temperature - boilingPoint) * capacity / HeatTuning.TANK_LATENT_HEAT);
                boilFraction += paidFor;
                int budget = (int) boilFraction;
                int expanded = tank.vaporiseExpanding(budget, HeatTuning.TANK_STEAM_EXPANSION);
                squeezed = expanded < budget ? tank.vaporise(budget - expanded) : 0;
                moved = expanded + squeezed;
                boilFraction -= moved;
                if (moved < budget) {
                    paidFor = Math.max(0.0D, paidFor - (budget - moved));
                    boilFraction = 0.0D;
                }
                temperature = Math.max(boilingPoint,
                        temperature - paidFor * HeatTuning.TANK_LATENT_HEAT / capacity);
            } else {
                int columns = Math.max(1, vessel().heaterColumns);
                int chunk = (int) Math.round(boilChunk(superheat) * columns * boilWeightFor(vessel().heaterStrength));
                int budget = Math.min(chunk,
                        TankHeat.affordableVaporisation(temperature, capacity,
                                HeatTuning.TANK_LATENT_HEAT, HeatTuning.AMBIENT_TEMPERATURE));
                int expanded = tank.vaporiseExpanding(budget, HeatTuning.TANK_STEAM_EXPANSION);
                squeezed = expanded < budget ? tank.vaporise(budget - expanded) : 0;
                moved = expanded + squeezed;
                if (moved > 0) {
                    temperature = TankHeat.spendLatent(temperature, capacity, moved,
                            HeatTuning.TANK_LATENT_HEAT, HeatTuning.AMBIENT_TEMPERATURE);
                }
            }
            if (squeezed > 0) {
                addPressure(HeatTuning.TANK_STEAM_PRESSURE_GAIN * squeezed);
                if (isRemoved()) {
                    return;
                }
            }
        }

        if (!tank.hasLiquid()) {
            boilTicks = 0;
            boilDrainCooldown = 0;
            boilFraction = 0.0D;
        }

        if (++steamCooldown < HeatTuning.TANK_STEAM_INTERVAL) {
            return;
        }
        steamCooldown = 0;
        puffSteam(level);
    }

    private double flashAmount(ReinforcedFluidTank tank, double capacity, double affordable) {
        double headspace = tank.getSpace() / (double) (HeatTuning.TANK_STEAM_EXPANSION - 1);
        double low = 0.0D;
        double high = affordable;
        for (int i = 0; i < 24; i++) {
            double mid = (low + high) * 0.5D;
            double kelvin = temperature - mid * HeatTuning.TANK_LATENT_HEAT / capacity;
            double pressure = getPressure()
                    + Math.max(0.0D, mid - headspace) * HeatTuning.TANK_STEAM_PRESSURE_GAIN;
            if (WaterPhysics.saturationPressureKPa(kelvin) > pressure) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return low;
    }

    public double exchangeHeatFrom(double conductance, double sourceKelvin) {
        vessel().exchangerFedTicks = HeatTuning.PIPE_EXCHANGE_INTERVAL * 2;
        return drawHeatFrom(conductance, sourceKelvin);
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

        double available = sourceKelvin - vessel.temperature;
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

        condenseRemainder += condenseRate(supercool);
        int whole = (int) condenseRemainder;
        if (whole <= 0) {
            return;
        }
        condenseRemainder -= whole;
        int moved = tank.condense(whole);
        relieveSteamPressure(moved, condenserFloor());
        beadCondensation(level, tank);

        if (!tank.hasSteam()) {
            condenseRemainder = 0.0D;
            condenseOnsetTicks = 0;
        }
    }

    public double getHeatCapacity() {
        ReinforcedFluidTank tank = vessel().vesselInventory();
        return tank == null ? 0.0D : heatCapacity(tank);
    }

    public double condenseRate(double supercool) {
        double boosted = HeatTuning.TANK_CONDENSE_RATE_MBT_PER_TICK * condenseDrive(supercool);
        return Math.min(boosted, HeatTuning.TANK_CONDENSE_MAX_RATE_MBT_PER_TICK);
    }

    public double condenserFloor() {
        double saturation = WaterPhysics.saturationPressureKPa(vessel().temperature);
        return Math.max(HeatTuning.TANK_CONDENSER_VACUUM_PRESSURE, saturation);
    }

    public int getHeaterColumns() {
        return vessel().heaterColumns;
    }

    private void ventIntoOpenEnds(ServerLevel level) {
        ReinforcedFluidTank tank = vesselInventory();
        if (tank == null || !tank.hasSteam()) {
            ventRemainder = 0.0D;
            return;
        }

        List<SteamVents.Mouth> mouths = ventMouths(level, tank);
        if (mouths.isEmpty()) {
            ventRemainder = 0.0D;
            return;
        }

        double pressure = getPressure();
        double rate = 0.0D;
        for (SteamVents.Mouth mouth : mouths) {
            rate += SteamVents.flow(mouth, pressure);
        }
        ventRemainder += rate;
        int whole = (int) ventRemainder;
        if (whole <= 0) {
            return;
        }
        ventRemainder -= whole;
        if (tank.drainSteam(whole, FluidAction.EXECUTE).isEmpty()) {
            return;
        }

        if (pressure > HeatTuning.STEAM_JET_PRESSURE) {
            ventCooldown = 0;
            if (++jetCooldown < HeatTuning.STEAM_JET_INTERVAL) {
                return;
            }
            jetCooldown = 0;
            for (SteamVents.Mouth mouth : mouths) {
                SteamVents.jet(level, mouth, pressure, getTemperature());
            }
            return;
        }
        jetCooldown = 0;
        if (++ventCooldown < HeatTuning.TANK_VENT_PARTICLE_INTERVAL) {
            return;
        }
        ventCooldown = 0;
        for (SteamVents.Mouth mouth : mouths) {
            puffRising(level, mouth.pos(), mouth.face(), Math.max(1, (int) Math.round(SteamVents.flow(mouth, pressure)
                    / HeatTuning.TANK_VENT_RATE_MBT_PER_TICK * 4.0D)));
        }
    }

    public static double plumeReach(double pressure) {
        return SteamVents.plumeReach(pressure);
    }

    private List<SteamVents.Mouth> ventMouths(ServerLevel level, ReinforcedFluidTank tank) {
        long now = level.getGameTime();
        if (ventMouths == null || Math.floorMod(now + HashCommon.mix(worldPosition.asLong()), VENT_SEARCH_INTERVAL) == 0) {
            ventMouths = findVentMouths(level, tank);
        }
        return ventMouths;
    }

    private List<SteamVents.Mouth> findVentMouths(ServerLevel level, ReinforcedFluidTank tank) {
        List<SteamVents.Mouth> mouths = new ArrayList<>();
        int width = Math.max(1, getWidth());
        int height = Math.max(1, getHeight());
        double liquid = tank.getCapacity() <= 0 ? 0.0D : (double) tank.getFluidAmount() / tank.getCapacity() * height;
        for (int y = 0; y < height; y++) {
            boolean steamSpace = y + 0.5D >= liquid;
            for (int x = 0; x < width; x++) {
                for (int z = 0; z < width; z++) {
                    BlockPos origin = worldPosition.offset(x, y, z);
                    for (Direction direction : Direction.values()) {
                        BlockPos block = origin.relative(direction);
                        if (level.isLoaded(block) && SteamVents.carriesFluid(level, block)) {
                            SteamVents.walk(level, block, direction,
                                    steamSpace && (direction != Direction.DOWN || y + 0.5D >= liquid), mouths);
                        }
                    }
                }
            }
        }
        return mouths;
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
        SteamBurns.puff(level, x, y, z);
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
        double onset = Mth.clamp(supercool / HeatTuning.TANK_CONDENSE_MIN_SUPERCOOL, 0.0D, 1.0D);
        return onset * (1.0D + supercool / HeatTuning.CONDENSE_SUPERCOOL_SCALE);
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

    private ReinforcedTankBlockEntity loadedVessel() {
        BlockPos controllerPos = getController();
        if (level == null || isController() || controllerPos == null || !level.isLoaded(controllerPos)) {
            return this;
        }
        return vessel();
    }

    @Override
    public double getPressure() {
        return vessel().pressure;
    }

    @Override
    public int receiveSteam(int amount) {
        ReinforcedFluidTank contents = vesselInventory();
        return contents == null || amount <= 0 ? 0
                : contents.fill(new FluidStack(StaFluids.STEAM.get(), amount), FluidAction.EXECUTE);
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
        StaAdvancements.awardNear(level, new Vec3(centreX, centreY, centreZ), 24.0D, StaAdvancements.TANK_BURST);
        float radius = (float) Mth.clamp(
                HeatTuning.TANK_BURST_RADIUS_BASE + doomed.size() * HeatTuning.TANK_BURST_RADIUS_PER_BLOCK,
                HeatTuning.TANK_BURST_RADIUS_BASE, HeatTuning.TANK_BURST_RADIUS_MAX);
        double spreadX = width / 2.0D;
        double spreadY = height / 2.0D;
        double spreadZ = width / 2.0D;

        forEachAssemblyNeighbour(level, (neighbour, towardsAssembly) -> {
            if (PipePressure.carriesFluid(level, neighbour)
                    && PipePressure.joins(level, neighbour, towardsAssembly)) {
                PipePressure.burst(level, neighbour.immutable(), HeatTuning.PIPE_SCAN_BUDGET);
            }
        });

        ReinforcedFluidTank inv = vesselInventory();
        float steamRatio = 0.75F;
        float liquidRatio = 0.25F;
        if (inv != null && inv.getCapacity() > 0) {
            steamRatio = Mth.clamp((float) inv.getSteamAmount() / (float) inv.getCapacity(), 0.15F, 1.0F);
            liquidRatio = Mth.clamp((float) inv.getFluidAmount() / (float) inv.getCapacity(), 0.0F, 1.0F);
        }
        float tempK = (float) getTemperature();

        BurstGlowOptions glowOptions = new BurstGlowOptions(radius, height, width, tempK, steamRatio);
        level.explode(null, Explosion.getDefaultDamageSource(level, null), null,
                centreX, centreY, centreZ, radius, false, Level.ExplosionInteraction.NONE,
                glowOptions, glowOptions, SoundEvents.GENERIC_EXPLODE);
        Vec3 base = SableCompat.toWorld(level, new Vec3(centreX, worldPosition.getY() + 0.5D, centreZ));
        level.sendParticles(new BurstParticleOptions(radius, width, height, tempK, steamRatio, liquidRatio),
                base.x, base.y, base.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        SteamBurns.cloud(level, new Vec3(centreX, centreY, centreZ), radius + Math.max(width, height) / 2.0D);
        level.sendParticles(ParticleTypes.CLOUD, centreX, centreY, centreZ,
                HeatTuning.TANK_BURST_CLOUD_PARTICLES, spreadX, spreadY, spreadZ, 0.02D);
        level.sendParticles(StaParticles.STEAM.get(), centreX, centreY, centreZ,
                HeatTuning.TANK_BURST_STEAM_PARTICLES, spreadX, spreadY, spreadZ, 0.12D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, centreX, centreY, centreZ,
                HeatTuning.TANK_BURST_SMOKE_PARTICLES, spreadX, spreadY, spreadZ, 0.02D);
        level.playSound(null, centreX, centreY, centreZ, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS,
                2.4F, 0.55F);
        level.playSound(null, centreX, centreY, centreZ, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS,
                1.4F, 0.65F);
        level.playSound(null, centreX, centreY, centreZ, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS,
                2.2F, 0.52F);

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

    public static int windowStart(int width) {
        return width >= 4 ? 1 : (width - 1) / 2;
    }

    @Override
    public void setWindows(boolean window) {
        if (width <= 3) {
            super.setWindows(window);
            clearPanes();
            return;
        }
        this.window = window;
        int start = windowStart(width);
        int end = width - 1 - start;
        for (int yOffset = 0; yOffset < height; yOffset++) {
            for (int xOffset = 0; xOffset < width; xOffset++) {
                for (int zOffset = 0; zOffset < width; zOffset++) {
                    BlockPos pos = this.worldPosition.offset(xOffset, yOffset, zOffset);
                    BlockState blockState = level.getBlockState(pos);
                    if (!FluidTankBlock.isTank(blockState)) {
                        continue;
                    }
                    FluidTankBlock.Shape shape = FluidTankBlock.Shape.PLAIN;
                    TankWindowPane pane = TankWindowPane.NONE;
                    if (window) {
                        boolean edgeX = xOffset == 0 || xOffset == width - 1;
                        boolean edgeZ = zOffset == 0 || zOffset == width - 1;
                        if (edgeZ && xOffset >= start && xOffset <= end) {
                            shape = FluidTankBlock.Shape.WINDOW;
                            pane = TankWindowPane.of(xOffset, start, end);
                        } else if (edgeX && zOffset >= start && zOffset <= end) {
                            shape = FluidTankBlock.Shape.WINDOW;
                            pane = TankWindowPane.of(zOffset, start, end);
                        }
                    }
                    blockState = blockState.setValue(FluidTankBlock.SHAPE, shape);
                    if (blockState.hasProperty(ReinforcedTankBlock.PANE)) {
                        blockState = blockState.setValue(ReinforcedTankBlock.PANE, pane);
                    }
                    level.setBlock(pos, blockState, Block.UPDATE_CLIENTS | Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE);
                    level.getChunkSource().getLightEngine().checkBlock(pos);
                }
            }
        }
    }

    @Override
    public void removeController(boolean keepFluids) {
        super.removeController(keepFluids);
        if (!level.isClientSide) {
            setPane(worldPosition, TankWindowPane.NONE);
        }
    }

    private void clearPanes() {
        for (int yOffset = 0; yOffset < height; yOffset++) {
            for (int xOffset = 0; xOffset < width; xOffset++) {
                for (int zOffset = 0; zOffset < width; zOffset++) {
                    setPane(worldPosition.offset(xOffset, yOffset, zOffset), TankWindowPane.NONE);
                }
            }
        }
    }

    private void setPane(BlockPos pos, TankWindowPane pane) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(ReinforcedTankBlock.PANE) && state.getValue(ReinforcedTankBlock.PANE) != pane) {
            level.setBlock(pos, state.setValue(ReinforcedTankBlock.PANE, pane),
                    Block.UPDATE_CLIENTS | Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE);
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
        if (!(getLevel() instanceof ServerLevel level)) {
            return;
        }
        flushContentsChange();
        if (!isController()) {
            return;
        }

        if (--heatScanCooldown <= 0) {
            heatScanCooldown = HeatTuning.TANK_HEAT_SCAN_INTERVAL;
            scanHeaters();
        }
        if (primaryLoop != HeatPipeNetwork.LoopStatus.NONE && level.getGameTime() - primaryLoopAt > LOOP_REPORT_TICKS) {
            primaryLoop = HeatPipeNetwork.LoopStatus.NONE;
            touch();
        }
        updateTemperature();
        if (exchangerFedTicks > 0) {
            exchangerFedTicks--;
        }
        tickBoiling(level);
        if (isRemoved()) {
            return;
        }
        tickCondensation(level);
        ventIntoOpenEnds(level);
        tickPrecursorLeaks(level);
        burstWeakPipes(level);
        syncIfTemperatureMoved();
    }

    private void tickPrecursorLeaks(ServerLevel level) {
        double dangerThreshold = HeatTuning.TANK_MAX_PRESSURE * 0.9D;
        double currentPressure = getPressure();
        if (currentPressure < dangerThreshold) {
            precursorCooldown = 0;
            return;
        }
        if (++precursorCooldown < HeatTuning.STEAM_JET_INTERVAL) {
            return;
        }
        precursorCooldown = 0;
        double strain = Mth.clamp((currentPressure - dangerThreshold)
                / (HeatTuning.TANK_MAX_PRESSURE - dangerThreshold), 0.0D, 1.0D);
        int width = Math.max(1, getWidth());
        int height = Math.max(1, getHeight());
        long vesselSeed = worldPosition.asLong();
        int seamCount = strain > 0.55D ? 2 : 1;
        Direction[] horiz = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (int s = 0; s < seamCount; s++) {
            int hash = (int) (vesselSeed ^ (s * 0x9E3779B9L));
            Direction face = horiz[Math.floorMod(hash, horiz.length)];
            double seamY = worldPosition.getY() + Math.min(height - 0.15D,
                    Math.max(0.25D, Math.floorMod(hash >> 3, Math.max(1, height)) + 0.02D));
            double along = (Math.floorMod(hash >> 7, 100) / 100.0D) * (width - 0.3D) + 0.15D;
            double lx;
            double lz;
            if (face.getAxis() == Direction.Axis.X) {
                lx = worldPosition.getX() + (face.getStepX() > 0 ? width + 0.02D : -0.02D);
                lz = worldPosition.getZ() + along;
            } else {
                lx = worldPosition.getX() + along;
                lz = worldPosition.getZ() + (face.getStepZ() > 0 ? width + 0.02D : -0.02D);
            }
            float leakReach = (float) (0.75D + 1.35D * strain);
            float leakSize = (float) (0.24D + 0.28D * strain);
            level.sendParticles(new SteamJetOptions(
                            leakReach,
                            leakSize,
                            face.get3DDataValue(),
                            (float) currentPressure,
                            (float) getTemperature(),
                            -1.0F),
                    lx, seamY, lz, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            SteamBurns.jet(level, lx, seamY, lz, face, leakReach, leakSize, strain * 0.5D);
            SteamThrust.jet(level, lx, seamY, lz, face, currentPressure, HeatTuning.STEAM_SEAM_AREA * strain);
            if (s == 0 && level.random.nextFloat() < 0.45F + 0.45F * (float) strain) {
                level.playSound(null, lx, seamY, lz, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS,
                        0.18F + 0.25F * (float) strain, 1.75F + level.random.nextFloat() * 0.25F);
            }
        }
    }

    private void burstWeakPipes(ServerLevel level) {
        if (++pipeBurstCooldown < HeatTuning.PIPE_BURST_INTERVAL) {
            return;
        }
        pipeBurstCooldown = 0;
        if (vessel().pressure <= HeatTuning.PIPE_MAX_PRESSURE) {
            return;
        }
        forEachAssemblyNeighbour(level, (neighbour, towardsAssembly) -> {
            if (PipePressure.carriesFluid(level, neighbour)
                    && PipePressure.joins(level, neighbour, towardsAssembly)) {
                PipePressure.burst(level, neighbour.immutable(), HeatTuning.PIPE_SCAN_BUDGET);
            }
        });
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        double pressure = getPressure();
        double temperature = getTemperature();
        double boilingPoint = getBoilingPoint();

        StaGoggles.header(tooltip, "vessel");
        StaGoggles.stat(tooltip, "pressure", StaGoggles.pressureColor(pressure, HeatTuning.TANK_MAX_PRESSURE),
                "pressure_of", StaGoggles.whole(pressure), StaGoggles.whole(HeatTuning.TANK_MAX_PRESSURE));
        StaGoggles.stat(tooltip, "temperature", ChatFormatting.AQUA, "temperature_boils_at",
                StaGoggles.celsius(temperature), StaGoggles.celsius(boilingPoint));
        if (isSteamGenerator()) {
            HeatPipeNetwork.LoopStatus loop = getPrimaryLoop();
            ChatFormatting color = switch (loop) {
                case FLOWING -> ChatFormatting.GOLD;
                case FILLING -> ChatFormatting.YELLOW;
                default -> ChatFormatting.RED;
            };
            StaGoggles.note(tooltip, color, "steam_generator_" + loop.name().toLowerCase(java.util.Locale.ROOT));
        }
        if (isBoiling()) {
            StaGoggles.note(tooltip, ChatFormatting.GOLD, "boiling");
        } else if (isCondensing()) {
            StaGoggles.note(tooltip, ChatFormatting.AQUA, "condensing",
                    StaGoggles.number(condenseRate(boilingPoint - temperature)));
        }
        return true;
    }

    @Override
    public void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(compound, registries, clientPacket);
        ReinforcedTankBlockEntity vessel = loadedVessel();
        compound.putDouble(KEY_PRESSURE, vessel.pressure);
        compound.putDouble(KEY_TEMPERATURE, vessel.temperature);
        compound.putInt(KEY_HEATER, vessel.heaterStrength);
        compound.putInt(KEY_HEATER_COLUMNS, vessel.heaterColumns);
        compound.putBoolean(KEY_STEAM_GENERATOR, vessel.steamGenerator);
        compound.putInt(KEY_PRIMARY_LOOP, vessel.primaryLoop.ordinal());
        if (isController()) {
            compound.putInt(KEY_BOIL_TICKS, boilTicks);
        }
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(compound, registries, clientPacket);
        if (lastKnownPos != null && !lastKnownPos.equals(worldPosition) && Level.isInSpawnableBounds(lastKnownPos)) {
            if (controller != null) {
                controller = controller.offset(worldPosition.subtract(lastKnownPos));
            }
            lastKnownPos = worldPosition;
        }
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
        heaterColumns = compound.contains(KEY_HEATER_COLUMNS, Tag.TAG_INT)
                ? Math.max(0, compound.getInt(KEY_HEATER_COLUMNS))
                : 0;
        steamGenerator = compound.getBoolean(KEY_STEAM_GENERATOR);
        primaryLoop = HeatPipeNetwork.LoopStatus.byOrdinal(compound.getInt(KEY_PRIMARY_LOOP));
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
}
