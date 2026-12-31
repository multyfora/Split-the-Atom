package net.multyfora.sta.instrument;

import java.util.Locale;

import net.minecraft.network.chat.Component;

public enum Channel {
    CORE_TEMPERATURE(Unit.CELSIUS),
    PRESSURE(Unit.KPA),
    CORE_HEATING(Unit.CELSIUS_PER_SECOND),
    REACTIVITY(Unit.CENTS),
    FUEL_COLUMNS(Unit.COUNT),
    ROD_INSERTION(Unit.PERCENT),
    FUEL_BURNUP(Unit.PERCENT),
    COOLANT_LEVEL(Unit.PERCENT),
    PRIMARY_FLOW(Unit.MB_PER_TICK),
    HOT_LEG(Unit.CELSIUS),
    COLD_LEG(Unit.CELSIUS),
    LOOP_FILL(Unit.PERCENT),
    MELTDOWN(Unit.PERCENT),
    TEMPERATURE(Unit.CELSIUS),
    BOILING_POINT(Unit.CELSIUS),
    WATER_LEVEL(Unit.PERCENT),
    STEAM(Unit.MB),
    FEED_FLOW(Unit.MB_PER_TICK),
    OUTPUT(Unit.SU),
    SPEED(Unit.RPM),
    INLET_PRESSURE(Unit.KPA),
    INLET_TEMPERATURE(Unit.CELSIUS),
    CROSSOVER_PRESSURE(Unit.KPA),
    EXHAUST_PRESSURE(Unit.KPA),
    STEAM_FLOW(Unit.MB_PER_TICK),
    EXHAUST_FLOW(Unit.MB_PER_TICK),
    SET_POINT(Unit.KPA),
    CONDENSING(Unit.MB_PER_TICK),
    HOTWELL(Unit.PERCENT),
    COOLANT_FLOW(Unit.MB_PER_TICK),
    COOLANT_IN(Unit.CELSIUS),
    COOLANT_OUT(Unit.CELSIUS),
    SHELL_PRESSURE(Unit.KPA),
    STEAM_BACKLOG(Unit.PERCENT),
    SPRAY_FLOW(Unit.MB_PER_TICK),
    WATER_IN(Unit.CELSIUS),
    WATER_OUT(Unit.CELSIUS),
    DRAFT(Unit.PERCENT),
    BASIN_LEVEL(Unit.PERCENT),
    BASIN_TEMPERATURE(Unit.CELSIUS),
    EVAPORATION(Unit.MB_PER_TICK),
    ELECTRIC_OUTPUT(Unit.FE_PER_TICK),
    LOAD(Unit.SU),
    BUFFER(Unit.PERCENT),
    CHARGE(Unit.PERCENT),
    STORED(Unit.FE),
    NET_FLOW(Unit.FE_PER_TICK),
    ENRICHMENT(Unit.PERCENT),
    FISSION_POWER(Unit.PERCENT),
    DECAY_HEAT(Unit.PERCENT),
    FUEL_TEMPERATURE(Unit.CELSIUS),
    CLADDING_TEMPERATURE(Unit.CELSIUS),
    REACTOR_PERIOD(Unit.SECONDS),
    VESSEL_HYDROGEN(Unit.COUNT),
    AIR_HYDROGEN(Unit.PERCENT),
    FALLOUT_DOSE(Unit.GRAY_PER_HOUR),
    PISTON_EXTENSION(Unit.PERCENT),
    CORIUM_MASS(Unit.COUNT);

    private final Unit unit;

    Channel(Unit unit) {
        this.unit = unit;
    }

    public Unit unit() {
        return unit;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component label() {
        return Component.translatable("sta.channel." + id());
    }

    public Component shortLabel() {
        return Component.translatable("sta.channel." + id() + ".short");
    }
}
