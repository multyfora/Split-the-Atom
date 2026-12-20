package net.multyfora.sta.reactor.corium;

import static net.multyfora.sta.reactor.MeltdownTuning.*;

import java.util.Arrays;

import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.fuel.FuelRodBlockEntity;
import net.multyfora.sta.fuel.RodThermal;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.particle.StaParticles;
import net.multyfora.sta.radiation.Irradiation;
import net.multyfora.sta.radiation.ReactorContainment;
import net.multyfora.sta.reactor.HydrogenClouds;
import net.multyfora.sta.reactor.ReactorAccidents;
import net.multyfora.sta.reactor.ReactorTuning;
import net.multyfora.sta.vat.SteelVatBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

public class CoriumBlockEntity extends BlockEntity implements Measurable {

    private static final String KEY_MASS = "Mass";
    private static final String KEY_CAPACITY = "Capacity";
    private static final String KEY_KELVIN = "Kelvin";
    private static final String KEY_DECAY = "Decay";
    private static final String KEY_ZIRCONIUM = "Zirconium";
    private static final String KEY_IRRADIATION = "Irradiation";
    private static final String KEY_ABLATION = "Ablation";
    private static final String KEY_BOILED = "Boiled";
    private static final String KEY_WET = "Wet";
    private static final String KEY_QUENCHED = "Quenched";
    private static final int THERMAL_INTERVAL = 20;
    private static final double OXIDATION_HEAT = OXIDATION_HEAT_SECONDS * 20.0D * ReactorTuning.ROD_POWER;
    private static final double IN_VESSEL_FCI_CHANCE = 0.02D;

    private double mass = 1.0D;
    private double capacity = ReactorTuning.ROD_POWER / FUEL_HEATUP_K_PER_TICK;
    private double kelvin = HeatTuning.AMBIENT_TEMPERATURE;
    private double[] decay = new double[DECAY_SECONDS.length];
    private double zirconium;
    private Irradiation irradiation = Irradiation.FRESH;
    private double ablation;
    private double boiled;
    private boolean wet;
    private boolean quenched;
    private int clock;
    private long stamp = Long.MIN_VALUE;

    public CoriumBlockEntity(BlockPos pos, BlockState state) {
        super(SplittheAtom.CORIUM_ENTITY.get(), pos, state);
    }

    public void absorbRod(RodThermal thermal, Irradiation rodIrradiation, long now) {
        mass = 1.0D;
        capacity = thermal.heatCapacity();
        kelvin = Math.max(thermal.fuelK(), CORIUM_LIQUIDUS_K + 50.0D);
        decay = thermal.decayGroups();
        zirconium = (1.0D - thermal.oxidation()) * HYDROGEN_PER_ROD;
        irradiation = rodIrradiation.decayed(now);
        setChanged();
    }

    public void absorbFuel(FuelRodBlockEntity rod, long now) {
        absorbRod(rod.thermal(), rod.getIrradiation(), now);
    }

    void merge(CoriumBlockEntity other, double share) {
        long now = level == null ? 0L : level.getGameTime();
        double energy = kelvin * capacity + other.kelvin * other.capacity * share;
        mass += other.mass * share;
        capacity += other.capacity * share;
        kelvin = energy / capacity;
        for (int k = 0; k < decay.length; k++) {
            decay[k] += other.decay[k] * share;
        }
        zirconium += other.zirconium * share;
        Irradiation mine = irradiation.decayed(now);
        Irradiation theirs = other.irradiation.decayed(now);
        irradiation = new Irradiation(mine.shortLived() + (float) (theirs.shortLived() * share),
                mine.longLived() + (float) (theirs.longLived() * share), now);
        setChanged();
    }

    private void copyShare(CoriumBlockEntity from, double share) {
        mass = from.mass;
        capacity = from.capacity;
        kelvin = from.kelvin;
        decay = from.decay.clone();
        zirconium = from.zirconium;
        irradiation = from.irradiation;
        scale(share);
    }

