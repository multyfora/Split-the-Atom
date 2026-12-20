package net.multyfora.sta.compat.computercraft;

import java.util.HashMap;
import java.util.Map;

import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;

import net.multyfora.sta.siren.NukeWarnings;
import net.multyfora.sta.siren.SirenBlock;
import net.multyfora.sta.siren.SirenBlockEntity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class SirenPeripheral extends WatchedPeripheral<SirenBlockEntity> {

    public static final String TYPE = "sta_siren";
    public static final String ALERT_EVENT = "sta_nuke_alert";

    private volatile boolean alert;

    SirenPeripheral(SirenBlockEntity be) {
        super(be);
    }

    @Override
    public String getType() {
        return TYPE;
    }

    private BlockState state() {
        return be.getBlockState();
    }

    private boolean alerting() {
        BlockState state = state();
        return state.hasProperty(SirenBlock.ALERT) && state.getValue(SirenBlock.ALERT);
    }

    @Override
    protected void baseline() {
        alert = alerting();
    }

    @Override
    protected void watch() {
        boolean now = alerting();
        if (now != alert) {
            alert = now;
            computers.forEach(computer -> computer.queueEvent(ALERT_EVENT, computer.getAttachmentName(), now));
        }
    }

    @LuaFunction(mainThread = true)
    public final boolean isSounding() {
        BlockState state = state();
        return state.hasProperty(SirenBlock.ACTIVE) && state.getValue(SirenBlock.ACTIVE);
    }

    @LuaFunction(mainThread = true)
    public final boolean isAlert() {
        return alerting();
    }

    @LuaFunction(mainThread = true)
    public final boolean isPowered() {
        BlockState state = state();
        return state.hasProperty(SirenBlock.POWERED) && state.getValue(SirenBlock.POWERED);
    }

    @LuaFunction(mainThread = true)
    public final boolean isForced() {
        return be.forced();
    }

    @LuaFunction(mainThread = true)
    public final void setForced(boolean forced) {
        be.setForced(forced);
    }

    @LuaFunction(mainThread = true)
    public final MethodResult getThreat() {
        if (!(be.getLevel() instanceof ServerLevel level)) {
            return MethodResult.of();
        }
        NukeWarnings.Threat threat = NukeWarnings.nearest(level, Vec3.atCenterOf(be.getBlockPos()));
        if (threat == null) {
            return MethodResult.of();
        }
        Map<String, Object> table = new HashMap<>();
        table.put("distance", Math.round(threat.pos().distanceTo(Vec3.atCenterOf(be.getBlockPos()))));
        table.put("radius", Math.round(threat.radius()));
        return MethodResult.of(table);
    }
}
