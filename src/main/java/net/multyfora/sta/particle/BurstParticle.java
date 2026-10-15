package net.multyfora.sta.particle;

import static net.multyfora.sta.particle.BurstDraw.MODE_SHOCK;
import static net.multyfora.sta.particle.BurstDraw.MODE_SOLID;
import static net.multyfora.sta.particle.BurstDraw.NOISE_U0;
import static net.multyfora.sta.particle.BurstDraw.NOISE_U1;
import static net.multyfora.sta.particle.BurstDraw.NOISE_V0;
import static net.multyfora.sta.particle.BurstDraw.NOISE_V1;
import static net.multyfora.sta.particle.BurstDraw.clamp01;
import static net.multyfora.sta.particle.BurstDraw.ease;
import static net.multyfora.sta.particle.BurstDraw.flipbookPuff;
import static net.multyfora.sta.particle.BurstDraw.frac;
import static net.multyfora.sta.particle.BurstDraw.lerp;
import static net.multyfora.sta.particle.BurstDraw.pow;
import static net.multyfora.sta.particle.BurstDraw.quad2Mode;
import static net.multyfora.sta.particle.BurstDraw.vertUv;

import java.util.ArrayList;
import java.util.Arrays;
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
public class BurstParticle extends Particle {

    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final float HALF_PI = (float) (Math.PI * 0.5);


    private static final int LIFE = 200;
    private static final int SHELL_LIFE = 13;
    private static final int WAVE_LIFE = 10;
    private static final int RING_LIFE = 42;
    private static final int SHARD_LIFE = 95;

    private static final int SHELL_LAT = 10;
    private static final int SHELL_LON = 20;
    private static final int SHELL_STRIDE = SHELL_LON + 1;
    private static final int RING_SEGMENTS = 32;
    private static final int WAVE_SEGMENTS = 40;


    private static final int MAX_CLOUD_PUFFS = 600;
    private static final byte CLOUD_CORE = 0;
    private static final byte CLOUD_VORTEX_CROWN = 1;
    private static final byte CLOUD_GROUND_SURGE = 2;
    private static final byte CLOUD_TAIL_WISP = 3;



    private static final float[] TILE_U0 = {0.015625F, 0.140625F, 0.015625F, 0.140625F};
    private static final float[] TILE_V0 = {0.015625F, 0.015625F, 0.140625F, 0.140625F};
    private static final float TILE_SPAN = 0.09375F;

    private final float radius;
    private final float width;
    private final float height;
    private final float halfWidth;
    private final float halfHeight;
    private final float temperature;
    private final float steamRatio;
    private final float liquidRatio;
    private final float cloudScale;


    private final float[] shellPos = new float[(SHELL_LAT + 1) * SHELL_STRIDE * 3];
    private final float[] shellAlpha = new float[(SHELL_LAT + 1) * SHELL_STRIDE];
    private final int[] shellLight = new int[(SHELL_LAT + 1) * SHELL_STRIDE];
    private final float[] shellWobble = new float[(SHELL_LAT + 1) * SHELL_STRIDE];
    private final float[] ringRadiusJitter = new float[RING_SEGMENTS];
    private final float[] ringAlphaJitter = new float[RING_SEGMENTS];
    private final float[] ringLiftJitter = new float[RING_SEGMENTS];
    private final float[] waveJitter = new float[WAVE_SEGMENTS];


    private final List<Shard> shards;
    private final float[] exScratch = new float[3];
    private final float[] eyScratch = new float[3];
    private final float[] ezScratch = new float[3];


    private final int puffCount;
    private final boolean[] cAlive = new boolean[MAX_CLOUD_PUFFS];
    private final double[] cx = new double[MAX_CLOUD_PUFFS];
    private final double[] cy = new double[MAX_CLOUD_PUFFS];
    private final double[] cz = new double[MAX_CLOUD_PUFFS];
    private final double[] cxo = new double[MAX_CLOUD_PUFFS];
    private final double[] cyo = new double[MAX_CLOUD_PUFFS];
    private final double[] czo = new double[MAX_CLOUD_PUFFS];
    private final float[] cvx = new float[MAX_CLOUD_PUFFS];
    private final float[] cvy = new float[MAX_CLOUD_PUFFS];
    private final float[] cvz = new float[MAX_CLOUD_PUFFS];
    private final int[] cDelay = new int[MAX_CLOUD_PUFFS];
    private final int[] cAge = new int[MAX_CLOUD_PUFFS];
    private final int[] cMaxAge = new int[MAX_CLOUD_PUFFS];
    private final float[] cBaseSize = new float[MAX_CLOUD_PUFFS];
    private final float[] cMaxSize = new float[MAX_CLOUD_PUFFS];
    private final float[] cRoll = new float[MAX_CLOUD_PUFFS];
    private final float[] cRollSpeed = new float[MAX_CLOUD_PUFFS];
    private final float[] cDensity = new float[MAX_CLOUD_PUFFS];
    private final byte[] cFrame = new byte[MAX_CLOUD_PUFFS];
    private final byte[] cRole = new byte[MAX_CLOUD_PUFFS];
    private final int[] cLight = new int[MAX_CLOUD_PUFFS];

    private final long[] sortKeys = new long[MAX_CLOUD_PUFFS];
    private final StaVolumetricLighting.EnvironmentLight envLight = new StaVolumetricLighting.EnvironmentLight();
    private final float[] curlScratch = new float[3];
    private final float[] rgbTopScratch = new float[3];
    private final float[] rgbBotScratch = new float[3];

    BurstParticle(ClientLevel level, double x, double y, double z, BurstParticleOptions options) {
        super(level, x, y, z);
        this.radius = Math.max(options.radius(), 1.5F);
        this.width = Math.max(options.width(), 1.0F);
        this.height = Math.max(options.height(), 1.0F);
        this.halfWidth = this.width * 0.5F;
        this.halfHeight = this.height * 0.5F;
        this.temperature = Math.max(options.temperature(), 373.15F);
        this.steamRatio = Mth.clamp(options.steamRatio(), 0.15F, 1.0F);
        this.liquidRatio = Mth.clamp(options.liquidRatio(), 0.0F, 1.0F);


        float tempBoost = 0.85F + 0.35F * clamp01((this.temperature - 373.15F) / 350.0F);
        float massBoost = 0.78F + 0.42F * (float) Math.sqrt(this.steamRatio);
        this.cloudScale = tempBoost * massBoost;

        this.lifetime = LIFE;
        this.hasPhysics = false;

        long seed = System.nanoTime()
                ^ (Double.doubleToLongBits(x) * 0x9E3779B97F4A7C15L)
                ^ (Double.doubleToLongBits(y) * 0xC2B2AE3D27D4EB4FL)
                ^ (Double.doubleToLongBits(z) * 0x165667B19E3779F9L);
        this.random.setSeed(seed);

        for (int i = 0; i < shellWobble.length; i++) {
            shellWobble[i] = (random.nextFloat() * 2.0F - 1.0F) * 0.055F;
        }
        for (int i = 0; i < RING_SEGMENTS; i++) {
            ringRadiusJitter[i] = random.nextFloat();
            ringAlphaJitter[i] = 0.60F + random.nextFloat() * 0.40F;
            ringLiftJitter[i] = random.nextFloat() * 2.0F - 1.0F;
        }
        for (int i = 0; i < WAVE_SEGMENTS; i++) {
            waveJitter[i] = random.nextFloat();
        }

        float quality = StaVolumetricLighting.effectiveQualityFactor(null, x, y, z);
        float debrisScale = StaClientConfig.quality().debrisScale();


        double centerY = (y - 0.5D) + halfHeight;
        int surfaceAreaProxy = Math.round(2.0F * width * width + 4.0F * width * height);
        int shardCount = Mth.clamp(Math.round((16 + surfaceAreaProxy * 0.55F) * debrisScale), 14, 58);
        this.shards = new ArrayList<>(shardCount);
        for (int i = 0; i < shardCount; i++) {
            shards.add(new Shard(random, x, centerY, z, halfWidth, halfHeight, radius));
        }


        int targetPuffs = Mth.clamp(Math.round((220 + (width * height * 16.0F) * cloudScale) * quality), 110, MAX_CLOUD_PUFFS);
        this.puffCount = targetPuffs;
        initVolumetricCloud(centerY);


        StaCameraAndAudioEffects.triggerBurst(level, x, centerY, z, radius, width, height, temperature, steamRatio);
    }

