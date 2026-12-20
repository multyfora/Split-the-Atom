package net.multyfora.sta.pressuriser;

import java.util.List;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaGoggles;
import net.multyfora.sta.burns.SteamBurns;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.heat.SteamThrust;
import net.multyfora.sta.heat.WaterPhysics;
import net.multyfora.sta.particle.SteamJetOptions;
import net.multyfora.sta.pipe.PipePressure;
import net.multyfora.sta.pipe.ReinforcedFluidPipeBlockEntity;
import net.multyfora.sta.reactor.HeatPipeNetwork;
import net.multyfora.sta.tank.ReinforcedTankBlockEntity;
import net.multyfora.sta.vat.SteelVatBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class PressuriserBlockEntity extends KineticBlockEntity implements Measurable {

    private static final String KEY_PRESSURE = "Pressure";
    private static final String KEY_COOLDOWN = "Cooldown";
    private static final String KEY_VENTING = "Venting";

    private int cooldown = HeatTuning.PRESSURISER_INTERVAL;
    private double pressure = HeatTuning.AMBIENT_PRESSURE;
    private double venting;

    public PressuriserBlockEntity(BlockPos pos, BlockState state) {
        this(SplittheAtom.PRESSURISER_ENTITY.get(), pos, state);
    }

    public PressuriserBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public double getPressure() {
        return pressure;
    }

    public boolean isVenting() {
        return venting > 0.0D;
    }

    public static double targetFor(float rpm) {
        double fraction = Mth.clamp(Math.abs(rpm) / HeatTuning.PRESSURISER_FULL_RPM, 0.0D, 1.0D);
        return HeatTuning.AMBIENT_PRESSURE
                + (HeatTuning.PRESSURISER_MAX_PRESSURE - HeatTuning.AMBIENT_PRESSURE) * fraction;
    }

    public double getTargetPressure() {
        return targetFor(getSpeed());
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (venting > 0.0D && server.getGameTime() % HeatTuning.STEAM_JET_INTERVAL == 0) {
            vent(server);
        }
        if (--cooldown > 0) {
            return;
        }
        cooldown = HeatTuning.PRESSURISER_INTERVAL;
        step(server);
    }

    private void step(ServerLevel server) {
        double before = pressure;
        double target = getTargetPressure();
        if (pressure < target) {
            double gain = HeatTuning.PRESSURISER_GAIN * Math.abs(getSpeed()) / HeatTuning.PRESSURISER_REFERENCE_RPM;
            pressure = Math.min(target, pressure + gain);
        } else if (pressure > target) {
            double drop = Math.max(HeatTuning.PRESSURISER_VENT_MIN,
                    (pressure - target) * HeatTuning.PRESSURISER_VENT_FRACTION);
            pressure = Math.max(target, pressure - drop);
        }
        double vented = before - pressure;
        venting = Math.max(0.0D, vented);

        boolean relieving = vented > 0.0D;
        boolean charging = pressure > HeatTuning.AMBIENT_PRESSURE;
        BlockPos port = worldPosition.below(2);
        if (PipePressure.carriesFluid(server, port)) {
            if (PipePressure.isPipe(server.getBlockState(port))
                    || PipePressure.joins(server, port.above(), Direction.DOWN)) {
                if (relieving) {
                    relieveRun(port);
                }
                if (charging) {
                    chargeRun(port);
                }
                if (pressure > HeatTuning.PIPE_MAX_PRESSURE) {
                    burstOverRatedRun(port);
                }
            }
        } else if (server.getBlockEntity(port) instanceof ReinforcedTankBlockEntity tank) {
            if (relieving || charging) {
                settle(tank, relieving);
            }
        } else if (HeatPipeNetwork.isHeatPipe(server, port)) {
            for (BlockPos vatPos : HeatPipeNetwork.trace(server, List.of(port.immutable())).vats()) {
                if (server.getBlockEntity(vatPos) instanceof SteelVatBlockEntity vat) {
                    if (relieving) {
                        vat.relieve(pressure);
                    }
                    if (charging) {
                        vat.charge(pressure);
                    }
                }
            }
        }

        if (pressure != before) {
            setChanged();
            sendData();
        }
    }

    private void vent(ServerLevel server) {
        double across = Mth.clamp(venting / HeatTuning.PRESSURISER_GAIN, 0.0D, 1.0D);
        double x = worldPosition.getX() + 0.5D;
        double y = worldPosition.getY() + 1.0D;
        double z = worldPosition.getZ() + 0.5D;
        float reach = (float) (1.2D + 3.8D * Math.sqrt(across));
        float size = (float) (0.3D + 0.55D * Math.sqrt(across));
        double felt = Math.max(pressure + venting, HeatTuning.STEAM_JET_PRESSURE);
        server.sendParticles(new SteamJetOptions(reach, size, Direction.UP.get3DDataValue(), (float) felt,
                        (float) WaterPhysics.boilingPointKelvin(felt), 32.0F),
                x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        SteamBurns.jet(server, x, y, z, Direction.UP, reach, size, across);
        SteamThrust.jet(server, x, y, z, Direction.UP, felt, HeatTuning.STEAM_VENT_AREA * across);
        if (server.random.nextFloat() < 0.5F) {
            server.playSound(null, x, y, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS,
                    0.25F + 0.45F * (float) across, 1.5F + 0.4F * server.random.nextFloat());
        }
    }

    private void chargeRun(BlockPos origin) {
        for (BlockPos pipePos : PipePressure.run(level, origin, HeatTuning.PIPE_SCAN_BUDGET)) {
            if (level.getBlockEntity(pipePos) instanceof ReinforcedFluidPipeBlockEntity pipe
                    && pressure > pipe.getPressure()) {
                pipe.setPressure(pressure);
            }
        }
        for (ReinforcedTankBlockEntity vessel : PipePressure.vesselsInRun(level, origin,
                HeatTuning.PIPE_SCAN_BUDGET)) {
            settle(vessel, false);
        }
    }

    private void relieveRun(BlockPos origin) {
        for (BlockPos pipePos : PipePressure.run(level, origin, HeatTuning.PIPE_SCAN_BUDGET)) {
            if (level.getBlockEntity(pipePos) instanceof ReinforcedFluidPipeBlockEntity pipe
                    && pipe.getPressure() > pressure) {
                pipe.setPressure(pressure);
            }
        }
        for (ReinforcedTankBlockEntity vessel : PipePressure.vesselsInRun(level, origin,
                HeatTuning.PIPE_SCAN_BUDGET)) {
            settle(vessel, true);
        }
    }

    private void settle(ReinforcedTankBlockEntity vessel, boolean relieving) {
        if (pressure > vessel.getPressure() || (relieving && vessel.getPressure() > pressure)) {
            vessel.setPressure(pressure);
        }
    }

    private void burstOverRatedRun(BlockPos origin) {
        for (BlockPos pipePos : PipePressure.run(level, origin, HeatTuning.PIPE_SCAN_BUDGET)) {
            if (pressure > PipePressure.ratingFor(level.getBlockState(pipePos))) {
                PipePressure.burst(level, pipePos, HeatTuning.PIPE_SCAN_BUDGET);
                return;
            }
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        StaGoggles.header(tooltip, "pressuriser");
        StaGoggles.stat(tooltip, "pressure", StaGoggles.pressureColor(pressure, HeatTuning.TANK_MAX_PRESSURE),
                "pressure_of", StaGoggles.whole(pressure), StaGoggles.whole(getTargetPressure()));
        if (venting > 0.0D) {
            StaGoggles.note(tooltip, ChatFormatting.AQUA, "pressuriser_venting");
        } else if (getSpeed() == 0.0F) {
            StaGoggles.note(tooltip, ChatFormatting.GRAY, "pressuriser_idle");
        }
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putDouble(KEY_PRESSURE, pressure);
        tag.putDouble(KEY_VENTING, venting);
        if (!clientPacket) {
            tag.putInt(KEY_COOLDOWN, cooldown);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        pressure = tag.contains(KEY_PRESSURE, Tag.TAG_DOUBLE)
                ? Mth.clamp(tag.getDouble(KEY_PRESSURE), HeatTuning.AMBIENT_PRESSURE,
                        HeatTuning.PRESSURISER_MAX_PRESSURE)
                : HeatTuning.AMBIENT_PRESSURE;
        venting = tag.getDouble(KEY_VENTING);
        if (!clientPacket) {
            cooldown = tag.contains(KEY_COOLDOWN, Tag.TAG_INT) ? tag.getInt(KEY_COOLDOWN)
                    : HeatTuning.PRESSURISER_INTERVAL;
        }
    }
}
