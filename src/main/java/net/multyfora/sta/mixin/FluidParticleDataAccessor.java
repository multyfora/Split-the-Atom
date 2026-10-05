package net.multyfora.sta.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.simibubi.create.content.fluids.particle.FluidParticleData;

import net.neoforged.neoforge.fluids.FluidStack;

@Mixin(FluidParticleData.class)
public interface FluidParticleDataAccessor {

    @Accessor(value = "fluid", remap = false)
    FluidStack sta$getFluid();
}
