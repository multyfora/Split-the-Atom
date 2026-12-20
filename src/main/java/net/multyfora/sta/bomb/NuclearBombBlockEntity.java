package net.multyfora.sta.bomb;

import java.util.List;

import javax.annotation.Nullable;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.world.entity.player.Player;
import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaAdvancements;
import net.multyfora.sta.StaGoggles;
import net.multyfora.sta.StaSounds;
import net.multyfora.sta.compat.sable.SableCompat;
import net.multyfora.sta.fuel.Enrichment;
import net.multyfora.sta.nuke.NukeEffects;
import net.multyfora.sta.siren.NukeWarnings;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class NuclearBombBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {

    private static final String KEY_FUSE = "Fuse";
    private static final String KEY_FUSE_TYPE = "FuseType";
    private static final String KEY_TIMER = "TimerSeconds";
    private static final String KEY_ALTITUDE = "Altitude";
    private static final String KEY_ARMED = "Armed";
    private static final String KEY_POWERED = "Powered";
    private static final String KEY_ENRICHMENT = "Enrichment";
    private static final String KEY_PELLETS = "Pellets";
    private static final String KEY_CASING = "Casing";
    private static final String KEY_DYE = "Dye";
    private static final int SAFE = -1;
    private static final int DEFAULT_ALTITUDE = 64;

    private static final float ALARM_VOLUME = 6.0F;
    private static final int FINAL_SECONDS = 60;
    private static final int LAST_MOMENTS = 20;
    private static final int DOUBLE_O_SEVEN = 7 * 20;
    private static final int ARMED_CHIRP = 40;
    private static final double WITNESS_RADIUS = 32.0D;

    private int fuse = SAFE;
    private BombFuse fuseType = BombFuse.NONE;
    private int timerSeconds = -1;
    private int altitude = DEFAULT_ALTITUDE;
    private boolean armedFlag;
    private boolean powered;
    private boolean impactPending;
    private boolean chunkHeld;
    @Nullable
    private Float enrichment;
    @Nullable
    private Integer pellets;
    private BombCasing casing = BombCasing.DEFAULT;
    @Nullable
    private DyeColor dye;

    public NuclearBombBlockEntity(BlockPos pos, BlockState state) {
        super(SplittheAtom.NUCLEAR_BOMB_ENTITY.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        behaviours.add(new FuseValueBehaviour(this));
    }

    @Nullable
    public static BlockPos masterOf(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof NuclearBombBlock) {
            return pos;
        }
        if (state.getBlock() instanceof NuclearBombPartBlock) {
            BlockPos master = NuclearBombPartBlock.liveMaster(state, level, pos);
            return master != null && level.getBlockState(master).getBlock() instanceof NuclearBombBlock ? master : null;
        }
        return null;
    }

    public NuclearBombTier tier() {
        return ((NuclearBombBlock) getBlockState().getBlock()).tier();
    }

    public BombCasing casing() {
        return casing;
    }

    @Nullable
    public DyeColor dye() {
        return dye;
    }

    ItemStack recase(BombCasing next) {
        ItemStack old = casing.refund();
        casing = next;
        sync();
        return old;
    }

    void paint(@Nullable DyeColor next) {
        dye = next;
        sync();
    }

    public BombFuse fuseType() {
        return fuseType;
    }

    public int timerSeconds() {
        return timerSeconds > 0 ? timerSeconds : Math.max(1, tier().fuseTicks() / 20);
    }

    public void setTimerSeconds(int seconds) {
        timerSeconds = Mth.clamp(seconds, FuseValueBehaviour.MIN_SECONDS, FuseValueBehaviour.MAX_SECONDS);
        sync();
    }

    public int altitude() {
        return altitude;
    }

    public void setAltitude(int altitude) {
        this.altitude = altitude;
        sync();
    }

    public boolean armed() {
        return fuseType == BombFuse.TIMED ? fuse != SAFE : armedFlag;
    }

    public boolean counting() {
        return fuse != SAFE;
    }

    public int fuse() {
        return fuse;
    }

    private int fuseTicks() {
        return timerSeconds() * 20;
    }

    public float fuseProgress(float partialTick) {
        if (!counting()) {
            return 0.0F;
        }
        return Mth.clamp((fuseTicks() - fuse + partialTick) / fuseTicks(), 0.0F, 1.0F);
    }

    public Vec3 burstPoint() {
        return SableCompat.toWorld(level, Vec3.atCenterOf(worldPosition));
    }

    void fit(BombFuse type) {
        fuseType = type;
        fuse = SAFE;
        armedFlag = false;
        impactPending = false;
        setArmedState(false);
        sync();
    }

    ItemStack takeFuse() {
        ItemStack stack = fuseType.stack();
        fit(BombFuse.NONE);
        return stack;
    }

    void redstone(boolean signal) {
        if (signal == powered || level == null || level.isClientSide) {
            return;
        }
        powered = signal;
        setChanged();
        if (!signal) {
            return;
        }
        if (!BombConfig.enabled()) {
            if (fuseType.present()) {
                level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 1.0F, 0.6F);
            }
            return;
        }
        switch (fuseType) {
            case TIMED -> startCountdown();
            case ALTITUDE, IMPACT -> toggleArming();
            default -> {
            }
        }
    }

    public boolean arm() {
        if (level == null || level.isClientSide || !BombConfig.enabled()) {
            return false;
        }
        switch (fuseType) {
            case TIMED -> startCountdown();
            case ALTITUDE, IMPACT -> {
                if (!armedFlag) {
                    toggleArming();
                }
            }
            default -> {
                return false;
            }
        }
        return armed();
    }

    @Nullable
    public Float enrichment() {
        return enrichment;
    }

    private void startCountdown() {
        if (counting() || level == null) {
            return;
        }
        fuse = fuseTicks();
        setArmedState(true);
        level.playSound(null, worldPosition, StaSounds.BOMB_ARMED.get(), SoundSource.BLOCKS, ALARM_VOLUME, 1.0F);
        witness();
        sync();
    }

    private void toggleArming() {
        armedFlag = !armedFlag;
        impactPending = false;
        setArmedState(armedFlag);
        if (armedFlag) {
            level.playSound(null, worldPosition, StaSounds.BOMB_ARMED.get(), SoundSource.BLOCKS, ALARM_VOLUME, 1.2F);
            witness();
        } else {
            level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1.0F, 0.6F);
        }
        sync();
    }

    private void witness() {
        if (level instanceof ServerLevel server) {
            StaAdvancements.awardNear(server, burstPoint(), WITNESS_RADIUS, StaAdvancements.BOMB_ARMED);
        }
    }

    private void setArmedState(boolean armed) {
        if (level != null && !level.isClientSide && getBlockState().getValue(NuclearBombBlock.ARMED) != armed) {
            level.setBlock(worldPosition, getBlockState().setValue(NuclearBombBlock.ARMED, armed), Block.UPDATE_ALL);
        }
    }

    public void disarm(@Nullable Player player) {
        if (player != null && counting() && fuse <= DOUBLE_O_SEVEN) {
            StaAdvancements.award(player, StaAdvancements.BOMB_DEFUSED_LATE);
        }
        fuse = SAFE;
        armedFlag = false;
        impactPending = false;
        setArmedState(false);
        sync();
    }

    public void impact() {
        if (fuseType == BombFuse.IMPACT && armedFlag) {
            impactPending = true;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null) {
            return;
        }
        if (!level.isClientSide && (counting() || armedFlag) && !BombConfig.enabled()) {
            disarm(null);
        }
        if (level instanceof ServerLevel server && counting() != chunkHeld) {
            chunkHeld = counting();
            BombChunkLoading.hold(server, worldPosition, chunkHeld);
        }
        if (counting()) {
            if (fuse > 0) {
                fuse--;
            }
            if (level.isClientSide) {
                return;
            }
            setChanged();
            if (fuse <= 0) {
                detonate();
            } else {
                alarm();
                if (level instanceof ServerLevel server && fuse % 10 == 0) {
                    NukeWarnings.report(server, burstPoint(), tier().power(enrichment), NukeWarnings.HOLD_TICKS);
                }
            }
            return;
        }
        if (level.isClientSide || !armedFlag) {
            return;
        }
        if (fuseType == BombFuse.IMPACT && impactPending) {
            detonate();
            return;
        }
        if (fuseType == BombFuse.ALTITUDE && burstPoint().y < altitude) {
            detonate();
            return;
        }
        if (level.getGameTime() % ARMED_CHIRP == 0) {
            level.playSound(null, worldPosition, StaSounds.BOMB_BEEP.get(), SoundSource.BLOCKS, ALARM_VOLUME * 0.5F, 0.8F);
        }
    }

    private void alarm() {
        int interval = fuse <= LAST_MOMENTS ? 4 : fuse <= FINAL_SECONDS ? 10 : 20;
        if (fuse % interval == 0) {
            float pitch = 1.0F + 0.5F * fuseProgress(0.0F);
            level.playSound(null, worldPosition, StaSounds.BOMB_BEEP.get(), SoundSource.BLOCKS, ALARM_VOLUME, pitch);
        }
    }

    void detonate() {
        if (!(level instanceof ServerLevel server) || !BombConfig.enabled()
                || NukeEffects.active().size() >= NukeEffects.MAX_ACTIVE) {
            return;
        }
        Vec3 burst = burstPoint();
        float power = tier().power(enrichment);
        fuseType = BombFuse.NONE;
        fuse = SAFE;
        armedFlag = false;
        casing = BombCasing.DEFAULT;
        server.removeBlock(worldPosition, false);
        NukeEffects.detonate(server, burst, power, true);
    }

    @Override
    public void remove() {
        if (level instanceof ServerLevel server) {
            chunkHeld = false;
            BombChunkLoading.hold(server, worldPosition, false);
        }
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            sendData();
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        NuclearBombTier tier = tier();
        StaGoggles.header(tooltip, "nuclear_bomb");
        StaGoggles.stat(tooltip, "bomb_yield", ChatFormatting.GOLD, "bomb_kilotons", StaGoggles.whole(tier.power(enrichment)));
        StaGoggles.stat(tooltip, "bomb_fuse_type", Component.translatable("sta.goggles.bomb_fuse_" + fuseType.getSerializedName())
                .withStyle(fuseType.present() ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY));
        switch (fuseType) {
            case TIMED -> StaGoggles.stat(tooltip, "bomb_fuse", counting() ? ChatFormatting.RED : ChatFormatting.GREEN,
                    "bomb_seconds", StaGoggles.whole(counting() ? Math.ceil(fuse / 20.0D) : timerSeconds()));
            case ALTITUDE -> StaGoggles.stat(tooltip, "bomb_altitude", ChatFormatting.AQUA, "bomb_below",
                    StaGoggles.whole(altitude));
            default -> {
            }
        }
        if (fuseType.needsArming()) {
            StaGoggles.note(tooltip, armedFlag ? ChatFormatting.RED : ChatFormatting.GREEN,
                    armedFlag ? "bomb_armed" : "bomb_safe");
        }
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt(KEY_FUSE, fuse);
        tag.putString(KEY_FUSE_TYPE, fuseType.getSerializedName());
        tag.putInt(KEY_TIMER, timerSeconds);
        tag.putInt(KEY_ALTITUDE, altitude);
        tag.putBoolean(KEY_ARMED, armedFlag);
        tag.putBoolean(KEY_POWERED, powered);
        if (enrichment != null) {
            tag.putFloat(KEY_ENRICHMENT, enrichment);
        }
        if (pellets != null) {
            tag.putInt(KEY_PELLETS, pellets);
        }
        tag.putString(KEY_CASING, casing.getSerializedName());
        if (dye != null) {
            tag.putString(KEY_DYE, dye.getSerializedName());
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        fuse = tag.contains(KEY_FUSE) ? tag.getInt(KEY_FUSE) : SAFE;
        fuseType = BombFuse.byName(tag.getString(KEY_FUSE_TYPE));
        timerSeconds = tag.contains(KEY_TIMER) ? tag.getInt(KEY_TIMER) : -1;
        altitude = tag.contains(KEY_ALTITUDE) ? tag.getInt(KEY_ALTITUDE) : DEFAULT_ALTITUDE;
        armedFlag = tag.getBoolean(KEY_ARMED);
        powered = tag.getBoolean(KEY_POWERED);
        enrichment = tag.contains(KEY_ENRICHMENT) ? tag.getFloat(KEY_ENRICHMENT) : null;
        pellets = tag.contains(KEY_PELLETS) ? tag.getInt(KEY_PELLETS) : null;
        casing = BombCasing.byName(tag.getString(KEY_CASING));
        dye = tag.contains(KEY_DYE) ? DyeColor.byName(tag.getString(KEY_DYE), null) : null;
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        enrichment = input.get(Enrichment.ENRICHMENT.get());
        pellets = input.get(Enrichment.PELLETS.get());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (enrichment != null) {
            components.set(Enrichment.ENRICHMENT.get(), enrichment);
        }
        if (pellets != null) {
            components.set(Enrichment.PELLETS.get(), pellets);
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove(KEY_ENRICHMENT);
        tag.remove(KEY_PELLETS);
    }

    public Direction facing() {
        return getBlockState().getValue(NuclearBombBlock.FACING);
    }
}
