package net.multyfora.sta.compat.computercraft;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IPeripheral;

import net.multyfora.sta.bomb.BombConfig;
import net.multyfora.sta.bomb.BombFuse;
import net.multyfora.sta.bomb.NuclearBombBlockEntity;

import net.minecraft.world.level.Level;

public final class NuclearBombPeripheral implements IPeripheral {

    public static final String TYPE = "sta_nuclear_bomb";

    private final NuclearBombBlockEntity bomb;

    NuclearBombPeripheral(NuclearBombBlockEntity bomb) {
        this.bomb = bomb;
    }

    @Override
    public String getType() {
        return TYPE;
    }

    @Override
    public Object getTarget() {
        return bomb;
    }

    @Override
    public boolean equals(IPeripheral other) {
        return other instanceof NuclearBombPeripheral peripheral && peripheral.bomb == bomb;
    }

    private void checkPresent() throws LuaException {
        if (bomb.isRemoved()) {
            throw new LuaException("The bomb is gone");
        }
    }

    private void checkSettable(BombFuse fuse) throws LuaException {
        checkPresent();
        if (!BombConfig.computerArming()) {
            throw new LuaException("Computers may not set bomb fuses on this server");
        }
        if (bomb.fuseType() != fuse) {
            throw new LuaException("No " + fuse.getSerializedName() + " fuse fitted");
        }
        if (bomb.armed()) {
            throw new LuaException("Disarm the bomb first");
        }
    }

    @LuaFunction(mainThread = true)
    public final String getTier() throws LuaException {
        checkPresent();
        return bomb.tier().getSerializedName();
    }

    @LuaFunction(mainThread = true)
    public final double getYield() throws LuaException {
        checkPresent();
        return bomb.tier().power(bomb.enrichment());
    }

    @LuaFunction(mainThread = true)
    public final MethodResult getEnrichment() throws LuaException {
        checkPresent();
        Float enrichment = bomb.enrichment();
        return enrichment == null ? MethodResult.of() : MethodResult.of(enrichment.doubleValue());
    }

    @LuaFunction(mainThread = true)
    public final String getFuse() throws LuaException {
        checkPresent();
        return bomb.fuseType().getSerializedName();
    }

    @LuaFunction(mainThread = true)
    public final boolean isArmed() throws LuaException {
        checkPresent();
        return bomb.armed();
    }

    @LuaFunction(mainThread = true)
    public final MethodResult getTimeLeft() throws LuaException {
        checkPresent();
        return bomb.counting() ? MethodResult.of(Math.max(0, bomb.fuse()) / 20.0D) : MethodResult.of();
    }

    @LuaFunction(mainThread = true)
    public final int getTimer() throws LuaException {
        checkPresent();
        return bomb.timerSeconds();
    }

    @LuaFunction(mainThread = true)
    public final int setTimer(int seconds) throws LuaException {
        checkSettable(BombFuse.TIMED);
        bomb.setTimerSeconds(seconds);
        return bomb.timerSeconds();
    }

    @LuaFunction(mainThread = true)
    public final int getAltitude() throws LuaException {
        checkPresent();
        return bomb.altitude();
    }

    @LuaFunction(mainThread = true)
    public final int setAltitude(int altitude) throws LuaException {
        checkSettable(BombFuse.ALTITUDE);
        Level level = bomb.getLevel();
        int floor = level == null ? -64 : level.getMinBuildHeight();
        int top = level == null ? 320 : level.getMaxBuildHeight() - 1;
        bomb.setAltitude(Math.max(floor, Math.min(top, altitude)));
        return bomb.altitude();
    }

    @LuaFunction(mainThread = true)
    public final MethodResult arm() throws LuaException {
        checkPresent();
        if (!BombConfig.enabled()) {
            return MethodResult.of(false, "Bombs are disabled on this server");
        }
        if (!BombConfig.computerArming()) {
            return MethodResult.of(false, "Computers may not arm bombs on this server");
        }
        if (!bomb.fuseType().present()) {
            return MethodResult.of(false, "No fuse fitted");
        }
        return MethodResult.of(bomb.arm());
    }

    @LuaFunction(mainThread = true)
    public final boolean disarm() throws LuaException {
        checkPresent();
        boolean was = bomb.armed();
        bomb.disarm(null);
        return was;
    }
}