    private void scale(double share) {
        mass *= share;
        capacity *= share;
        for (int k = 0; k < decay.length; k++) {
            decay[k] *= share;
        }
        zirconium *= share;
        irradiation = new Irradiation((float) (irradiation.shortLived() * share),
                (float) (irradiation.longLived() * share), irradiation.stamp());
    }

    void tick(ServerLevel level) {
        if (mass <= 0.0D) {
            return;
        }
        clock++;
        if (clock % THERMAL_INTERVAL == 0) {
            thermal(level, THERMAL_INTERVAL);
        }
        if (clock % CORIUM_MOVE_INTERVAL == 0 && getBlockState().getValue(CoriumBlock.MOLTEN)) {
            move(level);
        }
    }

    private void thermal(ServerLevel level, int ticks) {
        long now = level.getGameTime();
        double seconds = ticks * SECONDS_PER_TICK;
        if (stamp != Long.MIN_VALUE && now - stamp > ticks) {
            seconds = (now - stamp) * SECONDS_PER_TICK;
        }
        stamp = now;
        double generated = 0.0D;
        for (int k = 0; k < decay.length; k++) {
            decay[k] *= Math.exp(-seconds / DECAY_SECONDS[k]);
            generated += decay[k];
        }
        double heat = generated * ticks;

        SteelVatBlockEntity vat = ReactorContainment.vatAround(level, worldPosition);
        boolean submerged = vat != null && vat.submerges(worldPosition.getY());
        int waterSides = 0;
        for (Direction direction : Direction.values()) {
            if (level.getFluidState(worldPosition.relative(direction)).getType().isSame(Fluids.WATER)) {
                waterSides++;
            }
        }
        boolean steam = submerged || waterSides > 0 || vat != null && vat.getCoolantLevel() > 0.0D;

        if (zirconium > 0.0D && steam && kelvin > OXIDATION_ONSET_K) {
            double hydrogen = zirconium * Math.min(1.0D, bakerJust(kelvin) * seconds);
            zirconium -= hydrogen;
            heat += hydrogen / HYDROGEN_PER_ROD * OXIDATION_HEAT;
            if (vat != null && vat.isSealed()) {
                vat.addHydrogen(hydrogen);
            } else {
                HydrogenClouds.release(level, worldPosition.above(), hydrogen);
            }
        }

        double lost = 0.0D;
        boolean molten = getBlockState().getValue(CoriumBlock.MOLTEN);
        if (submerged) {
            double quench = Math.max(0.0D, kelvin - vat.getTemperature()) * capacity
                    * (1.0D - Math.exp(-ticks / CORIUM_QUENCH_TICKS));
            vat.absorbHeat(quench);
            lost += quench;
            if (!quenched && molten && level.random.nextDouble() < IN_VESSEL_FCI_CHANCE * Math.min(1.0D, mass / 4.0D)) {
                fuelCoolantInteraction(level);
            }
            quenched = true;
        } else if (waterSides > 0) {
            double quench = Math.max(0.0D, kelvin - 373.15D) * capacity
                    * (1.0D - Math.exp(-ticks / CORIUM_WATER_TICKS)) * waterSides / 6.0D;
            boiled += quench;
            lost += quench;
            if (!wet && molten && level.random.nextDouble() < CORIUM_FCI_CHANCE * Math.min(1.0D, mass / 4.0D)) {
                fuelCoolantInteraction(level);
            }
            wet = true;
            while (boiled >= WATER_BLOCK_KJ && boilAway(level)) {
                boiled -= WATER_BLOCK_KJ;
            }
        } else {
            wet = false;
        }
        if (!submerged) {
            double share = CORIUM_RADIATION * capacity / Math.cbrt(Math.max(1.0D, mass))
                    * Math.pow(kelvin / 2000.0D, 3.0D);
            lost += share * Math.max(0.0D, kelvin - HeatTuning.AMBIENT_TEMPERATURE) * ticks;
        }

        BlockPos below = worldPosition.below();
        BlockState under = level.getBlockState(below);
        if (level.getBlockEntity(below) instanceof FuelRodBlockEntity rod) {
            double contact = Math.max(0.0D, kelvin - rod.thermal().fuelK()) * capacity
                    * (1.0D - Math.exp(-ticks / CORIUM_CONTACT_TICKS));
            rod.thermal().deposit(contact);
            lost += contact;
        } else if (kelvin > CORIUM_HOT_K && !(under.getBlock() instanceof CoriumBlock)
                && !passable(level, below, under)) {
            double down = CORIUM_DOWNWARD * heat;
            lost += down;
            float hardness = under.getDestroySpeed(level, below);
            if (hardness >= 0.0F) {
                ablation += down;
                double needed = Math.clamp(hardness, ABLATION_MIN_HARDNESS, ABLATION_MAX_HARDNESS)
                        * ABLATION_KJ_PER_HARDNESS;
                if (ablation >= needed) {
                    ablation = 0.0D;
                    level.destroyBlock(below, false);
                    level.sendParticles(StaParticles.STEAM.get(), below.getX() + 0.5D, below.getY() + 0.5D,
                            below.getZ() + 0.5D, 12, 0.4D, 0.4D, 0.4D, 0.05D);
                }
            }
        }

        kelvin = Math.max(HeatTuning.AMBIENT_TEMPERATURE, kelvin + (heat - lost) / capacity);
        updateState(level);

        boolean contained = vat != null && vat.isSealed();
        if (!contained && molten && clock % RELEASE_INTERVAL < THERMAL_INTERVAL) {
            double fraction = CORIUM_RELEASE_PER_SECOND * RELEASE_INTERVAL * SECONDS_PER_TICK;
            ReactorAccidents.release(level, Vec3.atCenterOf(worldPosition.above()),
                    irradiation.shortGray(now) * fraction, irradiation.longGray(now) * fraction);
            irradiation = irradiation.decayed(now).scaled(1.0D - fraction);
        }
        setChanged();
    }

