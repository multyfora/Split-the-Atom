package net.multyfora.sta.particle;

import java.io.IOException;
import java.lang.reflect.Method;

import javax.annotation.Nullable;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.StaClientConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

@OnlyIn(Dist.CLIENT)
public final class BurstRenderTypes {

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "textures/misc/burst.png");
    public static final ResourceLocation FLIPBOOK_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "textures/misc/steam_flipbook.png");

    private static boolean textureBound;
    @Nullable
    private static ShaderInstance volumetricShader;
    @Nullable
    private static TextureTarget depthCopyTarget;
    private static long lastDepthCopyFrame = -1L;
    private static long renderFrameCounter = 0L;

    private static Boolean shaderModLoaded;
    @Nullable
    private static Object irisApiInstance;
    @Nullable
    private static Method irisIsShaderPackInUse;

    private BurstRenderTypes() {
    }

    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "sta_volumetric"),
                            DefaultVertexFormat.PARTICLE),
                    shader -> volumetricShader = shader);
        } catch (IOException | RuntimeException e) {
            SplittheAtom.LOGGER.warn("Failed to register sta_volumetric shader; using vanilla particle shader fallback", e);
            volumetricShader = null;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getTextureManager() != null) {
            preloadTextures(mc.getTextureManager());
        }
    }

    public static void preloadTextures(TextureManager textureManager) {
        if (!textureBound) {
            textureManager.register(TEXTURE, new SimpleTexture(TEXTURE));
            textureManager.register(FLIPBOOK_TEXTURE, new SimpleTexture(FLIPBOOK_TEXTURE));
            textureBound = true;
        }
    }

    public static void advanceFrameCounter() {
        renderFrameCounter++;
    }

    public static boolean useCustomShader() {
        if (!StaClientConfig.shaders() || volumetricShader == null) {
            return false;
        }
        return !isExternalShaderPackActive();
    }

    public static boolean isExternalShaderPackActive() {
        if (shaderModLoaded == null) {
            ModList modList = ModList.get();
            boolean loaded = modList != null && (modList.isLoaded("iris") || modList.isLoaded("oculus"));
            shaderModLoaded = loaded;
            if (loaded) {
                try {
                    Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    Method getInstance = apiClass.getMethod("getInstance");
                    irisApiInstance = getInstance.invoke(null);
                    irisIsShaderPackInUse = apiClass.getMethod("isShaderPackInUse");
                } catch (Throwable ignored) {
                    irisApiInstance = null;
                    irisIsShaderPackInUse = null;
                }
            }
        }
        if (!shaderModLoaded) {
            return false;
        }
        if (irisApiInstance != null && irisIsShaderPackInUse != null) {
            try {
                return Boolean.TRUE.equals(irisIsShaderPackInUse.invoke(irisApiInstance));
            } catch (Throwable ignored) {
                return true;
            }
        }
        return true;
    }

    public static final ParticleRenderType SHAPE = new ParticleRenderType() {
        @Override
        public BufferBuilder begin(Tesselator tesselator, TextureManager textureManager) {
            renderFrameCounter++;
            bindTextureAndShader(textureManager, true);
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
            bindTextureAndShader(textureManager, false);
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

    private static void bindTextureAndShader(TextureManager textureManager, boolean withSoftDepth) {
        preloadTextures(textureManager);
        RenderSystem.setShaderTexture(0, TEXTURE);

        if (useCustomShader()) {
            int depthTexId = withSoftDepth ? prepareSceneDepthTexture() : 0;
            RenderSystem.setShaderTexture(1, depthTexId);
            RenderSystem.setShader(() -> volumetricShader);
        } else {
            RenderSystem.setShader(GameRenderer::getParticleShader);
        }
    }

    private static int prepareSceneDepthTexture() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.levelRenderer == null) {
                return 0;
            }
            RenderTarget mainTarget = mc.getMainRenderTarget();
            if (mainTarget == null || mainTarget.width <= 0 || mainTarget.height <= 0) {
                return 0;
            }

            if (mc.levelRenderer.getParticlesTarget() != null) {
                return mainTarget.getDepthTextureId();
            }

            if (depthCopyTarget == null
                    || depthCopyTarget.width != mainTarget.width
                    || depthCopyTarget.height != mainTarget.height) {
                if (depthCopyTarget != null) {
                    depthCopyTarget.destroyBuffers();
                }
                depthCopyTarget = new TextureTarget(mainTarget.width, mainTarget.height, true, Minecraft.ON_OSX);
            }
            if (lastDepthCopyFrame != renderFrameCounter) {
                lastDepthCopyFrame = renderFrameCounter;
                depthCopyTarget.copyDepthFrom(mainTarget);
                mainTarget.bindWrite(false);
            }
            return depthCopyTarget.getDepthTextureId();
        } catch (Throwable t) {
            return 0;
        }
    }
}
