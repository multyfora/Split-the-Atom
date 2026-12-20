package net.multyfora.sta.fuel;

import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.radiation.Irradiation;
import net.multyfora.sta.reactor.HydrogenClouds;
import net.multyfora.sta.reactor.MeltdownTuning;
import net.multyfora.sta.reactor.ReactorAccidents;
import net.multyfora.sta.reactor.ReactorTuning;
import net.multyfora.sta.reactor.corium.CoriumBlock;
import net.multyfora.sta.reactor.corium.CoriumBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

public class FuelRodBlockEntity extends BlockEntity implements Measurable {

    private static final String ENRICHMENT_KEY = "Enrichment";
    private static final String IRRADIATION_KEY = "Irradiation";
    private static final String BURNUP_KEY = "Burnup";
    private static final long ACTIVITY_TIMEOUT = 50L;
    private static final int LOOSE_INTERVAL = 20;

    private Float enrichment;
    private Irradiation irradiation = Irradiation.FRESH;
    private float burnup;
    private double activity;
    private long activityStamp = Long.MIN_VALUE;
    private final RodThermal thermal = new RodThermal();

    public FuelRodBlockEntity(BlockPos pos, BlockState state) {
        super(SplittheAtom.FUEL_ROD_ENTITY.get(), pos, state);
    }

    public Float getEnrichment() {
        return enrichment;
    }

    public void setEnrichment(Float value) {
        enrichment = value;
        setChanged();
    }

    public Irradiation getIrradiation() {
        return irradiation;
    }

    public float getBurnup() {
        return burnup;
    }

    public void setBurnup(float value) {
        int shade = Burnup.shade(burnup);
        burnup = Math.clamp(value, 0.0F, 1.0F);
        setChanged();
        if (level != null && !level.isClientSide && Burnup.shade(burnup) != shade) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void leak(ServerLevel level, double fraction) {
        long now = level.getGameTime();
        ReactorAccidents.release(level, Vec3.atCenterOf(worldPosition), irradiation.shortGray(now) * fraction,
                irradiation.longGray(now) * fraction);
        irradiation = irradiation.decayed(now).scaled(1.0D - fraction);
        setChanged();
    }

    public void deplete(double fraction) {
        irradiation = irradiation.scaled(1.0D - fraction);
        setChanged();
    }

    public RodThermal thermal() {
        return thermal;
    }

    void tickLoose(ServerLevel level) {
        if (level.getGameTime() % LOOSE_INTERVAL != worldPosition.asLong() % LOOSE_INTERVAL) {
            return;
        }
        if (!thermal.untended() || !thermal.warm()) {
            return;
        }
        double cover = 0.0D;
        for (Direction direction : Direction.values()) {
            if (direction != Direction.DOWN && level.getFluidState(worldPosition.relative(direction)).getType().isSame(Fluids.WATER)) {
                cover = 1.0D;
                break;
            }
        }
        RodThermal.Conditions at = new RodThermal.Conditions(cover > 0.0D ? 300.0D : HeatTuning.AMBIENT_TEMPERATURE,
                HeatTuning.AMBIENT_TEMPERATURE, cover > 0.0D, false, false);
        thermal.catchUp(level.getGameTime() - LOOSE_INTERVAL);
        double rated = ReactorTuning.ROD_POWER * ReactorTuning.enrichmentFactor(enrichment);
        double hydrogen = 0.0D;
        boolean breached = false;
        boolean melted = false;
        for (int i = 0; i < LOOSE_INTERVAL; i++) {
            RodThermal.Step step = thermal.tick(0.0D, rated, cover, at);
            hydrogen += step.hydrogen();
            breached |= step.breached();
            melted |= step.melted();
        }
        thermal.untended();
        thermal.catchUp(level.getGameTime());
        setChanged();
        HydrogenClouds.release(level, worldPosition.above(), hydrogen);
        if (breached) {
            leak(level, MeltdownTuning.GAP_RELEASE);
        }
        if (melted) {
            leak(level, MeltdownTuning.MELT_RELEASE);
            RodThermal kept = thermal;
            Irradiation dose = irradiation;
            level.setBlock(worldPosition, CoriumBlock.molten(SplittheAtom.CORIUM.get()), Block.UPDATE_ALL);
            if (level.getBlockEntity(worldPosition) instanceof CoriumBlockEntity corium) {
                corium.absorbRod(kept, dose, level.getGameTime());
            }
        }
    }

    public double activity(long now) {
        return now - activityStamp <= ACTIVITY_TIMEOUT ? activity : 0.0D;
    }

    public void irradiate(double fraction, long ticks) {
        if (level == null) {
            return;
        }
        long now = level.getGameTime();
        activity = Math.max(0.0D, fraction);
        activityStamp = now;
        if (activity > 0.0D) {
            irradiation = irradiation.irradiate(activity, ticks, now);
            double fresh = activity / (ReactorTuning.enrichmentFactor(enrichment) * Burnup.fuelLeft(burnup));
            setBurnup((float) (burnup + fresh * ticks / Burnup.LIFE_TICKS));
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        enrichment = input.get(Enrichment.ENRICHMENT.get());
        irradiation = input.getOrDefault(Irradiation.COMPONENT.get(), Irradiation.FRESH);
        burnup = input.getOrDefault(Burnup.COMPONENT.get(), 0.0F);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (enrichment != null) {
            components.set(Enrichment.ENRICHMENT.get(), enrichment);
        }
        if (!irradiation.equals(Irradiation.FRESH)) {
            components.set(Irradiation.COMPONENT.get(), level == null ? irradiation
                    : irradiation.decayed(level.getGameTime()));
        }
        if (burnup > 0.0F) {
            components.set(Burnup.COMPONENT.get(), burnup);
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove(ENRICHMENT_KEY);
        tag.remove(IRRADIATION_KEY);
        tag.remove(BURNUP_KEY);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (enrichment != null) {
            tag.putFloat(ENRICHMENT_KEY, enrichment);
        }
        if (!irradiation.equals(Irradiation.FRESH)) {
            tag.put(IRRADIATION_KEY, irradiation.save());
        }
        if (burnup > 0.0F) {
            tag.putFloat(BURNUP_KEY, burnup);
        }
        thermal.write(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        enrichment = tag.contains(ENRICHMENT_KEY) ? tag.getFloat(ENRICHMENT_KEY) : null;
        irradiation = tag.contains(IRRADIATION_KEY) ? Irradiation.load(tag.getCompound(IRRADIATION_KEY))
                : Irradiation.FRESH;
        int shade = Burnup.shade(burnup);
        burnup = tag.getFloat(BURNUP_KEY);
        thermal.read(tag);
        if (level != null && level.isClientSide && Burnup.shade(burnup) != shade) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