    private void initVolumetricCloud(double centerY) {
        double baseFloorY = y - 0.35D;
        float vesselSpan = Math.max(width, height);

        float targetCloudRadius = (halfWidth * 2.9F + radius * 0.85F) * cloudScale;
        float targetCloudHeight = (height * 2.7F + radius * 0.90F) * cloudScale;

        for (int i = 0; i < puffCount; i++) {
            float u = i / (float) puffCount;
            byte role;
            if (u < 0.48F) {
                role = CLOUD_CORE;
            } else if (u < 0.74F) {
                role = CLOUD_VORTEX_CROWN;
            } else if (u < 0.92F) {
                role = CLOUD_GROUND_SURGE;
            } else {
                role = CLOUD_TAIL_WISP;
            }
            cRole[i] = role;
            cAlive[i] = true;
            cRoll[i] = random.nextFloat() * TWO_PI;

            if (role == CLOUD_GROUND_SURGE) {

                float angle = TWO_PI * (i / (float) (puffCount * 0.18F)) + (random.nextFloat() - 0.5F) * 0.35F;
                float dirX = Mth.cos(angle);
                float dirZ = Mth.sin(angle);
                double startR = halfWidth * (0.35D + 0.55D * random.nextDouble());
                cx[i] = x + dirX * startR;
                cy[i] = baseFloorY + 0.25D + random.nextDouble() * 0.55D;
                cz[i] = z + dirZ * startR;

                float surgeSpeed = (0.36F + 0.48F * random.nextFloat()) * (0.75F + 0.25F * cloudScale)
                        * (0.8F + 0.15F * width);
                cvx[i] = dirX * surgeSpeed;
                cvy[i] = 0.015F + 0.035F * random.nextFloat();
                cvz[i] = dirZ * surgeSpeed;

                cDelay[i] = 1 + random.nextInt(5);
                cMaxAge[i] = 75 + random.nextInt(55);
                cBaseSize[i] = (0.45F + 0.35F * random.nextFloat()) * (0.85F + 0.15F * vesselSpan);
                cMaxSize[i] = (1.35F + 0.95F * random.nextFloat()) * (0.85F + 0.22F * vesselSpan) * cloudScale;
                cRollSpeed[i] = (random.nextFloat() - 0.5F) * 0.09F;
                cDensity[i] = 0.68F + 0.24F * random.nextFloat();
                cFrame[i] = (byte) (4 + random.nextInt(4));
            } else if (role == CLOUD_VORTEX_CROWN) {

                float angle = random.nextFloat() * TWO_PI;
                float dirX = Mth.cos(angle);
                float dirZ = Mth.sin(angle);
                float radialFrac = 0.25F + 0.75F * (float) Math.sqrt(random.nextFloat());
                double startX = x + dirX * halfWidth * radialFrac * 0.85D;
                double startY = centerY + (random.nextDouble() - 0.2D) * halfHeight * 0.9D;
                double startZ = z + dirZ * halfWidth * radialFrac * 0.85D;
                cx[i] = startX;
                cy[i] = startY;
                cz[i] = startZ;

                float outSpeed = (0.22F + 0.38F * radialFrac) * (targetCloudRadius / 5.5F);
                float upSpeed = (0.28F + 0.36F * (1.0F - 0.45F * radialFrac)) * (targetCloudHeight / 6.5F);
                cvx[i] = dirX * outSpeed;
                cvy[i] = upSpeed;
                cvz[i] = dirZ * outSpeed;

                cDelay[i] = 2 + random.nextInt(7);
                cMaxAge[i] = 115 + random.nextInt(75);
                cBaseSize[i] = (0.65F + 0.45F * random.nextFloat()) * (0.80F + 0.20F * vesselSpan);
                cMaxSize[i] = (1.85F + 1.35F * random.nextFloat()) * (0.80F + 0.25F * vesselSpan) * cloudScale;

                cRollSpeed[i] = (angle > Math.PI ? 1.0F : -1.0F) * (0.045F + 0.055F * random.nextFloat());
                cDensity[i] = 0.78F + 0.22F * random.nextFloat();
                cFrame[i] = (byte) random.nextInt(4);
            } else if (role == CLOUD_CORE) {

                double theta = random.nextDouble() * Math.PI * 2.0D;
                double phi = Math.acos(2.0D * random.nextDouble() - 1.0D);
                float dx = (float) (Math.sin(phi) * Math.cos(theta));
                float dy = (float) Math.cos(phi);
                float dz = (float) (Math.sin(phi) * Math.sin(theta));
                float shellFrac = 0.15F + 0.85F * (float) Math.cbrt(random.nextFloat());

                cx[i] = x + dx * halfWidth * 0.85D * shellFrac;
                cy[i] = centerY + dy * halfHeight * 0.85D * shellFrac;
                cz[i] = z + dz * halfWidth * 0.85D * shellFrac;

                float burstSpeed = (0.24F + 0.46F * shellFrac) * (targetCloudRadius / 5.0F);
                cvx[i] = dx * burstSpeed;
                cvy[i] = Math.max(-0.08F, dy * burstSpeed * 0.85F) + 0.08F;
                cvz[i] = dz * burstSpeed;

                cDelay[i] = random.nextInt(5);
                cMaxAge[i] = 95 + random.nextInt(80);
                cBaseSize[i] = (0.70F + 0.55F * random.nextFloat()) * (0.80F + 0.22F * vesselSpan);
                cMaxSize[i] = (1.95F + 1.45F * random.nextFloat()) * (0.80F + 0.25F * vesselSpan) * cloudScale;
                cRollSpeed[i] = (random.nextFloat() - 0.5F) * 0.065F;
                cDensity[i] = 0.82F + 0.18F * random.nextFloat();
                cFrame[i] = (byte) (random.nextBoolean() ? random.nextInt(4) : (4 + random.nextInt(4)));
            } else {

                double theta = random.nextDouble() * Math.PI * 2.0D;
                double phi = Math.acos(2.0D * random.nextDouble() - 1.0D);
                float dx = (float) (Math.sin(phi) * Math.cos(theta));
                float dy = (float) Math.cos(phi);
                float dz = (float) (Math.sin(phi) * Math.sin(theta));

                cx[i] = x + dx * halfWidth * 0.9D;
                cy[i] = centerY + dy * halfHeight * 0.9D;
                cz[i] = z + dz * halfWidth * 0.9D;

                float spd = (0.35F + 0.55F * random.nextFloat()) * (targetCloudRadius / 4.8F);
                cvx[i] = dx * spd;
                cvy[i] = Math.abs(dy) * spd * 0.9F + 0.06F;
                cvz[i] = dz * spd;

                cDelay[i] = 4 + random.nextInt(14);
                cMaxAge[i] = 135 + random.nextInt(58);
                cBaseSize[i] = (0.55F + 0.40F * random.nextFloat()) * (0.80F + 0.20F * vesselSpan);
                cMaxSize[i] = (2.10F + 1.50F * random.nextFloat()) * (0.85F + 0.25F * vesselSpan) * cloudScale;
                cRollSpeed[i] = (random.nextFloat() - 0.5F) * 0.05F;
                cDensity[i] = 0.48F + 0.25F * random.nextFloat();
                cFrame[i] = (byte) (8 + random.nextInt(8));
            }

            cxo[i] = cx[i];
            cyo[i] = cy[i];
            czo[i] = cz[i];
            cAge[i] = 0;
            cLight[i] = StaVolumetricLighting.smoothLightAt(level, cx[i], cy[i], cz[i]);
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return BurstRenderTypes.SHAPE;
    }

    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        double reachXZ = (halfWidth * 4.5D + radius * 2.5D) * cloudScale + 8.0D;
        double reachY = (height * 4.5D + radius * 3.0D) * cloudScale + 10.0D;
        return new AABB(x - reachXZ, y - 4.0D, z - reachXZ, x + reachXZ, y + reachY, z + reachXZ);
    }