    private void updateState(ServerLevel level) {
        BlockState state = getBlockState();
        boolean molten = state.getValue(CoriumBlock.MOLTEN);
        boolean nextMolten = molten ? kelvin >= CORIUM_SOLIDUS_K : kelvin >= CORIUM_LIQUIDUS_K;
        boolean hot = kelvin >= CORIUM_HOT_K;
        if (nextMolten != molten || hot != state.getValue(CoriumBlock.HOT)) {
            level.setBlock(worldPosition, state.setValue(CoriumBlock.MOLTEN, nextMolten).setValue(CoriumBlock.HOT, hot),
                    Block.UPDATE_ALL);
        }
    }

    private void move(ServerLevel level) {
        BlockPos below = worldPosition.below();
        BlockState under = level.getBlockState(below);
        if (level.getBlockEntity(below) instanceof CoriumBlockEntity pool) {
            pool.merge(this, 1.0D);
            mass = 0.0D;
            level.removeBlock(worldPosition, false);
            return;
        }
        if (passable(level, below, under) || under.getFluidState().getType().isSame(Fluids.WATER)) {
            if (under.getFluidState().getType().isSame(Fluids.WATER)) {
                level.playSound(null, below, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 2.0F, 0.6F);
                if (!wet && level.random.nextDouble() < CORIUM_FCI_CHANCE * Math.min(1.0D, mass / 4.0D)) {
                    fuelCoolantInteraction(level);
                    if (isRemoved()) {
                        return;
                    }
                }
            }
            relocate(level, below, 1.0D);
            return;
        }
        if (mass <= CORIUM_SPREAD_MASS) {
            return;
        }
        Direction direction = Direction.Plane.HORIZONTAL.getRandomDirection(level.random);
        BlockPos side = worldPosition.relative(direction);
        if (passable(level, side, level.getBlockState(side))) {
            relocate(level, side, 1.0D / 3.0D);
        }
    }

    private void relocate(ServerLevel level, BlockPos target, double share) {
        BlockState state = getBlockState();
        level.setBlock(target, state, Block.UPDATE_ALL);
        if (!(level.getBlockEntity(target) instanceof CoriumBlockEntity moved)) {
            return;
        }
        moved.copyShare(this, share);
        moved.wet = wet;
        moved.quenched = quenched;
        if (share >= 1.0D) {
            mass = 0.0D;
            level.removeBlock(worldPosition, false);
        } else {
            scale(1.0D - share);
            setChanged();
        }
    }

