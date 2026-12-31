package net.multyfora.sta.instrument;

import static net.multyfora.sta.instrument.Alarm.*;
import static net.multyfora.sta.instrument.Channel.*;

import java.util.List;
import java.util.Locale;

import net.minecraft.network.chat.Component;

public enum SystemKind {
    REACTOR(List.of(CORE_TEMPERATURE, PRESSURE, CORE_HEATING, REACTIVITY, ROD_INSERTION, FUEL_BURNUP, COOLANT_LEVEL,
            PRIMARY_FLOW, HOT_LEG, COLD_LEG, LOOP_FILL, FUEL_COLUMNS, MELTDOWN, FISSION_POWER, DECAY_HEAT,
            FUEL_TEMPERATURE, CLADDING_TEMPERATURE, REACTOR_PERIOD, VESSEL_HYDROGEN),
            List.of(CORE_RUNAWAY, CORE_DAMAGE, CORE_UNCOVERED, FUEL_HOT, HYDROGEN, RELIEF_OPEN, RELIEF_STUCK,
                    COOLANT_LEAK, HIGH_PRESSURE, LOW_COOLANT, NO_PRIMARY_FLOW, BOILING, CORE_THROTTLED, VAT_OPEN,
                    FUEL_SPENT, RODS_OUT, CORE_CRITICAL)),
    STEAM_GENERATOR(List.of(PRESSURE, TEMPERATURE, BOILING_POINT, WATER_LEVEL, FEED_FLOW, STEAM),
            List.of(HIGH_PRESSURE, LOOP_DOWN, LOW_WATER, LOOP_FILLING, STEAM_CONDENSING, STEAMING)),
    VESSEL(List.of(PRESSURE, TEMPERATURE, BOILING_POINT, WATER_LEVEL, FEED_FLOW, STEAM),
            List.of(HIGH_PRESSURE, LOW_WATER, STEAM_CONDENSING, STEAMING)),
    TURBINE(List.of(OUTPUT, SPEED, INLET_PRESSURE, INLET_TEMPERATURE, CROSSOVER_PRESSURE, EXHAUST_PRESSURE,
            STEAM_FLOW, EXHAUST_FLOW),
            List.of(NO_STEAM, EXHAUST_BLOCKED, VENTING, MISSING_VANES, SPINNING_UP, RUNNING)),
    PRESSURISER(List.of(PRESSURE, SET_POINT, SPEED),
            List.of(HIGH_PRESSURE, VENTING, IDLE, AT_PRESSURE)),
    CONDENSER(List.of(CONDENSING, HOTWELL, SHELL_PRESSURE, COOLANT_FLOW, COOLANT_IN, COOLANT_OUT, STEAM_BACKLOG),
            List.of(NOT_FORMED, HOTWELL_FULL, NO_COOLANT, COOLANT_STILL, BACKING_UP, CONDENSER_RUNNING)),
    COOLING_TOWER(List.of(SPRAY_FLOW, WATER_IN, WATER_OUT, DRAFT, BASIN_LEVEL, BASIN_TEMPERATURE, EVAPORATION),
            List.of(CHOKED, NO_BASIN, POOR_DRAFT, LOW_BASIN, GOOD_DRAFT)),
    GENERATOR(List.of(ELECTRIC_OUTPUT, LOAD, SPEED, BUFFER),
            List.of(OVERSTRESSED, BUFFER_FULL, NO_SPARE_STRESS, MOTORING, GENERATING)),
    ACCUMULATOR(List.of(CHARGE, STORED, NET_FLOW),
            List.of(EMPTY, FULL, DISCHARGING, CHARGING)),
    PIPE(List.of(PRESSURE, TEMPERATURE),
            List.of(OVER_PRESSURE, HOT, PRESSURISED)),
    PUMP(List.of(SPEED),
            List.of(PUMP_STOPPED, OVERSTRESSED, PUMPING)),
    CONTROL_ROD(List.of(ROD_INSERTION),
            List.of(RODS_OUT, RODS_IN)),
    FUEL_ROD(List.of(FUEL_BURNUP, ENRICHMENT),
            List.of(FUEL_SPENT, FUEL_OK)),
    AREA(List.of(AIR_HYDROGEN, FALLOUT_DOSE),
            List.of(HYDROGEN_DETONABLE, HYDROGEN_BURNABLE, HIGH_RADIATION, AIR_CLEAR)),
    CORIUM(List.of(TEMPERATURE, CORIUM_MASS, DECAY_HEAT),
            List.of(CORIUM_MOLTEN, CORIUM_HOT, CORIUM_COLD)),
    REACTOR_LID(List.of(ROD_INSERTION, COOLANT_LEVEL, PRESSURE, CLADDING_TEMPERATURE, VESSEL_HYDROGEN),
            List.of(LID_RODS_OUT, LID_FLOODED, LID_PRESSURISED, LID_FUEL_HOT, LID_HYDROGEN, LID_SAFE)),
    SMART_PISTON(List.of(PRESSURE, PISTON_EXTENSION),
            List.of(HIGH_PRESSURE));
    
    private final List<Channel> channels;
    private final List<Alarm> alarms;

    SystemKind(List<Channel> channels, List<Alarm> alarms) {
        this.channels = channels;
        this.alarms = alarms;
    }

    public List<Channel> channels() {
        return channels;
    }

    public List<Alarm> alarms() {
        return alarms;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable("sta.system." + id());
    }
}