    @Override
    public void tick() {
        age++;
        if (age >= lifetime) {
            remove();
            return;
        }

        if (age <= SHARD_LIFE) {
            tickShards();
        }
        tickVolumetricCloud();
    }

    private void tickShards() {
        for (Shard shard : shards) {
            shard.xo = shard.x;
            shard.yo = shard.y;
            shard.zo = shard.z;
            shard.hx2 = shard.hx1;
            shard.hy2 = shard.hy1;
            shard.hz2 = shard.hz1;
            shard.hx1 = shard.hx0;
            shard.hy1 = shard.hy0;
            shard.hz1 = shard.hz0;
            shard.hx0 = shard.x;
            shard.hy0 = shard.y;
            shard.hz0 = shard.z;

            if (!shard.settled) {

                shard.vy -= 0.052D;
                shard.vx *= 0.984D;
                shard.vy *= 0.984D;
                shard.vz *= 0.984D;

                double nextX = shard.x + shard.vx;
                double nextY = shard.y + shard.vy;
                double nextZ = shard.z + shard.vz;

                Vec3 from = new Vec3(shard.x, shard.y, shard.z);
                Vec3 to = new Vec3(nextX, nextY, nextZ);
                BlockHitResult hit = level.clip(new ClipContext(
                        from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    Direction face = hit.getDirection();
                    int nx = face.getStepX();
                    int ny = face.getStepY();
                    int nz = face.getStepZ();
                    double vDotN = shard.vx * nx + shard.vy * ny + shard.vz * nz;
                    if (vDotN < 0.0D) {

                        shard.vx -= nx * vDotN * 1.36D;
                        shard.vy -= ny * vDotN * 1.36D;
                        shard.vz -= nz * vDotN * 1.36D;
                        shard.vx *= 0.68D;
                        shard.vy *= 0.68D;
                        shard.vz *= 0.68D;
                        shard.spin *= 0.62F;
                    }
                    double offset = Math.max(0.06D, shard.size * 0.25D);
                    Vec3 loc = hit.getLocation();
                    nextX = loc.x + nx * offset;
                    nextY = loc.y + ny * offset;
                    nextZ = loc.z + nz * offset;

                    double speedSq = shard.vx * shard.vx + shard.vy * shard.vy + shard.vz * shard.vz;
                    if (ny > 0 && speedSq < 0.0025D) {
                        shard.vx = 0.0D;
                        shard.vy = 0.0D;
                        shard.vz = 0.0D;
                        shard.spin = 0.0F;
                        shard.settled = true;
                    }
                }

                shard.x = nextX;
                shard.y = nextY;
                shard.z = nextZ;
                shard.phase += shard.spin;
            }
        }
    }

    private void tickVolumetricCloud() {
        float tempNorm = clamp01((temperature - 373.15F) / 350.0F);
        float curlAmp = (0.012F + 0.010F * tempNorm) * cloudScale;

        for (int i = 0; i < puffCount; i++) {
            if (!cAlive[i]) {
                continue;
            }
            if (age < cDelay[i]) {
                continue;
            }
            int localAge = ++cAge[i];
            int maxA = cMaxAge[i];
            if (localAge >= maxA) {
                cAlive[i] = false;
                continue;
            }

            cxo[i] = cx[i];
            cyo[i] = cy[i];
            czo[i] = cz[i];

            float u = localAge / (float) maxA;
            byte role = cRole[i];


            float drag = localAge < 10 ? 0.84F : (role == CLOUD_GROUND_SURGE ? 0.91F : 0.945F);
            float vx = cvx[i] * drag;
            float vy = cvy[i] * drag;
            float vz = cvz[i] * drag;


            if (role == CLOUD_GROUND_SURGE) {

                if (u > 0.35F) {
                    vy += 0.0035F * (u - 0.35F);
                }
            } else {
                float buoyancy = (0.0040F + 0.0038F * tempNorm) * (role == CLOUD_VORTEX_CROWN ? 1.35F : 1.0F);

                if (age > 65) {
                    buoyancy *= lerp(1.0F, 0.45F, clamp01((age - 65) / 135.0F));
                }
                vy += buoyancy;


                if (age < 90) {
                    double dx = cx[i] - x;
                    double dz = cz[i] - z;
                    double horizDist = Math.sqrt(dx * dx + dz * dz);
                    double ringRadius = (halfWidth * 1.4D + radius * 0.55D) * cloudScale * (0.6D + 0.6D * u);
                    if (horizDist > 0.05D) {
                        float rx = (float) (dx / horizDist);
                        float rz = (float) (dz / horizDist);

                        float relY = (float) (cy[i] - (y + halfHeight + age * 0.045D));
                        float torusRoll = Mth.clamp(relY / (height + 1.5F), -1.0F, 1.0F);
                        vx += rx * torusRoll * 0.0065F;
                        vz += rz * torusRoll * 0.0065F;
                    }
                }
            }


            StaVolumetricLighting.curlNoise3D(
                    (float) (cx[i] * 0.35D),
                    (float) (cy[i] * 0.35D),
                    (float) (cz[i] * 0.35D),
                    age + (i & 31) * 0.5F,
                    curlScratch);
            vx += curlScratch[0] * curlAmp;
            vy += curlScratch[1] * curlAmp * 0.75F;
            vz += curlScratch[2] * curlAmp;

            double curX = cx[i], curY = cy[i], curZ = cz[i];
            double nextX = curX + vx;
            double nextY = curY + vy;
            double nextZ = curZ + vz;


            if (((localAge + i) & 3) == 0 || localAge < 8) {
                Vec3 from = new Vec3(curX, curY, curZ);
                Vec3 to = new Vec3(nextX, nextY, nextZ);
                BlockHitResult hit = level.clip(new ClipContext(
                        from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    Direction face = hit.getDirection();
                    int nx = face.getStepX(), ny = face.getStepY(), nz = face.getStepZ();
                    float vDotN = vx * nx + vy * ny + vz * nz;
                    if (vDotN < 0.0F) {
                        vx -= nx * vDotN * 1.1F;
                        vy -= ny * vDotN * 1.1F;
                        vz -= nz * vDotN * 1.1F;
                    }
                    Vec3 loc = hit.getLocation();
                    nextX = loc.x + nx * 0.22D;
                    nextY = loc.y + ny * 0.22D;
                    nextZ = loc.z + nz * 0.22D;
                    if (ny == 0) {

                        vy += 0.025F;
                    }
                }
            }

            cx[i] = nextX;
            cy[i] = nextY;
            cz[i] = nextZ;
            cvx[i] = vx;
            cvy[i] = vy;
            cvz[i] = vz;
            cRoll[i] += cRollSpeed[i] * (1.0F - 0.55F * u);


            if (u > 0.62F && cFrame[i] < 8) {
                cFrame[i] = (byte) (12 + (i & 3));
            }

            if (((localAge + i) & 3) == 0) {
                cLight[i] = StaVolumetricLighting.smoothLightAt(level, nextX, nextY, nextZ);
            }


            if (age > 50 && age < 185 && ((localAge + i) & 15) == 0) {
                float dropChance = 0.028F * (0.45F + 0.55F * liquidRatio + 0.35F * steamRatio);
                if (random.nextFloat() < dropChance) {
                    level.addParticle(
                            new DropletParticleOptions(DropletParticleOptions.FREE),
                            nextX + (random.nextDouble() - 0.5D) * 0.8D,
                            nextY - 0.2D,
                            nextZ + (random.nextDouble() - 0.5D) * 0.8D,
                            vx * 0.2D, -0.06D, vz * 0.2D);
                }
            }
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        Vec3 cam = camera.getPosition();
        this.envLight.update(level, partialTicks);
        float ageF = age + partialTicks;


        renderVolumetricCloud(buffer, camera, cam, partialTicks, ageF);


        if (ageF < SHARD_LIFE) {
            renderShards(buffer, cam, ageF);
        }


        if (ageF < SHELL_LIFE) {
            renderShockShell(buffer, cam, ageF);
        }


        if (ageF < RING_LIFE) {
            renderGroundSkirtRing(buffer, cam, ageF);
        }
        if (ageF < WAVE_LIFE) {
            renderShockWaveRing(buffer, cam, ageF);
        }
    }

    private void renderVolumetricCloud(VertexConsumer buf, Camera camera, Vec3 cam, float partialTicks, float ageF) {
        double camX = cam.x, camY = cam.y, camZ = cam.z;

        int activeCount = 0;
        for (int i = 0; i < puffCount; i++) {
            if (!cAlive[i] || age < cDelay[i]) {
                continue;
            }
            double ix = Mth.lerp(partialTicks, cxo[i], cx[i]) - camX;
            double iy = Mth.lerp(partialTicks, cyo[i], cy[i]) - camY;
            double iz = Mth.lerp(partialTicks, czo[i], cz[i]) - camZ;
            double distSq = ix * ix + iy * iy + iz * iz;
            long distBits = (0x7FFFFFFFL - (long) (distSq * 512.0D)) & 0x7FFFFFFFL;
            sortKeys[activeCount] = (distBits << 16) | (i & 0xFFFF);
            activeCount++;
        }
        if (activeCount == 0) {
            return;
        }
        Arrays.sort(sortKeys, 0, activeCount);

        org.joml.Vector3f leftVec = camera.getLeftVector();
        org.joml.Vector3f upVec = camera.getUpVector();
        float camRightX = -leftVec.x, camRightY = -leftVec.y, camRightZ = -leftVec.z;
        float camUpX = upVec.x, camUpY = upVec.y, camUpZ = upVec.z;


        float flashBoost = ageF < 6.5F ? pow(1.0F - ageF / 6.5F, 1.85F) : 0.0F;


        float cloudCenterY = (float) (y + halfHeight) + Math.min(height * 2.2F, ageF * 0.042F);
        float cloudHalfSpanY = Math.max(1.5F, (halfHeight * 2.4F + radius * 0.7F) * cloudScale);

        for (int s = 0; s < activeCount; s++) {
            int i = (int) (sortKeys[s] & 0xFFFF);
            float localAge = cAge[i] + partialTicks;
            float maxA = cMaxAge[i];
            float u = clamp01(localAge / maxA);

            float wx = (float) Mth.lerp(partialTicks, cxo[i], cx[i]);
            float wy = (float) Mth.lerp(partialTicks, cyo[i], cy[i]);
            float wz = (float) Mth.lerp(partialTicks, czo[i], cz[i]);

            float rx = wx - (float) camX;
            float ry = wy - (float) camY;
            float rz = wz - (float) camZ;
            float viewDist = Mth.sqrt(rx * rx + ry * ry + rz * rz);
            if (viewDist < 0.12F) {
                continue;
            }


            float fadeIn = clamp01(localAge / 3.2F);
            float globalTailFade = ageF > 140.0F ? pow(clamp01((LIFE - ageF) / 60.0F), 1.5F) : 1.0F;
            float fadeOut = pow(1.0F - u, 1.65F) * globalTailFade;
            float camFade = clamp01((viewDist - 0.25F) / 0.85F);

            float alpha = cDensity[i] * fadeIn * fadeOut * camFade * 0.68F;
            if (alpha <= 0.003F) {
                continue;
            }


            float growCurve = ease(u, 2.2F);
            float size = lerp(cBaseSize[i], cMaxSize[i], growCurve);
            float roll = cRoll[i] + cRollSpeed[i] * partialTicks;


            float nx = wx - (float) x;
            float ny = wy - cloudCenterY;
            float nz = wz - (float) z;
            float nLen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
            if (nLen > 1.0E-3F) {
                nx /= nLen;
                ny /= nLen;
                nz /= nLen;
            } else {
                nx = 0.0F;
                ny = 1.0F;
                nz = 0.0F;
            }

            float vDirX = rx / viewDist;
            float vDirY = ry / viewDist;
            float vDirZ = rz / viewDist;


            float height01 = clamp01(0.5F + (wy - cloudCenterY) / (cloudHalfSpanY * 1.6F));
            if (cRole[i] == CLOUD_GROUND_SURGE) {
                height01 *= 0.45F;
            } else if (cRole[i] == CLOUD_VORTEX_CROWN) {
                height01 = Math.max(height01, 0.58F);
            }


            float opticalDepth = clamp01(alpha * (1.35F - 0.65F * u));
            int light = cLight[i];

            StaVolumetricLighting.shadeVolumetricPuff(
                    envLight, vDirX, vDirY, vDirZ,
                    nx, Math.max(0.25F, ny + 0.35F), nz,
                    opticalDepth * 0.68F, Math.min(1.0F, height01 + 0.24F),
                    light, flashBoost, rgbTopScratch);
            StaVolumetricLighting.shadeVolumetricPuff(
                    envLight, vDirX, vDirY, vDirZ,
                    nx, Math.min(-0.25F, ny - 0.45F), nz,
                    Math.min(1.0F, opticalDepth * 1.30F + 0.22F), Math.max(0.0F, height01 - 0.30F),
                    light, flashBoost * 0.65F, rgbBotScratch);

            flipbookPuff(buf,
                    rx, ry, rz,
                    camRightX, camRightY, camRightZ,
                    camUpX, camUpY, camUpZ,
                    size, roll, cFrame[i],
                    rgbTopScratch[0], rgbTopScratch[1], rgbTopScratch[2],
                    rgbBotScratch[0], rgbBotScratch[1], rgbBotScratch[2],
                    alpha, light);
        }
    }

    private void renderShockShell(VertexConsumer buf, Vec3 cam, float ageF) {
        float age01 = clamp01(ageF / SHELL_LIFE);
        float expand = ease(ageF / 7.5F, 2.2F);
        float margin = Math.max(0.08F, (radius * 1.45F + halfWidth * 0.85F) * expand);
        float extentX = halfWidth + margin;
        float extentY = halfHeight + margin;

        float boxExp = lerp(0.42F, 1.0F, clamp01(ageF / 5.5F));
        float fade = pow(1.0F - age01, 1.75F);
        if (fade <= 0.004F) {
            return;
        }

        for (int i = 0; i <= SHELL_LAT; i++) {
            float phi = -HALF_PI + (float) Math.PI * i / SHELL_LAT;
            float cv = se(boxExp, Mth.cos(phi));
            float sv = se(boxExp, Mth.sin(phi));
            for (int j = 0; j <= SHELL_LON; j++) {
                float theta = TWO_PI * j / SHELL_LON;
                float cu = se(boxExp, Mth.cos(theta));
                float su = se(boxExp, Mth.sin(theta));
                int cell = i * SHELL_STRIDE + j;
                float wobble = 1.0F + shellWobble[cell] * (0.35F + 0.65F * expand);
                int k = cell * 3;
                shellPos[k] = extentX * cv * cu * wobble;
                shellPos[k + 1] = extentY * sv * wobble;
                shellPos[k + 2] = extentX * cv * su * wobble;
            }
        }

        float centreWorldY = (float) ((y - 0.5D) + halfHeight);
        for (int i = 0; i <= SHELL_LAT; i++) {
            for (int j = 0; j <= SHELL_LON; j++) {
                int cell = i * SHELL_STRIDE + j;
                int k = cell * 3;
                float lx = shellPos[k], ly = shellPos[k + 1], lz = shellPos[k + 2];
                float rx = (float) (x + lx - cam.x);
                float ry = (float) (centreWorldY + ly - cam.y);
                float rz = (float) (z + lz - cam.z);
                float viewLen = Mth.sqrt(rx * rx + ry * ry + rz * rz);
                float radialLen = Mth.sqrt(lx * lx + ly * ly + lz * lz);
                float rim;
                if (viewLen < 1.0E-3F || radialLen < 1.0E-3F) {
                    rim = 0.0F;
                } else {
                    float dot = (lx * rx + ly * ry + lz * rz) / (radialLen * viewLen);
                    rim = 1.0F - Math.abs(dot);
                }

                float equatorBand = 0.65F + 0.35F * (1.0F - Math.abs(ly) / Math.max(0.1F, extentY));
                shellAlpha[cell] = fade * equatorBand * (0.48F * pow(rim, 1.75F) + 0.04F);
                shellLight[cell] = StaVolumetricLighting.smoothLightAt(level, x + lx, centreWorldY + ly, z + lz);
            }
        }

        float amb = 0.45F + 0.55F * envLight.daylight01;
        float r = lerp(1.00F, 0.84F, age01) * amb;
        float g = lerp(1.00F, 0.92F, age01) * amb;
        float b = 1.00F * amb;

        float camX = (float) cam.x, camY = (float) cam.y, camZ = (float) cam.z;
        for (int i = 0; i < SHELL_LAT; i++) {
            for (int j = 0; j < SHELL_LON; j++) {
                int c00 = i * SHELL_STRIDE + j;
                int c10 = (i + 1) * SHELL_STRIDE + j;
                int c11 = (i + 1) * SHELL_STRIDE + j + 1;
                int c01 = i * SHELL_STRIDE + j + 1;

                float u0 = NOISE_U0 + frac(j * 0.16F + ageF * 0.025F) * (NOISE_U1 - NOISE_U0);
                float u1 = NOISE_U0 + frac((j + 1) * 0.16F + ageF * 0.025F) * (NOISE_U1 - NOISE_U0);
                float v0 = NOISE_V0 + frac(i * 0.21F - ageF * 0.020F) * (NOISE_V1 - NOISE_V0);
                float v1 = NOISE_V0 + frac((i + 1) * 0.21F - ageF * 0.020F) * (NOISE_V1 - NOISE_V0);

                int k00 = c00 * 3, k10 = c10 * 3, k11 = c11 * 3, k01 = c01 * 3;
                quad2Mode(buf,
                        (float) x + shellPos[k00] - camX, centreWorldY + shellPos[k00 + 1] - camY, (float) z + shellPos[k00 + 2] - camZ,
                        u0, v0, shellAlpha[c00], shellLight[c00],
                        (float) x + shellPos[k10] - camX, centreWorldY + shellPos[k10 + 1] - camY, (float) z + shellPos[k10 + 2] - camZ,
                        u0, v1, shellAlpha[c10], shellLight[c10],
                        (float) x + shellPos[k11] - camX, centreWorldY + shellPos[k11 + 1] - camY, (float) z + shellPos[k11 + 2] - camZ,
                        u1, v1, shellAlpha[c11], shellLight[c11],
                        (float) x + shellPos[k01] - camX, centreWorldY + shellPos[k01 + 1] - camY, (float) z + shellPos[k01 + 2] - camZ,
                        u1, v0, shellAlpha[c01], shellLight[c01],
                        r, g, b, 0.45F, MODE_SHOCK);
            }
        }
    }

    private void renderShockWaveRing(VertexConsumer buf, Vec3 cam, float ageF) {
        float u = clamp01(ageF / WAVE_LIFE);
        float waveR = halfWidth + 0.35F + (radius * 2.15F + width * 0.85F) * ease(u, 2.0F);
        float band = 0.25F + 0.65F * u;
        float alpha = pow(1.0F - u, 1.75F) * 0.78F;
        if (alpha <= 0.004F) {
            return;
        }
        float deck = (float) (y - 0.42D) + u * 0.25F;
        float amb = 0.45F + 0.55F * envLight.daylight01;
        float r = 0.92F * amb;
        float g = 0.96F * amb;
        float b = 1.00F * amb;

        for (int s = 0; s < WAVE_SEGMENTS; s++) {
            int sNext = (s + 1) % WAVE_SEGMENTS;
            float a0 = TWO_PI * s / WAVE_SEGMENTS;
            float a1 = TWO_PI * sNext / WAVE_SEGMENTS;
            float j0 = 0.95F + 0.10F * waveJitter[s];
            float j1 = 0.95F + 0.10F * waveJitter[sNext];
            float segAlpha0 = alpha * (0.65F + 0.35F * waveJitter[s]);
            float segAlpha1 = alpha * (0.65F + 0.35F * waveJitter[sNext]);

            float in0x = (float) (x + Math.cos(a0) * waveR * j0);
            float in0z = (float) (z + Math.sin(a0) * waveR * j0);
            float in1x = (float) (x + Math.cos(a1) * waveR * j1);
            float in1z = (float) (z + Math.sin(a1) * waveR * j1);
            float ou0x = (float) (x + Math.cos(a0) * (waveR + band) * j0);
            float ou0z = (float) (z + Math.sin(a0) * (waveR + band) * j0);
            float ou1x = (float) (x + Math.cos(a1) * (waveR + band) * j1);
            float ou1z = (float) (z + Math.sin(a1) * (waveR + band) * j1);

            int light = StaVolumetricLighting.smoothLightAt(level, in0x, deck, in0z);
            float tu0 = NOISE_U0 + (NOISE_U1 - NOISE_U0) * frac(s * 0.41F);
            float tu1 = NOISE_U0 + (NOISE_U1 - NOISE_U0) * frac(sNext * 0.41F);

            quad2Mode(buf,
                    (float) (in0x - cam.x), (float) (deck - cam.y), (float) (in0z - cam.z),
                    tu0, NOISE_V0, segAlpha0, light,
                    (float) (in1x - cam.x), (float) (deck - cam.y), (float) (in1z - cam.z),
                    tu1, NOISE_V0, segAlpha1, light,
                    (float) (ou1x - cam.x), (float) (deck + band * 0.35F - cam.y), (float) (ou1z - cam.z),
                    tu1, NOISE_V1, segAlpha1 * 0.25F, light,
                    (float) (ou0x - cam.x), (float) (deck + band * 0.35F - cam.y), (float) (ou0z - cam.z),
                    tu0, NOISE_V1, segAlpha0 * 0.25F, light,
                    r, g, b, 0.75F, MODE_SHOCK);
        }
    }

    private void renderGroundSkirtRing(VertexConsumer buf, Vec3 cam, float ageF) {
        float age01 = clamp01(ageF / RING_LIFE);
        float expand = ease(ageF / 16.0F, 2.0F);
        float margin = (radius * 1.45F + width * 0.65F) * expand;
        float inner = halfWidth * 0.80F + margin * 0.72F;
        float outer = inner + 1.15F + margin * 0.38F;
        float lift = 0.14F + margin * 0.14F;
        float fade = pow(1.0F - age01, 1.45F);
        if (fade <= 0.004F || outer <= inner) {
            return;
        }

        float amb = 0.40F + 0.60F * envLight.daylight01;
        float r = lerp(0.84F, 0.68F, age01) * amb;
        float g = lerp(0.82F, 0.66F, age01) * amb;
        float b = lerp(0.80F, 0.65F, age01) * amb;
        float deck = (float) (y - 0.45D);

        for (int s = 0; s < RING_SEGMENTS; s++) {
            int sNext = (s + 1) % RING_SEGMENTS;
            float a0 = TWO_PI * s / RING_SEGMENTS;
            float a1 = TWO_PI * sNext / RING_SEGMENTS;
            float f0 = 0.90F + 0.20F * ringRadiusJitter[s];
            float f1 = 0.90F + 0.20F * ringRadiusJitter[sNext];
            float alpha0 = fade * 0.55F * ringAlphaJitter[s];
            float alpha1 = fade * 0.55F * ringAlphaJitter[sNext];
            float lift0 = lift + margin * 0.15F * ringLiftJitter[s];
            float lift1 = lift + margin * 0.15F * ringLiftJitter[sNext];

            float in0x = (float) (x + Math.cos(a0) * inner * f0);
            float in0z = (float) (z + Math.sin(a0) * inner * f0);
            float in1x = (float) (x + Math.cos(a1) * inner * f1);
            float in1z = (float) (z + Math.sin(a1) * inner * f1);
            float ou0x = (float) (x + Math.cos(a0) * outer * f0);
            float ou0z = (float) (z + Math.sin(a0) * outer * f0);
            float ou1x = (float) (x + Math.cos(a1) * outer * f1);
            float ou1z = (float) (z + Math.sin(a1) * outer * f1);

            int lightIn0 = StaVolumetricLighting.smoothLightAt(level, in0x, deck + 0.1D, in0z);
            int lightOut0 = StaVolumetricLighting.smoothLightAt(level, ou0x, deck + lift0, ou0z);

            float u0 = NOISE_U0 + (NOISE_U1 - NOISE_U0) * frac(s * 0.37F);
            float u1 = NOISE_U0 + (NOISE_U1 - NOISE_U0) * frac(sNext * 0.37F);

            quad2Mode(buf,
                    (float) (in0x - cam.x), (float) (deck + 0.04F - cam.y), (float) (in0z - cam.z), u0, NOISE_V0, alpha0, lightIn0,
                    (float) (in1x - cam.x), (float) (deck + 0.04F - cam.y), (float) (in1z - cam.z), u1, NOISE_V0, alpha1, lightIn0,
                    (float) (ou1x - cam.x), (float) (deck + lift1 - cam.y), (float) (ou1z - cam.z), u1, NOISE_V1, alpha1 * 0.35F, lightOut0,
                    (float) (ou0x - cam.x), (float) (deck + lift0 - cam.y), (float) (ou0z - cam.z), u0, NOISE_V1, alpha0 * 0.35F, lightOut0,
                    r, g, b, 0.9F, MODE_SHOCK);
        }
    }

    private void renderShards(VertexConsumer buf, Vec3 cam, float ageF) {
        float fade = ageF > SHARD_LIFE - 18.0F ? clamp01((SHARD_LIFE - ageF) / 18.0F) : 1.0F;
        if (fade <= 0.004F) {
            return;
        }
        float partial = frac(ageF);
        float lx = envLight.sunDirX;
        float ly = envLight.sunDirY;
        float lz = envLight.sunDirZ;

        float camX = (float) cam.x, camY = (float) cam.y, camZ = (float) cam.z;

        for (Shard shard : shards) {
            double px = shard.xo + (shard.x - shard.xo) * partial;
            double py = shard.yo + (shard.y - shard.yo) * partial;
            double pz = shard.zo + (shard.z - shard.zo) * partial;

            if (ageF > 1.5F && !shard.settled) {
                renderShardSteamRibbon(buf, cam, shard, px, py, pz, ageF, fade);
            }

            float angle = shard.phase + shard.spin * partial;
            rotateAxis(exScratch, 1.0F, 0.0F, 0.0F, shard.ax, shard.ay, shard.az, angle);
            rotateAxis(eyScratch, 0.0F, 1.0F, 0.0F, shard.ax, shard.ay, shard.az, angle);
            ezScratch[0] = exScratch[1] * eyScratch[2] - exScratch[2] * eyScratch[1];
            ezScratch[1] = exScratch[2] * eyScratch[0] - exScratch[0] * eyScratch[2];
            ezScratch[2] = exScratch[0] * eyScratch[1] - exScratch[1] * eyScratch[0];
            float nl = Mth.sqrt(ezScratch[0] * ezScratch[0] + ezScratch[1] * ezScratch[1] + ezScratch[2] * ezScratch[2]);
            if (nl > 1.0E-4F) {
                ezScratch[0] /= nl;
                ezScratch[1] /= nl;
                ezScratch[2] /= nl;
            }

            float ndl = ezScratch[0] * lx + ezScratch[1] * ly + ezScratch[2] * lz;
            float shadeFront = 0.52F + 0.48F * Math.max(0.0F, ndl);
            float shadeBack = 0.52F + 0.48F * Math.max(0.0F, -ndl);
            float shadeRim = 0.42F;


            float heat = shard.hot ? pow(1.0F - clamp01(ageF / 34.0F), 1.5F) : 0.0F;
            float baseR = lerp(1.00F, 1.35F, heat);
            float baseG = lerp(1.00F, 0.72F, heat);
            float baseB = lerp(1.00F, 0.36F, heat);

            int worldLight = StaVolumetricLighting.smoothLightAt(level, px, py, pz);
            int light = heat > 0.25F
                    ? LightTexture.pack(
                            Math.max(LightTexture.block(worldLight), Math.round(heat * 15.0F)),
                            LightTexture.sky(worldLight))
                    : worldLight;
            int taggedLight = StaVolumetricLighting.packWithShaderTags(light, 0, MODE_SOLID);

            float size = shard.size;
            float halfThick = shard.thickness * 0.5F;
            float ox = (float) px - camX;
            float oy = (float) py - camY;
            float oz = (float) pz - camZ;

            float tx = ezScratch[0] * halfThick;
            float ty = ezScratch[1] * halfThick;
            float tz = ezScratch[2] * halfThick;

            float uc = shard.uCenter;
            float vc = shard.vCenter;

            for (int k = 0; k < shard.vertexCount; k++) {
                int kNext = (k + 1) % shard.vertexCount;
                float lx0 = shard.polyX[k] * shard.stretch * size;
                float ly0 = shard.polyY[k] * size;
                float lx1 = shard.polyX[kNext] * shard.stretch * size;
                float ly1 = shard.polyY[kNext] * size;

                float vx0 = ox + exScratch[0] * lx0 + eyScratch[0] * ly0;
                float vy0 = oy + exScratch[1] * lx0 + eyScratch[1] * ly0;
                float vz0 = oz + exScratch[2] * lx0 + eyScratch[2] * ly0;

                float vx1 = ox + exScratch[0] * lx1 + eyScratch[0] * ly1;
                float vy1 = oy + exScratch[1] * lx1 + eyScratch[1] * ly1;
                float vz1 = oz + exScratch[2] * lx1 + eyScratch[2] * ly1;

                float u0 = shard.polyU[k];
                float v0 = shard.polyV[k];
                float u1 = shard.polyU[kNext];
                float v1 = shard.polyV[kNext];


                float fr = Math.min(1.0F, baseR * shadeFront);
                float fg = Math.min(1.0F, baseG * shadeFront);
                float fb = Math.min(1.0F, baseB * shadeFront);
                vertUv(buf, ox + tx, oy + ty, oz + tz, uc, vc, fr, fg, fb, fade, taggedLight);
                vertUv(buf, vx0 + tx, vy0 + ty, vz0 + tz, u0, v0, fr, fg, fb, fade, taggedLight);
                vertUv(buf, vx1 + tx, vy1 + ty, vz1 + tz, u1, v1, fr, fg, fb, fade, taggedLight);


                float br = Math.min(1.0F, baseR * shadeBack);
                float bg = Math.min(1.0F, baseG * shadeBack);
                float bb = Math.min(1.0F, baseB * shadeBack);
                vertUv(buf, vx1 - tx, vy1 - ty, vz1 - tz, u1, v1, br, bg, bb, fade, taggedLight);
                vertUv(buf, vx0 - tx, vy0 - ty, vz0 - tz, u0, v0, br, bg, bb, fade, taggedLight);
                vertUv(buf, ox - tx, oy - ty, oz - tz, uc, vc, br, bg, bb, fade, taggedLight);


                float rr = Math.min(1.0F, baseR * shadeRim);
                float rg = Math.min(1.0F, baseG * shadeRim);
                float rb = Math.min(1.0F, baseB * shadeRim);
                vertUv(buf, vx0 - tx, vy0 - ty, vz0 - tz, u0, v0, rr, rg, rb, fade, taggedLight);
                vertUv(buf, vx1 - tx, vy1 - ty, vz1 - tz, u1, v1, rr, rg, rb, fade, taggedLight);
                vertUv(buf, vx1 + tx, vy1 + ty, vz1 + tz, u1, v1, rr, rg, rb, fade, taggedLight);

                vertUv(buf, vx0 - tx, vy0 - ty, vz0 - tz, u0, v0, rr, rg, rb, fade, taggedLight);
                vertUv(buf, vx1 + tx, vy1 + ty, vz1 + tz, u1, v1, rr, rg, rb, fade, taggedLight);
                vertUv(buf, vx0 + tx, vy0 + ty, vz0 + tz, u0, v0, rr, rg, rb, fade, taggedLight);
            }
        }
    }

    private void renderShardSteamRibbon(VertexConsumer buf, Vec3 cam, Shard shard,
            double px, double py, double pz, float ageF, float fade) {
        double speedSq = shard.vx * shard.vx + shard.vy * shard.vy + shard.vz * shard.vz;
        if (speedSq < 0.015D) {
            return;
        }
        float amb = 0.42F + 0.58F * envLight.daylight01;
        float r = (shard.hot ? 0.96F : 0.88F) * amb;
        float g = (shard.hot ? 0.92F : 0.92F) * amb;
        float b = (shard.hot ? 0.86F : 0.96F) * amb;
        int light = StaVolumetricLighting.smoothLightAt(level, px, py, pz);
        float a0 = 0.34F * fade;
        float a1 = 0.18F * fade;
        float a2 = 0.05F * fade;
        trailSegment(buf, cam, shard.hx0, shard.hy0, shard.hz0, px, py, pz,
                shard.size * 0.42F, shard.size * 0.28F, a1, a0, r, g, b, light, ageF);
        trailSegment(buf, cam, shard.hx1, shard.hy1, shard.hz1, shard.hx0, shard.hy0, shard.hz0,
                shard.size * 0.58F, shard.size * 0.42F, a2, a1, r, g, b, light, ageF + 0.3F);
    }

    private void trailSegment(VertexConsumer buf, Vec3 cam,
            double x0, double y0, double z0, double x1, double y1, double z1,
            float w0, float w1, float a0, float a1,
            float r, float g, float b, int light, float scroll) {
        if (a0 <= 0.004F && a1 <= 0.004F) {
            return;
        }
        float dx = (float) (x1 - x0);
        float dy = (float) (y1 - y0);
        float dz = (float) (z1 - z0);
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0E-3F) {
            return;
        }
        dx /= len;
        dy /= len;
        dz /= len;

        float mx = (float) ((x0 + x1) * 0.5D - cam.x);
        float my = (float) ((y0 + y1) * 0.5D - cam.y);
        float mz = (float) ((z0 + z1) * 0.5D - cam.z);
        float viewLen = Mth.sqrt(mx * mx + my * my + mz * mz);
        if (viewLen < 1.0E-4F) {
            return;
        }
        float vx = -mx / viewLen;
        float vy = -my / viewLen;
        float vz = -mz / viewLen;

        float sx = dy * vz - dz * vy;
        float sy = dz * vx - dx * vz;
        float sz = dx * vy - dy * vx;
        float sideLen = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sideLen < 1.0E-4F) {
            return;
        }
        sx /= sideLen;
        sy /= sideLen;
        sz /= sideLen;

        float ax = (float) (x0 - cam.x);
        float ay = (float) (y0 - cam.y);
        float az = (float) (z0 - cam.z);
        float bx = (float) (x1 - cam.x);
        float by = (float) (y1 - cam.y);
        float bz = (float) (z1 - cam.z);

        float u0 = NOISE_U0 + frac(scroll * 0.07F) * (NOISE_U1 - NOISE_U0) * 0.5F;
        float u1 = u0 + (NOISE_U1 - NOISE_U0) * 0.45F;

        quad2Mode(buf,
                ax - sx * w0, ay - sy * w0, az - sz * w0, u0, NOISE_V0, a0, light,
                ax + sx * w0, ay + sy * w0, az + sz * w0, u0, NOISE_V1, a0, light,
                bx + sx * w1, by + sy * w1, bz + sz * w1, u1, NOISE_V1, a1, light,
                bx - sx * w1, by - sy * w1, bz - sz * w1, u1, NOISE_V0, a1, light,
                r, g, b, 0.85F, MODE_SHOCK);
    }

    private static void rotateAxis(float[] out, float vx, float vy, float vz,
            float ax, float ay, float az, float angle) {
        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);
        float dot = ax * vx + ay * vy + az * vz;
        float cx = ay * vz - az * vy;
        float cy = az * vx - ax * vz;
        float cz = ax * vy - ay * vx;
        float oneMinusCos = 1.0F - cos;
        out[0] = vx * cos + cx * sin + ax * dot * oneMinusCos;
        out[1] = vy * cos + cy * sin + ay * dot * oneMinusCos;
        out[2] = vz * cos + cz * sin + az * dot * oneMinusCos;
    }

