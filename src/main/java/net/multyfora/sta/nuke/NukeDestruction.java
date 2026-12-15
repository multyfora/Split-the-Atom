package net.multyfora.sta.nuke;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.Tags;

final class NukeDestruction {

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final int VISITS_PER_TICK = 60000;
    private static final int CHANGES_PER_TICK = 16000;
    private static final int SHATTER_SOUNDS_PER_TICK = 4;
    private static final float INDESTRUCTIBLE = 1200.0F;
    private static final double RESISTANCE_PER_PRESSURE = 120.0D;
    private static final int MAX_COLUMN_SCAN = 160;
    private static final int DEFERRED_SWEEP_TICKS = 20;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final ServerLevel level;
    private final Vec3 burst;
    private final BlockPos origin;
    private final double power;
    private final double scale;
    private final double groundY;
    private final RandomSource random;
    private final ImprovedNoise noise;

    private final double vaporRadius;
    private final double craterRadius;
    private final double craterDepth;
    private final double coreRadius;
    private final double columnRadius;
    private final double thermalRadius;
    private final double scorchRadius;
    private final int maxEjecta;
    private int ejecta;

    private int shell;
    private int[] shellOffsets;
    private int shellCursor;
    private int ring;
    private int[] ringOffsets;
    private int ringCursor;

    private int visits;
    private int changes;
    private int shatterSounds;

    private final Long2ObjectMap<long[]> deferredCore = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<long[]> deferredColumns = new Long2ObjectOpenHashMap<>();
    private final LongLinkedOpenHashSet loadedDeferred = new LongLinkedOpenHashSet();
    private int sweepCountdown;

    NukeDestruction(ServerLevel level, Vec3 burst, double power, double groundY, int seed) {
        this.level = level;
        this.burst = burst;
        this.origin = BlockPos.containing(burst);
        this.power = power;
        this.scale = NukeScale.scale(power);
        this.groundY = groundY;
        this.random = RandomSource.create(seed * 341873128712L + level.getGameTime());
        this.noise = new ImprovedNoise(RandomSource.create(seed * 132897987541L));

        double fireball = NukeScale.FIREBALL * scale;
        double height = burst.y - groundY;
        this.vaporRadius = fireball * 0.62D;
        double contact = Mth.clamp(1.0D - height / fireball, 0.0D, 1.0D);
        this.craterRadius = NukeScale.CRATER * scale * Math.sqrt(contact);
        this.craterDepth = craterRadius * 0.42D;
        this.coreRadius = Math.max(vaporRadius, Math.sqrt(craterRadius * craterRadius + height * height)
                + craterDepth) + 2.0D;
        this.columnRadius = NukeScale.GLASS * scale;
        this.thermalRadius = NukeScale.THERMAL * scale;
        this.scorchRadius = NukeScale.THERMAL * scale;
        this.maxEjecta = (int) Math.min(320.0D, 50.0D + 40.0D * scale * contact);
    }

    boolean finished() {
        return shell > coreRadius && ring > columnRadius;
    }

    boolean done() {
        return finished() && deferredCore.isEmpty() && deferredColumns.isEmpty();
    }

    ServerLevel level() {
        return level;
    }

    void tick(double front) {
        visits = 0;
        changes = 0;
        shatterSounds = 0;
        while (budgetLeft() && shell <= coreRadius && shell <= front) {
            if (shellOffsets == null) {
                shellOffsets = shellOffsets(shell);
                shellCursor = 0;
            }
            while (budgetLeft() && shellCursor < shellOffsets.length) {
                core(origin.offset(shellOffsets[shellCursor], shellOffsets[shellCursor + 1],
                        shellOffsets[shellCursor + 2]));
                shellCursor += 3;
            }
            if (shellCursor >= shellOffsets.length) {
                shellOffsets = null;
                shell++;
            }
        }
        while (budgetLeft() && ring <= columnRadius && ring <= front && (ring < shell - 2 || shell > coreRadius)) {
            if (ringOffsets == null) {
                ringOffsets = ringOffsets(ring);
                ringCursor = 0;
            }
            while (budgetLeft() && ringCursor < ringOffsets.length) {
                column(origin.getX() + ringOffsets[ringCursor], origin.getZ() + ringOffsets[ringCursor + 1]);
                ringCursor += 2;
            }
            if (ringCursor >= ringOffsets.length) {
                ringOffsets = null;
                ring++;
            }
        }
        catchUp();
    }

