package net.multyfora.sta.compat.computercraft;

import java.util.EnumSet;
import java.util.Set;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;

import net.multyfora.sta.instrument.Alarm;
import net.multyfora.sta.instrument.SystemLinkBlockEntity;
import net.multyfora.sta.instrument.SystemReading;

public final class SystemLinkPeripheral extends WatchedPeripheral<SystemLinkBlockEntity> {

    public static final String TYPE = "sta_system_link";
    public static final String ALARM_EVENT = "sta_alarm";

    private volatile Set<Alarm> seen = EnumSet.noneOf(Alarm.class);

    SystemLinkPeripheral(SystemLinkBlockEntity be) {
        super(be);
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public Set<String> getAdditionalTypes() {
        return Set.of(SystemMethods.TYPE);
    }

    @Override
    protected void baseline() {
        seen = SystemLua.activeSet(be.reading());
    }

    @Override
    protected void watch() {
        Set<Alarm> now = SystemLua.activeSet(be.reading());
        if (now.equals(seen)) {
            return;
        }
        for (Alarm alarm : seen) {
            if (!now.contains(alarm)) {
                computers.forEach(computer -> computer.queueEvent(ALARM_EVENT, computer.getAttachmentName(),
                        alarm.id(), false, SystemLua.level(alarm)));
            }
        }
        for (Alarm alarm : now) {
            if (!seen.contains(alarm)) {
                computers.forEach(computer -> computer.queueEvent(ALARM_EVENT, computer.getAttachmentName(),
                        alarm.id(), true, SystemLua.level(alarm)));
            }
        }
        seen = now;
    }

    private SystemReading reading() {
        return be.reading();
    }

    @LuaFunction
    public final MethodResult getKind() {
        return SystemLua.kind(reading());
    }

    @LuaFunction
    public final MethodResult getChannels() {
        return SystemLua.channels(reading());
    }

    @LuaFunction
    public final MethodResult getValue(String channel) throws LuaException {
        return SystemLua.value(reading(), channel);
    }

    @LuaFunction
    public final MethodResult getReading(String channel) throws LuaException {
        return SystemLua.reading(reading(), channel);
    }

    @LuaFunction
    public final MethodResult getReadings() {
        return SystemLua.readings(reading());
    }

    @LuaFunction
    public final MethodResult getAlarms() {
        return SystemLua.alarms(reading());
    }

    @LuaFunction
    public final MethodResult getAllAlarms() {
        return SystemLua.allAlarms(reading());
    }

    @LuaFunction
    public final MethodResult isAlarmActive(String alarm) throws LuaException {
        return SystemLua.alarmActive(reading(), alarm);
    }

    @LuaFunction
    public final MethodResult getStatus() {
        return SystemLua.status(reading());
    }

    @LuaFunction
    public final MethodResult hasFault() {
        return SystemLua.fault(reading());
    }

    @LuaFunction
    public final MethodResult getSystem() {
        return SystemLua.system(reading());
    }
}
