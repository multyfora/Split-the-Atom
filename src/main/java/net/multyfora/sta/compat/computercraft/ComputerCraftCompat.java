package net.multyfora.sta.compat.computercraft;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralCapability;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.bomb.NuclearBombBlockEntity;
import net.multyfora.sta.instrument.Instruments;
import net.multyfora.sta.siren.Sirens;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class ComputerCraftCompat {

    private static final Map<BlockEntity, IPeripheral> PERIPHERALS = Collections.synchronizedMap(new WeakHashMap<>());

    private ComputerCraftCompat() {
    }

    public static void init(IEventBus modEventBus) {
        ComputerCraftAPI.registerGenericSource(new SystemMethods());
        modEventBus.addListener(ComputerCraftCompat::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(ComputerCraftCompat::onServerTick);
        NeoForge.EVENT_BUS.addListener(ComputerCraftCompat::onServerStopped);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(PeripheralCapability.get(), Instruments.SYSTEM_LINK_ENTITY.get(),
                (be, side) -> cached(be, SystemLinkPeripheral::new));
        event.registerBlockEntity(PeripheralCapability.get(), Sirens.SIREN_ENTITY.get(),
                (be, side) -> cached(be, SirenPeripheral::new));
        event.registerBlock(PeripheralCapability.get(), (level, pos, state, be, side) -> bomb(level, pos),
                SplittheAtom.NUCLEAR_BOMB_SMALL.get(), SplittheAtom.NUCLEAR_BOMB_MEDIUM.get(),
                SplittheAtom.NUCLEAR_BOMB_LARGE.get(), SplittheAtom.NUCLEAR_BOMB_PART.get());
    }

    @Nullable
    private static IPeripheral bomb(Level level, BlockPos pos) {
        BlockPos master = NuclearBombBlockEntity.masterOf(level, pos);
        if (master != null && level.getBlockEntity(master) instanceof NuclearBombBlockEntity bomb) {
            return cached(bomb, NuclearBombPeripheral::new);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> IPeripheral cached(T be, Function<T, ? extends IPeripheral> factory) {
        return PERIPHERALS.computeIfAbsent(be, key -> factory.apply((T) key));
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        WatchedPeripheral.tickAll();
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        WatchedPeripheral.clear();
        PERIPHERALS.clear();
    }
}