    private static float se(float e, float t) {
        return t < 0.0F ? (float) -Math.pow(-t, e) : (float) Math.pow(t, e);
    }

    public static class Provider implements ParticleProvider<BurstParticleOptions> {
        @Override
        public Particle createParticle(BurstParticleOptions options, ClientLevel level, double x, double y, double z,
                double xd, double yd, double zd) {
            if (StaClientConfig.legacySteamRendering()) {
                return new LegacyBurstParticle(level, x, y, z, options);
            }
            return new BurstParticle(level, x, y, z, options);
        }
    }

    private static final class Shard {
        double x, y, z;
        double xo, yo, zo;
        double hx0, hy0, hz0;
        double hx1, hy1, hz1;
        double hx2, hy2, hz2;
        double vx, vy, vz;
        final float[] polyX;
        final float[] polyY;
        final float[] polyU;
        final float[] polyV;
        final float uCenter, vCenter;
        final int vertexCount;
        final float ax, ay, az;
        float phase;
        float spin;
        final float size;
        final float thickness;
        final float stretch;
        final boolean hot;
        boolean settled;

        Shard(RandomSource rnd, double cx, double cy, double cz,
                float halfWidth, float halfHeight, float radius) {
            this.vertexCount = 4 + rnd.nextInt(3);
            this.polyX = new float[vertexCount];
            this.polyY = new float[vertexCount];
            this.polyU = new float[vertexCount];
            this.polyV = new float[vertexCount];



            int tileIdx = rnd.nextInt(4);
            float baseU = TILE_U0[tileIdx];
            float baseV = TILE_V0[tileIdx];
            float subSpan = TILE_SPAN * (0.42F + 0.36F * rnd.nextFloat());
            this.uCenter = baseU + TILE_SPAN * (0.28F + 0.44F * rnd.nextFloat());
            this.vCenter = baseV + TILE_SPAN * (0.28F + 0.44F * rnd.nextFloat());

            for (int i = 0; i < vertexCount; i++) {
                float angle = TWO_PI * i / vertexCount + (rnd.nextFloat() - 0.5F) * 0.55F;
                float rad = 0.65F + rnd.nextFloat() * 0.35F;
                float px = Mth.cos(angle) * rad;
                float py = Mth.sin(angle) * rad;
                polyX[i] = px;
                polyY[i] = py;
                polyU[i] = Mth.clamp(uCenter + px * subSpan * 0.5F, baseU + 0.002F, baseU + TILE_SPAN - 0.002F);
                polyV[i] = Mth.clamp(vCenter + py * subSpan * 0.5F, baseV + 0.002F, baseV + TILE_SPAN - 0.002F);
            }


            double theta = rnd.nextDouble() * Math.PI * 2.0D;
            double phi = Math.acos(2.0D * rnd.nextDouble() - 1.0D);
            double dx = Math.sin(phi) * Math.cos(theta);
            double dy = Math.cos(phi);
            double dz = Math.sin(phi) * Math.sin(theta);

            this.x = cx + dx * Math.max(0.45D, halfWidth * 0.85D);
            this.y = cy + dy * Math.max(0.45D, halfHeight * 0.80D);
            this.z = cz + dz * Math.max(0.45D, halfWidth * 0.85D);
            this.xo = this.x;
            this.yo = this.y;
            this.zo = this.z;
            this.hx0 = this.x;
            this.hy0 = this.y;
            this.hz0 = this.z;
            this.hx1 = this.x;
            this.hy1 = this.y;
            this.hz1 = this.z;
            this.hx2 = this.x;
            this.hy2 = this.y;
            this.hz2 = this.z;


            float speedScale = 0.72F + radius * 0.09F;
            double speed = (0.38D + rnd.nextDouble() * 0.58D) * speedScale;
            this.vx = dx * speed;
            this.vy = dy * speed * 0.65D + (0.16D + rnd.nextDouble() * 0.38D) * speedScale;
            this.vz = dz * speed;

            float axisX = (float) rnd.nextGaussian();
            float axisY = (float) rnd.nextGaussian();
            float axisZ = (float) rnd.nextGaussian();
            float axisLen = Mth.sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ);
            if (axisLen < 1.0E-3F) {
                axisX = 0.0F;
                axisY = 1.0F;
                axisZ = 0.0F;
            } else {
                axisX /= axisLen;
                axisY /= axisLen;
                axisZ /= axisLen;
            }
            this.ax = axisX;
            this.ay = axisY;
            this.az = axisZ;
            this.phase = rnd.nextFloat() * TWO_PI;
            this.spin = (rnd.nextBoolean() ? 1.0F : -1.0F) * (0.14F + rnd.nextFloat() * 0.28F);
            this.size = 0.18F + rnd.nextFloat() * 0.34F;
            this.thickness = 0.035F + rnd.nextFloat() * 0.035F;
            this.stretch = rnd.nextFloat() < 0.42F ? 1.45F + rnd.nextFloat() * 0.85F : 1.0F;
            this.hot = rnd.nextFloat() < 0.34F;
        }
    }
}