    private void catchUp() {
        if (deferredCore.isEmpty() && deferredColumns.isEmpty()) {
            return;
        }
        if (loadedDeferred.isEmpty() && --sweepCountdown <= 0) {
            sweepCountdown = DEFERRED_SWEEP_TICKS;
            sweep(deferredCore);
            sweep(deferredColumns);
        }
        while (budgetLeft() && !loadedDeferred.isEmpty()) {
            long chunk = loadedDeferred.lastLong();
            int cx = ChunkPos.getX(chunk);
            int cz = ChunkPos.getZ(chunk);
            if (level.hasChunk(cx, cz) && !(drain(deferredCore, chunk, cx, cz, true)
                    && drain(deferredColumns, chunk, cx, cz, false))) {
                return;
            }
            loadedDeferred.removeLastLong();
        }
    }

    private void sweep(Long2ObjectMap<long[]> deferred) {
        for (long chunk : deferred.keySet()) {
            if (level.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) {
                loadedDeferred.add(chunk);
            }
        }
    }

    private boolean drain(Long2ObjectMap<long[]> deferred, long chunk, int cx, int cz, boolean core) {
        long[] mask = deferred.get(chunk);
        if (mask == null) {
            return true;
        }
        for (int i = 0; i < 256; i++) {
            if ((mask[i >> 6] & (1L << i)) == 0L) {
                continue;
            }
            if (!budgetLeft()) {
                return false;
            }
            mask[i >> 6] &= ~(1L << i);
            int x = (cx << 4) + (i & 15);
            int z = (cz << 4) + (i >> 4);
            if (core) {
                coreColumn(x, z);
            } else {
                column(x, z);
            }
        }
        deferred.remove(chunk);
        return true;
    }

    private static void defer(Long2ObjectMap<long[]> deferred, int x, int z) {
        long[] mask = deferred.computeIfAbsent(ChunkPos.asLong(x >> 4, z >> 4), chunk -> new long[4]);
        int i = (x & 15) | (z & 15) << 4;
        mask[i >> 6] |= 1L << i;
    }