    private boolean boilAway(ServerLevel level) {
        for (Direction direction : Direction.values()) {
            BlockPos pos = worldPosition.relative(direction);
            if (level.getFluidState(pos).getType().isSame(Fluids.WATER)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.sendParticles(StaParticles.STEAM.get(), pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                        16, 0.4D, 0.4D, 0.4D, 0.08D);
                level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.8F);
                return true;
            }
        }
        return false;
    }

    private void fuelCoolantInteraction(ServerLevel level) {
        double energy = FCI_EFFICIENCY * capacity * Math.max(0.0D, kelvin - 373.15D);
        kelvin = Math.max(CORIUM_SOLIDUS_K - 100.0D, kelvin - FCI_EFFICIENCY * (kelvin - 373.15D) * 4.0D);
        ReactorAccidents.steamExplosion(level, Vec3.atCenterOf(worldPosition), energy, 1.0F, 1.0F, true);
    }

    private static boolean passable(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty()
                && state.getDestroySpeed(level, pos) >= 0.0F;
    }

    public double getMass() {
        return mass;
    }

    public double getKelvin() {
        return kelvin;
    }

    public double getDecayHeat() {
        return Arrays.stream(decay).sum();
    }

    public double getZirconium() {
        return zirconium;
    }

    public void setKelvin(double value) {
        kelvin = value;
        setChanged();
    }

    public void prime(double massRods, double kelvinValue, double decayHeat) {
        mass = massRods;
        capacity = massRods * ReactorTuning.ROD_POWER / FUEL_HEATUP_K_PER_TICK;
        kelvin = kelvinValue;
        Arrays.fill(decay, 0.0D);
        decay[decay.length - 1] = decayHeat;
        setChanged();
    }

    public double grayPerHour(long now) {
        return irradiation.grayPerHour(now) * CORIUM_EXPOSURE + 2.0E-5D * mass;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble(KEY_MASS, mass);
        tag.putDouble(KEY_CAPACITY, capacity);
        tag.putDouble(KEY_KELVIN, kelvin);
        tag.putLongArray(KEY_DECAY, Arrays.stream(decay).mapToLong(Double::doubleToRawLongBits).toArray());
        tag.putDouble(KEY_ZIRCONIUM, zirconium);
        tag.put(KEY_IRRADIATION, irradiation.save());
        tag.putDouble(KEY_ABLATION, ablation);
        tag.putDouble(KEY_BOILED, boiled);
        tag.putBoolean(KEY_WET, wet);
        tag.putBoolean(KEY_QUENCHED, quenched);
        if (stamp != Long.MIN_VALUE) {
            tag.putLong("Stamp", stamp);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mass = tag.getDouble(KEY_MASS);
        capacity = tag.contains(KEY_CAPACITY) ? tag.getDouble(KEY_CAPACITY) : capacity;
        kelvin = tag.contains(KEY_KELVIN) ? tag.getDouble(KEY_KELVIN) : kelvin;
        long[] packed = tag.getLongArray(KEY_DECAY);
        for (int k = 0; k < decay.length; k++) {
            decay[k] = k < packed.length ? Double.longBitsToDouble(packed[k]) : 0.0D;
        }
        zirconium = tag.getDouble(KEY_ZIRCONIUM);
        irradiation = tag.contains(KEY_IRRADIATION) ? Irradiation.load(tag.getCompound(KEY_IRRADIATION))
                : Irradiation.FRESH;
        ablation = tag.getDouble(KEY_ABLATION);
        boiled = tag.getDouble(KEY_BOILED);
        wet = tag.getBoolean(KEY_WET);
        quenched = tag.getBoolean(KEY_QUENCHED);
        stamp = tag.contains("Stamp") ? tag.getLong("Stamp") : Long.MIN_VALUE;
    }
}
