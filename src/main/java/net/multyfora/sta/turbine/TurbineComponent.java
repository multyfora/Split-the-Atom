package net.multyfora.sta.turbine;

import net.multyfora.sta.instrument.Measurable;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;

public interface TurbineComponent extends Measurable {

    void joinTurbine(BlockPos controller);

    void leaveTurbine();

    @Nullable
    BlockPos controllerPos();
}
