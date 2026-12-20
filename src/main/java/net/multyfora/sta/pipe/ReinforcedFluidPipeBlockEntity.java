package net.multyfora.sta.pipe;

import java.util.ArrayList;
import java.util.List;

import it.unimi.dsi.fastutil.HashCommon;

import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaGoggles;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.tank.ReinforcedTankBlockEntity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class ReinforcedFluidPipeBlockEntity extends FluidPipeBlockEntity
        implements IHaveGoggleInformation, Measurable {

    private static final String KEY_PRESSURE = "PipePressure";
    private static final String KEY_TEMPERATURE = "PipeTemperature";

    private double pressure = HeatTuning.AMBIENT_PRESSURE;
    private double temperature = HeatTuning.AMBIENT_TEMPERATURE;
    private long scannedAt = -HeatTuning.PIPE_SCAN_INTERVAL;
    private int scanCooldown = HeatTuning.PIPE_SCAN_INTERVAL;
    private int exchangeCooldown = HeatTuning.PIPE_EXCHANGE_INTERVAL;

    public ReinforcedFluidPipeBlockEntity(BlockPos pos, BlockState state) {
        this(SplittheAtom.REINFORCED_FLUID_PIPE_ENTITY.get(), pos, state);
    }

    public ReinforcedFluidPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public double getPressure() {
        return pressure;
    }

    public double getTemperature() {
        return temperature;
    }

    public double getSuperheat() {
        return Math.max(0.0D, temperature - HeatTuning.AMBIENT_TEMPERATURE);
    }

    public boolean isOverPressure() {
        return pressure > HeatTuning.PIPE_MAX_PRESSURE;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (--scanCooldown <= 0) {
            scanCooldown = HeatTuning.PIPE_SCAN_INTERVAL;
            long time = level.getGameTime();
            if (time - scannedAt >= HeatTuning.PIPE_SCAN_INTERVAL || time < scannedAt) {
                scan(level);
            }
        }
        if (--exchangeCooldown <= 0) {
            exchangeCooldown = HeatTuning.PIPE_EXCHANGE_INTERVAL;
            exchange(level);
        }
    }

    private void exchange(ServerLevel level) {
        if (getSuperheat() <= 0.0D) {
            return;
        }

        BlockEntity above = level.getBlockEntity(worldPosition.above());
        if (!(above instanceof ReinforcedTankBlockEntity vessel)
                || !PipePressure.connections(level, worldPosition).contains(Direction.UP)) {
            return;
        }

        double charge = HeatTuning.PIPE_HEAT_CHARGE_MBT * HeatTuning.TANK_LIQUID_SPECIFIC_HEAT;
        if (vessel.drawHeatFrom(charge, temperature) <= 0.0D) {
            return;
        }
        coolRun(level);
    }

    private void coolRun(ServerLevel level) {
        for (BlockPos pos : PipePressure.run(level, worldPosition, HeatTuning.PIPE_SCAN_BUDGET)) {
            if (level.getBlockEntity(pos) instanceof ReinforcedFluidPipeBlockEntity pipe) {
                pipe.setTemperature(HeatTuning.AMBIENT_TEMPERATURE);
            }
        }
    }

    public void setPressure(double pressure) {
        double clamped = Mth.clamp(pressure, HeatTuning.TANK_MIN_PRESSURE, HeatTuning.TANK_MAX_PRESSURE);
        if (clamped == this.pressure) {
            return;
        }
        this.pressure = clamped;
        setChanged();
        notifyUpdate();
    }

    public double addPressure(double delta) {
        double before = this.pressure;
        this.pressure = Mth.clamp(this.pressure + delta, HeatTuning.TANK_MIN_PRESSURE,
                HeatTuning.TANK_MAX_PRESSURE);
        if (this.pressure == before) {
            return 0.0D;
        }
        setChanged();
        notifyUpdate();
        return this.pressure - before;
    }

    public void setTemperature(double temperature) {
        this.temperature = Mth.clamp(temperature, 0.0D, HeatTuning.MAX_TEMPERATURE);
        setChanged();
        notifyUpdate();
    }

    public void scan(ServerLevel level) {
        List<BlockPos> network = new ArrayList<>();
        PipePressure.Reading reading =
                PipePressure.scan(level, worldPosition, HeatTuning.PIPE_SCAN_BUDGET, network);
        long now = level.getGameTime();
        scannedAt = now;
        take(reading);
        for (BlockPos pos : network) {
            if (!pos.equals(worldPosition) && level.getBlockEntity(pos) instanceof ReinforcedFluidPipeBlockEntity pipe) {
                pipe.scannedAt = now;
                pipe.take(reading);
            }
        }
    }

    private void take(PipePressure.Reading reading) {
        boolean changed = false;

        if (reading.foundVessel()) {
            double pressure = Mth.clamp(reading.pressure(), HeatTuning.TANK_MIN_PRESSURE,
                    HeatTuning.TANK_MAX_PRESSURE);
            if (pressure != this.pressure) {
                this.pressure = pressure;
                changed = true;
            }

            double temperature = Mth.clamp(reading.temperature(), 0.0D, HeatTuning.MAX_TEMPERATURE);
            if (Math.abs(temperature - this.temperature) >= 1.0E-4D) {
                this.temperature = temperature;
                changed = true;
            }
        }

        if (!changed) {
            return;
        }
        setChanged();
        notifyUpdate();
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        double pressure = getPressure();
        StaGoggles.header(tooltip, "pipe");
        StaGoggles.stat(tooltip, "pressure", StaGoggles.pressureColor(pressure, HeatTuning.TANK_MAX_PRESSURE),
                "pressure_of", StaGoggles.whole(pressure), StaGoggles.whole(HeatTuning.TANK_MAX_PRESSURE));
        StaGoggles.stat(tooltip, "temperature", ChatFormatting.AQUA, "value",
                StaGoggles.celsius(getTemperature()));
        if (isOverPressure()) {
            StaGoggles.note(tooltip, ChatFormatting.GOLD, "stock_pipes_burst",
                    StaGoggles.whole(HeatTuning.PIPE_MAX_PRESSURE));
        }
        return true;
    }

    @Override
    public void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(compound, registries, clientPacket);
        compound.putDouble(KEY_PRESSURE, pressure);
        compound.putDouble(KEY_TEMPERATURE, temperature);
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(compound, registries, clientPacket);
        pressure = compound.contains(KEY_PRESSURE, Tag.TAG_DOUBLE)
                ? Mth.clamp(compound.getDouble(KEY_PRESSURE), HeatTuning.TANK_MIN_PRESSURE,
                        HeatTuning.TANK_MAX_PRESSURE)
                : HeatTuning.AMBIENT_PRESSURE;
        temperature = compound.contains(KEY_TEMPERATURE, Tag.TAG_DOUBLE)
                ? Mth.clamp(compound.getDouble(KEY_TEMPERATURE), 0.0D, HeatTuning.MAX_TEMPERATURE)
                : HeatTuning.AMBIENT_TEMPERATURE;
        if (!clientPacket) {
            long phase = HashCommon.mix(worldPosition.asLong());
            scanCooldown = 1 + (int) Math.floorMod(phase, (long) HeatTuning.PIPE_SCAN_INTERVAL);
            exchangeCooldown = 1 + (int) Math.floorMod(phase >>> 32, (long) HeatTuning.PIPE_EXCHANGE_INTERVAL);
        }
    }
}
