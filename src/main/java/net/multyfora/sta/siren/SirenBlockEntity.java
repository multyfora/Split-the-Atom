package net.multyfora.sta.siren;

import java.util.List;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;

import net.multyfora.sta.StaGoggles;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class SirenBlockEntity extends BlockEntity implements IHaveGoggleInformation {

    public static final float DEGREES_PER_TICK = 360.0F / (9.0F * 20.0F);
    private static final int SCAN_INTERVAL = 10;
    private static final float SPIN_UP = 1.0F / 70.0F;
    private static final float COAST = 0.993F;
    private static final float COAST_FLOOR = 1.0F / 600.0F;
    private static final String KEY_FORCED = "Forced";

    private float spin;
    private float previousAngle;
    private float angle;
    private Object sound;
    private boolean forced;

    public SirenBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        angle = state.getValue(SirenBlock.FACING).toYRot() + 90.0F;
        previousAngle = angle;
    }

    void tick() {
        if (level == null) {
            return;
        }
        if (level instanceof ServerLevel server) {
            if ((server.getGameTime() + worldPosition.asLong()) % SCAN_INTERVAL == 0) {
                scan(server);
            }
            return;
        }
        boolean active = getBlockState().getValue(SirenBlock.ACTIVE);
        if (active) {
            spin = Math.min(1.0F, spin + SPIN_UP);
        } else if (spin > 0.0F) {
            spin = spin * COAST - COAST_FLOOR;
            spin = Math.max(0.0F, spin);
        }
        previousAngle = angle;
        angle += spin * DEGREES_PER_TICK;
        if (angle >= 360.0F) {
            angle -= 360.0F;
            previousAngle -= 360.0F;
        }
        if (spin > 0.0F) {
            sound = SirenClientHooks.keepSounding(this, sound);
        }
    }

    private void scan(ServerLevel server) {
        NukeWarnings.Threat threat = NukeWarnings.nearest(server, Vec3.atCenterOf(worldPosition));
        BlockState state = getBlockState();
        boolean alert = threat != null;
        if (alert != state.getValue(SirenBlock.ALERT)) {
            server.setBlock(worldPosition, state.setValue(SirenBlock.ALERT, alert)
                    .setValue(SirenBlock.ACTIVE, alert || state.getValue(SirenBlock.POWERED) || forced),
                    Block.UPDATE_ALL);
        }
    }

    public boolean forced() {
        return forced;
    }

    public void setForced(boolean forced) {
        if (this.forced == forced || level == null || level.isClientSide) {
            return;
        }
        this.forced = forced;
        setChanged();
        BlockState state = getBlockState();
        boolean active = forced || state.getValue(SirenBlock.ALERT) || state.getValue(SirenBlock.POWERED);
        if (active != state.getValue(SirenBlock.ACTIVE)) {
            level.setBlock(worldPosition, state.setValue(SirenBlock.ACTIVE, active), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (forced) {
            tag.putBoolean(KEY_FORCED, true);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        forced = tag.getBoolean(KEY_FORCED);
    }

    public float spin() {
        return spin;
    }

    public float angle(float partialTick) {
        return Mth.lerp(partialTick, previousAngle, angle);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        BlockState state = getBlockState();
        StaGoggles.header(tooltip, "siren");
        if (state.getValue(SirenBlock.ALERT)) {
            StaGoggles.stat(tooltip, "siren_status", ChatFormatting.RED, "siren_alert");
        } else if (state.getValue(SirenBlock.ACTIVE)) {
            StaGoggles.stat(tooltip, "siren_status", ChatFormatting.GOLD, "siren_test");
        } else {
            StaGoggles.stat(tooltip, "siren_status", ChatFormatting.GREEN, "siren_standby");
        }
        return true;
    }
}
