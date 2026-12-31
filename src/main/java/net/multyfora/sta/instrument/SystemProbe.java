package net.multyfora.sta.instrument;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;

import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.multyfora.sta.piston.SmartPistonBlockEntity;
import net.multyfora.sta.accumulator.AccumulatorBlockEntity;
import net.multyfora.sta.fuel.FuelRodBlockEntity;
import net.multyfora.sta.pump.IndustrialPumpBlockEntity;
import net.multyfora.sta.reactor.ControlRodBlock;
import net.multyfora.sta.reactor.ControlRodGuideBlock;
import net.multyfora.sta.vat.SteelVatBlock;
import net.multyfora.sta.reactor.MovingControlRods;
import net.multyfora.sta.vat.SteelVatStructure;
import net.multyfora.sta.condenser.CondenserBlockEntity;
import net.multyfora.sta.generator.GeneratorBlockEntity;
import net.multyfora.sta.generator.GeneratorTuning;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.heat.WaterPhysics;
import net.multyfora.sta.pipe.ReinforcedFluidPipeBlockEntity;
import net.multyfora.sta.pressuriser.PressuriserBlockEntity;
import net.multyfora.sta.reactor.HeatPipeNetwork;
import net.multyfora.sta.reactor.MeltdownTuning;
import net.multyfora.sta.reactor.ReactorTuning;
import net.multyfora.sta.reactor.HydrogenClouds;
import net.multyfora.sta.reactor.corium.CoriumBlockEntity;
import net.multyfora.sta.radiation.RadiationExposure;
import net.multyfora.sta.tank.ReinforcedTankBlockEntity;
import net.multyfora.sta.tower.CoolingTowerBlockEntity;
import net.multyfora.sta.tower.CoolingTowerTuning;
import net.multyfora.sta.tower.DraftSite;
import net.multyfora.sta.turbine.TurbineComponent;
import net.multyfora.sta.turbine.TurbineSize;
import net.multyfora.sta.turbine.TurbineSteamChestBlockEntity;
import net.multyfora.sta.turbine.TurbineTuning;
import net.multyfora.sta.turbine.TurbineView;
import net.multyfora.sta.vat.SteelVatBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class SystemProbe {

    private static final double MAX_TEMPERATURE_C = 400.0D;
    private static final double FUEL_MAX_C = 2800.0D;
    private static final int TOWER_SEARCH = 48;
    private static final double HIGH_DOSE_GRAY_PER_HOUR = 1.0E-3D;
    private static final int SMART_PISTON_MAX_STEPS = 1024;

    private SystemProbe() {
    }

    public static final class Memory {
        private long tick = Long.MIN_VALUE;
        private double energy;
        private double flow;
    }

    public static boolean measurable(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(source(level, pos));
        BlockState state = level.getBlockState(source(level, pos));
        Block block = state.getBlock();
        return block instanceof ControlRodGuideBlock || block instanceof ControlRodBlock
                || be instanceof FuelRodBlockEntity
                || be instanceof SteelVatBlockEntity || be instanceof ReinforcedTankBlockEntity
                || be instanceof TurbineComponent || be instanceof PressuriserBlockEntity
                || be instanceof CondenserBlockEntity || be instanceof CoolingTowerBlockEntity
                || be instanceof GeneratorBlockEntity || be instanceof AccumulatorBlockEntity
                || be instanceof ReinforcedFluidPipeBlockEntity || be instanceof SmartPistonBlockEntity
                || pump(be);
    }

    @Nullable
    public static SystemReading probe(Level level, BlockPos pos, BlockPos link, Memory memory) {
        SystemReading reading = probe(level, pos, memory);
        if (reading != null || !(level instanceof ServerLevel server) || level.getBlockState(pos).isAir()) {
            return reading;
        }
        return area(server, link);
    }

    @Nullable
    public static SystemReading probe(Level level, BlockPos pos, Memory memory) {
        BlockPos at = source(level, pos);
        BlockState state = level.getBlockState(at);
        if (rodColumn(state)) {
            return controlRod(level, at);
        }
        BlockEntity be = level.getBlockEntity(at);
        if (be instanceof FuelRodBlockEntity rod) {
            return fuelRod(rod);
        }
        if (be instanceof CoriumBlockEntity corium) {
            return corium(corium);
        }
        if (be instanceof TurbineComponent component && !(be instanceof TurbineSteamChestBlockEntity)) {
            BlockPos controller = component.controllerPos();
            be = controller == null ? null : level.getBlockEntity(controller);
        }
        if (be instanceof SteelVatBlockEntity vat) {
            return reactor(level, vat.getControllerBE());
        }
        if (be instanceof ReinforcedTankBlockEntity tank) {
            return vessel(level, tank.vessel(), memory);
        }
        if (be instanceof TurbineSteamChestBlockEntity chest) {
            return turbine(chest);
        }
        if (be instanceof PressuriserBlockEntity pressuriser) {
            return pressuriser(pressuriser);
        }
        if (be instanceof CondenserBlockEntity condenser) {
            return condenser(condenser.controller());
        }
        if (be instanceof CoolingTowerBlockEntity tower) {
            return tower(level, tower);
        }
        if (be instanceof GeneratorBlockEntity generator) {
            return generator(generator.driver());
        }
        if (be instanceof AccumulatorBlockEntity accumulator) {
            return accumulator(level, accumulator.getControllerBE(), memory);
        }
        if (be instanceof ReinforcedFluidPipeBlockEntity pipe) {
            return pipe(pipe);
        }
        if (be instanceof SmartPistonBlockEntity piston) {
            return piston(piston);
        }
        if (pump(be)) {
            return pump((KineticBlockEntity) be);
        }
        return null;
    }

    private static SystemReading area(ServerLevel level, BlockPos link) {
        double fraction = HydrogenClouds.fractionAt(level, link);
        for (Direction direction : Direction.values()) {
            fraction = Math.max(fraction, HydrogenClouds.fractionAt(level, link.relative(direction)));
        }
        double dose = RadiationExposure.dosePerHourAt(level, Vec3.atCenterOf(link));
        boolean burnable = fraction >= MeltdownTuning.HYDROGEN_FLAMMABLE;
        boolean detonable = fraction >= MeltdownTuning.HYDROGEN_DETONATION;
        boolean hot = dose >= HIGH_DOSE_GRAY_PER_HOUR;
        return SystemReading.builder(SystemKind.AREA)
                .value(Channel.AIR_HYDROGEN, fraction * 100.0D, 20.0D)
                .value(Channel.FALLOUT_DOSE, dose, ceiling(dose, 1.0E-3D, 1.0E-3D))
                .alarm(Alarm.HYDROGEN_DETONABLE, detonable)
                .alarm(Alarm.HYDROGEN_BURNABLE, burnable)
                .alarm(Alarm.HIGH_RADIATION, hot)
                .alarm(Alarm.AIR_CLEAR, !burnable && !hot)
                .build();
    }

    private static SystemReading corium(CoriumBlockEntity corium) {
        double kelvin = corium.getKelvin();
        boolean molten = kelvin >= MeltdownTuning.CORIUM_SOLIDUS_K;
        boolean hot = !molten && kelvin >= MeltdownTuning.CORIUM_HOT_K;
        double decay = corium.getMass() > 0.0D
                ? corium.getDecayHeat() / (corium.getMass() * ReactorTuning.ROD_POWER) : 0.0D;
        return SystemReading.builder(SystemKind.CORIUM)
                .value(Channel.TEMPERATURE, celsius(kelvin), FUEL_MAX_C)
                .value(Channel.CORIUM_MASS, corium.getMass(), ceiling(corium.getMass(), 4.0D, 4.0D))
                .value(Channel.DECAY_HEAT, decay * 100.0D, 10.0D)
                .alarm(Alarm.CORIUM_MOLTEN, molten)
                .alarm(Alarm.CORIUM_HOT, hot)
                .alarm(Alarm.CORIUM_COLD, !molten && !hot)
                .build();
    }

    private static BlockPos source(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof IProxyHoveringInformation proxy) {
            return proxy.getInformationSource(level, pos, state);
        }
        return pos;
    }

    private static double celsius(double kelvin) {
        return kelvin - WaterPhysics.ZERO_CELSIUS;
    }

    private static double ceiling(double value, double step, double floor) {
        return Math.max(floor, Math.ceil(value * 1.25D / step) * step);
    }

    @Nullable
    private static boolean pump(@Nullable BlockEntity be) {
        return be instanceof IndustrialPumpBlockEntity || be instanceof PumpBlockEntity;
    }

    private static SystemReading pump(KineticBlockEntity pump) {
        float speed = Math.abs(pump.getSpeed());
        return SystemReading.builder(SystemKind.PUMP)
                .value(Channel.SPEED, speed, 256.0D)
                .alarm(Alarm.PUMP_STOPPED, speed == 0.0F)
                .alarm(Alarm.OVERSTRESSED, pump.isOverStressed())
                .alarm(Alarm.PUMPING, speed != 0.0F && !pump.isOverStressed())
                .build();
    }

    private static final int ROD_SEARCH = 64;

    private static boolean rodColumn(BlockState state) {
        return state.getBlock() instanceof ControlRodGuideBlock || state.getBlock() instanceof ControlRodBlock
                || state.isAir() || AllBlocks.PISTON_EXTENSION_POLE.has(state)
                || AllBlocks.MECHANICAL_PISTON_HEAD.has(state);
    }

    @Nullable
    private static SystemReading controlRod(Level level, BlockPos at) {
        BlockPos.MutableBlockPos cursor = at.mutable();
        Block target = level.getBlockState(at).getBlock();
        boolean direct = target instanceof ControlRodBlock || target instanceof ControlRodGuideBlock;
        BlockPos guide = null;
        BlockPos floor = null;
        for (int i = 0; i <= ROD_SEARCH && level.isLoaded(cursor); i++, cursor.move(0, -1, 0)) {
            Block block = level.getBlockState(cursor).getBlock();
            if (block instanceof ControlRodGuideBlock) {
                guide = cursor.immutable();
            } else if (block instanceof SteelVatBlock) {
                floor = cursor.immutable();
                if (guide == null && direct && level.getBlockEntity(cursor) instanceof SteelVatBlockEntity part) {
                    SteelVatStructure.Shape shape = part.getShape();
                    if (shape != null && shape.center().getY() == floor.getY()
                            && shape.isInterior(at.getX() - shape.center().getX(), at.getZ() - shape.center().getZ())) {
                        guide = floor.above(shape.height());
                    }
                }
                break;
            }
        }
        if (guide == null || floor == null || guide.getY() <= floor.getY() + 1) {
            return direct ? rodReading(0.0D) : null;
        }
        int cells = guide.getY() - floor.getY() - 1;
        MovingControlRods moving = MovingControlRods.within(level,
                new AABB(floor).minmax(new AABB(guide)).expandTowards(0.0D, ROD_SEARCH, 0.0D));
        double rodded = 0.0D;
        for (int y = floor.getY() + 1; y < guide.getY(); y++) {
            cursor.set(guide.getX(), y, guide.getZ());
            rodded += level.getBlockState(cursor).getBlock() instanceof ControlRodBlock ? 1.0D : moving.at(cursor);
        }
        return rodReading(rodded / cells);
    }

    private static SystemReading rodReading(double insertion) {
        return SystemReading.builder(SystemKind.CONTROL_ROD)
                .value(Channel.ROD_INSERTION, insertion * 100.0D, 100.0D)
                .alarm(Alarm.RODS_OUT, insertion < 0.05D)
                .alarm(Alarm.RODS_IN, insertion >= 0.95D)
                .build();
    }
    
    private static SystemReading piston(SmartPistonBlockEntity piston) {
        int pressure = piston.getCurrentValue();
        double maxPressure = piston.getMaxValue();
        double pistonExtensionPercent = 100 * ((double) piston.getSteps() / SMART_PISTON_MAX_STEPS);

        return SystemReading.builder(SystemKind.SMART_PISTON)
                .value(Channel.PRESSURE, pressure, maxPressure)
                .value(Channel.PISTON_EXTENSION, pistonExtensionPercent, 100)
                .alarm(Alarm.HIGH_PRESSURE, pressure >= maxPressure * 0.9D)
                .build();
    }

    private static SystemReading fuelRod(FuelRodBlockEntity rod) {
        Float enrichment = rod.getEnrichment();
        double burnup = rod.getBurnup();
        return SystemReading.builder(SystemKind.FUEL_ROD)
                .value(Channel.FUEL_BURNUP, burnup * 100.0D, 100.0D)
                .value(Channel.ENRICHMENT, enrichment == null ? ReactorTuning.REFERENCE_ENRICHMENT : enrichment, 100.0D)
                .alarm(Alarm.FUEL_SPENT, burnup >= 0.9D)
                .alarm(Alarm.FUEL_OK, burnup < 0.9D)
                .build();
    }

    private record CoreSurvey(double insertion, double burnup, boolean channels) {
    }

    private static CoreSurvey survey(Level level, SteelVatStructure.Shape shape) {
        BlockPos center = shape.center();
        int radius = shape.radius();
        MovingControlRods moving = MovingControlRods.within(level,
                shape.bounds().expandTowards(0.0D, ROD_SEARCH, 0.0D));
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        double rodded = 0.0D;
        int channelCells = 0;
        double burnup = 0.0D;
        int rods = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!shape.isInterior(dx, dz)) {
                    continue;
                }
                boolean fuelled = false;
                double column = 0.0D;
                int cells = 0;
                for (int y = center.getY() + 1; y < center.getY() + shape.height(); y++) {
                    cursor.set(center.getX() + dx, y, center.getZ() + dz);
                    if (level.getBlockEntity(cursor) instanceof FuelRodBlockEntity rod) {
                        fuelled = true;
                        burnup += rod.getBurnup();
                        rods++;
                        continue;
                    }
                    cells++;
                    column += level.getBlockState(cursor).getBlock() instanceof ControlRodBlock ? 1.0D
                            : moving.at(cursor);
                }
                cursor.set(center.getX() + dx, center.getY() + shape.height(), center.getZ() + dz);
                Block lid = level.getBlockState(cursor).getBlock();
                if (!fuelled && (column > 0.0D || lid instanceof ControlRodGuideBlock
                        || lid instanceof ControlRodBlock || moving.plugs(cursor))) {
                    rodded += column;
                    channelCells += cells;
                }
            }
        }
        return new CoreSurvey(channelCells == 0 ? 0.0D : rodded / channelCells, rods == 0 ? 0.0D : burnup / rods,
                channelCells > 0);
    }

    private static SystemReading reactor(Level level, @Nullable SteelVatBlockEntity vat) {
        if (vat == null || vat.getShape() == null) {
            return null;
        }
        CoreSurvey core = survey(level, vat.getShape());
        double kelvin = vat.getTemperature();
        double pressure = vat.getPressure();
        double boiling = vat.getBoilingPoint();
        boolean active = vat.getCore().active() || vat.getFissionRatio() > 1.0E-3D;
        boolean runaway = vat.isSupercritical() || vat.getReactivity() >= 1.0D;
        double throttle = active ? Math.max(0.0D, ReactorTuning.reactivity(kelvin)) : 0.0D;
        double coolant = vat.getCoolantLevel();
        int volume = vat.getLoopVolume();
        double flow = vat.getLoopFlow();
        double period = vat.getPeriod();
        double fuel = vat.getPeakFuelTemperature();
        double clad = vat.getPeakCladdingTemperature();
        return SystemReading.builder(SystemKind.REACTOR)
                .value(Channel.CORE_TEMPERATURE, celsius(kelvin), MAX_TEMPERATURE_C)
                .value(Channel.PRESSURE, pressure, MeltdownTuning.VAT_RUPTURE_KPA)
                .value(Channel.CORE_HEATING, vat.getHeatingRate(), ceiling(vat.getHeatingRate(), 5.0D, 5.0D))
                .value(Channel.REACTIVITY, vat.getReactivity() * 100.0D, 100.0D)
                .value(Channel.ROD_INSERTION, core.insertion() * 100.0D, 100.0D)
                .value(Channel.FUEL_BURNUP, core.burnup() * 100.0D, 100.0D)
                .value(Channel.COOLANT_LEVEL, coolant * 100.0D, 100.0D)
                .value(Channel.PRIMARY_FLOW, flow, ceiling(flow, 1024.0D, 1024.0D))
                .value(Channel.HOT_LEG, celsius(kelvin), MAX_TEMPERATURE_C)
                .value(Channel.COLD_LEG, celsius(vat.getColdLegTemperature()), MAX_TEMPERATURE_C)
                .value(Channel.LOOP_FILL, volume > 0 ? 100.0D * vat.getLoopWater() / volume : 0.0D, 100.0D)
                .value(Channel.FUEL_COLUMNS, vat.getCore().columns().size(),
                        Math.max(1, vat.getCore().columns().size()))
                .value(Channel.MELTDOWN, vat.getCoreDamage() * 100.0D, 100.0D)
                .value(Channel.FISSION_POWER, vat.getFissionRatio() * 100.0D,
                        ceiling(vat.getFissionRatio() * 100.0D, 100.0D, 100.0D))
                .value(Channel.DECAY_HEAT, vat.getDecayRatio() * 100.0D, 10.0D)
                .value(Channel.FUEL_TEMPERATURE, celsius(fuel), FUEL_MAX_C)
                .value(Channel.CLADDING_TEMPERATURE, celsius(clad), FUEL_MAX_C)
                .value(Channel.REACTOR_PERIOD, Double.isFinite(period) && period > 0.0D ? Math.min(period, 999.0D)
                        : 999.0D, 120.0D)
                .value(Channel.VESSEL_HYDROGEN, vat.getHydrogen(), ceiling(vat.getHydrogen(), 1000.0D, 1000.0D))
                .alarm(Alarm.CORE_RUNAWAY, runaway)
                .alarm(Alarm.CORE_DAMAGE, vat.getBreachedRods() > 0 || vat.getMeltedRods() > 0)
                .alarm(Alarm.CORE_UNCOVERED, vat.getUncoveredRods() > 0)
                .alarm(Alarm.RELIEF_OPEN, vat.isRelieving())
                .alarm(Alarm.RELIEF_STUCK, vat.isReliefStuck())
                .alarm(Alarm.COOLANT_LEAK, vat.getBreakFlow() > 0.0D && coolant > 0.0D)
                .alarm(Alarm.HYDROGEN, vat.getHydrogen() > 1.0D)
                .alarm(Alarm.FUEL_HOT, clad >= MeltdownTuning.RECOVERED_K)
                .alarm(Alarm.HIGH_PRESSURE, pressure >= MeltdownTuning.VAT_RELIEF_KPA * 0.95D)
                .alarm(Alarm.LOW_COOLANT, coolant < 0.25D || active && coolant < 0.5D)
                .alarm(Alarm.NO_PRIMARY_FLOW, volume > 0 && flow <= 0.0D)
                .alarm(Alarm.CORE_THROTTLED, active && !runaway && throttle < 1.0D)
                .alarm(Alarm.BOILING, coolant > 0.0D && kelvin >= boiling - 0.05D)
                .alarm(Alarm.VAT_OPEN, !vat.isSealed())
                .alarm(Alarm.FUEL_SPENT, core.burnup() >= 0.9D)
                .alarm(Alarm.RODS_OUT, core.channels() && core.insertion() < 0.05D)
                .alarm(Alarm.CORE_CRITICAL, active)
                .build();
    }

    private static double rate(Level level, Memory memory, double amount) {
        long now = level.getGameTime();
        if (memory.tick != Long.MIN_VALUE && now > memory.tick) {
            double rate = (amount - memory.energy) / (now - memory.tick);
            memory.flow += (rate - memory.flow) * 0.5D;
        }
        memory.tick = now;
        memory.energy = amount;
        return memory.flow;
    }

    private static SystemReading vessel(Level level, ReinforcedTankBlockEntity tank, Memory memory) {
        boolean generator = tank.isSteamGenerator();
        double pressure = tank.getPressure();
        int capacity = Math.max(1, tank.getVesselTank().getCapacity());
        double water = tank.getVesselTank().getFluidAmount() / (double) capacity;
        HeatPipeNetwork.LoopStatus loop = tank.getPrimaryLoop();
        double feed = rate(level, memory, tank.getVesselTank().getFluidAmount());
        double feedTop = ceiling(Math.abs(feed), 64.0D, 64.0D);
        return SystemReading.builder(generator ? SystemKind.STEAM_GENERATOR : SystemKind.VESSEL)
                .value(Channel.PRESSURE, pressure, HeatTuning.TANK_MAX_PRESSURE)
                .value(Channel.TEMPERATURE, celsius(tank.getTemperature()), MAX_TEMPERATURE_C)
                .value(Channel.BOILING_POINT, celsius(tank.getBoilingPoint()), MAX_TEMPERATURE_C)
                .value(Channel.WATER_LEVEL, water * 100.0D, 100.0D)
                .value(Channel.FEED_FLOW, feed, -feedTop, feedTop)
                .value(Channel.STEAM, tank.getSteamAmount(), capacity)
                .alarm(Alarm.HIGH_PRESSURE, pressure >= HeatTuning.TANK_MAX_PRESSURE * 0.9D)
                .alarm(Alarm.LOOP_DOWN, generator && loop != HeatPipeNetwork.LoopStatus.FLOWING
                        && loop != HeatPipeNetwork.LoopStatus.FILLING)
                .alarm(Alarm.LOW_WATER, water < 0.1D)
                .alarm(Alarm.LOOP_FILLING, generator && loop == HeatPipeNetwork.LoopStatus.FILLING)
                .alarm(Alarm.STEAM_CONDENSING, tank.isCondensing())
                .alarm(Alarm.STEAMING, tank.isBoiling())
                .build();
    }

    @Nullable
    private static SystemReading turbine(TurbineSteamChestBlockEntity chest) {
        TurbineSize size = chest.size();
        if (size == null) {
            return null;
        }
        TurbineView v = chest.view();
        String problem = v.problem() == null ? "" : v.problem();
        double rated = size.ratedKw() * TurbineTuning.SU_PER_KW;
        double flowTop = ceiling(Math.max(size.designFlow(), Math.max(v.hpFlow(), v.lpFlow())), 64.0D, 64.0D);
        return SystemReading.builder(SystemKind.TURBINE)
                .value(Channel.OUTPUT, v.kilowatts() * TurbineTuning.SU_PER_KW, Math.max(rated, 1.0D))
                .value(Channel.SPEED, v.rpm(), 256.0D)
                .value(Channel.INLET_PRESSURE, v.inletPressure(), HeatTuning.TANK_MAX_PRESSURE)
                .value(Channel.INLET_TEMPERATURE, celsius(v.inletKelvin()), MAX_TEMPERATURE_C)
                .value(Channel.CROSSOVER_PRESSURE, v.crossoverPressure(), ceiling(v.crossoverPressure(), 500.0D, 1000.0D))
                .value(Channel.EXHAUST_PRESSURE, v.hoodPressure(), HeatTuning.AMBIENT_PRESSURE * 2.0D)
                .value(Channel.STEAM_FLOW, Math.max(v.hpFlow(), v.lpFlow()), flowTop)
                .value(Channel.EXHAUST_FLOW, v.exhausted(), flowTop)
                .alarm(Alarm.NO_STEAM, problem.equals("no_inlet_pipe") || problem.equals("no_supply")
                        || problem.equals("no_flow"))
                .alarm(Alarm.EXHAUST_BLOCKED, problem.startsWith("exhaust_") || problem.equals("no_exhaust_pipe")
                        || problem.equals("no_sink"))
                .alarm(Alarm.VENTING, problem.equals("venting"))
                .alarm(Alarm.MISSING_VANES, size.vaned() < size.stages())
                .alarm(Alarm.SPINNING_UP, problem.equals("spinning_up"))
                .alarm(Alarm.RUNNING, v.kilowatts() > 0.0D)
                .build();
    }

    private static SystemReading pressuriser(PressuriserBlockEntity pressuriser) {
        double pressure = pressuriser.getPressure();
        double target = pressuriser.getTargetPressure();
        float speed = Math.abs(pressuriser.getSpeed());
        return SystemReading.builder(SystemKind.PRESSURISER)
                .value(Channel.PRESSURE, pressure, HeatTuning.PRESSURISER_MAX_PRESSURE)
                .value(Channel.SET_POINT, target, HeatTuning.PRESSURISER_MAX_PRESSURE)
                .value(Channel.SPEED, speed, 256.0D)
                .alarm(Alarm.HIGH_PRESSURE, pressure >= HeatTuning.TANK_MAX_PRESSURE * 0.9D)
                .alarm(Alarm.VENTING, pressuriser.isVenting())
                .alarm(Alarm.IDLE, speed == 0.0F)
                .alarm(Alarm.AT_PRESSURE, speed != 0.0F && Math.abs(pressure - target) <= Math.max(50.0D, target * 0.03D))
                .build();
    }

    private static SystemReading condenser(@Nullable CondenserBlockEntity head) {
        if (head == null) {
            return SystemReading.builder(SystemKind.CONDENSER).alarm(Alarm.NOT_FORMED, true).build();
        }
        int hotwell = Math.max(1, head.hotwellCapacity());
        int steamCapacity = Math.max(1, head.steamCapacity());
        double rate = head.getCondensingRate();
        double coolantFlow = head.getCoolantFlow();
        return SystemReading.builder(SystemKind.CONDENSER)
                .value(Channel.CONDENSING, rate, Math.max(1, head.condenseRate()))
                .value(Channel.HOTWELL, 100.0D * head.getWater() / hotwell, 100.0D)
                .value(Channel.SHELL_PRESSURE, head.getPressure(), HeatTuning.AMBIENT_PRESSURE)
                .value(Channel.COOLANT_FLOW, coolantFlow, ceiling(coolantFlow, 256.0D, 512.0D))
                .value(Channel.COOLANT_IN, celsius(head.getCoolantInletTemperature()), 100.0D)
                .value(Channel.COOLANT_OUT, celsius(head.getCoolantOutletTemperature()), 100.0D)
                .value(Channel.STEAM_BACKLOG, 100.0D * head.getSteam() / steamCapacity, 100.0D)
                .alarm(Alarm.HOTWELL_FULL, head.getWater() >= hotwell)
                .alarm(Alarm.NO_COOLANT, head.getCoolant() <= 0)
                .alarm(Alarm.COOLANT_STILL, head.getCoolant() > 0 && coolantFlow < 1.0D && head.getSteam() > 0)
                .alarm(Alarm.BACKING_UP, head.getSteam() > steamCapacity / 2)
                .alarm(Alarm.CONDENSER_RUNNING, rate > 0.0D)
                .build();
    }

    private static SystemReading tower(Level level, CoolingTowerBlockEntity tower) {
        CoolingTowerBlockEntity spray = tower.isSpray() ? tower : sprayAbove(level, tower);
        List<CoolingTowerBlockEntity> sprays = new ArrayList<>();
        if (spray != null) {
            DraftSite site = spray.getSite();
            Collection<BlockPos> positions = site == null || site.isDead() ? List.of() : site.sprays();
            for (BlockPos pos : positions) {
                if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof CoolingTowerBlockEntity found
                        && found.isSpray()) {
                    sprays.add(found);
                }
            }
            if (sprays.isEmpty()) {
                sprays.addAll(spray.header());
            }
        }
        double flow = 0.0D, in = 0.0D, out = 0.0D, evaporation = 0.0D, draft = 0.0D;
        int measured = 0;
        boolean choked = false;
        boolean noBasin = spray == null && !tower.isBasin();
        Set<BlockPos> basinsSeen = new HashSet<>();
        List<CoolingTowerBlockEntity> basins = new ArrayList<>();
        if (tower.isBasin()) {
            basinsSeen.add(tower.getBlockPos());
            basins.add(tower);
        }
        for (CoolingTowerBlockEntity s : sprays) {
            double f = s.getFlow();
            flow += f;
            in += f * s.getInletTemperature();
            out += f * s.getOutletTemperature();
            evaporation += s.getEvaporation();
            if (s.isDraftMeasured()) {
                draft += s.getDraft();
                measured++;
            }
            choked |= s.isChoked();
            CoolingTowerBlockEntity foot = s.basinBelow();
            if (foot == null || s.fallBelow() == 0) {
                noBasin = true;
            } else if (basinsSeen.add(foot.getBlockPos())) {
                basins.add(foot);
            }
        }
        double water = 0.0D, basinKelvin = 0.0D;
        for (CoolingTowerBlockEntity b : basins) {
            water += b.getWater();
            basinKelvin += b.getTemperature();
        }
        double capacity = Math.max(1, basins.size()) * CoolingTowerTuning.BASIN_CAPACITY;
        double basinLevel = basins.isEmpty() ? 0.0D : water / capacity;
        double ambient = HeatTuning.AMBIENT_TEMPERATURE;
        double meanDraft = measured == 0 ? 0.0D : draft / measured;
        return SystemReading.builder(SystemKind.COOLING_TOWER)
                .value(Channel.SPRAY_FLOW, flow, ceiling(flow, 1024.0D, 1024.0D))
                .value(Channel.WATER_IN, celsius(flow > 0.0D ? in / flow : ambient), 100.0D)
                .value(Channel.WATER_OUT, celsius(flow > 0.0D ? out / flow : ambient), 100.0D)
                .value(Channel.DRAFT, meanDraft * 100.0D, 100.0D)
                .value(Channel.BASIN_LEVEL, basinLevel * 100.0D, 100.0D)
                .value(Channel.BASIN_TEMPERATURE, celsius(basins.isEmpty() ? ambient : basinKelvin / basins.size()),
                        100.0D)
                .value(Channel.EVAPORATION, evaporation, ceiling(evaporation, 16.0D, 16.0D))
                .alarm(Alarm.CHOKED, choked)
                .alarm(Alarm.NO_BASIN, noBasin)
                .alarm(Alarm.POOR_DRAFT, measured > 0 && meanDraft < CoolingTowerTuning.DRAFT_POOR)
                .alarm(Alarm.LOW_BASIN, !basins.isEmpty() && basinLevel < 0.1D)
                .alarm(Alarm.GOOD_DRAFT, measured > 0 && meanDraft >= 0.8D)
                .build();
    }

    @Nullable
    private static CoolingTowerBlockEntity sprayAbove(Level level, CoolingTowerBlockEntity basin) {
        BlockPos.MutableBlockPos cursor = basin.getBlockPos().mutable();
        for (int i = 0; i < TOWER_SEARCH; i++) {
            cursor.move(0, 1, 0);
            if (!level.isLoaded(cursor)) {
                return null;
            }
            if (level.getBlockEntity(cursor) instanceof CoolingTowerBlockEntity found && found.isSpray()) {
                return found;
            }
        }
        return null;
    }

    @Nullable
    private static SystemReading generator(@Nullable GeneratorBlockEntity driver) {
        if (driver == null) {
            return null;
        }
        boolean motor = driver.isMotor();
        float speed = Math.abs(driver.getSpeed());
        int capacity = Math.max(1, driver.energyCapacity());
        double rated = driver.ratedSU();
        return SystemReading.builder(SystemKind.GENERATOR)
                .value(Channel.ELECTRIC_OUTPUT, driver.rateFE(), Math.max(1.0D, rated * GeneratorTuning.FE_PER_SU))
                .value(Channel.LOAD, driver.loadSU(), Math.max(1.0D, rated))
                .value(Channel.SPEED, speed, 256.0D)
                .value(Channel.BUFFER, 100.0D * driver.energy() / capacity, 100.0D)
                .alarm(Alarm.OVERSTRESSED, driver.isOverStressed())
                .alarm(Alarm.BUFFER_FULL, !motor && driver.energy() >= capacity * GeneratorTuning.FILL_HIGH)
                .alarm(Alarm.NO_SPARE_STRESS, !motor && speed != 0.0F && driver.loadSU() <= 0.0F)
                .alarm(Alarm.MOTORING, motor)
                .alarm(Alarm.GENERATING, !motor && driver.rateFE() > 0.0F)
                .build();
    }

    @Nullable
    private static SystemReading accumulator(Level level, @Nullable AccumulatorBlockEntity head, Memory memory) {
        if (head == null) {
            return null;
        }
        int capacity = Math.max(1, head.capacity());
        double energy = head.energy();
        rate(level, memory, energy);
        double charge = energy / capacity;
        double top = ceiling(Math.abs(memory.flow), 1000.0D, 1000.0D);
        return SystemReading.builder(SystemKind.ACCUMULATOR)
                .value(Channel.CHARGE, charge * 100.0D, 100.0D)
                .value(Channel.STORED, energy, capacity)
                .value(Channel.NET_FLOW, memory.flow, -top, top)
                .alarm(Alarm.EMPTY, energy <= 0.0D)
                .alarm(Alarm.FULL, energy >= capacity)
                .alarm(Alarm.DISCHARGING, memory.flow < -0.5D)
                .alarm(Alarm.CHARGING, memory.flow > 0.5D)
                .build();
    }

    private static SystemReading pipe(ReinforcedFluidPipeBlockEntity pipe) {
        double pressure = pipe.getPressure();
        double kelvin = pipe.getTemperature();
        return SystemReading.builder(SystemKind.PIPE)
                .value(Channel.PRESSURE, pressure, HeatTuning.TANK_MAX_PRESSURE)
                .value(Channel.TEMPERATURE, celsius(kelvin), MAX_TEMPERATURE_C)
                .alarm(Alarm.OVER_PRESSURE, pipe.isOverPressure() || pressure >= HeatTuning.TANK_MAX_PRESSURE * 0.9D)
                .alarm(Alarm.HOT, celsius(kelvin) >= 100.0D)
                .alarm(Alarm.PRESSURISED, pressure > HeatTuning.AMBIENT_PRESSURE * 1.5D)
                .build();
    }
}
