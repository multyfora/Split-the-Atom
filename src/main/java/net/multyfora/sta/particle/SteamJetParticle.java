package net.multyfora.sta.particle;

import static net.multyfora.sta.particle.BurstDraw.GLOW_U0;
import static net.multyfora.sta.particle.BurstDraw.GLOW_U1;
import static net.multyfora.sta.particle.BurstDraw.GLOW_V0;
import static net.multyfora.sta.particle.BurstDraw.GLOW_V1;
import static net.multyfora.sta.particle.BurstDraw.MODE_SHOCK;
import static net.multyfora.sta.particle.BurstDraw.MODE_THROAT;
import static net.multyfora.sta.particle.BurstDraw.NOISE_U0;
import static net.multyfora.sta.particle.BurstDraw.NOISE_U1;
import static net.multyfora.sta.particle.BurstDraw.NOISE_V0;
import static net.multyfora.sta.particle.BurstDraw.NOISE_V1;
import static net.multyfora.sta.particle.BurstDraw.STREAK_U0;
import static net.multyfora.sta.particle.BurstDraw.STREAK_U1;
import static net.multyfora.sta.particle.BurstDraw.STREAK_V0;
import static net.multyfora.sta.particle.BurstDraw.STREAK_V1;
import static net.multyfora.sta.particle.BurstDraw.clamp01;
import static net.multyfora.sta.particle.BurstDraw.flipbookPuff;
import static net.multyfora.sta.particle.BurstDraw.frac;
import static net.multyfora.sta.particle.BurstDraw.lerp;
import static net.multyfora.sta.particle.BurstDraw.pow;
import static net.multyfora.sta.particle.BurstDraw.quad2Mode;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.multyfora.sta.StaClientConfig;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.turbine.SmallTurbineBlock;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SteamJetParticle extends Particle {

    private static final float TWO_PI = (float) (Math.PI * 2.0);
    private static final AtomicLong INSTANCE_COUNTER = new AtomicLong(1L);


    private static final Map<MouthKey, SteamJetParticle> ACTIVE_JETS = new HashMap<>();

    private record MouthKey(ResourceKey<Level> dimension, int qx, int qy, int qz, int dir) {
        static MouthKey of(ClientLevel level, double x, double y, double z, int dir) {
            return new MouthKey(
                    level.dimension(),
                    (int) Math.round(x * 16.0D),
                    (int) Math.round(y * 16.0D),
                    (int) Math.round(z * 16.0D),
                    dir);
        }
    }

    private static final int KEEP_ALIVE_GRACE_TICKS = 9;
    private static final int TAIL_DISSIPATE_TICKS = 76;


    private static final int MAX_PUFFS = 420;
    private static final int MAX_SPRAYS = 48;
    private static final int THROAT_RINGS = 8;
    private static final int THROAT_SEGS = 12;
    private static final int THROAT_STRIDE = THROAT_SEGS + 1;
    private static final int DIAMOND_SEGS = 10;


    private static final byte TYPE_CORE_BILLOW = 0;
    private static final byte TYPE_SHEAR_VORTEX = 1;
    private static final byte TYPE_SHRED_WISP = 2;
    private static final byte TYPE_BUOYANT_TAIL = 3;
    private static final byte TYPE_START_RING = 4;

    private final MouthKey mouthKey;
    private final boolean isPrecursorLeak;
    private final float dirX, dirY, dirZ;
    private final float bAX, bAY, bAZ;
    private final float bBX, bBY, bBZ;
    private final float phaseA, phaseB;


    private float targetReach;
    private float targetSize;
    private float targetPressure;
    private float targetTemperature;
    private float targetDriveSpeed;

    private float currentReach;
    private float currentSize;
    private float currentPressure;
    private float currentTemperature;
    private float effectiveReach;
    private boolean hasWallImpact;
    private float impactNormalX, impactNormalY, impactNormalZ;
    private double impactX, impactY, impactZ;

    private int ticksSinceKeepAlive;
    private int activeAge;
    private boolean stopping;


    private final boolean[] pAlive = new boolean[MAX_PUFFS];
    private final double[] px = new double[MAX_PUFFS];
    private final double[] py = new double[MAX_PUFFS];
    private final double[] pz = new double[MAX_PUFFS];
    private final double[] pxo = new double[MAX_PUFFS];
    private final double[] pyo = new double[MAX_PUFFS];
    private final double[] pzo = new double[MAX_PUFFS];
    private final float[] pvx = new float[MAX_PUFFS];
    private final float[] pvy = new float[MAX_PUFFS];
    private final float[] pvz = new float[MAX_PUFFS];
    private final int[] pAge = new int[MAX_PUFFS];
    private final int[] pMaxAge = new int[MAX_PUFFS];
    private final float[] pBaseSize = new float[MAX_PUFFS];
    private final float[] pGrowRate = new float[MAX_PUFFS];
    private final float[] pRoll = new float[MAX_PUFFS];
    private final float[] pRollSpeed = new float[MAX_PUFFS];
    private final float[] pDensity = new float[MAX_PUFFS];
    private final float[] pTemp = new float[MAX_PUFFS];
    private final byte[] pFrame = new byte[MAX_PUFFS];
    private final byte[] pType = new byte[MAX_PUFFS];
    private final boolean[] pWallJet = new boolean[MAX_PUFFS];
    private final int[] pLight = new int[MAX_PUFFS];
    private int nextPuffSlot = 0;
    private int activePuffCount = 0;


    private final int[] sortIndices = new int[MAX_PUFFS];
    private final long[] sortKeys = new long[MAX_PUFFS];


    private final boolean[] sAlive = new boolean[MAX_SPRAYS];
    private final double[] sx = new double[MAX_SPRAYS];
    private final double[] sy = new double[MAX_SPRAYS];
    private final double[] sz = new double[MAX_SPRAYS];
    private final double[] sxo = new double[MAX_SPRAYS];
    private final double[] syo = new double[MAX_SPRAYS];
    private final double[] szo = new double[MAX_SPRAYS];
    private final float[] svx = new float[MAX_SPRAYS];
    private final float[] svy = new float[MAX_SPRAYS];
    private final float[] svz = new float[MAX_SPRAYS];
    private final int[] sAge = new int[MAX_SPRAYS];
    private final int[] sMaxAge = new int[MAX_SPRAYS];
    private final float[] sSize = new float[MAX_SPRAYS];
    private int nextSpraySlot = 0;


    private final float[] throatPos = new float[(THROAT_RINGS + 1) * THROAT_STRIDE * 3];
    private final float[] throatAlpha = new float[(THROAT_RINGS + 1) * THROAT_STRIDE];
    private final int[] throatLight = new int[(THROAT_RINGS + 1) * THROAT_STRIDE];
    private final StaVolumetricLighting.EnvironmentLight envLight = new StaVolumetricLighting.EnvironmentLight();
    private final float[] curlScratch = new float[3];
    private final float[] rgbTopScratch = new float[3];
    private final float[] rgbBotScratch = new float[3];

    SteamJetParticle(ClientLevel level, double x, double y, double z, SteamJetOptions options, MouthKey key) {
        super(level, x, y, z);
        this.mouthKey = key;
        this.isPrecursorLeak = options.driveSpeed() < 0.0F;
        this.targetReach = Math.max(options.reach(), 0.6F);
        this.targetSize = Math.max(options.size(), 0.15F);
        this.targetPressure = Math.max(options.pressure(), 200.0F);
        this.targetTemperature = Math.max(options.temperature(), 373.15F);
        this.targetDriveSpeed = Math.max(options.driveSpeed(), 8.0F);

        this.currentReach = this.targetReach;
        this.currentSize = this.targetSize;
        this.currentPressure = this.targetPressure;
        this.currentTemperature = this.targetTemperature;

        Direction face = options.face();
        this.dirX = face.getStepX();
        this.dirY = face.getStepY();
        this.dirZ = face.getStepZ();
        if (Math.abs(dirY) > 0.9F) {
            this.bAX = 1.0F;
            this.bAY = 0.0F;
            this.bAZ = 0.0F;
            this.bBX = 0.0F;
            this.bBY = 0.0F;
            this.bBZ = 1.0F;
        } else {
            this.bAX = -dirZ;
            this.bAY = 0.0F;
            this.bAZ = dirX;
            this.bBX = 0.0F;
            this.bBY = 1.0F;
            this.bBZ = 0.0F;
        }


        long uniqueSeed = System.nanoTime()
                ^ (INSTANCE_COUNTER.getAndIncrement() * 0x9E3779B97F4A7C15L)
                ^ (Double.doubleToLongBits(x) * 0xC2B2AE3D27D4EB4FL)
                ^ (Double.doubleToLongBits(z) * 0x165667B19E3779F9L);
        this.random.setSeed(uniqueSeed);
        this.phaseA = random.nextFloat() * TWO_PI;
        this.phaseB = random.nextFloat() * TWO_PI;

        this.lifetime = KEEP_ALIVE_GRACE_TICKS + TAIL_DISSIPATE_TICKS + 40;
        this.hasPhysics = false;

        updateAxisCollision();
        spawnInitialStartPop();
    }

    public void keepAlive(SteamJetOptions options) {
        this.targetReach = Math.max(options.reach(), 0.6F);
        this.targetSize = Math.max(options.size(), 0.15F);
        this.targetPressure = Math.max(options.pressure(), 200.0F);
        this.targetTemperature = Math.max(options.temperature(), 373.15F);
        this.targetDriveSpeed = Math.max(options.driveSpeed(), 8.0F);
        this.ticksSinceKeepAlive = 0;
        this.stopping = false;
        this.lifetime = this.age + KEEP_ALIVE_GRACE_TICKS + TAIL_DISSIPATE_TICKS + 20;
    }

    private float pressureNorm() {
        return clamp01((currentPressure - 200.0F) / 14800.0F);
    }

    private float throatLength(float pNorm) {
        if (isPrecursorLeak) {
            return Math.min(effectiveReach * 0.28F, 0.18F);
        }

        float raw = 0.12F + 1.65F * pow(pNorm, 0.85F);
        return Math.min(effectiveReach * 0.42F, raw);
    }

    private float coneHalfAngleTan(float pNorm) {

        if (isPrecursorLeak) {
            return 0.12F;
        }
        return lerp(0.30F, 0.115F, pow(pNorm, 0.55F));
    }

    private float nozzleExitSpeed(float pNorm) {
        if (isPrecursorLeak) {
            return 0.42F;
        }

        return 0.17F + 1.21F * pow(pNorm, 0.62F);
    }

    private void spawnInitialStartPop() {
        if (isPrecursorLeak) {
            return;
        }
        float pNorm = pressureNorm();
        int ringCount = Mth.clamp(Math.round(8 * StaVolumetricLighting.effectiveQualityFactor(null, x, y, z)), 4, 12);
        float popSpeed = nozzleExitSpeed(pNorm) * 0.65F;
        for (int i = 0; i < ringCount; i++) {
            float angle = TWO_PI * i / ringCount + random.nextFloat() * 0.3F;
            float ca = Mth.cos(angle);
            float sa = Mth.sin(angle);
            float rx = bAX * ca + bBX * sa;
            float ry = bAY * ca + bBY * sa;
            float rz = bAZ * ca + bBZ * sa;
            double sx = x + dirX * 0.12D + rx * 0.08D;
            double sy = y + dirY * 0.12D + ry * 0.08D;
            double sz = z + dirZ * 0.12D + rz * 0.08D;
            float vx = dirX * popSpeed + rx * (0.06F + 0.10F * pNorm);
            float vy = dirY * popSpeed + ry * (0.06F + 0.10F * pNorm);
            float vz = dirZ * popSpeed + rz * (0.06F + 0.10F * pNorm);
            int frame = 4 + (i & 3);
            emitPuff(sx, sy, sz, vx, vy, vz,
                    0.14F + 0.08F * currentSize,
                    0.022F + 0.015F * currentSize,
                    16 + random.nextInt(10),
                    0.55F + 0.25F * pNorm,
                    frame, TYPE_START_RING,
                    (i % 2 == 0 ? 1.0F : -1.0F) * (0.12F + 0.08F * pNorm));
        }
    }

    private void updateAxisCollision() {
        Vec3 start = new Vec3(x, y, z);
        float maxR = this.currentReach;
        float computedReach = maxR;
        boolean hitFound = false;
        float nx = -dirX, ny = -dirY, nz = -dirZ;
        double hx = x + dirX * maxR;
        double hy = y + dirY * maxR;
        double hz = z + dirZ * maxR;

        Vec3 cursor = start;
        double remaining = maxR;
        for (int i = 0; i < 16 && remaining > 0.01D; i++) {
            Vec3 end = cursor.add(dirX * remaining, dirY * remaining, dirZ * remaining);
            BlockHitResult hit = level.clip(new ClipContext(
                    cursor, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.MISS) {
                break;
            }
            BlockState hitState = level.getBlockState(hit.getBlockPos());
            if (hitState.getBlock() instanceof SmallTurbineBlock) {
                double step = hit.getLocation().distanceTo(cursor) + 0.06D;
                remaining -= step;
                cursor = hit.getLocation().add(dirX * 0.06D, dirY * 0.06D, dirZ * 0.06D);
                continue;
            }
            computedReach = (float) Math.max(0.05D, hit.getLocation().distanceTo(start) - 0.05D);
            hitFound = computedReach < maxR - 0.05F;
            Direction hitFace = hit.getDirection();
            nx = hitFace.getStepX();
            ny = hitFace.getStepY();
            nz = hitFace.getStepZ();
            hx = hit.getLocation().x + nx * 0.06D;
            hy = hit.getLocation().y + ny * 0.06D;
            hz = hit.getLocation().z + nz * 0.06D;
            break;
        }
        this.effectiveReach = computedReach;
        this.hasWallImpact = hitFound;
        this.impactNormalX = nx;
        this.impactNormalY = ny;
        this.impactNormalZ = nz;
        this.impactX = hx;
        this.impactY = hy;
        this.impactZ = hz;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return BurstRenderTypes.SHAPE;
    }

    @Override
    public AABB getRenderBoundingBox(float partialTicks) {
        double margin = Math.max(currentReach, targetReach) + 8.0D * Math.max(currentSize, 1.0F);
        return new AABB(x - margin, y - margin * 0.6D, z - margin,
                x + margin, y + margin * 1.35D, z + margin);
    }

    @Override
    public void remove() {
        super.remove();
        ACTIVE_JETS.remove(this.mouthKey, this);
    }

    @Override
    public void tick() {
        age++;
        activeAge++;
        ticksSinceKeepAlive++;

        if (ticksSinceKeepAlive > KEEP_ALIVE_GRACE_TICKS) {
            stopping = true;
        }


        this.currentReach = Mth.lerp(0.18F, this.currentReach, this.targetReach);
        this.currentSize = Mth.lerp(0.18F, this.currentSize, this.targetSize);
        this.currentPressure = Mth.lerp(0.20F, this.currentPressure, this.targetPressure);
        this.currentTemperature = Mth.lerp(0.15F, this.currentTemperature, this.targetTemperature);

        if ((activeAge & 3) == 0) {
            updateAxisCollision();
        }

        if (!stopping) {
            spawnTickPuffsAndSprays();
        }

        tickPuffs();
        tickSprays();

        if (stopping && (activePuffCount == 0 || ticksSinceKeepAlive > KEEP_ALIVE_GRACE_TICKS + TAIL_DISSIPATE_TICKS)) {
            remove();
        }
    }

    private void spawnTickPuffsAndSprays() {
        float pNorm = pressureNorm();
        float quality = StaVolumetricLighting.effectiveQualityFactor(
                MinecraftClientCameraPos.get(), x, y, z);


        float flutter = 1.0F
                + 0.06F * Mth.sin(activeAge * 0.43F + phaseA)
                + 0.04F * Mth.sin(activeAge * 1.17F + phaseB);


        float develop = clamp01(activeAge / 18.0F);
        float throat = throatLength(pNorm);
        float coneTan = coneHalfAngleTan(pNorm);
        float exitSpeed = nozzleExitSpeed(pNorm) * flutter * (0.55F + 0.45F * develop);


        float rawRate = (isPrecursorLeak ? 2.2F : (4.2F + 5.8F * pow(pNorm, 0.55F))) * quality;
        int spawnCount = (int) rawRate + (random.nextFloat() < (rawRate - (int) rawRate) ? 1 : 0);

        for (int s = 0; s < spawnCount; s++) {
            float u = random.nextFloat();

            float startAlong = throat * (0.65F + 0.55F * u);
            if (startAlong > effectiveReach * 0.92F) {
                startAlong = Math.max(0.06F, effectiveReach * 0.5F * u);
            }

            float angle = random.nextFloat() * TWO_PI;
            float ca = Mth.cos(angle);
            float sa = Mth.sin(angle);
            float radDirX = bAX * ca + bBX * sa;
            float radDirY = bAY * ca + bBY * sa;
            float radDirZ = bAZ * ca + bBZ * sa;

            float typeRoll = random.nextFloat();
            byte type;
            int frame;
            float radialFraction;
            float sizeBase;
            float growRate;
            int life;
            float density;
            float rollSpd;

            if (typeRoll < 0.46F) {

                type = TYPE_CORE_BILLOW;
                frame = random.nextInt(4);
                radialFraction = random.nextFloat() * 0.45F;
                sizeBase = (0.14F + 0.12F * currentSize) * (0.85F + 0.30F * pNorm);
                growRate = (0.024F + 0.018F * currentSize) * lerp(1.15F, 0.85F, pNorm);
                life = isPrecursorLeak
                        ? (14 + random.nextInt(10))
                        : (int) (lerp(38.0F, 26.0F, pNorm) + random.nextInt(14));
                density = lerp(0.42F, 0.92F, pow(pNorm, 0.45F));
                rollSpd = (random.nextFloat() - 0.5F) * (0.04F + 0.08F * pNorm);
            } else if (typeRoll < 0.82F - 0.12F * pNorm) {

                type = TYPE_SHEAR_VORTEX;
                frame = 4 + random.nextInt(4);
                radialFraction = 0.55F + 0.45F * random.nextFloat();
                sizeBase = (0.16F + 0.14F * currentSize) * (0.80F + 0.35F * pNorm);
                growRate = (0.028F + 0.022F * currentSize);
                life = isPrecursorLeak
                        ? (12 + random.nextInt(8))
                        : (int) (lerp(34.0F, 24.0F, pNorm) + random.nextInt(12));
                density = lerp(0.36F, 0.78F, pow(pNorm, 0.5F));

                rollSpd = ((angle > Math.PI ? 1.0F : -1.0F) * (0.08F + 0.16F * pNorm));
            } else {

                type = TYPE_SHRED_WISP;
                frame = 8 + random.nextInt(4);
                radialFraction = 0.75F + 0.40F * random.nextFloat();
                sizeBase = (0.12F + 0.11F * currentSize) * (0.75F + 0.45F * pNorm);
                growRate = 0.032F + 0.028F * pNorm;
                life = isPrecursorLeak
                        ? (10 + random.nextInt(6))
                        : (int) (lerp(22.0F, 15.0F, pNorm) + random.nextInt(8));
                density = lerp(0.28F, 0.68F, pNorm);
                rollSpd = (random.nextFloat() - 0.5F) * (0.15F + 0.25F * pNorm);
            }

            float localRadius = (0.06F + startAlong * coneTan) * radialFraction * (0.7F + 0.3F * currentSize);
            double spawnX = x + dirX * startAlong + radDirX * localRadius;
            double spawnY = y + dirY * startAlong + radDirY * localRadius;
            double spawnZ = z + dirZ * startAlong + radDirZ * localRadius;


            float speedMul = (1.0F - 0.28F * radialFraction) * (0.88F + 0.24F * random.nextFloat());
            float axialSpeed = exitSpeed * speedMul;
            float radialSpeed = axialSpeed * coneTan * (0.45F + 0.65F * radialFraction);

            float vx = dirX * axialSpeed + radDirX * radialSpeed;
            float vy = dirY * axialSpeed + radDirY * radialSpeed;
            float vz = dirZ * axialSpeed + radDirZ * radialSpeed;

            emitPuff(spawnX, spawnY, spawnZ, vx, vy, vz, sizeBase, growRate, life, density, frame, type, rollSpd);
        }


        if (!isPrecursorLeak) {
            float sprayChance = (0.35F + 1.85F * pow(pNorm, 0.75F)) * quality;
            int sprayCount = (int) sprayChance + (random.nextFloat() < (sprayChance - (int) sprayChance) ? 1 : 0);
            for (int i = 0; i < sprayCount; i++) {
                emitSpray(pNorm, exitSpeed);
            }
        }
    }

    private void emitPuff(double sx, double sy, double sz,
            float vx, float vy, float vz,
            float baseSize, float growRate, int maxAge, float density,
            int frame, byte type, float rollSpeed) {
        int slot = nextPuffSlot;
        nextPuffSlot = (nextPuffSlot + 1) % MAX_PUFFS;
        if (!pAlive[slot]) {
            activePuffCount++;
        }
        pAlive[slot] = true;
        px[slot] = sx;
        py[slot] = sy;
        pz[slot] = sz;
        pxo[slot] = sx;
        pyo[slot] = sy;
        pzo[slot] = sz;
        pvx[slot] = vx;
        pvy[slot] = vy;
        pvz[slot] = vz;
        pAge[slot] = 0;
        pMaxAge[slot] = Math.max(6, maxAge);
        pBaseSize[slot] = baseSize;
        pGrowRate[slot] = growRate;
        pRoll[slot] = random.nextFloat() * TWO_PI;
        pRollSpeed[slot] = rollSpeed;
        pDensity[slot] = density;
        pTemp[slot] = clamp01((currentTemperature - 373.15F) / 300.0F);
        pFrame[slot] = (byte) (frame & 15);
        pType[slot] = type;
        pWallJet[slot] = false;
        pLight[slot] = StaVolumetricLighting.smoothLightAt(level, sx, sy, sz);
    }

    private void emitSpray(float pNorm, float exitSpeed) {
        int slot = nextSpraySlot;
        nextSpraySlot = (nextSpraySlot + 1) % MAX_SPRAYS;
        sAlive[slot] = true;

        float angle = random.nextFloat() * TWO_PI;
        float ca = Mth.cos(angle);
        float sa = Mth.sin(angle);
        float lx = bAX * ca + bBX * sa;
        float ly = bAY * ca + bBY * sa;
        float lz = bAZ * ca + bBZ * sa;

        double along = 0.08D + random.nextDouble() * 0.28D;
        double spread = 0.03D + random.nextDouble() * 0.09D * currentSize;
        double startX = x + dirX * along + lx * spread;
        double startY = y + dirY * along + ly * spread;
        double startZ = z + dirZ * along + lz * spread;

        sx[slot] = startX;
        sy[slot] = startY;
        sz[slot] = startZ;
        sxo[slot] = startX;
        syo[slot] = startY;
        szo[slot] = startZ;

        float spd = exitSpeed * (0.65F + 0.55F * random.nextFloat());
        float lat = (0.04F + 0.14F * pNorm) * (0.5F + random.nextFloat());
        svx[slot] = dirX * spd + lx * lat;
        svy[slot] = dirY * spd + ly * lat;
        svz[slot] = dirZ * spd + lz * lat;
        sAge[slot] = 0;
        sMaxAge[slot] = 7 + random.nextInt(9);
        sSize[slot] = (0.55F + random.nextFloat() * 0.85F) * (0.75F + 0.35F * currentSize);
    }

    private void tickPuffs() {
        float pNorm = pressureNorm();
        float drag = lerp(0.90F, 0.935F, pNorm);
        float curlAmp = (0.008F + 0.022F * pow(pNorm, 0.65F)) * (0.75F + 0.25F * currentSize);

        for (int i = 0; i < MAX_PUFFS; i++) {
            if (!pAlive[i]) {
                continue;
            }
            int a = ++pAge[i];
            int maxA = pMaxAge[i];
            if (a >= maxA) {
                pAlive[i] = false;
                activePuffCount = Math.max(0, activePuffCount - 1);
                continue;
            }

            pxo[i] = px[i];
            pyo[i] = py[i];
            pzo[i] = pz[i];

            float u = a / (float) maxA;
            float vx = pvx[i] * drag;
            float vy = pvy[i] * drag;
            float vz = pvz[i] * drag;


            float speedSq = vx * vx + vy * vy + vz * vz;
            float slowFactor = clamp01(1.0F - (float) Math.sqrt(speedSq) * 1.4F);
            float buoyancy = (0.0045F + 0.0065F * slowFactor + 0.0035F * pTemp[i]) * (0.6F + 0.8F * u);
            vy += buoyancy;


            StaVolumetricLighting.curlNoise3D(
                    (float) (px[i] * 0.55D),
                    (float) (py[i] * 0.55D),
                    (float) (pz[i] * 0.55D),
                    activeAge + (i & 31) * 0.7F,
                    curlScratch);
            float turbWeight = clamp01(0.25F + 1.15F * u) * (pType[i] == TYPE_SHRED_WISP ? 1.45F : 1.0F);
            vx += curlScratch[0] * curlAmp * turbWeight;
            vy += curlScratch[1] * curlAmp * turbWeight * 0.85F;
            vz += curlScratch[2] * curlAmp * turbWeight;

            double curX = px[i];
            double curY = py[i];
            double curZ = pz[i];
            double nextX = curX + vx;
            double nextY = curY + vy;
            double nextZ = curZ + vz;


            if ((a & 1) == 0 || hasWallImpact) {
                Vec3 from = new Vec3(curX, curY, curZ);
                Vec3 to = new Vec3(nextX, nextY, nextZ);
                BlockHitResult hit = level.clip(new ClipContext(
                        from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    BlockState hitState = level.getBlockState(hit.getBlockPos());
                    if (!(hitState.getBlock() instanceof SmallTurbineBlock)) {
                        Direction face = hit.getDirection();
                        float nx = face.getStepX();
                        float ny = face.getStepY();
                        float nz = face.getStepZ();


                        float vDotN = vx * nx + vy * ny + vz * nz;
                        if (vDotN < 0.0F) {
                            vx -= nx * vDotN * 1.12F;
                            vy -= ny * vDotN * 1.12F;
                            vz -= nz * vDotN * 1.12F;
                        }

                        double dxImp = curX - impactX;
                        double dyImp = curY - impactY;
                        double dzImp = curZ - impactZ;

                        double impDotN = dxImp * nx + dyImp * ny + dzImp * nz;
                        dxImp -= nx * impDotN;
                        dyImp -= ny * impDotN;
                        dzImp -= nz * impDotN;
                        double tanLen = Math.sqrt(dxImp * dxImp + dyImp * dyImp + dzImp * dzImp);
                        float wallSpeed = Math.max(0.05F, Math.abs(vDotN) * 0.72F);
                        if (tanLen > 1.0E-3D) {
                            vx += (float) (dxImp / tanLen) * wallSpeed;
                            vy += (float) (dyImp / tanLen) * wallSpeed;
                            vz += (float) (dzImp / tanLen) * wallSpeed;
                        } else {
                            float randAngle = (i * 1.618F + activeAge * 0.3F) * TWO_PI;
                            float tx = (Math.abs(ny) > 0.9F ? 1.0F : -nz) * Mth.cos(randAngle);
                            float tz = (Math.abs(ny) > 0.9F ? 1.0F : nx) * Mth.sin(randAngle);
                            vx += tx * wallSpeed;
                            vz += tz * wallSpeed;
                        }
                        if (Math.abs(ny) < 0.5F) {

                            vy += 0.025F + 0.035F * pNorm;
                        }
                        pWallJet[i] = true;
                        pGrowRate[i] = Math.min(pGrowRate[i] * 1.18F, 0.065F);

                        Vec3 hitLoc = hit.getLocation();
                        nextX = hitLoc.x + nx * 0.14D + vx * 0.5D;
                        nextY = hitLoc.y + ny * 0.14D + vy * 0.5D;
                        nextZ = hitLoc.z + nz * 0.14D + vz * 0.5D;
                    }
                }
            }

            px[i] = nextX;
            py[i] = nextY;
            pz[i] = nextZ;
            pvx[i] = vx;
            pvy[i] = vy;
            pvz[i] = vz;
            pRoll[i] += pRollSpeed[i] * (1.0F - 0.45F * u);


            if (u > 0.68F && pType[i] == TYPE_CORE_BILLOW) {
                pFrame[i] = (byte) (12 + (i & 3));
            }


            if (((a + i) & 3) == 0) {
                pLight[i] = StaVolumetricLighting.smoothLightAt(level, nextX, nextY, nextZ);
            }


            if (!isPrecursorLeak && u > 0.55F && u < 0.80F && random.nextFloat() < 0.008F * (0.5F + pNorm)) {
                level.addParticle(
                        new DropletParticleOptions(DropletParticleOptions.FREE),
                        nextX, nextY - 0.1D, nextZ,
                        vx * 0.15D, -0.04D, vz * 0.15D);
            }
        }
    }

    private void tickSprays() {
        for (int i = 0; i < MAX_SPRAYS; i++) {
            if (!sAlive[i]) {
                continue;
            }
            int a = ++sAge[i];
            if (a >= sMaxAge[i]) {
                sAlive[i] = false;
                continue;
            }
            sxo[i] = sx[i];
            syo[i] = sy[i];
            szo[i] = sz[i];
            svx[i] *= 0.94F;
            svy[i] = svy[i] * 0.94F - 0.045F;
            svz[i] *= 0.94F;
            if (hasWallImpact) {
                double along = (sx[i] - x) * dirX + (sy[i] - y) * dirY + (sz[i] - z) * dirZ;
                if (along >= effectiveReach - 0.08D) {
                    float vDotN = svx[i] * impactNormalX + svy[i] * impactNormalY + svz[i] * impactNormalZ;
                    if (vDotN < 0.0F) {
                        svx[i] = (svx[i] - impactNormalX * vDotN) * 1.25F;
                        svy[i] = (svy[i] - impactNormalY * vDotN) * 1.25F;
                        svz[i] = (svz[i] - impactNormalZ * vDotN) * 1.25F;
                    }
                }
            }
            sx[i] += svx[i];
            sy[i] += svy[i];
            sz[i] += svz[i];
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        Vec3 cam = camera.getPosition();
        this.envLight.update(level, partialTicks);
        float pNorm = pressureNorm();
        float timeF = activeAge + partialTicks;

        float nozzleEnvelope = stopping
                ? clamp01(1.0F - (ticksSinceKeepAlive - KEEP_ALIVE_GRACE_TICKS + partialTicks) / 8.0F)
                : clamp01(timeF / 4.0F);


        renderSortedPuffs(buffer, camera, cam, partialTicks, pNorm);


        if (nozzleEnvelope > 0.01F && effectiveReach > 0.25F) {
            renderSuperheatedThroat(buffer, cam, timeF, pNorm, nozzleEnvelope);
            if (!isPrecursorLeak && currentPressure >= 1600.0F) {
                renderMachDiamonds(buffer, cam, timeF, pNorm, nozzleEnvelope);
            }
        }


        renderSprays(buffer, cam, partialTicks);
    }

    private void renderSortedPuffs(VertexConsumer buf, Camera camera, Vec3 cam, float partialTicks, float pNorm) {
        double camX = cam.x;
        double camY = cam.y;
        double camZ = cam.z;

        int count = 0;
        for (int i = 0; i < MAX_PUFFS; i++) {
            if (!pAlive[i]) {
                continue;
            }
            double ix = Mth.lerp(partialTicks, pxo[i], px[i]) - camX;
            double iy = Mth.lerp(partialTicks, pyo[i], py[i]) - camY;
            double iz = Mth.lerp(partialTicks, pzo[i], pz[i]) - camZ;
            double distSq = ix * ix + iy * iy + iz * iz;

            long distBits = (0x7FFFFFFFL - (long) (distSq * 1024.0D)) & 0x7FFFFFFFL;
            sortKeys[count] = (distBits << 16) | (i & 0xFFFF);
            count++;
        }
        if (count == 0) {
            return;
        }
        Arrays.sort(sortKeys, 0, count);

        org.joml.Vector3f leftVec = camera.getLeftVector();
        org.joml.Vector3f upVec = camera.getUpVector();
        float camRightX = -leftVec.x, camRightY = -leftVec.y, camRightZ = -leftVec.z;
        float camUpX = upVec.x, camUpY = upVec.y, camUpZ = upVec.z;

        for (int s = 0; s < count; s++) {
            int i = (int) (sortKeys[s] & 0xFFFF);
            float ageF = pAge[i] + partialTicks;
            float maxA = pMaxAge[i];
            float u = clamp01(ageF / maxA);

            float wx = (float) Mth.lerp(partialTicks, pxo[i], px[i]);
            float wy = (float) Mth.lerp(partialTicks, pyo[i], py[i]);
            float wz = (float) Mth.lerp(partialTicks, pzo[i], pz[i]);

            float rx = wx - (float) camX;
            float ry = wy - (float) camY;
            float rz = wz - (float) camZ;
            float viewDist = Mth.sqrt(rx * rx + ry * ry + rz * rz);
            if (viewDist < 0.08F) {
                continue;
            }


            float dxNoz = wx - (float) x;
            float dyNoz = wy - (float) y;
            float dzNoz = wz - (float) z;
            float along = Math.max(0.0F, dxNoz * dirX + dyNoz * dirY + dzNoz * dirZ);
            float throat = throatLength(pNorm);


            float condenseOnset = clamp01((along - throat * 0.55F) / Math.max(0.18F, throat * 0.65F));
            if (pType[i] == TYPE_START_RING || pWallJet[i]) {
                condenseOnset = Math.max(condenseOnset, 0.85F);
            }

            float fadeIn = clamp01(ageF / 2.6F);
            float fadeOut = pow(1.0F - u, pType[i] == TYPE_SHRED_WISP ? 1.75F : 1.45F);

            float camFade = clamp01((viewDist - 0.15F) / 0.55F);
            float alpha = pDensity[i] * condenseOnset * fadeIn * fadeOut * camFade * 0.62F;
            if (alpha <= 0.003F) {
                continue;
            }

            float size = pBaseSize[i] + pGrowRate[i] * ageF;
            float roll = pRoll[i] + pRollSpeed[i] * partialTicks;


            float centerX = (float) x + dirX * along;
            float centerY = (float) y + dirY * along + pow(clamp01(along / Math.max(1.0F, effectiveReach)), 2.0F) * 0.35F;
            float centerZ = (float) z + dirZ * along;
            float nx = wx - centerX;
            float ny = wy - centerY + 0.15F * size;
            float nz = wz - centerZ;
            float nLen = Mth.sqrt(nx * nx + ny * ny + nz * nz);
            if (nLen > 1.0E-3F) {
                nx /= nLen;
                ny /= nLen;
                nz /= nLen;
            } else {
                nx = envLight.sunDirX;
                ny = 1.0F;
                nz = envLight.sunDirZ;
            }

            float vDirX = rx / viewDist;
            float vDirY = ry / viewDist;
            float vDirZ = rz / viewDist;


            float opticalDepth = clamp01(alpha * (1.25F - 0.55F * u));
            float height01 = clamp01(0.55F + 0.45F * ny + 0.20F * u);
            int light = pLight[i];


            StaVolumetricLighting.shadeVolumetricPuff(
                    envLight, vDirX, vDirY, vDirZ,
                    nx, Math.max(0.25F, ny), nz,
                    opticalDepth * 0.72F, Math.min(1.0F, height01 + 0.22F),
                    light, 0.0F, rgbTopScratch);
            StaVolumetricLighting.shadeVolumetricPuff(
                    envLight, vDirX, vDirY, vDirZ,
                    nx, Math.min(-0.20F, ny - 0.45F), nz,
                    Math.min(1.0F, opticalDepth * 1.25F + 0.18F), Math.max(0.0F, height01 - 0.28F),
                    light, 0.0F, rgbBotScratch);

            flipbookPuff(buf,
                    rx, ry, rz,
                    camRightX, camRightY, camRightZ,
                    camUpX, camUpY, camUpZ,
                    size, roll, pFrame[i],
                    rgbTopScratch[0], rgbTopScratch[1], rgbTopScratch[2],
                    rgbBotScratch[0], rgbBotScratch[1], rgbBotScratch[2],
                    alpha, light);
        }
    }

    private void renderSuperheatedThroat(VertexConsumer buf, Vec3 cam, float timeF, float pNorm, float env) {
        float throatLen = throatLength(pNorm);
        float sheathLen = Math.min(effectiveReach, throatLen * 1.45F);
        if (sheathLen < 0.08F) {
            return;
        }
        float camX = (float) cam.x;
        float camY = (float) cam.y;
        float camZ = (float) cam.z;
        float coneTan = coneHalfAngleTan(pNorm);
        float baseNozzleRad = isPrecursorLeak ? 0.055F : (0.14F + 0.05F * currentSize);

        for (int i = 0; i <= THROAT_RINGS; i++) {
            float t = i / (float) THROAT_RINGS;
            float along = t * sheathLen;
            float rad = baseNozzleRad + along * coneTan * 0.55F;
            float ax = (float) x + dirX * along;
            float ay = (float) y + dirY * along;
            float az = (float) z + dirZ * along;
            int ringLight = StaVolumetricLighting.smoothLightAt(level, ax, ay, az);


            float ringAlpha = env * (0.04F + 0.13F * pNorm) * Mth.sin(t * (float) Math.PI);

            for (int j = 0; j <= THROAT_SEGS; j++) {
                int cell = i * THROAT_STRIDE + j;
                float theta = TWO_PI * j / THROAT_SEGS + timeF * 0.12F;
                float c = Mth.cos(theta);
                float s = Mth.sin(theta);
                float flutter = 1.0F + 0.04F * Mth.sin(theta * 4.0F - timeF * 0.7F + i);
                float rNow = rad * flutter;
                float nx = bAX * c + bBX * s;
                float ny = bAY * c + bBY * s;
                float nz = bAZ * c + bBZ * s;
                int k = cell * 3;
                throatPos[k] = ax + nx * rNow;
                throatPos[k + 1] = ay + ny * rNow;
                throatPos[k + 2] = az + nz * rNow;
                this.throatAlpha[cell] = ringAlpha;
                this.throatLight[cell] = ringLight;
            }
        }


        float amb = 0.45F + 0.55F * envLight.daylight01;
        float r = 0.86F * amb;
        float g = 0.93F * amb;
        float b = 1.00F * amb;

        for (int i = 0; i < THROAT_RINGS; i++) {
            float t0 = i / (float) THROAT_RINGS;
            float t1 = (i + 1) / (float) THROAT_RINGS;
            for (int j = 0; j < THROAT_SEGS; j++) {
                int c00 = i * THROAT_STRIDE + j;
                int c10 = (i + 1) * THROAT_STRIDE + j;
                int c11 = (i + 1) * THROAT_STRIDE + j + 1;
                int c01 = i * THROAT_STRIDE + j + 1;

                float u0 = NOISE_U0 + frac(j * 0.18F - timeF * 0.09F) * (NOISE_U1 - NOISE_U0);
                float u1 = NOISE_U0 + frac((j + 1) * 0.18F - timeF * 0.09F) * (NOISE_U1 - NOISE_U0);
                float v0 = NOISE_V0 + frac(t0 * 0.85F - timeF * 0.22F) * (NOISE_V1 - NOISE_V0);
                float v1 = NOISE_V0 + frac(t1 * 0.85F - timeF * 0.22F) * (NOISE_V1 - NOISE_V0);

                int k00 = c00 * 3, k10 = c10 * 3, k11 = c11 * 3, k01 = c01 * 3;
                quad2Mode(buf,
                        throatPos[k00] - camX, throatPos[k00 + 1] - camY, throatPos[k00 + 2] - camZ,
                        u0, v0, throatAlpha[c00], throatLight[c00],
                        throatPos[k10] - camX, throatPos[k10 + 1] - camY, throatPos[k10 + 2] - camZ,
                        u0, v1, throatAlpha[c10], throatLight[c10],
                        throatPos[k11] - camX, throatPos[k11 + 1] - camY, throatPos[k11 + 2] - camZ,
                        u1, v1, throatAlpha[c11], throatLight[c11],
                        throatPos[k01] - camX, throatPos[k01 + 1] - camY, throatPos[k01 + 2] - camZ,
                        u1, v0, throatAlpha[c01], throatLight[c01],
                        r, g, b, 0.35F, MODE_THROAT);
            }
        }
    }

    private void renderMachDiamonds(VertexConsumer buf, Vec3 cam, float timeF, float pNorm, float env) {

        float machStrength = clamp01((currentPressure - 1600.0F) / 13400.0F);
        if (machStrength <= 0.01F) {
            return;
        }
        float throatLen = throatLength(pNorm);
        int diamondCount = 2 + Math.round(machStrength * 4.0F);
        float spacing = (throatLen * 1.15F) / (diamondCount + 0.5F);
        float camX = (float) cam.x;
        float camY = (float) cam.y;
        float camZ = (float) cam.z;
        float baseRad = (0.11F + 0.045F * currentSize) * (0.85F + 0.30F * machStrength);

        for (int d = 0; d < diamondCount; d++) {
            float flutter = 0.015F * Mth.sin(timeF * 1.35F + d * 1.4F + phaseA);
            float centerAlong = 0.14F + (d + 0.5F) * spacing + flutter;
            if (centerAlong >= effectiveReach - 0.10F) {
                break;
            }
            float decay = 1.0F - (d / (float) (diamondCount + 1)) * 0.62F;
            float diskAlpha = env * machStrength * decay * 0.28F
                    * (0.88F + 0.12F * Mth.sin(timeF * 1.8F + d * 2.1F));
            if (diskAlpha <= 0.003F) {
                continue;
            }

            float halfLen = spacing * 0.34F;
            float alongUp = Math.max(0.03F, centerAlong - halfLen);
            float alongMid = centerAlong;
            float alongDn = Math.min(effectiveReach, centerAlong + halfLen);

            float radEnd = baseRad * decay * 0.35F;
            float radMid = baseRad * decay * 1.05F;

            float ux = (float) x + dirX * alongUp;
            float uy = (float) y + dirY * alongUp;
            float uz = (float) z + dirZ * alongUp;
            float mx = (float) x + dirX * alongMid;
            float my = (float) y + dirY * alongMid;
            float mz = (float) z + dirZ * alongMid;
            float dx = (float) x + dirX * alongDn;
            float dy = (float) y + dirY * alongDn;
            float dz = (float) z + dirZ * alongDn;

            int light = StaVolumetricLighting.smoothLightAt(level, mx, my, mz);
            float amb = 0.55F + 0.45F * envLight.daylight01;
            float r = 0.88F * amb;
            float g = 0.95F * amb;
            float b = 1.00F * amb;


            for (int j = 0; j < DIAMOND_SEGS; j++) {
                float th0 = TWO_PI * j / DIAMOND_SEGS;
                float th1 = TWO_PI * (j + 1) / DIAMOND_SEGS;
                float c0 = Mth.cos(th0), s0 = Mth.sin(th0);
                float c1 = Mth.cos(th1), s1 = Mth.sin(th1);

                float n0x = bAX * c0 + bBX * s0, n0y = bAY * c0 + bBY * s0, n0z = bAZ * c0 + bBZ * s0;
                float n1x = bAX * c1 + bBX * s1, n1y = bAY * c1 + bBY * s1, n1z = bAZ * c1 + bBZ * s1;


                quad2Mode(buf,
                        ux + n0x * radEnd - camX, uy + n0y * radEnd - camY, uz + n0z * radEnd - camZ,
                        GLOW_U0, GLOW_V0, diskAlpha * 0.25F, light,
                        mx + n0x * radMid - camX, my + n0y * radMid - camY, mz + n0z * radMid - camZ,
                        GLOW_U0, (GLOW_V0 + GLOW_V1) * 0.5F, diskAlpha, light,
                        mx + n1x * radMid - camX, my + n1y * radMid - camY, mz + n1z * radMid - camZ,
                        GLOW_U1, (GLOW_V0 + GLOW_V1) * 0.5F, diskAlpha, light,
                        ux + n1x * radEnd - camX, uy + n1y * radEnd - camY, uz + n1z * radEnd - camZ,
                        GLOW_U1, GLOW_V0, diskAlpha * 0.25F, light,
                        r, g, b, 0.5F, MODE_SHOCK);


                quad2Mode(buf,
                        mx + n0x * radMid - camX, my + n0y * radMid - camY, mz + n0z * radMid - camZ,
                        GLOW_U0, (GLOW_V0 + GLOW_V1) * 0.5F, diskAlpha, light,
                        dx + n0x * radEnd - camX, dy + n0y * radEnd - camY, dz + n0z * radEnd - camZ,
                        GLOW_U0, GLOW_V1, diskAlpha * 0.15F, light,
                        dx + n1x * radEnd - camX, dy + n1y * radEnd - camY, dz + n1z * radEnd - camZ,
                        GLOW_U1, GLOW_V1, diskAlpha * 0.15F, light,
                        mx + n1x * radMid - camX, my + n1y * radMid - camY, mz + n1z * radMid - camZ,
                        GLOW_U1, (GLOW_V0 + GLOW_V1) * 0.5F, diskAlpha, light,
                        r, g, b, 0.5F, MODE_SHOCK);
            }
        }
    }

    private void renderSprays(VertexConsumer buf, Vec3 cam, float partialTicks) {
        float camX = (float) cam.x;
        float camY = (float) cam.y;
        float camZ = (float) cam.z;
        float amb = 0.45F + 0.55F * envLight.daylight01;
        float r = 0.92F * amb;
        float g = 0.96F * amb;
        float b = 1.00F * amb;

        for (int i = 0; i < MAX_SPRAYS; i++) {
            if (!sAlive[i]) {
                continue;
            }
            float ageF = sAge[i] + partialTicks;
            float progress = clamp01(ageF / sMaxAge[i]);
            float wx = (float) Mth.lerp(partialTicks, sxo[i], sx[i]);
            float wy = (float) Mth.lerp(partialTicks, syo[i], sy[i]);
            float wz = (float) Mth.lerp(partialTicks, szo[i], sz[i]);
            float rx = wx - camX;
            float ry = wy - camY;
            float rz = wz - camZ;

            float vx = svx[i], vy = svy[i], vz = svz[i];
            float speed = Mth.sqrt(vx * vx + vy * vy + vz * vz);
            if (speed < 1.0E-3F) {
                continue;
            }
            float dx = vx / speed;
            float dy = vy / speed;
            float dz = vz / speed;

            float viewLen = Mth.sqrt(rx * rx + ry * ry + rz * rz);
            if (viewLen < 0.05F) {
                continue;
            }
            float vvx = -rx / viewLen;
            float vvy = -ry / viewLen;
            float vvz = -rz / viewLen;

            float sideX = dy * vvz - dz * vvy;
            float sideY = dz * vvx - dx * vvz;
            float sideZ = dx * vvy - dy * vvx;
            float sideLen = Mth.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
            if (sideLen < 1.0E-4F) {
                continue;
            }
            sideX /= sideLen;
            sideY /= sideLen;
            sideZ /= sideLen;

            float length = Mth.clamp(speed * 0.45F, 0.08F, 0.95F) * sSize[i];
            float width = (0.022F + length * 0.045F) * sSize[i];
            float alpha = pow(1.0F - progress, 1.4F) * 0.58F;
            if (alpha <= 0.004F) {
                continue;
            }

            float halfLX = dx * length * 0.5F;
            float halfLY = dy * length * 0.5F;
            float halfLZ = dz * length * 0.5F;
            float halfWX = sideX * width;
            float halfWY = sideY * width;
            float halfWZ = sideZ * width;

            int light = StaVolumetricLighting.smoothLightAt(level, wx, wy, wz);
            quad2Mode(buf,
                    rx - halfLX - halfWX, ry - halfLY - halfWY, rz - halfLZ - halfWZ,
                    STREAK_U0, STREAK_V0, alpha, light,
                    rx + halfLX - halfWX, ry + halfLY - halfWY, rz + halfLZ - halfWZ,
                    STREAK_U1, STREAK_V0, alpha, light,
                    rx + halfLX + halfWX, ry + halfLY + halfWY, rz + halfLZ + halfWZ,
                    STREAK_U1, STREAK_V1, alpha, light,
                    rx - halfLX + halfWX, ry - halfLY + halfWY, rz - halfLZ + halfWZ,
                    STREAK_U0, STREAK_V1, alpha, light,
                    r, g, b, 0.8F, MODE_SHOCK);
        }
    }

    private static final class MinecraftClientCameraPos {
        static Vec3 get() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc != null && mc.gameRenderer != null && mc.gameRenderer.getMainCamera() != null) {
                return mc.gameRenderer.getMainCamera().getPosition();
            }
            return null;
        }
    }

    public static class Provider implements ParticleProvider<SteamJetOptions> {
        @Override
        public Particle createParticle(SteamJetOptions options, ClientLevel level, double x, double y, double z,
                double xd, double yd, double zd) {
            if (StaClientConfig.legacySteamRendering()) {
                return new LegacySteamJetParticle(level, x, y, z, options);
            }
            MouthKey key = MouthKey.of(level, x, y, z, options.direction());
            SteamJetParticle existing = ACTIVE_JETS.get(key);
            if (existing != null && existing.isAlive() && existing.level == level) {
                existing.keepAlive(options);
                return null;
            }
            SteamJetParticle created = new SteamJetParticle(level, x, y, z, options, key);
            ACTIVE_JETS.put(key, created);
            return created;
        }
    }
}
