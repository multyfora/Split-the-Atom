package net.multyfora.sta.vat;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.fluid.SmartFluidTank;

import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaAdvancements;
import net.multyfora.sta.StaGoggles;
import net.multyfora.sta.StaNbt;
import net.multyfora.sta.burns.SteamBurns;
import net.multyfora.sta.cherenkov.CherenkovClient;
import net.multyfora.sta.fuel.FuelRodBlockEntity;
import net.multyfora.sta.fuel.RodThermal;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.heat.SteamThrust;
import net.multyfora.sta.heat.TankHeat;
import net.multyfora.sta.heat.WaterPhysics;
import net.multyfora.sta.particle.ReactorSmokeOptions;
import net.multyfora.sta.particle.StaParticles;
import net.multyfora.sta.particle.SteamJetOptions;
import net.multyfora.sta.radiation.Irradiation;
import net.multyfora.sta.reactor.ControlRodBlock;
import net.multyfora.sta.reactor.HeatPipeNetwork;
import net.multyfora.sta.reactor.HydrogenClouds;
import net.multyfora.sta.reactor.LidLaunch;
import net.multyfora.sta.reactor.MeltdownTuning;
import net.multyfora.sta.reactor.MeltdownVisuals;
import net.multyfora.sta.reactor.ReactorAccidents;
import net.multyfora.sta.reactor.ReactorCore;
import net.multyfora.sta.reactor.ReactorKinetics;
import net.multyfora.sta.reactor.ReactorTuning;
import net.multyfora.sta.reactor.corium.CoriumBlock;
import net.multyfora.sta.reactor.corium.CoriumBlockEntity;
import net.multyfora.sta.tank.ReinforcedTankBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

public class SteelVatBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, Measurable {

