package net.multyfora.sta.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.fluid.StaFluids;
import net.multyfora.sta.particle.RiserParticle;

import com.simibubi.create.content.fluids.particle.FluidStackParticle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.fluids.FluidStack;

@Mixin(FluidStackParticle.class)
public abstract class FluidStackParticleMixin extends TextureSheetParticle {

    private static final ResourceLocation STA_STEAM_PUFF =
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/steam_puff");

    @Shadow
    @Final
    @Mutable
    private float uo;

    @Shadow
    @Final
    @Mutable
    private float vo;

    protected FluidStackParticleMixin(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void sta$makeSteamRise(ClientLevel level, FluidStack fluid, double x, double y, double z,
            double vx, double vy, double vz, CallbackInfo ci) {
        if (fluid == null || !fluid.is(StaFluids.STEAM.get())) {
            return;
        }
        ((RiserParticle) (Object) this).sta$rise();
        this.setSprite(Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(STA_STEAM_PUFF));
        this.uo = 1.0F;
        this.vo = 1.0F;
        this.quadSize = 0.18F + this.random.nextFloat() * 0.16F;
        this.lifetime = 18 + this.random.nextInt(14);
        this.setAlpha(0.5F + this.random.nextFloat() * 0.25F);
        this.gravity = 0.0F;
        this.friction = 0.97F;
        this.rCol = 0.97F;
        this.gCol = 0.99F;
        this.bCol = 1.0F;
    }
}
