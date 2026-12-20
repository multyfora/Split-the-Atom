package net.multyfora.sta.compat.computercraft;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dan200.computercraft.api.peripheral.AttachedComputerSet;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;

import net.minecraft.world.level.block.entity.BlockEntity;

abstract class WatchedPeripheral<T extends BlockEntity> implements IPeripheral {

    private static final Set<WatchedPeripheral<?>> WATCHED = ConcurrentHashMap.newKeySet();

    protected final T be;
    protected final AttachedComputerSet computers = new AttachedComputerSet();

    WatchedPeripheral(T be) {
        this.be = be;
    }

    static void tickAll() {
        for (WatchedPeripheral<?> peripheral : WATCHED) {
            if (peripheral.be.isRemoved() || !peripheral.computers.hasComputers()) {
                WATCHED.remove(peripheral);
                continue;
            }
            peripheral.watch();
        }
    }

    static void clear() {
        WATCHED.clear();
    }

    protected abstract void baseline();

    protected abstract void watch();

    @Override
    public void attach(IComputerAccess computer) {
        computers.add(computer);
        if (WATCHED.add(this)) {
            baseline();
        }
    }

    @Override
    public void detach(IComputerAccess computer) {
        computers.remove(computer);
    }

    @Override
    public Object getTarget() {
        return be;
    }

    @Override
    public boolean equals(IPeripheral other) {
        return other instanceof WatchedPeripheral<?> watched && watched.getClass() == getClass() && watched.be == be;
    }
}
