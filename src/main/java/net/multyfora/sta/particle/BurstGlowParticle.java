package net.multyfora.sta.particle;

import static net.multyfora.sta.particle.BurstDraw.GLOW_U0;
import static net.multyfora.sta.particle.BurstDraw.GLOW_U1;
import static net.multyfora.sta.particle.BurstDraw.GLOW_V0;
import static net.multyfora.sta.particle.BurstDraw.GLOW_V1;
import static net.multyfora.sta.particle.BurstDraw.MODE_SHOCK;
import static net.multyfora.sta.particle.BurstDraw.NOISE_U0;
import static net.multyfora.sta.particle.BurstDraw.NOISE_U1;
import static net.multyfora.sta.particle.BurstDraw.NOISE_V0;
import static net.multyfora.sta.particle.BurstDraw.NOISE_V1;
import static net.multyfora.sta.particle.BurstDraw.STREAK_U0;
import static net.multyfora.sta.particle.BurstDraw.STREAK_U1;
import static net.multyfora.sta.particle.BurstDraw.STREAK_V0;
import static net.multyfora.sta.particle.BurstDraw.STREAK_V1;
import static net.multyfora.sta.particle.BurstDraw.clamp01;
import static net.multyfora.sta.particle.BurstDraw.ease;
import static net.multyfora.sta.particle.BurstDraw.frac;
import static net.multyfora.sta.particle.BurstDraw.lerp;
import static net.multyfora.sta.particle.BurstDraw.pow;
import static net.multyfora.sta.particle.BurstDraw.quad2Mode;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.multyfora.sta.StaClientConfig;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class BurstGlowParticle extends Particle {

    private static final float TWO_PI = (float) (Math.PI * 2.0);


    private static final float FLASH_LIFE = 3.6F;

    private static final float HALO_LIFE = 9.5F;
    private static final int HALO_LAT = 10;
    private static final int HALO_LON = 20;
    private static final int HALO_STRIDE = HALO_LON + 1;

    private final float radius;
    private final float width;
    private final float height;
    private final float steamRatio;

    private final float[] haloPos = new float[(HALO_LAT + 1) * HALO_STRIDE * 3];
    private final float[] haloWobble = new float[(HALO_LAT + 1) * HALO_STRIDE];
    private final List<Spark> sparks;

    BurstGlowParticle(ClientLevel level, double x, double y, double z, BurstGlowOptions options) {
        super(level, x, y, z);
        this.radius = Math.max(options.radius(), 1.0F);
        this.height = Math.max(options.height(), 1.0F);
        this.width = Math.max(options.width(), 1.0F);
        this.steamRatio = Mth.clamp(options.steamRatio(), 0.15F, 1.0F);
        this.hasPhysics = false;

        long seed = System.nanoTime()
                ^ (Double.doubleToLongBits(x) * 0xD1B54A32D192ED03L)
                ^ (Double.doubleToLongBits(z) * 0xAEF17502108EF2D9L);
        this.random.setSeed(seed);

        for (int i = 0; i < haloWobble.length; i++) {
            haloWobble[i] = (random.nextFloat() * 2.0F - 1.0F);
        }

        float quality = StaVolumetricLighting.effectiveQualityFactor(null, x, y, z);
        int sparkCount = Mth.clamp(Math.round((16 + radius * 4.5F) * quality), 8, 48);
        this.sparks = new ArrayList<>(sparkCount);
        int maxLife = (int) Math.ceil(HALO_LIFE) + 2;
        for (int i = 0; i < sparkCount; i++) {
            Spark spark = new Spark(random, x, y, z, width, height, radius);
            sparks.add(spark);
            maxLife = Math.max(maxLife, spark.total);
        }
        this.lifetime = maxLife + 2;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return BurstRenderTypes.GLOW;
    }

    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        double reach = Math.max(width, height) + radius * 2.5D + 12.0D;
        return new AABB(x - reach, y - reach, z - reach, x + reach, y + reach, z + reach);
    }

    @Override
    public void tick() {
        age++;
        if (age >= lifetime) {
            remove();
            return;
        }
        for (Spark spark : sparks) {
            if (age > spark.total) {
                continue;
            }
            spark.xo = spark.x;
            spark.yo = spark.y;
            spark.zo = spark.z;

            spark.vy -= 0.055D;
            spark.vx *= 0.96D;
            spark.vy *= 0.96D;
            spark.vz *= 0.96D;

            double nx = spark.x + spark.vx;
            double ny = spark.y + spark.vy;
            double nz = spark.z + spark.vz;

            Vec3 from = new Vec3(spark.x, spark.y, spark.z);
            Vec3 to = new Vec3(nx, ny, nz);
            BlockHitResult hit = level.clip(new ClipContext(
                    from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.BLOCK) {
                Direction face = hit.getDirection();
                int sx = face.getStepX(), sy = face.getStepY(), sz = face.getStepZ();
                double vDotN = spark.vx * sx + spark.vy * sy + spark.vz * sz;
                if (vDotN < 0.0D) {
                    spark.vx -= sx * vDotN * 1.45D;
                    spark.vy -= sy * vDotN * 1.45D;
                    spark.vz -= sz * vDotN * 1.45D;
                    spark.vx *= 0.68D;
                    spark.vy *= 0.68D;
                    spark.vz *= 0.68D;
                }
                Vec3 loc = hit.getLocation();
                nx = loc.x + sx * 0.04D;
                ny = loc.y + sy * 0.04D;
                nz = loc.z + sz * 0.04D;
            }

            spark.x = nx;
            spark.y = ny;
            spark.z = nz;
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        Vec3 cam = camera.getPosition();
        float ageF = age + partialTicks;

        if (ageF < FLASH_LIFE) {
            renderFlash(buffer, camera, cam, ageF);
        }
        if (ageF < HALO_LIFE) {
            renderCondensationHalo(buffer, cam, ageF);
        }
        renderSparks(buffer, cam, ageF);
    }

    private void renderFlash(VertexConsumer buf, Camera camera, Vec3 cam, float ageF) {
        float u = clamp01(ageF / FLASH_LIFE);
        float vesselSpan = Math.max(width, height) * 0.65F + radius * 0.75F;
        float env = pow(1.0F - u, 1.85F);

        org.joml.Vector3f leftVec = camera.getLeftVector();
        org.joml.Vector3f upVec = camera.getUpVector();
        float rx = -leftVec.x, ry = -leftVec.y, rz = -leftVec.z;
        float ux = upVec.x, uy = upVec.y, uz = upVec.z;

        float cx = (float) (x - cam.x);
        float cy = (float) (y - cam.y);
        float cz = (float) (z - cam.z);


        float wideSize = vesselSpan * (0.95F + 1.35F * ease(u, 2.2F));
        emitAlignedQuad(buf, cx, cy, cz, rx, ry, rz, ux, uy, uz,
                wideSize, wideSize,
                GLOW_U0, GLOW_V0, GLOW_U1, GLOW_V1,
                0.88F, 0.94F, 1.00F, env * 0.52F);


        float coreSize = vesselSpan * (0.45F + 0.65F * ease(u, 2.6F));
        emitAlignedQuad(buf, cx, cy, cz, rx, ry, rz, ux, uy, uz,
                coreSize, coreSize,
                GLOW_U0, GLOW_V0, GLOW_U1, GLOW_V1,
                1.00F, 0.98F, 0.92F, Math.min(1.0F, env * 0.95F));


        float glareW = vesselSpan * (1.8F + 1.4F * ease(u, 2.0F));
        float glareH = vesselSpan * (0.16F * (1.0F - 0.5F * u));
        emitAlignedQuad(buf, cx, cy, cz, rx, ry, rz, ux, uy, uz,
                glareW, glareH,
                STREAK_U0, STREAK_V0, STREAK_U1, STREAK_V1,
                0.95F, 0.98F, 1.00F, env * 0.65F);
    }

    private void emitAlignedQuad(VertexConsumer buf,
            float cx, float cy, float cz,
            float rx, float ry, float rz,
            float ux, float uy, float uz,
            float halfW, float halfH,
            float u0, float v0, float u1, float v1,
            float r, float g, float b, float a) {
        if (a <= 0.004F || halfW <= 0.01F || halfH <= 0.01F) {
            return;
        }
        float wx = rx * halfW, wy = ry * halfW, wz = rz * halfW;
        float hx = ux * halfH, hy = uy * halfH, hz = uz * halfH;
        quad2Mode(buf,
                cx - wx - hx, cy - wy - hy, cz - wz - hz, u0, v1, a, LightTexture.FULL_BRIGHT,
                cx + wx - hx, cy + wy - hy, cz + wz - hz, u1, v1, a, LightTexture.FULL_BRIGHT,
                cx + wx + hx, cy + wy + hy, cz + wz + hz, u1, v0, a, LightTexture.FULL_BRIGHT,
                cx - wx + hx, cy - wy + hy, cz - wz + hz, u0, v0, a, LightTexture.FULL_BRIGHT,
                r, g, b, 1.0F, MODE_SHOCK);
    }

    private void renderCondensationHalo(VertexConsumer buf, Vec3 cam, float ageF) {
        float u = clamp01(ageF / HALO_LIFE);
        float expand = ease(u, 2.1F);
        float baseSpanX = width * 0.52F + radius * 1.65F * expand;
        float baseSpanY = height * 0.52F + radius * 1.55F * expand;

        float boxExp = lerp(0.52F, 1.0F, clamp01(ageF / 4.5F));
        float fade = clamp01(ageF / 0.8F) * pow(1.0F - u, 1.75F) * (0.65F + 0.35F * steamRatio);
        if (fade <= 0.004F) {
            return;
        }

        for (int i = 0; i <= HALO_LAT; i++) {
            float phi = -(float) Math.PI * 0.5F + (float) Math.PI * i / HALO_LAT;
            float cv = signedPow(Mth.cos(phi), boxExp);
            float sv = signedPow(Mth.sin(phi), boxExp);
            for (int j = 0; j <= HALO_LON; j++) {
                float theta = TWO_PI * j / HALO_LON;
                float cu = signedPow(Mth.cos(theta), boxExp);
                float su = signedPow(Mth.sin(theta), boxExp);
                int cell = i * HALO_STRIDE + j;
                float wobble = 1.0F + haloWobble[cell] * 0.045F * expand;
                int k = cell * 3;
                haloPos[k] = baseSpanX * cv * cu * wobble;
                haloPos[k + 1] = baseSpanY * sv * wobble;
                haloPos[k + 2] = baseSpanX * cv * su * wobble;
            }
        }

        float cx = (float) (x - cam.x);
        float cy = (float) (y - cam.y);
        float cz = (float) (z - cam.z);


        float r = lerp(0.96F, 0.82F, u);
        float g = lerp(0.98F, 0.92F, u);
        float b = 1.00F;

        for (int i = 0; i < HALO_LAT; i++) {
            for (int j = 0; j < HALO_LON; j++) {
                int c00 = i * HALO_STRIDE + j;
                int c10 = (i + 1) * HALO_STRIDE + j;
                int c11 = (i + 1) * HALO_STRIDE + j + 1;
                int c01 = i * HALO_STRIDE + j + 1;

                float uTex0 = NOISE_U0 + frac(j * 0.14F + ageF * 0.03F) * (NOISE_U1 - NOISE_U0);
                float uTex1 = NOISE_U0 + frac((j + 1) * 0.14F + ageF * 0.03F) * (NOISE_U1 - NOISE_U0);
                float vTex0 = NOISE_V0 + frac(i * 0.18F - ageF * 0.02F) * (NOISE_V1 - NOISE_V0);
                float vTex1 = NOISE_V0 + frac((i + 1) * 0.18F - ageF * 0.02F) * (NOISE_V1 - NOISE_V0);

                int k00 = c00 * 3, k10 = c10 * 3, k11 = c11 * 3, k01 = c01 * 3;
                float a00 = haloRimAlpha(k00, cx, cy, cz, fade);
                float a10 = haloRimAlpha(k10, cx, cy, cz, fade);
                float a11 = haloRimAlpha(k11, cx, cy, cz, fade);
                float a01 = haloRimAlpha(k01, cx, cy, cz, fade);

                int light = StaVolumetricLighting.smoothLightAt(
                        level, x + haloPos[k00], y + haloPos[k00 + 1], z + haloPos[k00 + 2]);

                quad2Mode(buf,
                        cx + haloPos[k00], cy + haloPos[k00 + 1], cz + haloPos[k00 + 2], uTex0, vTex0, a00, light,
                        cx + haloPos[k10], cy + haloPos[k10 + 1], cz + haloPos[k10 + 2], uTex0, vTex1, a10, light,
                        cx + haloPos[k11], cy + haloPos[k11 + 1], cz + haloPos[k11 + 2], uTex1, vTex1, a11, light,
                        cx + haloPos[k01], cy + haloPos[k01 + 1], cz + haloPos[k01 + 2], uTex1, vTex0, a01, light,
                        r, g, b, 0.45F, MODE_SHOCK);
            }
        }
    }

    private float haloRimAlpha(int k, float cx, float cy, float cz, float fade) {
        float lx = haloPos[k], ly = haloPos[k + 1], lz = haloPos[k + 2];
        float vx = cx + lx, vy = cy + ly, vz = cz + lz;
        float rLen = Mth.sqrt(lx * lx + ly * ly + lz * lz);
        float vLen = Mth.sqrt(vx * vx + vy * vy + vz * vz);
        if (rLen < 1.0E-4F || vLen < 1.0E-4F) {
            return fade * 0.1F;
        }
        float absDot = Math.abs((lx * vx + ly * vy + lz * vz) / (rLen * vLen));

        float rim = pow(1.0F - absDot, 2.0F);
        return fade * (0.34F * rim + 0.025F);
    }

    private void renderSparks(VertexConsumer buf, Vec3 cam, float ageF) {
        float partial = frac(ageF);
        for (Spark spark : sparks) {
            if (ageF >= spark.total) {
                continue;
            }
            float progress = clamp01(ageF / spark.total);
            double px = spark.xo + (spark.x - spark.xo) * partial;
            double py = spark.yo + (spark.y - spark.yo) * partial;
            double pz = spark.zo + (spark.z - spark.zo) * partial;
            float rx = (float) (px - cam.x);
            float ry = (float) (py - cam.y);
            float rz = (float) (pz - cam.z);

            float speed = (float) Math.sqrt(spark.vx * spark.vx + spark.vy * spark.vy + spark.vz * spark.vz);
            if (speed < 1.0E-3F) {
                continue;
            }
            float dirX = (float) (spark.vx / speed);
            float dirY = (float) (spark.vy / speed);
            float dirZ = (float) (spark.vz / speed);

            float viewLen = Mth.sqrt(rx * rx + ry * ry + rz * rz);
            if (viewLen < 1.0E-4F) {
                continue;
            }
            float viewX = -rx / viewLen;
            float viewY = -ry / viewLen;
            float viewZ = -rz / viewLen;

            float sideX = dirY * viewZ - dirZ * viewY;
            float sideY = dirZ * viewX - dirX * viewZ;
            float sideZ = dirX * viewY - dirY * viewX;
            float sideLen = Mth.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
            if (sideLen < 1.0E-4F) {
                continue;
            }
            sideX /= sideLen;
            sideY /= sideLen;
            sideZ /= sideLen;

            float length = Mth.clamp(speed * 0.55F, 0.08F, 0.95F) * spark.size;
            float width = 0.022F * spark.size + length * 0.035F;

            float halfLX = dirX * length * 0.5F;
            float halfLY = dirY * length * 0.5F;
            float halfLZ = dirZ * length * 0.5F;
            float halfWX = sideX * width;
            float halfWY = sideY * width;
            float halfWZ = sideZ * width;

            float heat = 1.0F - progress;
            float alpha = pow(heat, 1.35F) * Math.min(1.0F, 0.30F + speed * 0.85F);
            if (alpha <= 0.004F) {
                continue;
            }

            float r = 1.0F;
            float g = lerp(0.92F, 0.34F, progress);
            float b = lerp(0.68F, 0.06F, progress);

            quad2Mode(buf,
                    rx - halfLX - halfWX, ry - halfLY - halfWY, rz - halfLZ - halfWZ,
                    STREAK_U0, STREAK_V0, alpha, LightTexture.FULL_BRIGHT,
                    rx + halfLX - halfWX, ry + halfLY - halfWY, rz + halfLZ - halfWZ,
                    STREAK_U1, STREAK_V0, alpha, LightTexture.FULL_BRIGHT,
                    rx + halfLX + halfWX, ry + halfLY + halfWY, rz + halfLZ + halfWZ,
                    STREAK_U1, STREAK_V1, alpha, LightTexture.FULL_BRIGHT,
                    rx - halfLX + halfWX, ry - halfLY + halfWY, rz - halfLZ + halfWZ,
                    STREAK_U0, STREAK_V1, alpha, LightTexture.FULL_BRIGHT,
                    r, g, b, 1.0F, MODE_SHOCK);
        }
    }

    private static float signedPow(float v, float e) {
        return v < 0.0F ? -(float) Math.pow(-v, e) : (float) Math.pow(v, e);
    }

    public static class Provider implements ParticleProvider<BurstGlowOptions> {
        @Override
        public Particle createParticle(BurstGlowOptions options, ClientLevel level, double x, double y, double z,
                double xd, double yd, double zd) {
            if (StaClientConfig.legacySteamRendering()) {
                return new LegacyBurstGlowParticle(level, x, y, z, options);
            }
            return new BurstGlowParticle(level, x, y, z, options);
        }
    }

    private static final class Spark {
        double x, y, z;
        double xo, yo, zo;
        double vx, vy, vz;
        final int total;
        final float size;

        Spark(RandomSource rnd, double cx, double cy, double cz, float width, float height, float radius) {
            double theta = rnd.nextDouble() * Math.PI * 2.0D;
            double phi = Math.acos(2.0D * rnd.nextDouble() - 1.0D);
            double dx = Math.sin(phi) * Math.cos(theta);
            double dy = Math.cos(phi);
            double dz = Math.sin(phi) * Math.sin(theta);

            this.x = cx + dx * (width * 0.45D);
            this.y = cy + dy * (height * 0.42D);
            this.z = cz + dz * (width * 0.45D);
            this.xo = this.x;
            this.yo = this.y;
            this.zo = this.z;

            float speedScale = 0.55F + radius * 0.12F;
            double speed = (0.55D + rnd.nextDouble() * 1.15D) * speedScale;
            this.vx = dx * speed;
            this.vy = dy * speed * 0.75D + (0.15D + rnd.nextDouble() * 0.45D) * speedScale;
            this.vz = dz * speed;
            this.total = 16 + rnd.nextInt(22);
            this.size = 0.55F + rnd.nextFloat() * 0.75F;
        }
    }
}
