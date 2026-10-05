package net.multyfora.sta.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.multyfora.sta.fluid.StaFluids;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.pipe.PipePressure;

import com.simibubi.create.content.fluids.FluidFX;
import com.simibubi.create.content.fluids.particle.FluidParticleData;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

@Mixin(FluidFX.class)
public class FluidFXMixin {

    @Inject(method = "spawnRimParticles", at = @At("HEAD"), cancellable = true, remap = false)
    private static void sta$skipHighPressureSteamRim(Level world, BlockPos pos, Direction side, int amount,
            ParticleOptions particle, float rimRadius, CallbackInfo ci) {
        if (sta$suppressSteam(world, pos, particle)) {
            ci.cancel();
        }
    }

    @Inject(method = "spawnPouringLiquid", at = @At("HEAD"), cancellable = true, remap = false)
    private static void sta$skipHighPressureSteamPour(Level world, BlockPos pos, int amount,
            ParticleOptions particle, float rimRadius, Vec3 directionVec, boolean inbound, CallbackInfo ci) {
        if (sta$suppressSteam(world, pos, particle)) {
            ci.cancel();
        }
    }

    @Inject(method = "splash", at = @At("HEAD"), cancellable = true, remap = false)
    private static void sta$skipSteamSplash(BlockPos pos, FluidStack fluidStack, CallbackInfo ci) {
        if (fluidStack != null && fluidStack.is(StaFluids.STEAM.get())) {
            ci.cancel();
        }
    }

    private static boolean sta$suppressSteam(Level world, BlockPos pos, ParticleOptions particle) {
        if (!sta$isSteam(particle)) {
            return false;
        }
        PipePressure.Reading reading = PipePressure.scan(world, pos, 48);
        return reading.foundVessel() && reading.pressure() > HeatTuning.STEAM_JET_PRESSURE;
    }

    private static boolean sta$isSteam(ParticleOptions particle) {
        if (!(particle instanceof FluidParticleData data)) {
            return false;
        }
        FluidStack stack = ((FluidParticleDataAccessor) data).sta$getFluid();
        return stack != null && stack.is(StaFluids.STEAM.get());
    }
}
