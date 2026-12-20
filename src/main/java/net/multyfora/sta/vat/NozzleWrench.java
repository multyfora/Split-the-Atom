package net.multyfora.sta.vat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.equipment.wrench.WrenchItem;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class NozzleWrench {

    private static final Map<UUID, BlockPos> SERVER = new HashMap<>();
    private static final Map<UUID, BlockPos> CLIENT = new HashMap<>();

    private NozzleWrench() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(NozzleWrench::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(NozzleWrench::onLoggedOut);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        Level level = player.level();
        BlockPos chosen = selected(level, player);
        if (chosen == null) {
            return;
        }
        boolean wrench = player.getMainHandItem().getItem() instanceof WrenchItem
                || player.getOffhandItem().getItem() instanceof WrenchItem;
        if (!wrench || !level.isLoaded(chosen) || !isNozzle(level.getBlockState(chosen))
                || player.distanceToSqr(chosen.getCenter()) > 32 * 32) {
            deselect(level, player);
        }
    }

    private static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SERVER.remove(event.getEntity().getUUID());
    }

    private static Map<UUID, BlockPos> selections(Level level) {
        return level.isClientSide ? CLIENT : SERVER;
    }

    @Nullable
    public static BlockPos selected(Level level, Player player) {
        return selections(level).get(player.getUUID());
    }

    public static void deselect(Level level, Player player) {
        selections(level).remove(player.getUUID());
    }

    public static boolean isNozzle(BlockState state) {
        return state.getBlock() instanceof SteelVatBlock && state.hasProperty(SteelVatBlock.PORT)
                && state.getValue(SteelVatBlock.PORT) != SteelVatStructure.Port.NONE;
    }

    @Nullable
    public static SteelVatBlockEntity vatOf(Level level, BlockPos pos) {
        SteelVatBlockEntity part = SteelVatStructure.vatAt(level, pos);
        return part == null ? null : part.getControllerBE();
    }

    public static boolean canMoveTo(Level level, BlockPos nozzle, BlockPos target) {
        SteelVatBlockEntity vat = vatOf(level, nozzle);
        if (vat == null || vatOf(level, target) != vat || nozzle.equals(target)
                || !isNozzle(level.getBlockState(nozzle))) {
            return false;
        }
        SteelVatStructure.Shape shape = vat.getShape();
        VatNozzles.Placed from = VatNozzles.placed(shape, nozzle);
        VatNozzles.Placed to = VatNozzles.placed(shape, target);
        return from != null && to != null && from.side() == to.side();
    }

    static InteractionResult use(BlockState state, UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (player == null) {
            return InteractionResult.PASS;
        }
        Map<UUID, BlockPos> selections = selections(level);
        BlockPos chosen = selections.get(player.getUUID());
        if (chosen != null) {
            selections.remove(player.getUUID());
            if (chosen.equals(pos)) {
                IWrenchable.playRotateSound(level, pos);
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (canMoveTo(level, chosen, pos)) {
                if (!level.isClientSide) {
                    SteelVatBlockEntity vat = vatOf(level, chosen);
                    if (vat != null && vat.moveNozzle(chosen, pos)) {
                        level.playSound(null, pos, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
                    }
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        if (isNozzle(state) && vatOf(level, pos) != null) {
            selections.put(player.getUUID(), pos.immutable());
            IWrenchable.playRotateSound(level, pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return chosen != null ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }
}