    private static final double WITNESS_RADIUS = 48.0D;
    private static final String KEY_CONTROLLER = "Controller";
    private static final String KEY_RADIUS = "Radius";
    private static final String KEY_BEVEL = "Bevel";
    private static final String KEY_HEIGHT = "Height";
    private static final String KEY_TANK = "Tank";
    private static final String KEY_TEMPERATURE = "Temperature";
    private static final String KEY_IGNITED = "Ignited";
    private static final String KEY_PRESSURE = "Pressure";
    public static final String KEY_LOOSE_LID = "LooseLid";
    private static final String KEY_CLOSED = "Closed";
    private static final String KEY_LOOP_WATER = "LoopWater";
    private static final String KEY_LOOP_VOLUME = "LoopVolume";
    private static final String KEY_LOOP_FLOWING = "LoopFlowing";
    private static final String KEY_LOOP_FLOW = "LoopFlow";
    private static final String KEY_COLD_LEG = "ColdLeg";
    private static final String KEY_NOZZLES = "Nozzles";
    private static final String KEY_GLOW_MODE = "GlowMode";
    private static final String KEY_GLOW = "Glow";
    private static final String KEY_KINETICS = "Kinetics";
    private static final String KEY_HYDROGEN = "Hydrogen";
    private static final String KEY_RETAINED = "Retained";
    private static final String KEY_PENDING = "PendingRelease";
    private static final String KEY_BREACHED = "BreachedRods";
    private static final String KEY_MELTED = "MeltedRods";
    private static final String KEY_EMERGENCY = "Emergency";
    private static final String KEY_RELIEVING = "Relieving";
    private static final String KEY_FISSION = "FissionRatio";
    private static final String KEY_DECAY = "DecayRatio";
    private static final String KEY_REACTIVITY = "Reactivity";
    private static final String KEY_PERIOD = "Period";
    private static final String KEY_RUNAWAY = "Runaway";
    private static final String KEY_PEAK_FUEL = "PeakFuel";
    private static final String KEY_PEAK_CLAD = "PeakClad";
    private static final String KEY_HEAT = "CoreHeat";
    private static final String KEY_RODS = "Rods";
    private static final int[][] NEIGHBOURS = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 1, 1 }, { 1, -1 },
            { -1, 1 }, { -1, -1 } };
    private static final double CRITICAL_KELVIN = 647.1D;
    private static final double CRITICAL_KPA = 22064.0D;
    private static final double STUCK_OPEN_CHANCE = 0.05D;
    private static final double STUCK_RESEAT_KPA = 500.0D;
    private static final String KEY_STUCK = "ReliefStuck";
    private static final String KEY_RETAINED_LONG = "RetainedLong";
    private static final String KEY_PENDING_LONG = "PendingLong";
    private static final String KEY_RELIEF_FAULT = "ReliefFault";
    private static final String KEY_BREAK_FLOW = "BreakFlow";
    private static final String KEY_UNCOVERED = "UncoveredRods";
    private static final double STUCK_VENT_KPA = 150.0D;
    private static final double DECOMPRESS_KPA = 20.0D;
    private static final long LID_LIFT_WINDOW = 40L;
    private static final double UNCOVERED_SHARE = 0.5D;
    private static final double LARGE_BREAK_FLOW = 100.0D;

    public enum GlowMode {
        AUTO, ON, OFF
    }

    public enum ReliefFault {
        NONE, STUCK_OPEN, FAILED_SHUT
    }

    private final SmartFluidTank tank;
    private final IFluidHandler inputPort;
    private final IFluidHandler outputPort;
    private BlockPos controller;
    private final VatNozzles nozzles = new VatNozzles();
    private int radius;
    private int bevel;
    private int height;
    private boolean closed;

    private double temperature = HeatTuning.AMBIENT_TEMPERATURE;
    private double syncedTemperature = HeatTuning.AMBIENT_TEMPERATURE;
    private double pressure = HeatTuning.AMBIENT_PRESSURE;
    private double syncedPressure = HeatTuning.AMBIENT_PRESSURE;
    private long chargedAt = Long.MIN_VALUE;
    private List<HeatPipeNetwork.Loop> steamGenerators = List.of();
    private int loopWater;
    private int loopVolume;
    private int loopFlowing;
    private double loopFlow;
    private double coldLegKelvin = HeatTuning.AMBIENT_TEMPERATURE;
    private int knownAmount;
    private ReactorCore.Snapshot core = ReactorCore.Snapshot.IDLE;
    private ReactorCore.Snapshot glow = ReactorCore.Snapshot.IDLE;
    private GlowMode glowMode = GlowMode.AUTO;
    private long ignitedAt = Long.MIN_VALUE;
    private int scanCooldown;
    private int boilCooldown;
    private final ReactorKinetics kinetics = new ReactorKinetics();
    private ReactorCore.Survey survey = ReactorCore.Survey.EMPTY;
    private double hydrogen;
    private double retainedShort;
    private double retainedLong;
    private double pendingShort;
    private double pendingLong;
    private int breachedRods;
    private int meltedRods;
    private boolean emergency;
    private boolean relieving;
    private boolean stuckOpen;
    private boolean promptLatch;
    private double boilingPower;
    private double coreHeat;
    private double fissionRatio;
    private double decayRatio;
    private double reactivityShown;
    private double periodShown = Double.POSITIVE_INFINITY;
    private boolean runaway;
    private double peakFuelK = HeatTuning.AMBIENT_TEMPERATURE;
    private double peakCladK = HeatTuning.AMBIENT_TEMPERATURE;
    private int rodCount;
    private double meanCladK = HeatTuning.AMBIENT_TEMPERATURE;
    private int releaseClock;
    private ReliefFault reliefFault = ReliefFault.NONE;
    private int blowdown;
    private boolean looseLid;
    private long lidLiftedAt = Long.MIN_VALUE;
    private double blowdownKPa;
    private double breakFlow;
    private int uncoveredRods;

    public SteelVatBlockEntity(BlockPos pos, BlockState state) {
        this(SplittheAtom.STEEL_VAT_ENTITY.get(), pos, state);
    }

    public SteelVatBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        tank = new SmartFluidTank(0, this::onFluidStackChanged);
        inputPort = new PortHandler(true);
        outputPort = new PortHandler(false);
        setLazyTickRate(20);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, SplittheAtom.STEEL_VAT_ENTITY.get(),
                (be, context) -> be.getPortHandler());
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    @Override
    public void tick() {
        super.tick();
        if (level instanceof ServerLevel server && isController()) {
            tickReactor(server);
        }
    }

    @Override
    public void lazyTick() {
        super.lazyTick();
        if (level == null || level.isClientSide) {
            return;
        }
        if (isController() || (controller == null && isFloorCorner()) || isOrphaned()) {
            SteelVatStructure.rebuild(level, worldPosition);
        }
        if (isController() && (Math.abs(temperature - syncedTemperature) >= HeatTuning.TANK_SYNC_EPSILON
                || Math.abs(pressure - syncedPressure) >= 1.0D)) {
            notifyUpdate();
        }
    }

    private boolean isOrphaned() {
        return controller != null && level.isLoaded(controller) && getControllerBE() == null;
    }

    private boolean isFloorCorner() {
        for (Direction direction : new Direction[] { Direction.WEST, Direction.NORTH, Direction.DOWN }) {
            BlockPos neighbour = worldPosition.relative(direction);
            if (!level.isLoaded(neighbour) || SteelVatStructure.isVat(level, neighbour)) {
                return false;
            }
        }
        return true;
    }

    void broken() {
        if (isController() && level instanceof ServerLevel server) {
            dumpAccident(server, Vec3.atCenterOf(worldPosition.above(Math.max(1, height / 2))),
                    worldPosition.above(Math.max(1, height)));
        }
    }

    void assign(SteelVatStructure.Shape shape, VatNozzles layout) {
        BlockPos nextController = shape == null ? null : shape.center();
        boolean leading = worldPosition.equals(nextController);
        boolean wasLeading = isController();
        int nextRadius = shape == null ? 0 : shape.radius();
        int nextBevel = shape == null ? 0 : shape.bevel();
        int nextHeight = shape == null ? 0 : shape.height();
        boolean nextClosed = shape != null && shape.closed();
        showPort(shape, layout);

        int capacity = leading ? shape.interiorBlocks() * FluidTankBlockEntity.getCapacityMultiplier() : 0;
        boolean changed = !Objects.equals(controller, nextController) || radius != nextRadius
                || bevel != nextBevel || height != nextHeight || closed != nextClosed || tank.getCapacity() != capacity
                || (!leading && !tank.isEmpty());
        if (!changed) {
            return;
        }

        boolean opened = leading && wasLeading && closed && !nextClosed;
        if (shape != null) {
            looseLid = false;
        }
        controller = nextController;
        radius = nextRadius;
        bevel = nextBevel;
        height = nextHeight;
        closed = nextClosed;
        tank.setCapacity(capacity);
        if (!leading) {
            if (wasLeading && level instanceof ServerLevel server) {
                dumpAccident(server, Vec3.atCenterOf(worldPosition.above(Math.max(1, height / 2))),
                        worldPosition.above(Math.max(1, height)));
            }
            tank.setFluid(FluidStack.EMPTY);
            temperature = HeatTuning.AMBIENT_TEMPERATURE;
            core = ReactorCore.Snapshot.IDLE;
            glow = ReactorCore.Snapshot.IDLE;
            glowMode = GlowMode.AUTO;
            pressure = HeatTuning.AMBIENT_PRESSURE;
            resetAccident();
        }
        int overflow = tank.getFluidAmount() - capacity;
        if (overflow > 0) {
            tank.drain(overflow, FluidAction.EXECUTE);
        }
        if (opened && level instanceof ServerLevel server
                && server.getGameTime() - lidLiftedAt <= LID_LIFT_WINDOW) {
            decompress(server);
        }
        invalidateRenderBoundingBox();
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
        }
        notifyUpdate();
    }

    private void showPort(SteelVatStructure.Shape shape, VatNozzles layout) {
        if (level == null) {
            return;
        }
        SteelVatStructure.Port port = shape == null || layout == null ? SteelVatStructure.Port.NONE
                : layout.portAt(shape, worldPosition);
        BlockState state = getBlockState();
        if (!state.hasProperty(SteelVatBlock.PORT)) {
            return;
        }
        BlockState shown = state.setValue(SteelVatBlock.PORT, port).setValue(SteelVatBlock.PART, partOf(shape));
        if (port != SteelVatStructure.Port.NONE) {
            shown = shown.setValue(SteelVatBlock.FACING, VatNozzles.placed(shape, worldPosition).side());
        }
        if (shown != state) {
            level.setBlock(worldPosition, shown, Block.UPDATE_ALL);
        }
    }

    private SteelVatStructure.Part partOf(SteelVatStructure.Shape shape) {
        if (shape == null) {
            return looseLid ? SteelVatStructure.Part.LID : SteelVatStructure.Part.WALL;
        }
        int layer = worldPosition.getY() - shape.center().getY();
        if (layer == 0) {
            return SteelVatStructure.Part.FLOOR;
        }
        return layer == shape.layers() - 1 ? SteelVatStructure.Part.LID : SteelVatStructure.Part.WALL;
    }

    public VatNozzles getNozzles() {
        return nozzles;
    }

    public boolean moveNozzle(BlockPos from, BlockPos to) {
        SteelVatStructure.Shape shape = getShape();
        if (!isController() || level == null || shape == null || !nozzles.move(shape, from, to)) {
            return false;
        }
        Direction side = VatNozzles.placed(shape, from).side();
        int limit = VatNozzles.lateralLimit(shape);
        for (int layer = 1; layer < shape.height(); layer++) {
            for (int lateral = -limit; lateral <= limit; lateral++) {
                BlockPos pos = VatNozzles.position(shape, side, new VatNozzles.Spot(lateral, layer));
                SteelVatBlockEntity part = SteelVatStructure.vatAt(level, pos);
                if (part != null && part.getControllerBE() == this) {
                    part.showPort(shape, nozzles);
                }
            }
        }
        setChanged();
        notifyUpdate();
        return true;
    }

    private void onFluidStackChanged(FluidStack stack) {
        int amount = tank.getFluidAmount();
        int added = amount - knownAmount;
        knownAmount = amount;
        if (amount <= 0) {
            temperature = HeatTuning.AMBIENT_TEMPERATURE;
        } else if (added > 0 && isController()) {
            temperature = TankHeat.mix(temperature, heatCapacity(amount - added), heatCapacity(added),
                    HeatTuning.AMBIENT_TEMPERATURE);
        }
        if (level != null && !level.isClientSide) {
            notifyUpdate();
        }
    }

    private void tickReactor(ServerLevel level) {
        if (--scanCooldown <= 0) {
            scanCooldown = ReactorTuning.SCAN_INTERVAL;
            survey = ReactorCore.survey(level, getShape(), surfaceY());
            circulate(level);
            refreshCore(level);
        }

        holdPressure(level);
        if (isRemoved()) {
            return;
        }
        if (blowdown > 0) {
            blowDown(level);
        }
        runCore(level);
        if (isRemoved() || !isController()) {
            return;
        }
        if (emergency) {
            smokeFromDamage(level);
        }
        leak(level);
        if (isRemoved()) {
            return;
        }
        tickReleases(level);
        double capacity = heatCapacity(tank.getFluidAmount());
        if (capacity <= 0.0D) {
            return;
        }
        temperature += coreHeat / capacity;
        temperature -= (temperature - HeatTuning.AMBIENT_TEMPERATURE)
                * (closed ? ReactorTuning.SEALED_HEAT_LOSS_PER_TICK : ReactorTuning.HEAT_LOSS_PER_TICK);
        temperature = Mth.clamp(temperature, HeatTuning.AMBIENT_TEMPERATURE, HeatTuning.MAX_TEMPERATURE);
        feedSteamGenerators(level, capacity);

        if (++boilCooldown >= ReactorTuning.BOIL_INTERVAL) {
            boilCooldown = 0;
            boilOff(level, capacity);
        }
    }

    private void refreshCore(ServerLevel level) {
        ReactorCore.Snapshot next = survey.snapshot();
        double ratio = next.active() ? kinetics.power() / next.power() : 0.0D;
        ReactorCore.Snapshot live = ratio < 0.02D ? ReactorCore.Snapshot.IDLE
                : next.scaled(Mth.clamp(ratio, 1.0D, 20.0D));
        ReactorCore.Snapshot shown = glowFor(level, live);
        boolean changed = !next.equals(core) || !shown.equals(glow);
        if (changed) {
            if (!glow.active() && shown.active()) {
                ignitedAt = level.getGameTime();
                StaAdvancements.awardNear(level, Vec3.atCenterOf(worldPosition), WITNESS_RADIUS,
                        StaAdvancements.REACTOR_LIT);
            }
            core = next;
            glow = shown;
        }
        rodCount = survey.rods().size();

        boolean danger = promptLatch || relieving || hydrogen > 1.0D
                || peakCladK >= MeltdownTuning.CLAD_BURST_K - 100.0D
                || kinetics.period() > 0.0D && kinetics.period() < 10.0D && kinetics.power() > 1.2D * next.power();
        promptLatch = false;
        if (danger && !emergency) {
            emergency = true;
            StaAdvancements.awardNear(level, Vec3.atCenterOf(worldPosition), WITNESS_RADIUS, StaAdvancements.EXCURSION);
        } else if (emergency && !danger && recovered()) {
            emergency = false;
            StaAdvancements.awardNear(level, Vec3.atCenterOf(worldPosition), WITNESS_RADIUS,
                    StaAdvancements.EXCURSION_SAVED);
        }
        if (changed || emergency || next.active() || kinetics.power() > 0.0D || decayRatio > 1.0E-4D) {
            setChanged();
            notifyUpdate();
        }
    }

    private boolean recovered() {
        return peakCladK < MeltdownTuning.RECOVERED_K && kinetics.reactivity() < 0.1D && !relieving
                && kinetics.power() <= 1.1D * Math.max(survey.snapshot().power(), 1.0D);
    }

    private void runCore(ServerLevel level) {
        double free = survey.free();
        double held = survey.snapshot().power();
        boolean water = holdsWater();
        double sink = water ? temperature : HeatTuning.AMBIENT_TEMPERATURE;
        double fuelDoppler = -1.0D;
        if (free > 0.0D) {
            double rise = 0.0D;
            for (ReactorCore.Rod rod : survey.rods()) {
                if (!rod.entity().isRemoved()) {
                    rise += rod.cover() * Math.max(0.0D, rod.entity().thermal().fuelK() - sink) * rod.rated();
                }
            }
            fuelDoppler = rise / MeltdownTuning.FUEL_RATED_RISE_K / free;
        }
        double fission = kinetics.step(new ReactorKinetics.Inputs(free, held, moderation(temperature),
                ReactorKinetics.excess(survey.multiplication(), survey.held()), boilingPower, fuelDoppler));
        double base = held > 0.0D ? held : free;
        if (kinetics.burst() > 0.0D) {
            promptLatch = true;
            if (promptBurst(level, kinetics.burst(), held > 0.0D, base)) {
                return;
            }
        }

        double drySink = MeltdownTuning.DRY_NEIGHBOUR_SHARE * Math.max(meanCladK, sink)
                + (1.0D - MeltdownTuning.DRY_NEIGHBOUR_SHARE) * sink;
        RodThermal.Conditions at = new RodThermal.Conditions(sink, drySink, water,
                water && temperature >= getBoilingPoint() - 0.5D, loopFlow > 0.0D);
        long now = level.getGameTime();
        double cladSum = 0.0D;
        int counted = 0;
        int breached = 0;
        boolean irradiate = scanCooldown == ReactorTuning.SCAN_INTERVAL;
        double heat = 0.0D;
        double decay = 0.0D;
        double made = 0.0D;
        double hottestFuel = HeatTuning.AMBIENT_TEMPERATURE;
        double hottestClad = HeatTuning.AMBIENT_TEMPERATURE;
        int uncovered = 0;
        double rated = 0.0D;
        List<ReactorCore.Rod> melting = new ArrayList<>();
        List<BlockPos> absorbers = new ArrayList<>();
        for (ReactorCore.Rod rod : survey.rods()) {
            FuelRodBlockEntity entity = rod.entity();
            if (entity.isRemoved()) {
                continue;
            }
            double weight = held > 0.0D ? rod.power() : rod.free();
            double share = base > 0.0D ? fission * weight / base : 0.0D;
            entity.thermal().catchUp(now);
            RodThermal.Step step = entity.thermal().tick(share, rod.rated(), rod.cover(), at);
            cladSum += entity.thermal().cladK();
            rated += rod.rated();
            counted++;
            if (rod.cover() < UNCOVERED_SHARE) {
                uncovered++;
            }
            if (entity.thermal().breached()) {
                breached++;
            }
            heat += step.toCoolant();
            made += step.hydrogen();
            decay += entity.thermal().decayHeat();
            hottestFuel = Math.max(hottestFuel, entity.thermal().fuelK());
            hottestClad = Math.max(hottestClad, entity.thermal().cladK());
            if (irradiate) {
                entity.irradiate(share / ReactorTuning.ROD_POWER, ReactorTuning.SCAN_INTERVAL);
                entity.setChanged();
            }
            if (step.breached()) {
                onBreach(level, entity);
            }
            if (step.melted()) {
                melting.add(rod);
            }
            if (step.absorberMelt()) {
                absorbers.add(rod.pos());
            }
        }
        coreHeat = water ? heat : 0.0D;
        meanCladK = counted > 0 ? cladSum / counted : HeatTuning.AMBIENT_TEMPERATURE;
        breachedRods = breached;
        uncoveredRods = uncovered;
        double reference = Math.max(Math.max(free, rated), ReactorTuning.ROD_POWER);
        fissionRatio = counted > 0 ? fission / reference : 0.0D;
        decayRatio = decay / reference;
        reactivityShown = kinetics.reactivity();
        periodShown = kinetics.period();
        runaway = periodShown > 0.0D && periodShown < (runaway ? 40.0D : 30.0D);
        peakFuelK = hottestFuel;
        peakCladK = hottestClad;
        addHydrogen(made);
        for (BlockPos pos : absorbers) {
            meltAbsorbers(level, pos);
        }
        for (ReactorCore.Rod rod : melting) {
            meltRod(level, rod);
        }
        if (!melting.isEmpty() || !absorbers.isEmpty()) {
            scanCooldown = 0;
        }
    }

    private boolean promptBurst(ServerLevel level, double energy, boolean byHeld, double base) {
        double fragmentHeat = 0.0D;
        List<ReactorCore.Rod> fragments = new ArrayList<>();
        for (ReactorCore.Rod rod : survey.rods()) {
            FuelRodBlockEntity entity = rod.entity();
            if (entity.isRemoved() || base <= 0.0D) {
                continue;
            }
            double weight = byHeld ? rod.power() : rod.free();
            entity.thermal().deposit(energy * weight / base);
            double enthalpy = MeltdownTuning.enthalpyCalPerGram(entity.thermal().fuelK());
            if (enthalpy >= MeltdownTuning.RIA_FRAGMENT && rod.cover() > 0.5D) {
                fragments.add(rod);
                fragmentHeat += entity.thermal().heatCapacity() * Math.max(0.0D, entity.thermal().fuelK() - temperature);
            } else if (enthalpy >= MeltdownTuning.failureEnthalpy(entity.getBurnup()) && entity.thermal().breach()) {
                onBreach(level, entity);
            }
        }
        if (fragments.isEmpty()) {
            return false;
        }
        long now = level.getGameTime();
        for (ReactorCore.Rod rod : fragments) {
            release(rod.entity().getIrradiation(), now, MeltdownTuning.EJECTED_RELEASE);
        }
        scatterDebris(level, fragments, now);
        for (ReactorCore.Rod rod : fragments) {
            level.removeBlock(rod.pos(), false);
        }
        double capacity = heatCapacity(tank.getFluidAmount());
        if (capacity > 0.0D) {
            temperature = Math.min(HeatTuning.MAX_TEMPERATURE,
                    temperature + fragmentHeat * (1.0D - MeltdownTuning.FCI_EFFICIENCY) / capacity);
        }
        SteelVatStructure.Shape shape = getShape();
        Vec3 at = Vec3.atCenterOf(worldPosition).add(0.0D, shape.height() / 2.0D, 0.0D);
        BlockPos vent = ventPos();
        StaAdvancements.awardNear(level, at, WITNESS_RADIUS * 4.0D, StaAdvancements.MELTDOWN);
        blowLid(level, shape, MeltdownTuning.explosionPower(MeltdownTuning.FCI_EFFICIENCY * fragmentHeat));
        ReactorAccidents.steamExplosion(level, at, MeltdownTuning.FCI_EFFICIENCY * fragmentHeat, 2 * radius + 1,
                shape.height(), true);
        dumpAccident(level, at, vent);
        scanCooldown = 0;
        return true;
    }

    private void scatterDebris(ServerLevel level, List<ReactorCore.Rod> fragments, long now) {
        List<ReactorCore.Rod> pool = new ArrayList<>(fragments);
        int pieces = Math.max(1, fragments.size() / 3);
        for (int i = 0; i < pieces && !pool.isEmpty(); i++) {
            ReactorCore.Rod rod = pool.remove(level.random.nextInt(pool.size()));
            int x = worldPosition.getX() + level.random.nextInt(17) - 8;
            int z = worldPosition.getZ() + level.random.nextInt(17) - 8;
            BlockPos ground = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    new BlockPos(x, worldPosition.getY(), z));
            if (!level.getBlockState(ground).isAir()) {
                continue;
            }
            level.setBlock(ground, CoriumBlock.molten(SplittheAtom.CORIUM.get()), Block.UPDATE_ALL);
            if (level.getBlockEntity(ground) instanceof CoriumBlockEntity debris) {
                debris.absorbRod(rod.entity().thermal(), rod.entity().getIrradiation(), now);
            }
        }
    }

    private void onBreach(ServerLevel level, FuelRodBlockEntity rod) {
        release(rod.getIrradiation(), level.getGameTime(), MeltdownTuning.GAP_RELEASE);
        rod.deplete(MeltdownTuning.GAP_RELEASE);
    }

    private void meltRod(ServerLevel level, ReactorCore.Rod rod) {
        FuelRodBlockEntity entity = rod.entity();
        if (entity.isRemoved()) {
            return;
        }
        long now = level.getGameTime();
        RodThermal thermal = entity.thermal();
        Irradiation irradiation = entity.getIrradiation();
        release(irradiation, now, MeltdownTuning.MELT_RELEASE);
        irradiation = irradiation.decayed(now).scaled(1.0D - MeltdownTuning.MELT_RELEASE);
        level.setBlock(rod.pos(), CoriumBlock.molten(SplittheAtom.CORIUM.get()), Block.UPDATE_ALL);
        if (level.getBlockEntity(rod.pos()) instanceof CoriumBlockEntity corium) {
            corium.absorbRod(thermal, irradiation, now);
        }
        if (meltedRods++ == 0) {
            StaAdvancements.awardNear(level, Vec3.atCenterOf(rod.pos()), WITNESS_RADIUS * 4.0D,
                    StaAdvancements.MELTDOWN);
        }
        emergency = true;
    }

    private void meltAbsorbers(ServerLevel level, BlockPos pos) {
        for (int[] offset : NEIGHBOURS) {
            BlockPos near = pos.offset(offset[0], 0, offset[1]);
            if (getShape().isInterior(near.getX() - worldPosition.getX(), near.getZ() - worldPosition.getZ())
                    && level.getBlockState(near).getBlock() instanceof ControlRodBlock) {
                level.setBlock(near, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, near.getX() + 0.5D, near.getY() + 0.5D,
                        near.getZ() + 0.5D, 6, 0.2D, 0.3D, 0.2D, 0.01D);
            }
        }
    }

    private void release(Irradiation irradiation, long now, double fraction) {
        double shortLived = irradiation.shortGray(now) * fraction;
        double longLived = irradiation.longGray(now) * fraction;
        if (closed) {
            retainedShort += shortLived;
            retainedLong += longLived;
        } else {
            pendingShort += shortLived;
            pendingLong += longLived;
        }
    }

    private void tickReleases(ServerLevel level) {
        if (!closed) {
            pendingShort += retainedShort;
            pendingLong += retainedLong;
            retainedShort = 0.0D;
            retainedLong = 0.0D;
        }
        if (++releaseClock < MeltdownTuning.RELEASE_INTERVAL) {
            return;
        }
        releaseClock = 0;
        if (pendingShort + pendingLong > 1.0E-4D) {
            ReactorAccidents.release(level, Vec3.atCenterOf(ventPos()), pendingShort, pendingLong);
            pendingShort = 0.0D;
            pendingLong = 0.0D;
        }
    }

    public void addHydrogen(double moles) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat == null || moles <= 0.0D) {
            return;
        }
        if (vat.closed) {
            vat.hydrogen += moles;
        } else if (vat.level instanceof ServerLevel server) {
            HydrogenClouds.release(server, vat.ventPos(), moles);
        }
    }

    public void absorbHeat(double heat) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat == null) {
            return;
        }
        double capacity = heatCapacity(vat.tank.getFluidAmount());
        if (capacity > 0.0D) {
            vat.temperature = Mth.clamp(vat.temperature + heat / capacity, HeatTuning.AMBIENT_TEMPERATURE,
                    HeatTuning.MAX_TEMPERATURE);
        }
    }

    public boolean submerges(int y) {
        SteelVatBlockEntity vat = getControllerBE();
        return vat != null && vat.holdsWater() && vat.surfaceY() > y + 0.5D;
    }

    private BlockPos ventPos() {
        SteelVatStructure.Shape shape = getShape();
        return worldPosition.above(shape == null ? 1 : shape.layers());
    }

    private void smokeFromDamage(ServerLevel level) {
        long now = level.getGameTime();
        boolean damaged = peakCladK >= MeltdownTuning.CLAD_BURST_K;
        if (!damaged || closed || now % 4 != 0) {
            return;
        }
        double top = worldPosition.getY() + getShape().layers();
        int dx = level.random.nextInt(2 * radius + 1) - radius;
        int reach = Math.min(radius, 2 * radius - bevel - Math.abs(dx));
        int dz = level.random.nextInt(2 * reach + 1) - reach;
        double x = worldPosition.getX() + dx + level.random.nextDouble();
        double z = worldPosition.getZ() + dz + level.random.nextDouble();
        float glow = meltedRods > 0 ? Math.min(1.0F, 0.35F + meltedRods * 0.08F) : 0.0F;
        MeltdownVisuals.send(level, new ReactorSmokeOptions(0.8F + radius * 0.25F, glow, 1.0F), x, top, z, 1, 0.3D,
                0.1D, 0.3D, 0.02D);
        if (meltedRods > 0) {
            level.sendParticles(StaParticles.FALLOUT_DUST.get(), x, top, z, 2, 0.4D, 0.3D, 0.4D, 0.01D);
            if (level.random.nextInt(3) == 0) {
                MeltdownVisuals.embers(level, new Vec3(x, top, z), 2 + level.random.nextInt(4), 0.3D, 0.12D);
            }
        }
    }

    private void resetAccident() {
        kinetics.reset();
        survey = ReactorCore.Survey.EMPTY;
        hydrogen = 0.0D;
        retainedShort = retainedLong = pendingShort = pendingLong = 0.0D;
        stuckOpen = false;
        reliefFault = ReliefFault.NONE;
        breakFlow = 0.0D;
        uncoveredRods = 0;
        breachedRods = 0;
        meltedRods = 0;
        emergency = false;
        relieving = false;
        coreHeat = 0.0D;
        fissionRatio = 0.0D;
        decayRatio = 0.0D;
    }

    private static double moderation(double kelvin) {
        return Mth.clamp((ReactorTuning.NO_POWER_KELVIN - kelvin)
                / (ReactorTuning.NO_POWER_KELVIN - ReactorTuning.FULL_POWER_KELVIN), -1.0D, 1.0D);
    }

    public double getFissionPower() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0.0D : vat.kinetics.power();
    }

    public double getFissionRatio() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0.0D : vat.fissionRatio;
    }

    public double getDecayRatio() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0.0D : vat.decayRatio;
    }

    public double getReactivity() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0.0D : vat.reactivityShown;
    }

    public double getPeriod() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? Double.POSITIVE_INFINITY : vat.periodShown;
    }

    public double getPeakFuelTemperature() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? HeatTuning.AMBIENT_TEMPERATURE : vat.peakFuelK;
    }

    public double getPeakCladdingTemperature() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? HeatTuning.AMBIENT_TEMPERATURE : vat.peakCladK;
    }

    public double getHydrogen() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0.0D : vat.hydrogen;
    }

    public int getBreachedRods() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0 : vat.breachedRods;
    }

    public int getMeltedRods() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0 : vat.meltedRods;
    }

    public int getRodCount() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0 : vat.rodCount;
    }

    public double getCoreDamage() {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat == null) {
            return 0.0D;
        }
        int total = vat.rodCount + vat.meltedRods;
        return total == 0 ? 0.0D : Math.min(1.0D, (vat.meltedRods + 0.25D * vat.breachedRods) / total);
    }

    public boolean isEmergency() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat != null && vat.emergency;
    }

    public boolean isRelieving() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat != null && vat.relieving;
    }

    public boolean isSupercritical() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat != null && vat.reactivityShown > 0.0D && vat.runaway;
    }

    public void primeOperation(double fission) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat == null) {
            return;
        }
        vat.kinetics.prime(fission);
        double base = vat.survey.snapshot().power() > 0.0D ? vat.survey.snapshot().power() : vat.survey.free();
        for (ReactorCore.Rod rod : vat.survey.rods()) {
            double weight = vat.survey.snapshot().power() > 0.0D ? rod.power() : rod.free();
            rod.entity().thermal().prime(base > 0.0D ? fission * weight / base : fission / vat.survey.rods().size());
        }
    }

    private void circulate(ServerLevel level) {
        HeatPipeNetwork.PrimaryLoop loop = HeatPipeNetwork.primaryLoop(level, getShape(), nozzles, worldPosition);
        int before = loopWater;
        int volumeBefore = loopVolume;
        int flowingBefore = loopFlowing;
        double pumped = 0.0D;
        for (HeatPipeNetwork.Loop generator : loop.generators()) {
            pumped = Math.max(pumped, generator.flow());
        }
        loopVolume = loop.volume();
        loopWater = Math.min(loopWater, loopVolume);
        if (loopWater < loopVolume && pumped > 0.0D && nozzleCovered(loop.hotNozzleY())) {
            int wanted = (int) Math.min(loopVolume - loopWater, pumped * ReactorTuning.SCAN_INTERVAL);
            loopWater += tank.drain(wanted, FluidAction.EXECUTE).getAmount();
        }
        boolean full = loopVolume > 0 && loopWater >= loopVolume;
        List<HeatPipeNetwork.Loop> fed = new java.util.ArrayList<>();
        long now = level.getGameTime();
        for (HeatPipeNetwork.Loop generator : loop.generators()) {
            HeatPipeNetwork.LoopStatus status = generator.status();
            if (status == HeatPipeNetwork.LoopStatus.FLOWING) {
                if (full) {
                    fed.add(generator);
                } else {
                    status = HeatPipeNetwork.LoopStatus.FILLING;
                }
            }
            if (level.getBlockEntity(generator.generator()) instanceof ReinforcedTankBlockEntity vessel) {
                vessel.notePrimaryLoop(status, now);
            }
        }
        steamGenerators = List.copyOf(fed);
        loopFlowing = fed.size();
        if (before != loopWater || volumeBefore != loopVolume || flowingBefore != loopFlowing) {
            setChanged();
            notifyUpdate();
        }
    }

    public int getLoopWater() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0 : vat.loopWater;
    }

    public double getLoopFlow() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0.0D : vat.loopFlow;
    }

    public double getColdLegTemperature() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? HeatTuning.AMBIENT_TEMPERATURE : vat.coldLegKelvin;
    }

    public int getLoopVolume() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0 : vat.loopVolume;
    }

    private boolean nozzleCovered(int hotNozzleY) {
        SteelVatStructure.Shape shape = getShape();
        return holdsWater() && shape.surfaceY(fill()) >= hotNozzleY + 1.0D;
    }

    private void feedSteamGenerators(ServerLevel level, double capacity) {
        double returned = 0.0D;
        double flowing = 0.0D;
        for (HeatPipeNetwork.Loop loop : steamGenerators) {
            BlockPos pos = loop.generator();
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof ReinforcedTankBlockEntity tank)) {
                continue;
            }
            ReinforcedTankBlockEntity vessel = tank.vessel();
            double vesselCapacity = vessel.getHeatCapacity();
            double gap = temperature - vessel.getTemperature();
            double carried = loop.flow() * HeatTuning.TANK_LIQUID_SPECIFIC_HEAT;
            flowing += loop.flow();
            if (vesselCapacity <= 0.0D || gap <= 0.0D || carried <= 0.0D) {
                returned += loop.flow() * temperature;
                continue;
            }
            double area = ReactorTuning.STEAM_GENERATOR_CONDUCTANCE * vessel.getTotalTankSize();
            double effectiveness = 1.0D - Math.exp(-area / carried);
            double conductance = Math.min(carried * effectiveness,
                    capacity * vesselCapacity / (capacity + vesselCapacity));
            double rise = vessel.exchangeHeatFrom(conductance, temperature);
            double heat = rise * vesselCapacity;
            returned += loop.flow() * (temperature - heat / carried);
            temperature = Math.max(HeatTuning.AMBIENT_TEMPERATURE, temperature - heat / capacity);
        }
        loopFlow = flowing;
        coldLegKelvin = flowing > 0.0D ? returned / flowing : temperature;
    }

    private double surfaceY() {
        return holdsWater() ? getShape().surfaceY(fill()) : Double.NEGATIVE_INFINITY;
    }

    private ReactorCore.Snapshot glowFor(Level level, ReactorCore.Snapshot live) {
        return switch (glowMode) {
            case AUTO -> live;
            case OFF -> ReactorCore.Snapshot.IDLE;
            case ON -> live.active() ? live : ReactorCore.showcase(level, getShape(), surfaceY());
        };
    }

    public ReactorCore.Snapshot setGlowMode(GlowMode mode) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat != this) {
            return vat == null ? ReactorCore.Snapshot.IDLE : vat.setGlowMode(mode);
        }
        glowMode = mode;
        ReactorCore.Snapshot shown = glowFor(level, core);
        if (shown.active() && (mode == GlowMode.ON || !glow.active())) {
            ignitedAt = level.getGameTime();
        }
        glow = shown;
        notifyUpdate();
        return glow;
    }

    public ReactorCore.Snapshot getGlow() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? ReactorCore.Snapshot.IDLE : vat.glow;
    }

    public GlowMode getGlowMode() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? GlowMode.AUTO : vat.glowMode;
    }

    public int fillWithWater(float fraction) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat != this) {
            return vat == null ? 0 : vat.fillWithWater(fraction);
        }
        int target = Math.round(Mth.clamp(fraction, 0.0F, 1.0F) * tank.getCapacity());
        if (!holdsWater() && !tank.isEmpty()) {
            tank.setFluid(FluidStack.EMPTY);
        }
        if (target <= 0) {
            tank.setFluid(FluidStack.EMPTY);
        } else if (target > tank.getFluidAmount()) {
            tank.fill(new FluidStack(Fluids.WATER, target - tank.getFluidAmount()), FluidAction.EXECUTE);
        } else if (target < tank.getFluidAmount()) {
            tank.drain(tank.getFluidAmount() - target, FluidAction.EXECUTE);
        }
        scanCooldown = 0;
        return tank.getFluidAmount();
    }

    private void holdPressure(ServerLevel level) {
        double floor = vapourFloor();
        boolean held = closed && breakFlow < LARGE_BREAK_FLOW
                && level.getGameTime() - chargedAt <= ReactorTuning.PRESSURE_HOLD_TICKS;
        if (pressure > floor && !held) {
            pressure -= (pressure - HeatTuning.AMBIENT_PRESSURE) * ReactorTuning.PRESSURE_BLEED_PER_TICK;
            if (pressure - HeatTuning.AMBIENT_PRESSURE < 0.5D) {
                pressure = HeatTuning.AMBIENT_PRESSURE;
            }
        }
        pressure = Math.max(pressure, floor);
        if (!closed) {
            relieving = false;
            if (hydrogen > 0.0D) {
                HydrogenClouds.release(level, ventPos(), hydrogen);
                hydrogen = 0.0D;
            }
            return;
        }
        if (pressure >= MeltdownTuning.VAT_RUPTURE_KPA) {
            rupture(level);
            return;
        }
        if (reliefFault == ReliefFault.FAILED_SHUT) {
            relieving = false;
            stuckOpen = false;
        } else if (reliefFault == ReliefFault.STUCK_OPEN) {
            stuckOpen = true;
            relieving = floor > STUCK_VENT_KPA;
        } else if (!relieving && floor > MeltdownTuning.VAT_RELIEF_KPA) {
            relieving = true;
            emergency = true;
            stuckOpen = level.random.nextDouble() < STUCK_OPEN_CHANCE;
        } else if (relieving && floor < (stuckOpen ? STUCK_RESEAT_KPA
                : MeltdownTuning.VAT_RELIEF_KPA * MeltdownTuning.VAT_RESEAT)) {
            relieving = false;
            stuckOpen = false;
        }
        if (relieving) {
            relieve(level);
        }
    }

    private double vapourFloor() {
        if (!closed) {
            return HeatTuning.AMBIENT_PRESSURE;
        }
        double steam = holdsWater() ? Math.max(HeatTuning.AMBIENT_PRESSURE, vapourPressure(temperature))
                : HeatTuning.AMBIENT_PRESSURE;
        return steam + hydrogenPressure();
    }

    private static double vapourPressure(double kelvin) {
        if (kelvin <= CRITICAL_KELVIN) {
            return WaterPhysics.saturationPressureKPa(kelvin);
        }
        return CRITICAL_KPA * kelvin / CRITICAL_KELVIN;
    }

    private double hydrogenPressure() {
        if (hydrogen <= 0.0D) {
            return 0.0D;
        }
        double gas = gasVolume();
        return hydrogen * MeltdownTuning.GAS_CONSTANT * Math.max(temperature, peakCladK * 0.5D) / gas / 1000.0D;
    }

    private void relieve(ServerLevel level) {
        int vent = (int) Math.min(tank.getFluidAmount(), MeltdownTuning.RELIEF_MB_PER_TICK);
        boilingPower = vent * HeatTuning.TANK_LATENT_HEAT;
        if (vent > 0) {
            double capacity = heatCapacity(tank.getFluidAmount());
            tank.drain(vent, FluidAction.EXECUTE);
            if (!tank.isEmpty()) {
                temperature = Math.max(HeatTuning.AMBIENT_TEMPERATURE,
                        temperature - vent * HeatTuning.TANK_LATENT_HEAT / capacity);
            }
        }
        double gas = hydrogen * MeltdownTuning.RELIEF_HYDROGEN_PER_TICK;
        hydrogen -= gas;
        BlockPos vented = ventPos();
        HydrogenClouds.release(level, vented, gas);
        pendingShort += retainedShort * 0.01D;
        pendingLong += retainedLong * 0.01D;
        retainedShort *= 0.99D;
        retainedLong *= 0.99D;
        if (level.getGameTime() % 2 != 0) {
            return;
        }
        double x = vented.getX() + 0.5D;
        double y = vented.getY();
        double z = vented.getZ() + 0.5D;
        level.sendParticles(new SteamJetOptions(5.0F, 0.9F, Direction.UP.get3DDataValue(), (float) pressure,
                (float) temperature, 32.0F), x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        SteamBurns.jet(level, x, y, z, Direction.UP, 5.0D, 0.9D, 1.0D);
        SteamThrust.jet(level, x, y, z, Direction.UP, pressure, HeatTuning.STEAM_VENT_AREA);
        if (level.random.nextInt(3) == 0) {
            level.playSound(null, x, y, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.5F, 0.7F);
        }
    }

    private void leak(ServerLevel level) {
        if (breakFlow <= 0.0D) {
            return;
        }
        if (tank.isEmpty()) {
            if (closed && hydrogen > 0.0D) {
                double gas = hydrogen * MeltdownTuning.RELIEF_HYDROGEN_PER_TICK
                        * Math.min(1.0D, breakFlow / MeltdownTuning.RELIEF_MB_PER_TICK);
                hydrogen -= gas;
                HydrogenClouds.release(level, breakPos(), gas);
            }
            return;
        }
        double driving = closed ? Math.min(1.0D, Math.sqrt(Math.max(0.0D, pressure - HeatTuning.AMBIENT_PRESSURE)
                / MeltdownTuning.VAT_RELIEF_KPA) + 0.25D) : 0.25D;
        int lost = (int) Math.min(tank.getFluidAmount(), Math.max(1.0D, breakFlow * driving));
        double capacity = heatCapacity(tank.getFluidAmount());
        double boilingPoint = WaterPhysics.boilingPointKelvin(HeatTuning.AMBIENT_PRESSURE);
        double superheat = Math.max(0.0D, temperature - boilingPoint) * HeatTuning.TANK_LIQUID_SPECIFIC_HEAT;
        double flashed = lost * superheat / (superheat + HeatTuning.TANK_LATENT_HEAT);
        tank.drain(lost, FluidAction.EXECUTE);
        if (!tank.isEmpty() && capacity > 0.0D) {
            temperature = Math.max(HeatTuning.AMBIENT_TEMPERATURE,
                    temperature - flashed * HeatTuning.TANK_LATENT_HEAT / capacity);
        }
        boilingPower = Math.max(boilingPower, flashed * HeatTuning.TANK_LATENT_HEAT);
        BlockPos at = breakPos();
        double share = Math.min(1.0D, lost / MeltdownTuning.RELIEF_MB_PER_TICK);
        if (closed && hydrogen > 0.0D) {
            double gas = hydrogen * MeltdownTuning.RELIEF_HYDROGEN_PER_TICK * share;
            hydrogen -= gas;
            HydrogenClouds.release(level, at, gas);
        }
        pendingShort += retainedShort * 0.01D * share;
        pendingLong += retainedLong * 0.01D * share;
        retainedShort *= 1.0D - 0.01D * share;
        retainedLong *= 1.0D - 0.01D * share;
        if (level.getGameTime() % 2 != 0) {
            return;
        }
        double x = at.getX() + 0.5D;
        double y = at.getY() + 0.5D;
        double z = at.getZ() + 0.5D;
        if (flashed > 0.5D) {
            level.sendParticles(new SteamJetOptions(4.0F, 0.7F, Direction.EAST.get3DDataValue(), (float) pressure,
                    (float) temperature, 24.0F), x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            SteamBurns.jet(level, x, y, z, Direction.EAST, 4.0D, 0.7D, 1.0D);
            SteamThrust.jet(level, x, y, z, Direction.EAST, pressure, HeatTuning.STEAM_VENT_AREA * share);
        } else {
            level.sendParticles(ParticleTypes.FALLING_WATER, x, y, z, 6, 0.2D, 0.2D, 0.2D, 0.0D);
        }
    }

    private BlockPos breakPos() {
        return worldPosition.offset(radius + 2, 1, 0);
    }

    public void setReliefFault(ReliefFault fault) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat != null) {
            vat.reliefFault = fault;
            if (fault == ReliefFault.NONE) {
                vat.stuckOpen = false;
            }
            vat.setChanged();
            vat.notifyUpdate();
        }
    }

    public ReliefFault getReliefFault() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? ReliefFault.NONE : vat.reliefFault;
    }

    public void setBreakFlow(double mbPerTick) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat != null) {
            vat.breakFlow = Math.max(0.0D, mbPerTick);
            vat.setChanged();
            vat.notifyUpdate();
        }
    }

    public double getBreakFlow() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0.0D : vat.breakFlow;
    }

    public boolean isReliefStuck() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat != null && vat.relieving && vat.stuckOpen;
    }

    public int getUncoveredRods() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? 0 : vat.uncoveredRods;
    }

    public BlockPos getVentPos() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? worldPosition : vat.ventPos();
    }

    private void rupture(ServerLevel level) {
        SteelVatStructure.Shape shape = getShape();
        BlockPos vented = ventPos();
        Vec3 at = Vec3.atCenterOf(worldPosition.above(shape.height()));
        StaAdvancements.awardNear(level, at, WITNESS_RADIUS, StaAdvancements.TANK_BURST);
        blowLid(level, shape, MeltdownTuning.explosionPower(burstEnergy()));
        dumpAccident(level, at, vented);
        emergency = true;
    }

    private double burstEnergy() {
        double superheat = Math.max(0.0D, temperature - 373.15D) * HeatTuning.TANK_LIQUID_SPECIFIC_HEAT;
        return Math.max(0.0D, pressure - HeatTuning.AMBIENT_PRESSURE) * gasVolume() / 0.33D
                + tank.getFluidAmount() * superheat * 0.05D;
    }

    private void dumpAccident(ServerLevel level, Vec3 at, BlockPos vented) {
        dump(level, at, vented, true);
    }

    private void dump(ServerLevel level, Vec3 at, BlockPos vented, boolean ignite) {
        double superheat = Math.max(0.0D, temperature - 373.15D) * HeatTuning.TANK_LIQUID_SPECIFIC_HEAT;
        double energy = burstEnergy();
        boolean bursting = pressure > 10.0D * HeatTuning.AMBIENT_PRESSURE;
        if (bursting || !ignite) {
            int flashed = (int) (tank.getFluidAmount() * superheat / (superheat + HeatTuning.TANK_LATENT_HEAT));
            if (flashed > 0) {
                tank.drain(flashed, FluidAction.EXECUTE);
            }
            temperature = tank.isEmpty() ? HeatTuning.AMBIENT_TEMPERATURE
                    : Math.min(temperature, WaterPhysics.boilingPointKelvin(HeatTuning.AMBIENT_PRESSURE));
        }
        pressure = HeatTuning.AMBIENT_PRESSURE;
        relieving = false;
        stuckOpen = false;
        HydrogenClouds.release(level, vented, hydrogen);
        hydrogen = 0.0D;
        double shortLived = retainedShort + pendingShort;
        double longLived = retainedLong + pendingLong;
        retainedShort = retainedLong = pendingShort = pendingLong = 0.0D;
        if (bursting) {
            SteelVatStructure.Shape shape = getShape();
            ReactorAccidents.steamExplosion(level, at, energy, 2 * radius + 1, shape == null ? 1 : shape.height(),
                    meltedRods > 0);
        }
        ReactorAccidents.release(level, at, shortLived, longLived);
        if (ignite) {
            HydrogenClouds.ignite(level, vented);
        }
    }

    private void decompress(ServerLevel level) {
        double gauge = pressure - HeatTuning.AMBIENT_PRESSURE;
        if (gauge < DECOMPRESS_KPA) {
            return;
        }
        BlockPos opening = worldPosition.above(height);
        Vec3 at = Vec3.atCenterOf(opening);
        blowdown = (int) Mth.clamp(gauge / 50.0D, 20.0D, 200.0D);
        blowdownKPa = pressure;
        SteamBurns.cloud(level, at, Math.min(2.0D + gauge / 1000.0D, 3.0D * radius + 4.0D));
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS,
                (float) Mth.clamp(gauge / 2000.0D, 0.6D, 4.0D), 0.6F);
        StaAdvancements.awardNear(level, at, WITNESS_RADIUS, StaAdvancements.TANK_BURST);
        dump(level, at, opening, false);
        emergency = true;
    }

    private void blowDown(ServerLevel level) {
        int left = blowdown--;
        if (level.getGameTime() % 2 != 0) {
            return;
        }
        float strength = (float) left / Math.max(1, (int) Mth.clamp((blowdownKPa - HeatTuning.AMBIENT_PRESSURE)
                / 50.0D, 20.0D, 200.0D));
        double kPa = HeatTuning.AMBIENT_PRESSURE + (blowdownKPa - HeatTuning.AMBIENT_PRESSURE) * strength;
        double y = worldPosition.getY() + height;
        int jets = Math.max(1, Math.min(4, radius + 1));
        for (int i = 0; i < jets; i++) {
            double x = worldPosition.getX() + 0.5D + (level.random.nextDouble() * 2.0D - 1.0D) * radius;
            double z = worldPosition.getZ() + 0.5D + (level.random.nextDouble() * 2.0D - 1.0D) * radius;
            level.sendParticles(new SteamJetOptions(3.0F + 5.0F * strength, 0.9F, Direction.UP.get3DDataValue(),
                    (float) kPa, (float) Math.max(temperature, 373.15D), 32.0F), x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            SteamBurns.jet(level, x, y, z, Direction.UP, 3.0D + 5.0D * strength, 0.9D, 1.0D);
            SteamThrust.jet(level, x, y, z, Direction.UP, kPa, HeatTuning.STEAM_VENT_AREA);
        }
        if (level.random.nextInt(4) == 0) {
            level.playSound(null, worldPosition.getX() + 0.5D, y, worldPosition.getZ() + 0.5D,
                    SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F + strength, 0.6F);
        }
    }

    private void blowLid(ServerLevel level, SteelVatStructure.Shape shape, float power) {
        if (!shape.closed()) {
            return;
        }
        if (LidLaunch.fly(level, worldPosition, LidLaunch.blocks(level, worldPosition, shape),
                LidLaunch.speedFor(power), LidLaunch.spinFor(power), level.random) != null) {
            return;
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -shape.radius(); dx <= shape.radius(); dx++) {
            for (int dz = -shape.radius(); dz <= shape.radius(); dz++) {
                if (shape.isInterior(dx, dz) && level.random.nextInt(3) != 0) {
                    cursor.set(worldPosition.getX() + dx, worldPosition.getY() + shape.height(),
                            worldPosition.getZ() + dz);
                    level.destroyBlock(cursor, false);
                }
            }
        }
    }

    @Override
    public void destroy() {
        super.destroy();
        if (isController() && level instanceof ServerLevel server && getShape() != null) {
            dumpAccident(server, Vec3.atCenterOf(worldPosition.above(getShape().height() / 2)), ventPos());
        }
    }

    private double gasVolume() {
        return Math.max(0.5D, (tank.getCapacity() - tank.getFluidAmount())
                / (double) FluidTankBlockEntity.getCapacityMultiplier());
    }

    public void charge(double kPa) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat == null || vat.level == null || !vat.closed || vat.breakFlow >= LARGE_BREAK_FLOW) {
            return;
        }
        vat.chargedAt = vat.level.getGameTime();
        double next = Mth.clamp(kPa, HeatTuning.AMBIENT_PRESSURE, HeatTuning.PRESSURISER_MAX_PRESSURE);
        if (next > vat.pressure) {
            vat.pressure = next;
        }
    }

    public void relieve(double kPa) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat == null || vat.pressure <= kPa) {
            return;
        }
        vat.pressure = Math.max(kPa, HeatTuning.AMBIENT_PRESSURE);
    }

    private void boilOff(ServerLevel level, double capacity) {
        double boilingPoint = getBoilingPoint();
        boilingPower = relieving ? boilingPower : 0.0D;
        if (closed || !holdsWater() || temperature <= boilingPoint) {
            return;
        }
        int vaporised = Math.min(tank.getFluidAmount(), TankHeat.affordableVaporisation(temperature, capacity,
                HeatTuning.TANK_LATENT_HEAT, boilingPoint));
        if (vaporised <= 0) {
            return;
        }
        boilingPower += vaporised * HeatTuning.TANK_LATENT_HEAT / ReactorTuning.BOIL_INTERVAL;
        double after = TankHeat.spendLatent(temperature, capacity, vaporised, HeatTuning.TANK_LATENT_HEAT,
                boilingPoint);
        tank.drain(vaporised, FluidAction.EXECUTE);
        temperature = tank.isEmpty() ? HeatTuning.AMBIENT_TEMPERATURE : after;

        SteelVatStructure.Shape shape = getShape();
        double surface = shape.surfaceY(fill());
        for (int i = 0; i < ReactorTuning.BOIL_PARTICLES; i++) {
            int dx = level.random.nextInt(2 * radius + 1) - radius;
            int reach = Math.min(radius, 2 * radius - bevel - Math.abs(dx));
            int dz = level.random.nextInt(2 * reach + 1) - reach;
            level.sendParticles(StaParticles.STEAM.get(), worldPosition.getX() + dx + level.random.nextDouble(),
                    surface, worldPosition.getZ() + dz + level.random.nextDouble(), 1, 0.2D, 0.25D, 0.2D, 0.02D);
        }
    }

    private static double heatCapacity(int amount) {
        return TankHeat.capacity(amount, 0, HeatTuning.TANK_LIQUID_SPECIFIC_HEAT, HeatTuning.TANK_STEAM_SPECIFIC_HEAT);
    }

    private boolean holdsWater() {
        return !tank.isEmpty() && tank.getFluid().getFluid().isSame(Fluids.WATER);
    }

    public float fill() {
        return tank.getCapacity() <= 0 ? 0.0F : Math.min(1.0F, tank.getFluidAmount() / (float) tank.getCapacity());
    }

    public double getTemperature() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? HeatTuning.AMBIENT_TEMPERATURE : vat.temperature;
    }

    public void setTemperature(double kelvin) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat != null) {
            vat.temperature = Mth.clamp(kelvin, HeatTuning.AMBIENT_TEMPERATURE, HeatTuning.MAX_TEMPERATURE);
            vat.notifyUpdate();
        }
    }

    public double getBoilingPoint() {
        return WaterPhysics.boilingPointKelvin(getPressure());
    }

    public double getPressure() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? HeatTuning.AMBIENT_PRESSURE : vat.pressure;
    }

    public ReactorCore.Snapshot getCore() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null ? ReactorCore.Snapshot.IDLE : vat.core;
    }

    public double getHeatingRate() {
        SteelVatBlockEntity vat = getControllerBE();
        double capacity = vat == null ? 0.0D : heatCapacity(vat.tank.getFluidAmount());
        return capacity <= 0.0D ? 0.0D : vat.coreHeat / capacity * 20.0D;
    }

    public double getCoolantLevel() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat == null || !vat.holdsWater() ? 0.0D : vat.fill();
    }

    public boolean isSealed() {
        SteelVatBlockEntity vat = getControllerBE();
        return vat != null && vat.closed;
    }

    public boolean isFormed() {
        return controller != null;
    }

    public void lidLifted() {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat != null && level != null) {
            vat.lidLiftedAt = level.getGameTime();
        }
    }

    public boolean isLooseLid() {
        return looseLid && controller == null;
    }

    public boolean isController() {
        return worldPosition.equals(controller);
    }

    public SteelVatBlockEntity getControllerBE() {
        if (controller == null || level == null) {
            return null;
        }
        if (isController()) {
            return this;
        }
        if (!level.isLoaded(controller)) {
            return null;
        }
        SteelVatBlockEntity vat = SteelVatStructure.vatAt(level, controller);
        return vat != null && vat.isController() ? vat : null;
    }

    public SteelVatStructure.Shape getShape() {
        return controller == null ? null : new SteelVatStructure.Shape(controller, radius, bevel, height, closed);
    }

    public SteelVatStructure.Port getPort() {
        SteelVatStructure.Shape shape = getShape();
        SteelVatBlockEntity vat = getControllerBE();
        return shape == null || vat == null ? SteelVatStructure.Port.NONE : vat.nozzles.portAt(shape, worldPosition);
    }

    private IFluidHandler getPortHandler() {
        return switch (getPort()) {
            case INPUT -> inputPort;
            case OUTPUT -> outputPort;
            case NONE -> null;
        };
    }

    public SmartFluidTank getTank() {
        return tank;
    }

    public int getRadius() {
        return radius;
    }

    public int getBevel() {
        return bevel;
    }

    public int getHeight() {
        return height;
    }

    @Override
    protected AABB createRenderBoundingBox() {
        if (!isController()) {
            return super.createRenderBoundingBox();
        }
        int reach = radius + 1;
        return super.createRenderBoundingBox().inflate(reach, 0, reach).expandTowards(0, getShape().layers() - 1, 0);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        SteelVatBlockEntity vat = getControllerBE();
        if (vat == null) {
            return false;
        }
        StaGoggles.header(tooltip, "reactor_vat");
        StaGoggles.stat(tooltip, "temperature", ChatFormatting.AQUA, "temperature_boils_at",
                StaGoggles.celsius(vat.temperature), StaGoggles.celsius(getBoilingPoint()));
        StaGoggles.stat(tooltip, "pressure", StaGoggles.pressureColor(vat.pressure, HeatTuning.TANK_MAX_PRESSURE),
                "pressure_of", StaGoggles.whole(vat.pressure), StaGoggles.whole(HeatTuning.PRESSURISER_MAX_PRESSURE));
        double capacity = heatCapacity(vat.tank.getFluidAmount());
        if (vat.core.active() || vat.fissionRatio > 1.0E-3D) {
            StaGoggles.stat(tooltip, "core", ChatFormatting.GOLD, "core_heating",
                    StaGoggles.number(capacity > 0.0D ? vat.coreHeat / capacity * 20.0D : 0.0D));
            StaGoggles.stat(tooltip, "fission", vat.reactivityShown >= 1.0D ? ChatFormatting.RED : ChatFormatting.AQUA,
                    "fission_of", StaGoggles.whole(vat.fissionRatio * 100.0D),
                    StaGoggles.number(vat.reactivityShown * 100.0D));
            double reactivity = moderation(vat.temperature);
            if (reactivity < 1.0D && !vat.emergency) {
                StaGoggles.note(tooltip, ChatFormatting.YELLOW, "core_throttled",
                        StaGoggles.whole(Math.max(0.0D, reactivity) * 100.0D));
            }
        } else {
            StaGoggles.stat(tooltip, "core", ChatFormatting.GRAY, "core_idle");
        }
        if (vat.decayRatio > 1.0E-3D) {
            StaGoggles.stat(tooltip, "decay_heat", ChatFormatting.GOLD, "decay_heat_of",
                    StaGoggles.number(vat.decayRatio * 100.0D));
        }
        if (vat.peakFuelK > HeatTuning.AMBIENT_TEMPERATURE + 50.0D) {
            ChatFormatting hot = vat.peakCladK >= MeltdownTuning.CLAD_BURST_K ? ChatFormatting.RED
                    : vat.peakCladK >= MeltdownTuning.RECOVERED_K ? ChatFormatting.GOLD : ChatFormatting.AQUA;
            StaGoggles.stat(tooltip, "fuel", hot, "fuel_clad", StaGoggles.celsius(vat.peakFuelK),
                    StaGoggles.celsius(vat.peakCladK));
        }
        if (vat.runaway) {
            StaGoggles.note(tooltip, ChatFormatting.RED, "core_runaway", StaGoggles.number(vat.periodShown));
        }
        if (vat.breachedRods > 0 || vat.meltedRods > 0) {
            StaGoggles.note(tooltip, ChatFormatting.RED, "core_damage", vat.breachedRods, vat.meltedRods);
        }
        if (vat.hydrogen > 1.0D) {
            StaGoggles.note(tooltip, ChatFormatting.RED, "vat_hydrogen", StaGoggles.whole(vat.hydrogen));
        }
        if (vat.relieving) {
            StaGoggles.note(tooltip, ChatFormatting.RED, "relief_lifting");
        }
        if (!vat.closed) {
            StaGoggles.note(tooltip, ChatFormatting.GOLD, "vat_open");
        }
        if (vat.loopVolume > 0) {
            boolean full = vat.loopWater >= vat.loopVolume;
            StaGoggles.stat(tooltip, "primary_loop", full ? ChatFormatting.GOLD : ChatFormatting.YELLOW,
                    full ? "primary_loop_flowing" : "primary_loop_filling", vat.loopFlowing,
                    StaGoggles.whole(vat.loopWater), StaGoggles.whole(vat.loopVolume));
            if (vat.loopFlow > 0.0D) {
                StaGoggles.stat(tooltip, "primary_flow", ChatFormatting.AQUA, "primary_flow_legs",
                        StaGoggles.whole(vat.loopFlow), StaGoggles.celsius(vat.temperature),
                        StaGoggles.celsius(vat.coldLegKelvin));
            } else {
                StaGoggles.note(tooltip, ChatFormatting.RED, "primary_loop_no_pump");
            }
        }
        if (vat.holdsWater() && vat.temperature >= getBoilingPoint() - 0.05D) {
            StaGoggles.note(tooltip, ChatFormatting.GOLD, "boiling");
        }
        containedFluidTooltip(tooltip, isPlayerSneaking, vat.tank);
        return true;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (level != null && level.isClientSide) {
            CherenkovClient.dropReactor(worldPosition);
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (controller != null) {
            StaNbt.putRelative(tag, KEY_CONTROLLER, worldPosition, controller);
            tag.putInt(KEY_RADIUS, radius);
            tag.putInt(KEY_BEVEL, bevel);
            tag.putInt(KEY_HEIGHT, height);
            tag.putBoolean(KEY_CLOSED, closed);
        }
        tag.put(KEY_TANK, tank.writeToNBT(registries, new CompoundTag()));
        if (looseLid) {
            tag.putBoolean(KEY_LOOSE_LID, true);
        }
        if (isController()) {
            tag.putDouble(KEY_TEMPERATURE, temperature);
            tag.putDouble(KEY_PRESSURE, pressure);
            tag.putInt(KEY_LOOP_WATER, loopWater);
            tag.putString(KEY_GLOW_MODE, glowMode.name());
            if (!nozzles.isEmpty()) {
                tag.put(KEY_NOZZLES, nozzles.write());
            }
            CompoundTag physics = new CompoundTag();
            kinetics.write(physics);
            if (!physics.isEmpty()) {
                tag.put(KEY_KINETICS, physics);
            }
            tag.putDouble(KEY_HYDROGEN, hydrogen);
            tag.putDouble(KEY_RETAINED, retainedShort);
            tag.putDouble(KEY_PENDING, pendingShort);
            tag.putDouble(KEY_RETAINED_LONG, retainedLong);
            tag.putDouble(KEY_PENDING_LONG, pendingLong);
            tag.putBoolean(KEY_STUCK, stuckOpen);
            tag.putString(KEY_RELIEF_FAULT, reliefFault.name());
            tag.putDouble(KEY_BREAK_FLOW, breakFlow);
            tag.putInt(KEY_UNCOVERED, uncoveredRods);
            tag.putInt(KEY_BREACHED, breachedRods);
            tag.putInt(KEY_MELTED, meltedRods);
            tag.putBoolean(KEY_EMERGENCY, emergency);
            tag.putBoolean(KEY_RELIEVING, relieving);
            tag.putDouble(KEY_PEAK_FUEL, peakFuelK);
            tag.putDouble(KEY_PEAK_CLAD, peakCladK);
            if (clientPacket) {
                tag.putDouble(KEY_FISSION, fissionRatio);
                tag.putDouble(KEY_DECAY, decayRatio);
                tag.putDouble(KEY_REACTIVITY, reactivityShown);
                tag.putDouble(KEY_PERIOD, Double.isFinite(periodShown) ? periodShown : 0.0D);
                tag.putBoolean(KEY_RUNAWAY, runaway);
                tag.putDouble(KEY_HEAT, coreHeat);
                tag.putInt(KEY_RODS, rodCount);
            }
            if (clientPacket) {
                tag.putInt(KEY_LOOP_VOLUME, loopVolume);
                tag.putInt(KEY_LOOP_FLOWING, loopFlowing);
                tag.putDouble(KEY_LOOP_FLOW, loopFlow);
                tag.putDouble(KEY_COLD_LEG, coldLegKelvin);
            }
            syncedPressure = pressure;
            syncedTemperature = temperature;
            if (clientPacket) {
                core.write(tag);
                if (glowMode != GlowMode.AUTO) {
                    CompoundTag shown = new CompoundTag();
                    glow.write(shown);
                    tag.put(KEY_GLOW, shown);
                }
                if (glow.active() && ignitedAt != Long.MIN_VALUE) {
                    tag.putLong(KEY_IGNITED, ignitedAt);
                }
            }
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        SteelVatStructure.Shape before = getShape();
        looseLid = tag.getBoolean(KEY_LOOSE_LID);
        controller = looseLid ? null : StaNbt.getRelative(tag, KEY_CONTROLLER, worldPosition);
        radius = controller == null ? 0 : tag.getInt(KEY_RADIUS);
        bevel = controller == null ? 0 : tag.contains(KEY_BEVEL) ? tag.getInt(KEY_BEVEL) : radius;
        height = controller == null ? 0 : tag.getInt(KEY_HEIGHT);
        closed = controller != null && tag.getBoolean(KEY_CLOSED);
        tank.readFromNBT(registries, tag.getCompound(KEY_TANK));
        knownAmount = tank.getFluidAmount();
        SteelVatStructure.Shape shape = getShape();
        tank.setCapacity(isController() ? shape.interiorBlocks() * FluidTankBlockEntity.getCapacityMultiplier() : 0);
        temperature = tag.contains(KEY_TEMPERATURE) ? tag.getDouble(KEY_TEMPERATURE) : HeatTuning.AMBIENT_TEMPERATURE;
        syncedTemperature = temperature;
        pressure = tag.contains(KEY_PRESSURE) ? Mth.clamp(tag.getDouble(KEY_PRESSURE), HeatTuning.AMBIENT_PRESSURE,
                HeatTuning.PRESSURISER_MAX_PRESSURE) : HeatTuning.AMBIENT_PRESSURE;
        loopWater = Math.max(0, tag.getInt(KEY_LOOP_WATER));
        glowMode = readGlowMode(tag.getString(KEY_GLOW_MODE));
        nozzles.read(tag.getCompound(KEY_NOZZLES));
        if (isController()) {
            kinetics.read(tag.getCompound(KEY_KINETICS));
            hydrogen = tag.getDouble(KEY_HYDROGEN);
            retainedShort = tag.getDouble(KEY_RETAINED);
            pendingShort = tag.getDouble(KEY_PENDING);
            retainedLong = tag.getDouble(KEY_RETAINED_LONG);
            pendingLong = tag.getDouble(KEY_PENDING_LONG);
            stuckOpen = tag.getBoolean(KEY_STUCK);
            reliefFault = readReliefFault(tag.getString(KEY_RELIEF_FAULT));
            breakFlow = tag.getDouble(KEY_BREAK_FLOW);
            uncoveredRods = tag.getInt(KEY_UNCOVERED);
            breachedRods = tag.getInt(KEY_BREACHED);
            meltedRods = tag.getInt(KEY_MELTED);
            emergency = tag.getBoolean(KEY_EMERGENCY);
            relieving = tag.getBoolean(KEY_RELIEVING);
            peakFuelK = tag.contains(KEY_PEAK_FUEL) ? tag.getDouble(KEY_PEAK_FUEL) : HeatTuning.AMBIENT_TEMPERATURE;
            peakCladK = tag.contains(KEY_PEAK_CLAD) ? tag.getDouble(KEY_PEAK_CLAD) : HeatTuning.AMBIENT_TEMPERATURE;
        }
        if (clientPacket) {
            fissionRatio = tag.getDouble(KEY_FISSION);
            decayRatio = tag.getDouble(KEY_DECAY);
            reactivityShown = tag.getDouble(KEY_REACTIVITY);
            double period = tag.getDouble(KEY_PERIOD);
            periodShown = period == 0.0D ? Double.POSITIVE_INFINITY : period;
            runaway = tag.getBoolean(KEY_RUNAWAY);
            coreHeat = tag.getDouble(KEY_HEAT);
            rodCount = tag.getInt(KEY_RODS);
        }
        if (clientPacket) {
            loopVolume = tag.getInt(KEY_LOOP_VOLUME);
            loopFlowing = tag.getInt(KEY_LOOP_FLOWING);
            loopFlow = tag.getDouble(KEY_LOOP_FLOW);
            coldLegKelvin = tag.contains(KEY_COLD_LEG) ? tag.getDouble(KEY_COLD_LEG) : HeatTuning.AMBIENT_TEMPERATURE;
        }
        invalidateRenderBoundingBox();

        if (clientPacket) {
            core = ReactorCore.Snapshot.read(tag);
            glow = tag.contains(KEY_GLOW) ? ReactorCore.Snapshot.read(tag.getCompound(KEY_GLOW)) : core;
            ignitedAt = tag.contains(KEY_IGNITED) ? tag.getLong(KEY_IGNITED) : Long.MIN_VALUE;
            if (level != null && level.isClientSide) {
                if (isController() && glow.active()) {
                    CherenkovClient.trackReactor(worldPosition, shape, glow, ignitedAt);
                } else {
                    CherenkovClient.idleReactor(worldPosition);
                }
            }
        }
        if (clientPacket && level != null && !Objects.equals(before, shape)) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
        }
    }

    private static ReliefFault readReliefFault(String name) {
        for (ReliefFault fault : ReliefFault.values()) {
            if (fault.name().equals(name)) {
                return fault;
            }
        }
        return ReliefFault.NONE;
    }

    private static GlowMode readGlowMode(String name) {
        for (GlowMode mode : GlowMode.values()) {
            if (mode.name().equals(name)) {
                return mode;
            }
        }
        return GlowMode.AUTO;
    }

    private class PortHandler implements IFluidHandler {

        private final boolean input;

        PortHandler(boolean input) {
            this.input = input;
        }

        private IFluidHandler vatTank() {
            SteelVatBlockEntity vat = getControllerBE();
            return vat == null ? null : vat.tank;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            IFluidHandler handler = vatTank();
            return handler == null ? FluidStack.EMPTY : handler.getFluidInTank(0);
        }

        @Override
        public int getTankCapacity(int tank) {
            IFluidHandler handler = vatTank();
            return handler == null ? 0 : handler.getTankCapacity(0);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            IFluidHandler handler = vatTank();
            return input && handler != null && handler.isFluidValid(0, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            IFluidHandler handler = vatTank();
            return input && handler != null ? handler.fill(resource, action) : 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            IFluidHandler handler = vatTank();
            return !input && handler != null ? handler.drain(resource, action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            IFluidHandler handler = vatTank();
            return !input && handler != null ? handler.drain(maxDrain, action) : FluidStack.EMPTY;
        }
    }
}