    private void coreColumn(int x, int z) {
        int reach = (int) Math.ceil(Math.min(shell, coreRadius + 1.0D));
        int dx = x - origin.getX();
        int dz = z - origin.getZ();
        int bottom = Math.max(level.getMinBuildHeight(), origin.getY() - reach);
        int top = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + reach);
        for (int y = bottom; y <= top; y++) {
            int dy = y - origin.getY();
            if (dx * dx + dy * dy + dz * dz < shell * shell) {
                core(new BlockPos(x, y, z));
            }
        }
    }

    private boolean budgetLeft() {
        return visits < VISITS_PER_TICK && changes < CHANGES_PER_TICK;
    }

    private void core(BlockPos pos) {
        visits++;
        if (level.isOutsideBuildHeight(pos) || !inCore(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D)) {
            return;
        }
        if (!level.isLoaded(pos)) {
            defer(deferredCore, pos.getX(), pos.getZ());
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || indestructible(state, pos)) {
            return;
        }
        BlockPos below = pos.below();
        boolean floor = !inCore(below.getX() + 0.5D, below.getY() + 0.5D, below.getZ() + 0.5D)
                && level.isLoaded(below);
        if (!floor && ejecta < maxEjecta && state.getFluidState().isEmpty() && isSurface(pos)
                && random.nextFloat() < 0.06F) {
            launch(pos, state);
        } else {
            set(pos, AIR);
        }
        if (floor) {
            BlockState under = level.getBlockState(below);
            if (!under.isAir() && under.getFluidState().isEmpty() && !indestructible(under, below)) {
                set(below, lining(below));
            }
        }
    }

    private boolean inCore(double x, double y, double z) {
        double dx = x - burst.x;
        double dy = y - burst.y;
        double dz = z - burst.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double ragged = 1.0D + 0.14D * noise.noise(x * 0.11D, y * 0.11D, z * 0.11D);
        if (distance < vaporRadius * ragged) {
            return true;
        }
        if (craterRadius < 1.0D) {
            return false;
        }
        double rho = Math.sqrt(dx * dx + dz * dz);
        double edge = craterEdge(x, z);
        if (rho >= edge) {
            return false;
        }
        double u = rho / edge;
        double depth = craterDepth * (1.0D - u * u) * (1.0D + 0.12D * u) * (1.0D + 0.18D * noise.noise(x * 0.16D, 3.7D, z * 0.16D));
        return y > groundY - depth && y < burst.y + vaporRadius;
    }

    private double craterEdge(double x, double z) {
        return craterRadius * (1.0D + 0.1D * noise.noise(x * 0.07D, 11.3D, z * 0.07D));
    }

    private boolean isSurface(BlockPos pos) {
        return level.getBlockState(pos.above()).isAir();
    }

    private void launch(BlockPos pos, BlockState state) {
        BlockState thrown = state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock
                || state.isCollisionShapeFullBlock(level, pos) ? state : Blocks.COARSE_DIRT.defaultBlockState();
        FallingBlockEntity entity = FallingBlockEntity.fall(level, pos, thrown);
        entity.dropItem = false;
        entity.disableDrop();
        double dx = pos.getX() + 0.5D - burst.x;
        double dz = pos.getZ() + 0.5D - burst.z;
        double rho = Math.max(Math.sqrt(dx * dx + dz * dz), 0.5D);
        double speed = (0.9D + random.nextDouble() * 1.6D) * Math.min(2.0D, Math.sqrt(scale));
        double lift = 0.9D + random.nextDouble() * 1.4D;
        entity.setDeltaMovement(dx / rho * speed, lift * Math.min(2.2D, Math.sqrt(scale)), dz / rho * speed);
        entity.hurtMarked = true;
        changes++;
        ejecta++;
    }

    private BlockState lining(BlockPos pos) {
        double rho = Math.sqrt(Math.pow(pos.getX() + 0.5D - burst.x, 2.0D) + Math.pow(pos.getZ() + 0.5D - burst.z, 2.0D));
        double u = craterRadius < 1.0D ? 0.0D : rho / craterRadius;
        float roll = random.nextFloat();
        if (u < 0.6D) {
            if (roll < 0.48F) {
                return Blocks.BLACKSTONE.defaultBlockState();
            } else if (roll < 0.64F) {
                return Blocks.BASALT.defaultBlockState();
            } else if (roll < 0.78F) {
                return Blocks.MAGMA_BLOCK.defaultBlockState();
            } else if (roll < 0.88F) {
                return Blocks.OBSIDIAN.defaultBlockState();
            }
            return Blocks.SMOOTH_BASALT.defaultBlockState();
        }
        if (roll < 0.3F) {
            return Blocks.COARSE_DIRT.defaultBlockState();
        } else if (roll < 0.52F) {
            return Blocks.GRAVEL.defaultBlockState();
        } else if (roll < 0.68F) {
            return Blocks.TUFF.defaultBlockState();
        } else if (roll < 0.82F) {
            return Blocks.BLACKSTONE.defaultBlockState();
        }
        return Blocks.COBBLED_DEEPSLATE.defaultBlockState();
    }

    private void column(int x, int z) {
        if (!level.hasChunk(x >> 4, z >> 4)) {
            visits++;
            defer(deferredColumns, x, z);
            return;
        }
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        int bottom = Math.max(level.getMinBuildHeight(), top - MAX_COLUMN_SCAN);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        boolean exposed = true;
        boolean submerged = false;
        boolean drained = craterRadius >= 1.0D
                && Math.hypot(x + 0.5D - burst.x, z + 0.5D - burst.z) < craterEdge(x + 0.5D, z + 0.5D);
        for (; pos.getY() >= bottom; pos.move(0, -1, 0)) {
            visits++;
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            if (state.getBlock() instanceof LiquidBlock) {
                if (drained) {
                    set(pos.immutable(), AIR);
                } else {
                    submerged = true;
                }
                continue;
            }
            if (isTerrain(state)) {
                if (isTerrain(level.getBlockState(pos.below()))) {
                    ground(pos.immutable(), state, exposed, submerged);
                    break;
                }
                continue;
            }
            if (blast(pos.immutable(), state, exposed)) {
                continue;
            }
            exposed = false;
        }
    }

    static boolean shatters(BlockState state, BlockPos pos, double distance, double power, double jitter) {
        if (indestructible(state, pos)) {
            return false;
        }
        double scale = NukeScale.scale(power);
        if (distance < NukeScale.FIREBALL * scale * 0.62D) {
            return true;
        }
        if (state.is(BlockTags.LEAVES)) {
            return distance < NukeScale.THERMAL * scale * 1.5D * jitter;
        }
        if (state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)) {
            return distance < NukeScale.GLASS * scale * jitter;
        }
        if (state.canBeReplaced() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)) {
            return distance < NukeScale.THERMAL * scale * 1.25D * jitter;
        }
        return state.getBlock().getExplosionResistance()
                < RESISTANCE_PER_PRESSURE * NukeScale.overpressure(power, distance) * jitter;
    }

    private boolean blast(BlockPos pos, BlockState state, boolean exposed) {
        if (indestructible(state, pos)) {
            return false;
        }
        double distance = distance(pos);
        double jitter = 0.75D + 0.5D * random.nextDouble();
        if (state.is(BlockTags.LEAVES)) {
            if (distance < thermalRadius * 1.5D * jitter) {
                set(pos, cleared(state));
                return true;
            }
            return false;
        }
        if (state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)) {
            if (distance < columnRadius * jitter) {
                set(pos, cleared(state));
                if (shatterSounds < SHATTER_SOUNDS_PER_TICK && random.nextFloat() < 0.08F) {
                    shatterSounds++;
                    level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.4F,
                            0.7F + random.nextFloat() * 0.5F);
                }
                return true;
            }
            return false;
        }
        if (state.canBeReplaced() || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)) {
            if (distance < thermalRadius * 1.25D * jitter) {
                set(pos, cleared(state));
                return true;
            }
            return false;
        }
        double pressure = NukeScale.overpressure(power, distance);
        if (state.getBlock().getExplosionResistance() < RESISTANCE_PER_PRESSURE * pressure * jitter) {
            set(pos, cleared(state));
            return true;
        }
        if (exposed && distance < thermalRadius) {
            ignite(pos, state, distance);
        }
        return false;
    }

    private void ground(BlockPos pos, BlockState state, boolean exposed, boolean submerged) {
        double distance = distance(pos);
        if (!exposed) {
            return;
        }
        if (submerged) {
            if (craterRadius >= 1.0D) {
                heapRim(pos, distance);
            }
            return;
        }
        if (scorched(pos, distance)) {
            if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)
                    || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND)) {
                set(pos, random.nextFloat() < 0.55F ? Blocks.COARSE_DIRT.defaultBlockState()
                        : Blocks.DIRT.defaultBlockState());
            } else if (state.is(BlockTags.SAND) && distance < scorchRadius * 0.45D && random.nextFloat() < 0.35F) {
                set(pos, Blocks.GLASS.defaultBlockState());
            } else if (state.is(BlockTags.SNOW) || state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE)) {
                set(pos, state.is(Blocks.ICE) ? Blocks.WATER.defaultBlockState() : Blocks.DIRT.defaultBlockState());
            }
        }
        if (craterRadius >= 1.0D) {
            heapRim(pos, distance);
        }
        if (distance < thermalRadius) {
            ignite(pos, level.getBlockState(pos), distance);
        }
    }

    private boolean scorched(BlockPos pos, double distance) {
        double edge = scorchRadius * (1.0D + 0.12D * noise.noise(pos.getX() * 0.03D, 5.1D, pos.getZ() * 0.03D));
        double u = distance / edge;
        if (u < 0.85D) {
            return true;
        }
        double patches = 0.5D + 0.5D * noise.noise(pos.getX() * 0.18D, 9.7D, pos.getZ() * 0.18D);
        return u < 1.0D && patches > (u - 0.85D) / 0.15D;
    }

    private void heapRim(BlockPos pos, double distance) {
        double rho = Math.sqrt(Math.pow(pos.getX() + 0.5D - burst.x, 2.0D) + Math.pow(pos.getZ() + 0.5D - burst.z, 2.0D));
        double u = rho / craterRadius;
        if (u < 1.0D || u > 1.9D) {
            return;
        }
        double heap = craterDepth * 0.32D * Math.exp(-(u - 1.0D) * 3.2D)
                * (1.0D + 0.35D * noise.noise(pos.getX() * 0.13D, 7.1D, pos.getZ() * 0.13D));
        int layers = (int) Math.floor(heap + random.nextDouble());
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < layers; i++) {
            cursor.move(Direction.UP);
            BlockState covered = level.getBlockState(cursor);
            if (!covered.isAir() && !(covered.getBlock() instanceof LiquidBlock)) {
                break;
            }
            float roll = random.nextFloat();
            set(cursor.immutable(), roll < 0.4F ? Blocks.COARSE_DIRT.defaultBlockState()
                    : roll < 0.7F ? Blocks.GRAVEL.defaultBlockState()
                    : roll < 0.85F ? Blocks.TUFF.defaultBlockState()
                    : Blocks.COBBLESTONE.defaultBlockState());
        }
    }

    private void ignite(BlockPos pos, BlockState state, double distance) {
        BlockPos above = pos.above();
        double heat = 1.0D - distance / thermalRadius;
        if (!level.getBlockState(above).isAir() || random.nextDouble() > 0.015D + 0.11D * heat * heat) {
            return;
        }
        boolean burns = state.isFlammable(level, pos, Direction.UP) || state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.DIRT);
        if (burns) {
            set(above, BaseFireBlock.getState(level, above));
        }
    }

    private double distance(BlockPos pos) {
        return Math.sqrt(pos.distToCenterSqr(burst));
    }

    private void set(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, FLAGS);
        changes++;
    }

    private static BlockState cleared(BlockState state) {
        return state.getFluidState().createLegacyBlock();
    }

    private static boolean indestructible(BlockState state, BlockPos pos) {
        return state.getBlock().getExplosionResistance() >= INDESTRUCTIBLE || state.is(Blocks.BEDROCK)
                || state.is(BlockTags.WITHER_IMMUNE);
    }

    private static boolean isTerrain(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(BlockTags.NYLIUM) || state.is(BlockTags.SNOW) || state.is(BlockTags.ICE)
                || state.is(Tags.Blocks.ORES) || state.is(Tags.Blocks.SANDSTONE_BLOCKS)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY) || state.is(Blocks.FARMLAND)
                || state.is(Blocks.DIRT_PATH) || state.is(Blocks.BEDROCK)
                || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.SMOOTH_BASALT)
                || state.is(Blocks.COBBLED_DEEPSLATE)
                || isTerrainSlab(state);
    }

    private static boolean isTerrainSlab(BlockState state) {
        if (!(state.getBlock() instanceof SlabBlock)) {
            return false;
        }
        // Do not create our own BooleanProperty: BlockState lookup compares properties by identity,
        // so a separately created property would never match. Take the property from the block itself.
        if (!(state.getBlock().getStateDefinition().getProperty("generated") instanceof BooleanProperty generated)) {
            return false;
        }
        return state.getValue(generated);
    }

    private static int[] shellOffsets(int k) {
        IntList list = new IntList();
        for (int dy = -k; dy <= k; dy++) {
            for (int dx = -k; dx <= k; dx++) {
                int lo = k * k - dy * dy - dx * dx;
                int hi = (k + 1) * (k + 1) - dy * dy - dx * dx;
                if (hi <= 0) {
                    continue;
                }
                int zMin = lo <= 0 ? 0 : (int) Math.ceil(Math.sqrt(lo));
                int zMax = (int) Math.floor(Math.sqrt(hi - 1e-6));
                for (int dz = zMin; dz <= zMax; dz++) {
                    list.add(dx, dy, dz);
                    if (dz != 0) {
                        list.add(dx, dy, -dz);
                    }
                }
            }
        }
        return list.toArray();
    }

    private static int[] ringOffsets(int k) {
        IntList list = new IntList();
        for (int dx = -k; dx <= k; dx++) {
            int lo = k * k - dx * dx;
            int hi = (k + 1) * (k + 1) - dx * dx;
            int zMin = lo <= 0 ? 0 : (int) Math.ceil(Math.sqrt(lo));
            int zMax = (int) Math.floor(Math.sqrt(hi - 1e-6));
            for (int dz = zMin; dz <= zMax; dz++) {
                list.add(dx, dz);
                if (dz != 0) {
                    list.add(dx, -dz);
                }
            }
        }
        return list.toArray();
    }

    private static final class IntList {
        private int[] data = new int[256];
        private int size;

        void add(int... values) {
            if (size + values.length > data.length) {
                data = java.util.Arrays.copyOf(data, Math.max(data.length * 2, size + values.length));
            }
            System.arraycopy(values, 0, data, size, values.length);
            size += values.length;
        }

        int[] toArray() {
            return java.util.Arrays.copyOf(data, size);
        }
    }
}
