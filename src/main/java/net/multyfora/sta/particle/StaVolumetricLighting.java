package net.multyfora.sta.particle;

import net.multyfora.sta.StaClientConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class StaVolumetricLighting {

    private static final float TWO_PI = (float) (Math.PI * 2.0);

    public static final class EnvironmentLight {
        public float sunDirX, sunDirY, sunDirZ;
        public float sunR, sunG, sunB;
        public float skyR, skyG, skyB;
        public float shadowR, shadowG, shadowB;
        public float directStrength;
        public float ambientStrength;
        public float daylight01;

        public void update(ClientLevel level, float partialTicks) {
            float sunAngle = level.getSunAngle(partialTicks);

            float sx = -Mth.sin(sunAngle);
            float sy = Mth.cos(sunAngle);
            float sz = 0.24F;
            float len = Mth.sqrt(sx * sx + sy * sy + sz * sz);
            sx /= len;
            sy /= len;
            sz /= len;

            float rain = level.getRainLevel(partialTicks);
            float thunder = level.getThunderLevel(partialTicks);
            float weatherDim = (1.0F - rain * 0.72F) * (1.0F - thunder * 0.45F);


            this.daylight01 = Mth.clamp((sy + 0.14F) / 0.34F, 0.0F, 1.0F);
            float goldenHour = Mth.clamp(1.0F - Math.abs(sy - 0.06F) / 0.28F, 0.0F, 1.0F) * daylight01;

            if (sy >= -0.10F) {
                this.sunDirX = sx;
                this.sunDirY = Math.max(0.08F, sy);
                this.sunDirZ = sz;
            } else {

                this.sunDirX = -sx;
                this.sunDirY = Math.max(0.15F, -sy);
                this.sunDirZ = -sz;
            }
            float lLen = Mth.sqrt(sunDirX * sunDirX + sunDirY * sunDirY + sunDirZ * sunDirZ);
            this.sunDirX /= lLen;
            this.sunDirY /= lLen;
            this.sunDirZ /= lLen;


            float daySunR = Mth.lerp(goldenHour, 1.00F, 1.00F);
            float daySunG = Mth.lerp(goldenHour, 0.98F, 0.78F);
            float daySunB = Mth.lerp(goldenHour, 0.94F, 0.56F);

            float nightMoonR = 0.54F;
            float nightMoonG = 0.64F;
            float nightMoonB = 0.86F;

            this.sunR = Mth.lerp(daylight01, nightMoonR, daySunR);
            this.sunG = Mth.lerp(daylight01, nightMoonG, daySunG);
            this.sunB = Mth.lerp(daylight01, nightMoonB, daySunB);


            float clearSkyR = Mth.lerp(goldenHour, 0.80F, 0.88F);
            float clearSkyG = Mth.lerp(goldenHour, 0.89F, 0.78F);
            float clearSkyB = Mth.lerp(goldenHour, 1.00F, 0.92F);

            float rainSkyR = 0.64F;
            float rainSkyG = 0.69F;
            float rainSkyB = 0.76F;

            float dayAmbR = Mth.lerp(rain, clearSkyR, rainSkyR);
            float dayAmbG = Mth.lerp(rain, clearSkyG, rainSkyG);
            float dayAmbB = Mth.lerp(rain, clearSkyB, rainSkyB);

            this.skyR = Mth.lerp(daylight01, 0.34F, dayAmbR);
            this.skyG = Mth.lerp(daylight01, 0.40F, dayAmbG);
            this.skyB = Mth.lerp(daylight01, 0.56F, dayAmbB);


            this.shadowR = Mth.lerp(daylight01, 0.22F, Mth.lerp(rain, 0.56F, 0.48F));
            this.shadowG = Mth.lerp(daylight01, 0.25F, Mth.lerp(rain, 0.58F, 0.50F));
            this.shadowB = Mth.lerp(daylight01, 0.33F, Mth.lerp(rain, 0.64F, 0.55F));

            this.directStrength = Mth.lerp(daylight01, 0.28F, 1.0F) * weatherDim;
            this.ambientStrength = Mth.lerp(daylight01, 0.42F, 0.88F) * (1.0F - thunder * 0.25F);
        }
    }

    private StaVolumetricLighting() {
    }

    public static int smoothLightAt(ClientLevel level, double wx, double wy, double wz) {
        double sx = wx - 0.5D;
        double sy = wy - 0.5D;
        double sz = wz - 0.5D;
        int x0 = Mth.floor(sx);
        int y0 = Mth.floor(sy);
        int z0 = Mth.floor(sz);
        float fx = (float) (sx - x0);
        float fy = (float) (sy - y0);
        float fz = (float) (sz - z0);

        int l000 = sampleRawLight(level, x0, y0, z0);
        int l100 = sampleRawLight(level, x0 + 1, y0, z0);
        int l010 = sampleRawLight(level, x0, y0 + 1, z0);
        int l110 = sampleRawLight(level, x0 + 1, y0 + 1, z0);
        int l001 = sampleRawLight(level, x0, y0, z0 + 1);
        int l101 = sampleRawLight(level, x0 + 1, y0, z0 + 1);
        int l011 = sampleRawLight(level, x0, y0 + 1, z0 + 1);
        int l111 = sampleRawLight(level, x0 + 1, y0 + 1, z0 + 1);

        float b00 = Mth.lerp(fx, LightTexture.block(l000), LightTexture.block(l100));
        float b10 = Mth.lerp(fx, LightTexture.block(l010), LightTexture.block(l110));
        float b01 = Mth.lerp(fx, LightTexture.block(l001), LightTexture.block(l101));
        float b11 = Mth.lerp(fx, LightTexture.block(l011), LightTexture.block(l111));
        float b0 = Mth.lerp(fy, b00, b10);
        float b1 = Mth.lerp(fy, b01, b11);
        int block = Mth.clamp(Math.round(Mth.lerp(fz, b0, b1) * 16.0F), 0, 240);

        float s00 = Mth.lerp(fx, LightTexture.sky(l000), LightTexture.sky(l100));
        float s10 = Mth.lerp(fx, LightTexture.sky(l010), LightTexture.sky(l110));
        float s01 = Mth.lerp(fx, LightTexture.sky(l001), LightTexture.sky(l101));
        float s11 = Mth.lerp(fx, LightTexture.sky(l011), LightTexture.sky(l111));
        float s0 = Mth.lerp(fy, s00, s10);
        float s1 = Mth.lerp(fy, s01, s11);
        int sky = Mth.clamp(Math.round(Mth.lerp(fz, s0, s1) * 16.0F), 0, 240);

        return (sky << 16) | block;
    }

    public static int packWithShaderTags(int packedLight, int cornerIndex, int shaderMode) {
        int blockBase = (packedLight & 0xFFFF) & ~15;
        int skyBase = ((packedLight >>> 16) & 0xFFFF) & ~15;
        int taggedBlock = blockBase | (cornerIndex & 3);
        int taggedSky = skyBase | (shaderMode & 3);
        return (taggedSky << 16) | taggedBlock;
    }

    private static int sampleRawLight(ClientLevel level, int bx, int by, int bz) {
        if (!level.hasChunk(SectionPos.blockToSectionCoord(bx), SectionPos.blockToSectionCoord(bz))) {
            return 0;
        }
        return LevelRenderer.getLightColor(level, new BlockPos(bx, by, bz));
    }

    public static float henyeyGreenstein(float cosTheta, float g) {
        float g2 = g * g;
        float denom = 1.0F + g2 - 2.0F * g * cosTheta;
        return (1.0F - g2) / (float) Math.pow(Math.max(1.0E-3F, denom), 1.5D);
    }

    public static void shadeVolumetricPuff(
            EnvironmentLight env,
            float viewToPuffX, float viewToPuffY, float viewToPuffZ,
            float normalX, float normalY, float normalZ,
            float opticalDepth, float height01,
            int packedLight, float flashBoost,
            float[] outRgb) {

        float sky01 = ((packedLight >>> 16) & 0xFF) / 240.0F;
        float block01 = (packedLight & 0xFF) / 240.0F;


        float ndl = normalX * env.sunDirX + normalY * env.sunDirY + normalZ * env.sunDirZ;
        float wrapDiffuse = Mth.clamp((ndl + 0.45F) / 1.45F, 0.0F, 1.0F);


        float transmittance = (float) Math.exp(-opticalDepth * 1.15F) * (0.38F + 0.62F * height01);
        float shadowMix = Mth.clamp(wrapDiffuse * 0.65F + height01 * 0.35F, 0.0F, 1.0F);


        float cosTheta = viewToPuffX * env.sunDirX + viewToPuffY * env.sunDirY + viewToPuffZ * env.sunDirZ;
        float hg = henyeyGreenstein(cosTheta, 0.58F);

        float thinEdge = 4.0F * opticalDepth * (1.0F - 0.65F * opticalDepth);
        float forwardScatter = Math.max(0.0F, hg - 0.35F) * 0.32F * thinEdge * env.directStrength * sky01;


        float baseR = Mth.lerp(shadowMix, env.shadowR, env.skyR * env.ambientStrength);
        float baseG = Mth.lerp(shadowMix, env.shadowG, env.skyG * env.ambientStrength);
        float baseB = Mth.lerp(shadowMix, env.shadowB, env.skyB * env.ambientStrength);

        float direct = (wrapDiffuse * 0.52F * (0.45F + 0.55F * transmittance) + forwardScatter) * env.directStrength * sky01;
        float r = baseR + env.sunR * direct;
        float g = baseG + env.sunG * direct;
        float b = baseB + env.sunB * direct;


        float outdoorMask = 0.22F + 0.78F * sky01;
        r *= outdoorMask;
        g *= outdoorMask;
        b *= outdoorMask;


        if (block01 > 0.02F) {
            float warm = block01 * block01 * 0.75F;
            r += warm * 1.05F;
            g += warm * 0.78F;
            b += warm * 0.48F;
        }


        if (flashBoost > 0.001F) {
            float internalScatter = flashBoost * (1.15F - 0.45F * height01);
            r = Mth.lerp(Mth.clamp(internalScatter, 0.0F, 1.0F), r, 1.00F);
            g = Mth.lerp(Mth.clamp(internalScatter, 0.0F, 1.0F), g, 0.96F);
            b = Mth.lerp(Mth.clamp(internalScatter, 0.0F, 1.0F), b, 0.88F);
        }

        outRgb[0] = Mth.clamp(r, 0.12F, 1.0F);
        outRgb[1] = Mth.clamp(g, 0.13F, 1.0F);
        outRgb[2] = Mth.clamp(b, 0.16F, 1.0F);
    }

    public static void curlNoise3D(float x, float y, float z, float time, float[] outVel) {
        float t = time * 0.09F;
        float px = x * 1.35F + t;
        float py = y * 1.35F - t * 0.8F;
        float pz = z * 1.35F + t * 0.6F;


        float dPsiz_dy = Mth.cos(py * 1.7F + px * 0.9F) * 1.7F
                - 0.5F * Mth.sin(py * 3.1F - pz * 2.3F) * 3.1F;
        float dPsiy_dz = Mth.cos(pz * 1.6F - px * 1.1F) * 1.6F
                + 0.5F * Mth.cos(pz * 2.9F + py * 2.1F) * 2.9F;

        float dPsix_dz = Mth.cos(pz * 1.5F + py * 1.2F) * 1.5F
                - 0.5F * Mth.sin(pz * 3.3F - px * 1.9F) * 3.3F;
        float dPsiz_dx = -Mth.sin(px * 1.8F - pz * 1.0F) * 1.8F
                + 0.5F * Mth.cos(px * 2.7F + py * 2.4F) * 2.7F;

        float dPsiy_dx = Mth.cos(px * 1.6F + pz * 1.1F) * 1.6F
                - 0.5F * Mth.sin(px * 3.0F - py * 2.2F) * 3.0F;
        float dPsix_dy = -Mth.sin(py * 1.9F - px * 0.8F) * 1.9F
                + 0.5F * Mth.cos(py * 2.8F + pz * 2.0F) * 2.8F;

        outVel[0] = (dPsiz_dy - dPsiy_dz) * 0.25F;
        outVel[1] = (dPsix_dz - dPsiz_dx) * 0.25F;
        outVel[2] = (dPsiy_dx - dPsix_dy) * 0.25F;
    }

    public static float effectiveQualityFactor(Vec3 camPos, double x, double y, double z) {
        float q = StaClientConfig.quality().puffScale();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null) {
            ParticleStatus status = mc.options.particles().get();
            if (status == ParticleStatus.DECREASED) {
                q *= 0.60F;
            } else if (status == ParticleStatus.MINIMAL) {
                q *= 0.30F;
            }
        }
        if (camPos != null) {
            double distSq = camPos.distanceToSqr(x, y, z);
            if (distSq > 36.0D * 36.0D) {
                float distFade = (float) Mth.clamp(1.0D - (Math.sqrt(distSq) - 36.0D) / 96.0D, 0.22D, 1.0D);
                q *= distFade;
            }
        }
        return Mth.clamp(q, 0.20F, 1.50F);
    }
}
