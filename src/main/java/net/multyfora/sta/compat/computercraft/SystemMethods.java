package net.multyfora.sta.compat.computercraft;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import org.jetbrains.annotations.Nullable;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.GenericPeripheral;
import dan200.computercraft.api.peripheral.PeripheralType;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.instrument.SystemProbe;
import net.multyfora.sta.instrument.SystemReading;

import net.minecraft.world.level.block.entity.BlockEntity;

public final class SystemMethods implements GenericPeripheral {

    public static final String TYPE = "sta_system";

    private static final Map<BlockEntity, SystemProbe.Memory> MEMORY = Collections.synchronizedMap(new WeakHashMap<>());

    @Override
    public PeripheralType getType() {
        return PeripheralType.ofAdditional(TYPE);
    }

    @Override
    public String id() {
        return SplittheAtom.MODID + ":system";
    }

    @Nullable
    private static SystemReading read(Measurable target) {
        if (!(target instanceof BlockEntity be) || be.isRemoved() || be.getLevel() == null) {
            return null;
        }
        SystemProbe.Memory memory = MEMORY.computeIfAbsent(be, key -> new SystemProbe.Memory());
        return SystemProbe.probe(be.getLevel(), be.getBlockPos(), memory);
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getKind(Measurable target) {
        return SystemLua.kind(read(target));
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getChannels(Measurable target) {
        return SystemLua.channels(read(target));
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getValue(Measurable target, String channel) throws LuaException {
        return SystemLua.value(read(target), channel);
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getReading(Measurable target, String channel) throws LuaException {
        return SystemLua.reading(read(target), channel);
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getReadings(Measurable target) {
        return SystemLua.readings(read(target));
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getAlarms(Measurable target) {
        return SystemLua.alarms(read(target));
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getAllAlarms(Measurable target) {
        return SystemLua.allAlarms(read(target));
    }

    @LuaFunction(mainThread = true)
    public static MethodResult isAlarmActive(Measurable target, String alarm) throws LuaException {
        return SystemLua.alarmActive(read(target), alarm);
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getStatus(Measurable target) {
        return SystemLua.status(read(target));
    }

    @LuaFunction(mainThread = true)
    public static MethodResult hasFault(Measurable target) {
        return SystemLua.fault(read(target));
    }

    @LuaFunction(mainThread = true)
    public static MethodResult getSystem(Measurable target) {
        return SystemLua.system(read(target));
    }
}
