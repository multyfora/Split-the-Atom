package net.multyfora.sta.particle;

import static net.multyfora.sta.particle.BurstDraw.clamp01;
import static net.multyfora.sta.particle.BurstDraw.ease;
import static net.multyfora.sta.particle.BurstDraw.frac;
import static net.multyfora.sta.particle.BurstDraw.frameV;
import static net.multyfora.sta.particle.BurstDraw.lerp;
import static net.multyfora.sta.particle.BurstDraw.pow;
import static net.multyfora.sta.particle.BurstDraw.quad2;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class LegacyBurstGlowParticle extends Particle {

    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private static final int FLASH_LIFE = 7;
    private static final int FIRE_LIFE = 16;
    private static final int FIRE_LAT = 8;
    private static final int FIRE_LON = 18;
    private static final int FIRE_STRIDE = FIRE_LON + 1;
    private static final int EMBER_COUNT = 30;

    private static final float GLOW_U0 = 0.52F;
    private static final float GLOW_U1 = 0.98F;
    private static final int STATIC_FRAME = 3;
    private static final float GLOW_V0 = frameV(0.02F, STATIC_FRAME);
    private static final float GLOW_V1 = frameV(0.48F, STATIC_FRAME);
    private static final float STREAK_U0 = 0.52F;
    private static final float STREAK_U1 = 0.98F;
    private static final float STREAK_V0 = frameV(0.52F, STATIC_FRAME);
    private static final float STREAK_V1 = frameV(0.98F, STATIC_FRAME);
    private static final float NOISE_U1 = 0.5F;
    private static final float NOISE_V0 = frameV(0.52F, STATIC_FRAME);
    private static final float NOISE_V1 = frameV(0.98F, STATIC_FRAME);

    private final float radius;
    private final float deckY;

    private final float[] firePos = new float[(FIRE_LAT + 1) * FIRE_STRIDE * 3];
    private final float[] fireWobble = new float[(FIRE_LAT + 1) * FIRE_STRIDE];
    private final List<Ember> embers = new ArrayList<>(EMBER_COUNT);

    LegacyBurstGlowParticle(ClientLevel level, double x, double y, double z, BurstGlowOptions options) {
        super(level, x, y, z);
        this.radius = Math.max(options.radius(), 1.0F);
        this.deckY = (float) (y - options.height() * 0.5D);
        this.hasPhysics = false;

        long seed = Double.doubleToLongBits(x) * 0xD1B54A32D192ED03L
                + Double.doubleToLongBits(z) * 0xAEF17502108EF2D9L
                + Float.floatToIntBits(options.radius());
        this.random.setSeed(seed);

        for (int i = 0; i < fireWobble.length; i++) {
            fireWobble[i] = (random.nextFloat() * 2.0F - 1.0F);
        }

        int maxLife = FIRE_LIFE;
        int emberCount = Math.min(44, Math.round(20 + radius * 2.6F));
        for (int i = 0; i < emberCount; i++) {
            Ember ember = new Ember(random, x, y, z, radius);
            embers.add(ember);
            maxLife = Math.max(maxLife, ember.total);
        }
        this.lifetime = maxLife + 2;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return LegacyBurstRenderTypes.GLOW;
    }

    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        double reach = radius * 1.7D + 14.0D;
        return new AABB(x - reach, y - reach, z - reach, x + reach, y + reach, z + reach);
    }

    @Override
    public void tick() {
        age++;
        if (age >= lifetime) {
            remove();
            return;
        }
        for (Ember ember : embers) {
            ember.xo = ember.x;
            ember.yo = ember.y;
            ember.zo = ember.z;
            ember.vy -= 0.19D;
            ember.vx *= 0.975D;
            ember.vy *= 0.975D;
            ember.vz *= 0.975D;
            ember.x += ember.vx;
            ember.y += ember.vy;
            ember.z += ember.vz;
            double rest = deckY + 0.04D;
            if (ember.y < rest) {
                ember.y = rest;
                if (ember.vy < 0.0D) {
                    ember.vy = -ember.vy * 0.40D;
                }
                ember.vx *= 0.55D;
                ember.vz *= 0.55D;
                if (Math.abs(ember.vy) < 0.05D) {
                    ember.vy = 0.0D;
                }
            }
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        Vec3 cam = camera.getPosition();
        float ageF = age + partialTicks;

        if (ageF < FLASH_LIFE) {
            renderFlash(buffer, cam, ageF);
        }
        if (ageF < FIRE_LIFE) {
            renderFireball(buffer, cam, ageF);
        }
        renderEmbers(buffer, cam, ageF);
    }

    private void renderFlash(VertexConsumer buf, Vec3 cam, float ageF) {
        float u = clamp01(ageF / FLASH_LIFE);
        float outer = radius * (0.24F + 0.72F * ease(u, 2.4F));
        float outerAlpha = pow(1.0F - u, 2.0F) * 0.95F;
        billboard(buf, cam, outer, 1.0F, 0.95F, 0.84F, outerAlpha);
        float inner = outer * 0.5F;
        float innerAlpha = pow(1.0F - u, 1.3F);
        billboard(buf, cam, inner, 1.0F, 1.0F, 0.96F, innerAlpha);
    }

    private void billboard(VertexConsumer buf, Vec3 cam, float size, float r, float g, float b, float a) {
        if (a <= 0.004F || size <= 0.01F) {
            return;
        }
        float cx = (float) (x - cam.x);
        float cy = (float) (y - cam.y);
        float cz = (float) (z - cam.z);
        float centreLen = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
        float dx;
        float dy;
        float dz;
        if (centreLen < 1.0E-4F) {
            dx = 0.0F;
            dy = 0.0F;
            dz = -1.0F;
        } else {
            dx = -cx / centreLen;
            dy = -cy / centreLen;
            dz = -cz / centreLen;
        }
        float upRefX = 0.0F;
        float upRefY = Math.abs(dy) > 0.99F ? 0.0F : 1.0F;
        float upRefZ = Math.abs(dy) > 0.99F ? 1.0F : 0.0F;
        float rx = dy * upRefZ - dz * upRefY;
        float ry = dz * upRefX - dx * upRefZ;
        float rz = dx * upRefY - dy * upRefX;
        float rLen = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rLen < 1.0E-4F) {
            return;
        }
        rx /= rLen;
        ry /= rLen;
        rz /= rLen;
        float ux = ry * dz - rz * dy;
        float uy = rz * dx - rx * dz;
        float uz = rx * dy - ry * dx;
        float uLen = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (uLen < 1.0E-4F) {
            return;
        }
        ux /= uLen;
        uy /= uLen;
        uz /= uLen;

        float blx = cx - rx * size - ux * size;
        float bly = cy - ry * size - uy * size;
        float blz = cz - rz * size - uz * size;
        float brx = cx + rx * size - ux * size;
        float bry = cy + ry * size - uy * size;
        float brz = cz + rz * size - uz * size;
        float trx = cx + rx * size + ux * size;
        float tryy = cy + ry * size + uy * size;
        float trz = cz + rz * size + uz * size;
        float tlx = cx - rx * size + ux * size;
        float tly = cy - ry * size + uy * size;
        float tlz = cz - rz * size + uz * size;

        quad2(buf,
                blx, bly, blz, GLOW_U0, GLOW_V1, a, LightTexture.FULL_BRIGHT,
                brx, bry, brz, GLOW_U1, GLOW_V1, a, LightTexture.FULL_BRIGHT,
                trx, tryy, trz, GLOW_U1, GLOW_V0, a, LightTexture.FULL_BRIGHT,
                tlx, tly, tlz, GLOW_U0, GLOW_V0, a, LightTexture.FULL_BRIGHT,
                r, g, b, 1.0F);
    }

    private void renderFireball(VertexConsumer buf, Vec3 cam, float ageF) {
        float u = clamp01(ageF / FIRE_LIFE);
        float radiusNow = radius * 0.52F * ease(ageF / (FIRE_LIFE * 0.55F), 2.0F);
        if (radiusNow < 0.06F) {
            return;
        }
        float fade = pow(1.0F - u, 1.5F);
        float rise = ease(u, 1.8F) * radius * 0.30F;
        float yScale = 1.0F + 0.45F * u;
        float xzScale = 1.0F - 0.10F * u;

        float r;
        float g;
        float b;
        if (u < 0.35F) {
            float t = u / 0.35F;
            r = 1.0F;
            g = lerp(0.97F, 0.72F, t);
            b = lerp(0.80F, 0.28F, t);
        } else if (u < 0.70F) {
            float t = (u - 0.35F) / 0.35F;
            r = 1.0F;
            g = lerp(0.72F, 0.42F, t);
            b = lerp(0.28F, 0.10F, t);
        } else {
            float t = (u - 0.70F) / 0.30F;
            r = lerp(1.0F, 0.55F, t);
            g = lerp(0.42F, 0.16F, t);
            b = lerp(0.10F, 0.05F, t);
        }

        for (int i = 0; i <= FIRE_LAT; i++) {
            float phi = -(float) Math.PI * 0.5F + (float) Math.PI * i / FIRE_LAT;
            float cv = (float) Math.cos(phi);
            float sv = (float) Math.sin(phi);
            for (int j = 0; j <= FIRE_LON; j++) {
                float theta = TWO_PI * j / FIRE_LON;
                float wobble = 1.0F + fireWobble[i * FIRE_STRIDE + j] * 0.16F;
                int k = (i * FIRE_STRIDE + j) * 3;
                firePos[k] = radiusNow * cv * (float) Math.cos(theta) * wobble * xzScale;
                firePos[k + 1] = radiusNow * sv * wobble * yScale;
                firePos[k + 2] = radiusNow * cv * (float) Math.sin(theta) * wobble * xzScale;
            }
        }

        float cx = (float) (x - cam.x);
        float cy = (float) (y + rise - cam.y);
        float cz = (float) (z - cam.z);

        for (int i = 0; i < FIRE_LAT; i++) {
            for (int j = 0; j < FIRE_LON; j++) {
                int c00 = i * FIRE_STRIDE + j;
                int c10 = (i + 1) * FIRE_STRIDE + j;
                int c11 = (i + 1) * FIRE_STRIDE + j + 1;
                int c01 = i * FIRE_STRIDE + j + 1;

                float uTex0 = frac(j * 0.11F + ageF * 0.040F) * NOISE_U1;
                float uTex1 = frac((j + 1) * 0.11F + ageF * 0.040F) * NOISE_U1;
                float vTex0 = NOISE_V0 + frac(i * 0.16F + ageF * 0.023F) * (NOISE_V1 - NOISE_V0);
                float vTex1 = NOISE_V0 + frac((i + 1) * 0.16F + ageF * 0.023F) * (NOISE_V1 - NOISE_V0);

                int k00 = c00 * 3;
                int k10 = c10 * 3;
                int k11 = c11 * 3;
                int k01 = c01 * 3;
                float x00 = cx + firePos[k00], y00 = cy + firePos[k00 + 1], z00 = cz + firePos[k00 + 2];
                float x10 = cx + firePos[k10], y10 = cy + firePos[k10 + 1], z10 = cz + firePos[k10 + 2];
                float x11 = cx + firePos[k11], y11 = cy + firePos[k11 + 1], z11 = cz + firePos[k11 + 2];
                float x01 = cx + firePos[k01], y01 = cy + firePos[k01 + 1], z01 = cz + firePos[k01 + 2];

                float aA = fireAlpha(c00, cx, cy, cz, fade);
                float aB = fireAlpha(c10, cx, cy, cz, fade);
                float aC = fireAlpha(c11, cx, cy, cz, fade);
                float aD = fireAlpha(c01, cx, cy, cz, fade);

                quad2(buf,
                        x00, y00, z00, uTex0, vTex0, aA, LightTexture.FULL_BRIGHT,
                        x10, y10, z10, uTex0, vTex1, aB, LightTexture.FULL_BRIGHT,
                        x11, y11, z11, uTex1, vTex1, aC, LightTexture.FULL_BRIGHT,
                        x01, y01, z01, uTex1, vTex0, aD, LightTexture.FULL_BRIGHT,
                        r, g, b, 1.0F);
            }
        }
    }

    private float fireAlpha(int cell, float cx, float cy, float cz, float fade) {
        int k = cell * 3;
        float lx = firePos[k];
        float ly = firePos[k + 1];
        float lz = firePos[k + 2];
        float rx = cx + lx;
        float ry = cy + ly;
        float rz = cz + lz;
        float radialLen = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        float viewLen = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (radialLen < 1.0E-4F || viewLen < 1.0E-4F) {
            return fade * 0.3F;
        }
        float dot = (lx * rx + ly * ry + lz * rz) / (radialLen * viewLen);
        return fade * (0.28F + 0.72F * Math.max(0.0F, dot));
    }

    private void renderEmbers(VertexConsumer buf, Vec3 cam, float ageF) {
        float partial = frac(ageF);
        for (Ember ember : embers) {
            if (ageF >= ember.total) {
                continue;
            }
            float progress = clamp01(ageF / ember.total);
            double px = ember.xo + (ember.x - ember.xo) * partial;
            double py = ember.yo + (ember.y - ember.yo) * partial;
            double pz = ember.zo + (ember.z - ember.zo) * partial;
            float rx = (float) (px - cam.x);
            float ry = (float) (py - cam.y);
            float rz = (float) (pz - cam.z);

            float speed = (float) Math.sqrt(ember.vx * ember.vx + ember.vy * ember.vy + ember.vz * ember.vz);
            float dirX;
            float dirY;
            float dirZ;
            if (speed > 1.0E-3F) {
                dirX = (float) (ember.vx / speed);
                dirY = (float) (ember.vy / speed);
                dirZ = (float) (ember.vz / speed);
            } else {
                dirX = 0.0F;
                dirY = 1.0F;
                dirZ = 0.0F;
            }

            float viewLen = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
            float viewX;
            float viewY;
            float viewZ;
            if (viewLen < 1.0E-4F) {
                viewX = 0.0F;
                viewY = 1.0F;
                viewZ = 0.0F;
            } else {
                viewX = -rx / viewLen;
                viewY = -ry / viewLen;
                viewZ = -rz / viewLen;
            }

            float sideX = dirY * viewZ - dirZ * viewY;
            float sideY = dirZ * viewX - dirX * viewZ;
            float sideZ = dirX * viewY - dirY * viewX;
            float sideLen = (float) Math.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
            if (sideLen < 1.0E-4F) {
                sideX = 1.0F;
                sideY = 0.0F;
                sideZ = 0.0F;
                sideLen = 1.0F;
            }
            sideX /= sideLen;
            sideY /= sideLen;
            sideZ /= sideLen;

            float length = clamp(speed * 0.17F, 0.10F, 1.5F) * ember.size;
            float width = 0.035F * ember.size + length * 0.05F;

            float halfLX = dirX * length * 0.5F;
            float halfLY = dirY * length * 0.5F;
            float halfLZ = dirZ * length * 0.5F;
            float halfWX = sideX * width;
            float halfWY = sideY * width;
            float halfWZ = sideZ * width;

            float heat = 1.0F - progress;
            float alpha = pow(heat, 1.15F) * Math.min(1.0F, 0.35F + speed * 0.35F);
            if (alpha <= 0.004F) {
                continue;
            }
            float r = 1.0F;
            float g = lerp(0.85F, 0.28F, progress);
            float b = lerp(0.50F, 0.05F, progress);

            quad2(buf,
                    rx - halfLX - halfWX, ry - halfLY - halfWY, rz - halfLZ - halfWZ,
                    STREAK_U0, STREAK_V0, alpha, LightTexture.FULL_BRIGHT,
                    rx + halfLX - halfWX, ry + halfLY - halfWY, rz + halfLZ - halfWZ,
                    STREAK_U1, STREAK_V0, alpha, LightTexture.FULL_BRIGHT,
                    rx + halfLX + halfWX, ry + halfLY + halfWY, rz + halfLZ + halfWZ,
                    STREAK_U1, STREAK_V1, alpha, LightTexture.FULL_BRIGHT,
                    rx - halfLX + halfWX, ry - halfLY + halfWY, rz - halfLZ + halfWZ,
                    STREAK_U0, STREAK_V1, alpha, LightTexture.FULL_BRIGHT,
                    r, g, b, 1.0F);
        }
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : Math.min(v, max);
    }

    public static class Provider implements ParticleProvider<BurstGlowOptions> {
        @Override
        public Particle createParticle(BurstGlowOptions options, ClientLevel level, double x, double y, double z,
                double xd, double yd, double zd) {
            return new LegacyBurstGlowParticle(level, x, y, z, options);
        }
    }

    private static final class Ember {
        double x, y, z;
        double xo, yo, zo;
        double vx, vy, vz;
        final int total;
        final float size;

        Ember(RandomSource rnd, double cx, double cy, double cz, float radius) {
            double theta = rnd.nextDouble() * Math.PI * 2.0D;
            double phi = Math.acos(2.0D * rnd.nextDouble() - 1.0D);
            double dx = Math.sin(phi) * Math.cos(theta);
            double dy = Math.cos(phi);
            double dz = Math.sin(phi) * Math.sin(theta);
            double spread = radius * 0.22D;
            this.x = cx + dx * spread;
            this.y = cy + dy * spread;
            this.z = cz + dz * spread;
            this.xo = this.x;
            this.yo = this.y;
            this.zo = this.z;
            float speedScale = 0.7F + radius * 0.10F;
            double speed = (3.5D + rnd.nextDouble() * 7.5D) * speedScale;
            this.vx = dx * speed;
            this.vy = Math.abs(dy) * speed * 0.6D + (1.2D + rnd.nextDouble() * 3.4D) * speedScale;
            this.vz = dz * speed;
            this.total = 24 + rnd.nextInt(26);
            this.size = 0.6F + rnd.nextFloat() * rnd.nextFloat() * 1.1F;
        }
    }
}
