package net.multyfora.sta.particle;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.multyfora.sta.SplittheAtom;

import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class LegacyBurstRenderTypes {

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "textures/misc/burst_legacy.png");

    private static boolean textureBound;

    private LegacyBurstRenderTypes() {
    }

    public static final ParticleRenderType SHAPE = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator tesselator, TextureManager textureManager) {
            bindTexture(textureManager);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
            RenderSystem.enableCull();
            return tesselator.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public boolean isTranslucent() {
            return true;
        }

        @Override
        public String toString() {
            return "STA_BURST_SHAPE";
        }
    };

    public static final ParticleRenderType GLOW = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator tesselator, TextureManager textureManager) {
            bindTexture(textureManager);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.depthMask(false);
            RenderSystem.enableCull();
            return tesselator.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public boolean isTranslucent() {
            return true;
        }

        @Override
        public String toString() {
            return "STA_BURST_GLOW";
        }
    };

    private static void bindTexture(TextureManager textureManager) {
        if (!textureBound) {
            textureManager.register(TEXTURE, new SimpleTexture(TEXTURE));
            textureBound = true;
        }
        RenderSystem.setShaderTexture(0, TEXTURE);
    }
}
