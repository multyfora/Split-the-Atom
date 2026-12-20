package net.multyfora.sta.condenser;

import java.util.List;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.multyfora.sta.instrument.Measurable;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaGoggles;
import net.multyfora.sta.StaNbt;
import net.multyfora.sta.fluid.StaFluids;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.heat.SteamSink;
import net.multyfora.sta.heat.TankHeat;
import net.multyfora.sta.heat.WaterPhysics;
import net.multyfora.sta.pipe.PipePressure;
import net.multyfora.sta.tower.CoolingTowerBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public class CondenserBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, SteamSink, Measurable {

    private static final String KEY_SHAPE = "Shape";
    private static final String KEY_SIZE = "Size";
    private static final String KEY_STEAM = "Steam";
    private static final String KEY_WATER = "Water";
    private static final String KEY_CONDENSED = "Condensed";
    private static final String KEY_SHELL = "ShellTemperature";
    private static final String KEY_CONDENSING = "CondensingRate";
    private static final String KEY_BACKLOG = "Backlog";
    private static final String KEY_COOLANT = "Coolant";
    private static final String KEY_COOLANT_TEMPERATURE = "CoolantTemperature";
    private static final String KEY_COOLANT_FLOW = "CoolantFlow";
    private static final String KEY_COOLANT_IN = "CoolantInletTemperature";
    private static final String KEY_COOLANT_OUT = "CoolantOutletTemperature";

    private static final int STEAM_TANK = 0;
    private static final int WATER_TANK = 1;

    public record Contents(int steam, int water, int coolant, double coolantKelvin) {

        public static final Contents EMPTY = new Contents(0, 0, 0, CondenserTuning.COOLANT_SUPPLY_TEMPERATURE);

        public Contents plus(Contents other) {
            return new Contents(steam + other.steam, water + other.water, coolant + other.coolant,
                    TankHeat.mix(coolantKelvin, coolant, other.coolant, other.coolantKelvin));
        }
    }

    private CondenserStructure.Shape shape;
    private int steam;
    private int water;
    private int condensed;
    private double condenseRemainder;
    private int coolant;
    private double coolantKelvin = CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
    private int coolantIn;
    private double coolantFlow;
    private double coolantInKelvin = CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
    private double coolantOutKelvin = CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
    private double shellKelvin = CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
    private double condensingRate;
    private int backlog;
    private double supplyKelvin = CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
    private boolean fed;
    private int syncCooldown;
    private boolean dirty;

    private final IFluidHandler shell = new Shell();
    private final IFluidHandler waterbox = new Waterbox();

    public CondenserBlockEntity(BlockPos pos, BlockState state) {
        this(SplittheAtom.CONDENSER_ENTITY.get(), pos, state);
    }

    public CondenserBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        setLazyTickRate(20);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, SplittheAtom.CONDENSER_ENTITY.get(),
                (be, side) -> be.isWaterboxFace(side) ? be.waterbox : be.shell);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    public CondenserStructure.Shape getShape() {
        return shape;
    }

    public boolean isController() {
        return shape != null && shape.min().equals(worldPosition);
    }

    public CondenserBlockEntity controller() {
        if (shape == null || level == null) {
            return null;
        }
        if (isController()) {
            return this;
        }
        return level.getBlockEntity(shape.min()) instanceof CondenserBlockEntity head && shape.equals(head.shape)
                ? head : null;
    }

    public boolean isFormed() {
        return controller() != null;
    }

    public boolean isWaterboxFace(Direction side) {
        return shape != null && side != null && side.getAxis() == shape.axis()
                && !shape.contains(worldPosition.relative(side));
    }

    void link(CondenserStructure.Shape formed) {
        if (formed == null ? shape == null : formed.equals(shape)) {
            return;
        }
        shape = formed;
        condensed = 0;
        condensingRate = 0.0D;
        coolantFlow = 0.0D;
        backlog = 0;
        shellKelvin = CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
        }
        notifyUpdate();
    }

    Contents surrender() {
        Contents held = new Contents(steam, water, coolant, coolantKelvin);
        steam = 0;
        water = 0;
        coolant = 0;
        return held;
    }

    void park(Contents held) {
        steam = held.steam();
        water = held.water();
        coolant = held.coolant();
        coolantKelvin = held.coolantKelvin();
        setChanged();
    }

    void adopt(Contents held) {
        steam = Math.min(held.steam(), steamCapacity());
        water = Math.min(held.water(), hotwellCapacity());
        coolant = Math.min(held.coolant(), coolantCapacity());
        coolantKelvin = held.coolantKelvin();
        dirty = true;
    }

    public int blocks() {
        return shape == null ? 0 : shape.volume();
    }

    public int steamCapacity() {
        return blocks() * CondenserTuning.STEAM_PER_BLOCK;
    }

    public int hotwellCapacity() {
        return blocks() * CondenserTuning.HOTWELL_PER_BLOCK;
    }

    public int condenseRate() {
        return blocks() * CondenserTuning.CONDENSE_PER_BLOCK;
    }

    public int coolantCapacity() {
        return blocks() * CondenserTuning.COOLANT_PER_BLOCK;
    }

    public int getCoolant() {
        CondenserBlockEntity head = controller();
        return head == null ? 0 : head.coolant;
    }

    public double getCoolantTemperature() {
        CondenserBlockEntity head = controller();
        return head == null ? HeatTuning.AMBIENT_TEMPERATURE : head.coolantKelvin;
    }

    public double getCoolantInletTemperature() {
        CondenserBlockEntity head = controller();
        return head == null ? HeatTuning.AMBIENT_TEMPERATURE : head.coolantInKelvin;
    }

    public double getCoolantOutletTemperature() {
        CondenserBlockEntity head = controller();
        return head == null ? HeatTuning.AMBIENT_TEMPERATURE : head.coolantOutKelvin;
    }

    public double getCoolantFlow() {
        CondenserBlockEntity head = controller();
        return head == null ? 0.0D : head.coolantFlow;
    }

    public double getCondensingRate() {
        return condensingRate;
    }

    public int getSteam() {
        CondenserBlockEntity head = controller();
        return head == null ? 0 : head.steam;
    }

    public int getWater() {
        CondenserBlockEntity head = controller();
        return head == null ? 0 : head.water;
    }

    public int getCondensed() {
        CondenserBlockEntity head = controller();
        return head == null ? 0 : head.condensed;
    }

    @Override
    public double getPressure() {
        CondenserBlockEntity head = controller();
        if (head == null) {
            return HeatTuning.AMBIENT_PRESSURE;
        }
        double backedUp = head.steamCapacity() <= 0 ? 1.0D : head.backlog / (double) head.steamCapacity();
        double vacuum = Math.max(HeatTuning.TANK_MIN_PRESSURE, WaterPhysics.saturationPressureKPa(head.shellKelvin));
        return vacuum + backedUp * (CondenserTuning.BACKED_UP - vacuum);
    }

    @Override
    public double getTemperature() {
        return WaterPhysics.boilingPointKelvin(getPressure());
    }

    @Override
    public int receiveSteam(int amount) {
        CondenserBlockEntity head = controller();
        if (head == null || amount <= 0) {
            return 0;
        }
        int taken = Math.min(amount, head.steamCapacity() - head.steam);
        if (taken > 0) {
            head.steam += taken;
            head.dirty = true;
        }
        return taken;
    }

    private int takeWater(int amount) {
        CondenserBlockEntity head = controller();
        if (head == null || amount <= 0) {
            return 0;
        }
        int taken = Math.min(amount, head.water);
        head.water -= taken;
        head.dirty |= taken > 0;
        return taken;
    }

    private int fillCoolant(FluidStack resource, IFluidHandler.FluidAction action) {
        CondenserBlockEntity head = controller();
        if (head == null || resource.isEmpty() || !resource.getFluid().isSame(Fluids.WATER)) {
            return 0;
        }
        int taken = Math.min(resource.getAmount(), head.coolantCapacity() - head.coolant);
        if (taken <= 0 || action.simulate()) {
            return Math.max(0, taken);
        }
        fed = true;
        head.coolantKelvin = TankHeat.mix(head.coolantKelvin, head.coolant, taken, supplyKelvin);
        head.coolantInKelvin = supplyKelvin;
        head.coolant += taken;
        head.coolantIn += taken;
        head.dirty = true;
        return taken;
    }

    private int takeCoolant(int amount) {
        CondenserBlockEntity head = controller();
        if (head == null || amount <= 0) {
            return 0;
        }
        int taken = Math.min(amount, head.coolant);
        head.coolant -= taken;
        if (taken > 0) {
            head.coolantOutKelvin += (head.coolantKelvin - head.coolantOutKelvin) * 0.2D;
            head.dirty = true;
        }
        return taken;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || !isController()) {
            return;
        }
        int before = condensed;
        condensed = 0;
        coolantFlow += (coolantIn - coolantFlow) * 0.05D;
        coolantIn = 0;
        double waterCapacity = coolant * HeatTuning.TANK_LIQUID_SPECIFIC_HEAT;
        double conductance = Math.min(blocks() * CondenserTuning.BLOCK_CONDUCTANCE, waterCapacity);
        double ceiling = WaterPhysics.boilingPointKelvin(CondenserTuning.BACKED_UP);
        if (steam > 0 && conductance > 0.0D && coolantKelvin < ceiling) {
            condenseRemainder += conductance * (ceiling - coolantKelvin) / HeatTuning.TANK_LATENT_HEAT;
            condensed = Math.max(0, Math.min((int) condenseRemainder, Math.min(steam, hotwellCapacity() - water)));
            condenseRemainder = Math.min(condenseRemainder - condensed, 1.0D);
            if (condensed > 0) {
                steam -= condensed;
                water += condensed;
                coolantKelvin += condensed * HeatTuning.TANK_LATENT_HEAT / waterCapacity;
                dirty = true;
            }
        } else {
            condenseRemainder = 0.0D;
        }
        condensingRate += (condensed - condensingRate) * 0.1D;
        double nextShell = conductance > 0.0D
                ? Math.min(ceiling, coolantKelvin + condensingRate * HeatTuning.TANK_LATENT_HEAT / conductance)
                : Math.max(coolantKelvin, shellKelvin);
        dirty |= Math.abs(nextShell - shellKelvin) > 0.05D || backlog != steam || before != condensed;
        shellKelvin = nextShell;
        backlog = steam;
        if (dirty && ++syncCooldown >= CondenserTuning.SYNC_INTERVAL) {
            syncCooldown = 0;
            dirty = false;
            setChanged();
            sendData();
        }
    }

    @Override
    public void lazyTick() {
        super.lazyTick();
        if (level == null || level.isClientSide) {
            return;
        }
        if (fed) {
            fed = false;
            CoolingTowerBlockEntity basin = PipePressure.findOnRuns(level, worldPosition,
                    CoolingTowerBlockEntity.class, CoolingTowerBlockEntity::isBasin,
                    CondenserTuning.PIPE_SCAN_BUDGET);
            supplyKelvin = basin != null ? basin.getTemperature() : CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
        }
        if (controller() == null || (isController() && !shape.equals(CondenserStructure.survey(level,
                worldPosition).shape()))) {
            CondenserStructure.rebuild(level, worldPosition);
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        StaGoggles.header(tooltip, "condenser");
        CondenserBlockEntity head = controller();
        if (head == null) {
            CondenserStructure.Problem problem = level == null ? CondenserStructure.Problem.NONE
                    : CondenserStructure.survey(level, worldPosition).problem();
            StaGoggles.note(tooltip, ChatFormatting.RED, problem == CondenserStructure.Problem.NONE
                    ? "condenser_forming" : problem.key());
            return true;
        }
        StaGoggles.stat(tooltip, "condenser_rate", ChatFormatting.AQUA, "condensing_of",
                StaGoggles.whole(head.condensingRate), StaGoggles.whole(head.condenseRate()));
        StaGoggles.stat(tooltip, "condenser_hotwell", ChatFormatting.BLUE, "amount_of", StaGoggles.whole(head.water),
                StaGoggles.whole(head.hotwellCapacity()));
        StaGoggles.stat(tooltip, "condenser_coolant", ChatFormatting.AQUA, "condenser_coolant_flow",
                StaGoggles.number(head.coolantFlow), StaGoggles.celsius(head.coolantInKelvin),
                StaGoggles.celsius(head.coolantOutKelvin));
        if (head.water >= head.hotwellCapacity()) {
            StaGoggles.note(tooltip, ChatFormatting.RED, "condenser_hotwell_full");
        } else if (head.coolant <= 0) {
            StaGoggles.note(tooltip, ChatFormatting.RED, "condenser_no_coolant");
        } else if (head.coolantFlow < 1.0D && head.steam > 0) {
            StaGoggles.note(tooltip, ChatFormatting.YELLOW, "condenser_coolant_still");
        } else if (head.steam > head.steamCapacity() / 2) {
            StaGoggles.note(tooltip, ChatFormatting.YELLOW, "condenser_backing_up");
        }
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (shape != null) {
            StaNbt.putRelative(tag, KEY_SHAPE, worldPosition, shape.min());
            tag.putIntArray(KEY_SIZE, new int[] { shape.sizeX(), shape.sizeY(), shape.sizeZ(),
                    shape.square() == Direction.Axis.Z ? 1 : 0 });
        }
        if (isController() || shape == null) {
            tag.putInt(KEY_STEAM, steam);
            tag.putInt(KEY_WATER, water);
            tag.putInt(KEY_CONDENSED, condensed);
            tag.putDouble(KEY_SHELL, shellKelvin);
            tag.putDouble(KEY_CONDENSING, condensingRate);
            tag.putInt(KEY_BACKLOG, backlog);
            tag.putInt(KEY_COOLANT, coolant);
            tag.putDouble(KEY_COOLANT_TEMPERATURE, coolantKelvin);
            tag.putDouble(KEY_COOLANT_FLOW, coolantFlow);
            tag.putDouble(KEY_COOLANT_IN, coolantInKelvin);
            tag.putDouble(KEY_COOLANT_OUT, coolantOutKelvin);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        int[] size = tag.getIntArray(KEY_SIZE);
        BlockPos min = size.length >= 3 ? StaNbt.getRelative(tag, KEY_SHAPE, worldPosition) : null;
        shape = min == null ? null : new CondenserStructure.Shape(min, size[0], size[1], size[2],
                size.length > 3 && size[3] == 1 ? Direction.Axis.Z : Direction.Axis.X);
        steam = Math.max(0, tag.getInt(KEY_STEAM));
        water = Math.max(0, tag.getInt(KEY_WATER));
        condensed = Math.max(0, tag.getInt(KEY_CONDENSED));
        shellKelvin = tag.contains(KEY_SHELL) ? tag.getDouble(KEY_SHELL) : CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
        condensingRate = tag.getDouble(KEY_CONDENSING);
        backlog = Math.max(0, tag.getInt(KEY_BACKLOG));
        coolant = Math.max(0, tag.getInt(KEY_COOLANT));
        coolantKelvin = kelvin(tag, KEY_COOLANT_TEMPERATURE);
        coolantFlow = tag.getDouble(KEY_COOLANT_FLOW);
        coolantInKelvin = kelvin(tag, KEY_COOLANT_IN);
        coolantOutKelvin = kelvin(tag, KEY_COOLANT_OUT);
    }

    private static double kelvin(CompoundTag tag, String key) {
        return tag.contains(key) ? tag.getDouble(key) : CondenserTuning.COOLANT_SUPPLY_TEMPERATURE;
    }

    private class Shell implements IFluidHandler {

        @Override
        public int getTanks() {
            return 2;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            if (tank == STEAM_TANK) {
                int held = getSteam();
                return held <= 0 ? FluidStack.EMPTY : new FluidStack(StaFluids.STEAM.get(), held);
            }
            int held = getWater();
            return held <= 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, held);
        }

        @Override
        public int getTankCapacity(int tank) {
            CondenserBlockEntity head = controller();
            if (head == null) {
                return 0;
            }
            return tank == STEAM_TANK ? head.steamCapacity() : head.hotwellCapacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == STEAM_TANK && stack.is(StaFluids.STEAM.get());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!resource.is(StaFluids.STEAM.get())) {
                return 0;
            }
            if (action.simulate()) {
                CondenserBlockEntity head = controller();
                return head == null ? 0 : Math.min(resource.getAmount(), head.steamCapacity() - head.steam);
            }
            return receiveSteam(resource.getAmount());
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return resource.is(Fluids.WATER) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            int amount = action.simulate() ? Math.min(maxDrain, getWater()) : takeWater(maxDrain);
            return amount <= 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, amount);
        }
    }

    private class Waterbox implements IFluidHandler {

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            int held = getCoolant();
            return held <= 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, held);
        }

        @Override
        public int getTankCapacity(int tank) {
            CondenserBlockEntity head = controller();
            return head == null ? 0 : head.coolantCapacity();
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.getFluid().isSame(Fluids.WATER);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return fillCoolant(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return resource.is(Fluids.WATER) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            int amount = action.simulate() ? Math.min(maxDrain, getCoolant()) : takeCoolant(maxDrain);
            return amount <= 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, amount);
        }
    }
}
