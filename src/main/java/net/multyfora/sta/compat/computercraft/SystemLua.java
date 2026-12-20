package net.multyfora.sta.compat.computercraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.MethodResult;

import net.multyfora.sta.instrument.Alarm;
import net.multyfora.sta.instrument.Channel;
import net.multyfora.sta.instrument.SystemKind;
import net.multyfora.sta.instrument.SystemReading;

final class SystemLua {

    static final String NO_SYSTEM = "No system to read";

    private SystemLua() {
    }

    static MethodResult kind(@Nullable SystemReading reading) {
        return reading == null ? MethodResult.of() : MethodResult.of(reading.kind().id());
    }

    static MethodResult channels(@Nullable SystemReading reading) {
        if (reading == null) {
            return MethodResult.of(null, NO_SYSTEM);
        }
        List<String> names = new ArrayList<>();
        for (Channel channel : reading.kind().channels()) {
            names.add(channel.id());
        }
        return MethodResult.of(names);
    }

    static MethodResult value(@Nullable SystemReading reading, String name) throws LuaException {
        if (reading == null) {
            return MethodResult.of(null, NO_SYSTEM);
        }
        Channel channel = channel(reading, name);
        return MethodResult.of(number(reading.value(channel)), channel.unit().symbol());
    }

    static MethodResult reading(@Nullable SystemReading reading, String name) throws LuaException {
        if (reading == null) {
            return MethodResult.of(null, NO_SYSTEM);
        }
        return MethodResult.of(entry(reading, channel(reading, name)));
    }

    static MethodResult readings(@Nullable SystemReading reading) {
        return reading == null ? MethodResult.of(null, NO_SYSTEM) : MethodResult.of(readingsTable(reading));
    }

    static MethodResult alarms(@Nullable SystemReading reading) {
        return reading == null ? MethodResult.of(null, NO_SYSTEM) : MethodResult.of(activeAlarms(reading));
    }

    static MethodResult allAlarms(@Nullable SystemReading reading) {
        if (reading == null) {
            return MethodResult.of(null, NO_SYSTEM);
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Alarm alarm : reading.kind().alarms()) {
            list.add(alarm(alarm, reading.active(alarm)));
        }
        return MethodResult.of(list);
    }

    static MethodResult alarmActive(@Nullable SystemReading reading, String name) throws LuaException {
        if (reading == null) {
            return MethodResult.of(null, NO_SYSTEM);
        }
        Alarm alarm = alarm(reading, name);
        return MethodResult.of(reading.active(alarm));
    }

    static MethodResult status(@Nullable SystemReading reading) {
        if (reading == null) {
            return MethodResult.of(null, NO_SYSTEM);
        }
        Alarm worst = reading.worst();
        return worst == null ? MethodResult.of() : MethodResult.of(worst.id(), level(worst));
    }

    static MethodResult fault(@Nullable SystemReading reading) {
        return reading == null ? MethodResult.of(null, NO_SYSTEM) : MethodResult.of(reading.anyFault());
    }

    static MethodResult system(@Nullable SystemReading reading) {
        if (reading == null) {
            return MethodResult.of(null, NO_SYSTEM);
        }
        Map<String, Object> table = new HashMap<>();
        table.put("kind", reading.kind().id());
        table.put("readings", readingsTable(reading));
        table.put("alarms", activeAlarms(reading));
        table.put("fault", reading.anyFault());
        Alarm worst = reading.worst();
        if (worst != null) {
            table.put("status", worst.id());
            table.put("level", level(worst));
        }
        return MethodResult.of(table);
    }

    static Set<Alarm> activeSet(@Nullable SystemReading reading) {
        Set<Alarm> set = EnumSet.noneOf(Alarm.class);
        if (reading != null) {
            for (Alarm alarm : reading.kind().alarms()) {
                if (reading.active(alarm)) {
                    set.add(alarm);
                }
            }
        }
        return set;
    }

    static String level(Alarm alarm) {
        return alarm.lamp().name().toLowerCase(Locale.ROOT);
    }

    private static Map<String, Object> readingsTable(SystemReading reading) {
        Map<String, Object> table = new HashMap<>();
        for (Channel channel : reading.kind().channels()) {
            table.put(channel.id(), entry(reading, channel));
        }
        return table;
    }

    private static List<Map<String, Object>> activeAlarms(SystemReading reading) {
        List<Alarm> active = new ArrayList<>();
        for (Alarm alarm : reading.kind().alarms()) {
            if (reading.active(alarm)) {
                active.add(alarm);
            }
        }
        active.sort(Comparator.comparingInt(alarm -> alarm.lamp().ordinal()));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Alarm alarm : active) {
            list.add(alarm(alarm, true));
        }
        return list;
    }

    private static Map<String, Object> entry(SystemReading reading, Channel channel) {
        Map<String, Object> table = new HashMap<>();
        table.put("value", number(reading.value(channel)));
        table.put("min", number(reading.min(channel)));
        table.put("max", number(reading.max(channel)));
        table.put("fraction", Math.round(reading.fraction(channel) * 10000.0D) / 10000.0D);
        table.put("unit", channel.unit().symbol());
        table.put("text", reading.format(channel));
        return table;
    }

    private static double number(float value) {
        return Double.parseDouble(Float.toString(value));
    }

    private static Map<String, Object> alarm(Alarm alarm, boolean active) {
        Map<String, Object> table = new HashMap<>();
        table.put("name", alarm.id());
        table.put("level", level(alarm));
        table.put("fault", alarm.lamp().fault());
        table.put("active", active);
        return table;
    }

    private static Channel channel(SystemReading reading, String name) throws LuaException {
        SystemKind kind = reading.kind();
        for (Channel channel : kind.channels()) {
            if (channel.id().equalsIgnoreCase(name)) {
                return channel;
            }
        }
        throw new LuaException("No channel '" + name + "' on " + kind.id() + " (try getChannels())");
    }

    private static Alarm alarm(SystemReading reading, String name) throws LuaException {
        SystemKind kind = reading.kind();
        for (Alarm alarm : kind.alarms()) {
            if (alarm.id().equalsIgnoreCase(name)) {
                return alarm;
            }
        }
        throw new LuaException("No alarm '" + name + "' on " + kind.id() + " (try getAllAlarms())");
    }
}
