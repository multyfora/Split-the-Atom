package net.multyfora.sta.vat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.reactor.ControlRodBlock;
import net.multyfora.sta.reactor.MovingControlRods;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class SteelVatStructure {

    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 5;
    public static final int MIN_HEIGHT = 4;
    public static final int MAX_HEIGHT = 32;
    public static final TagKey<Block> INTERNALS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "vat_internals"));
    private static final int MAX_MEMBERS = 2 * footprintCount(MAX_RADIUS, 0)
            + (MAX_HEIGHT - 1) * wallCount(MAX_RADIUS, 0);

    private SteelVatStructure() {
    }

    public enum Port implements StringRepresentable {
        NONE, INPUT, OUTPUT, WINDOW;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Shape(BlockPos center, int radius, int bevel, int height, boolean closed) {

        public Shape(BlockPos center, int radius, int bevel, int height) {
            this(center, radius, bevel, height, false);
        }

        public int layers() {
            return closed ? height + 1 : height;
        }

        public boolean contains(BlockPos pos) {
            int dx = pos.getX() - center.getX();
            int dz = pos.getZ() - center.getZ();
            int layer = pos.getY() - center.getY();
            if (layer < 0 || layer >= layers() || !inFootprint(dx, dz)) {
                return false;
            }
            return layer == 0 || layer == height || isWall(dx, dz);
        }

        public boolean isInterior(int dx, int dz) {
            return SteelVatStructure.isInterior(dx, dz, radius, bevel);
        }

        public boolean inFootprint(int dx, int dz) {
            return SteelVatStructure.inFootprint(dx, dz, radius, bevel);
        }

        public boolean isWall(int dx, int dz) {
            return SteelVatStructure.isWall(dx, dz, radius, bevel);
        }

        public int width() {
            return 2 * radius + 3;
        }

        public int interiorBlocks() {
            return interiorCount(radius, bevel) * (height - 1);
        }

        public int outputLayer() {
            return (height - 2) / 2;
        }

        public Port portAt(BlockPos pos) {
            int dx = pos.getX() - center.getX();
            int dz = pos.getZ() - center.getZ();
            int layer = pos.getY() - center.getY();
            if (!isFlatMiddle(dx, dz, radius)) {
                return Port.NONE;
            }
            if (layer == outputLayer()) {
                return Port.OUTPUT;
            }
            return layer == outputLayer() + 1 ? Port.INPUT : Port.NONE;
        }

        public List<BlockPos> ports(Port port) {
            int layer = port == Port.OUTPUT ? outputLayer() : outputLayer() + 1;
            int reach = radius + 1;
            BlockPos level = center.above(layer);
            return port == Port.NONE ? List.of() : List.of(level.east(reach), level.west(reach),
                    level.south(reach), level.north(reach));
        }

        public Direction portFacing(BlockPos pos) {
            if (pos.getX() == center.getX()) {
                return pos.getZ() > center.getZ() ? Direction.SOUTH : Direction.NORTH;
            }
            return pos.getX() > center.getX() ? Direction.EAST : Direction.WEST;
        }

        public AABB bounds() {
            int reach = radius + 1;
            return new AABB(center.getX() - reach, center.getY(), center.getZ() - reach,
                    center.getX() + reach + 1, center.getY() + layers(), center.getZ() + reach + 1);
        }

        public double surfaceY(float fill) {
            return center.getY() + 1.0D + fill * (height - 1);
        }
    }

    public static boolean isInterior(int dx, int dz, int radius) {
        return isInterior(dx, dz, radius, radius);
    }

    public static boolean inFootprint(int dx, int dz, int radius) {
        return inFootprint(dx, dz, radius, radius);
    }

    public static boolean isWall(int dx, int dz, int radius) {
        return isWall(dx, dz, radius, radius);
    }

    public static boolean isInterior(int dx, int dz, int radius, int bevel) {
        return Math.max(Math.abs(dx), Math.abs(dz)) <= radius && Math.abs(dx) + Math.abs(dz) <= 2 * radius - bevel;
    }

    public static boolean inFootprint(int dx, int dz, int radius, int bevel) {
        return Math.max(Math.abs(dx), Math.abs(dz)) <= radius + 1
                && Math.abs(dx) + Math.abs(dz) <= 2 * radius + 2 - bevel;
    }

    public static boolean isWall(int dx, int dz, int radius, int bevel) {
        return inFootprint(dx, dz, radius, bevel) && !isInterior(dx, dz, radius, bevel);
    }

    static boolean isFlatMiddle(int dx, int dz, int radius) {
        return dx == 0 && Math.abs(dz) == radius + 1 || dz == 0 && Math.abs(dx) == radius + 1;
    }

    static int interiorCount(int radius, int bevel) {
        int count = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (isInterior(dx, dz, radius, bevel)) {
                    count++;
                }
            }
        }
        return count;
    }

    static int footprintCount(int radius, int bevel) {
        int count = 0;
        for (int dx = -radius - 1; dx <= radius + 1; dx++) {
            for (int dz = -radius - 1; dz <= radius + 1; dz++) {
                if (inFootprint(dx, dz, radius, bevel)) {
                    count++;
                }
            }
        }
        return count;
    }

    static int wallCount(int radius, int bevel) {
        return footprintCount(radius, bevel) - interiorCount(radius, bevel);
    }

    private static int bevelOf(Set<BlockPos> cells, BlockPos center, int radius, int y) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int z = center.getZ() - radius - 1;
        int reach = 0;
        while (reach <= radius && cells.contains(cursor.set(center.getX() + reach + 1, y, z))
                && cells.contains(cursor.set(center.getX() - reach - 1, y, z))) {
            reach++;
        }
        return cells.contains(cursor.set(center.getX(), y, z)) && reach >= 1 ? radius + 1 - reach : -1;
    }

    public static boolean isVat(Level level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof SteelVatBlock;
    }

    static void rebuild(Level level, BlockPos start) {
        if (level.isClientSide || !level.isLoaded(start) || !isVat(level, start)) {
            return;
        }

        Set<BlockPos> members = new HashSet<>();
        Deque<BlockPos> frontier = new ArrayDeque<>();
        members.add(start.immutable());
        frontier.add(start.immutable());
        boolean overflow = false;
        while (!frontier.isEmpty() && !overflow) {
            BlockPos pos = frontier.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (members.contains(next)) {
                    continue;
                }
                if (!level.isLoaded(next)) {
                    return;
                }
                if (!isVat(level, next)) {
                    continue;
                }
                members.add(next);
                frontier.add(next);
                if (members.size() > MAX_MEMBERS) {
                    overflow = true;
                    break;
                }
            }
        }

        Shape shape = overflow ? null : match(level, members);
        SteelVatBlockEntity controller = shape == null ? null : vatAt(level, shape.center());
        if (controller == null) {
            shape = null;
        }

        for (BlockPos pos : members) {
            SteelVatBlockEntity part = vatAt(level, pos);
            if (part != null) {
                part.assign(shape != null && shape.contains(pos) ? shape : null);
            }
        }
    }

    private static Shape match(Level level, Set<BlockPos> members) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : members) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        int width = maxX - minX + 1;
        int radius = (width - 3) / 2;
        if (maxZ - minZ + 1 != width || width % 2 == 0 || radius < MIN_RADIUS || radius > MAX_RADIUS) {
            return null;
        }
        BlockPos center = new BlockPos(minX + radius + 1, minY, minZ + radius + 1);
        int bevel = bevelOf(members, center, radius, minY);
        if (bevel < 0) {
            return null;
        }
        MovingControlRods moving = MovingControlRods.within(level,
                new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1));
        for (int top = Math.min(maxY, minY + MAX_HEIGHT); top >= minY + MIN_HEIGHT - 1; top--) {
            Shape sealed = new Shape(center, radius, bevel, top - minY, true);
            if (sealed.height() >= MIN_HEIGHT && fits(level, members, sealed, moving)) {
                return sealed;
            }
            Shape open = new Shape(center, radius, bevel, top - minY + 1, false);
            if (open.height() <= MAX_HEIGHT && fits(level, members, open, moving)) {
                return open;
            }
        }
        return null;
    }

    private static boolean fits(Level level, Set<BlockPos> members, Shape shape, MovingControlRods moving) {
        BlockPos center = shape.center();
        int radius = shape.radius();
        int lid = center.getY() + shape.height();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = center.getY(); y < center.getY() + shape.layers(); y++) {
            boolean solid = y == center.getY() || y == lid;
            for (int dx = -radius - 1; dx <= radius + 1; dx++) {
                for (int dz = -radius - 1; dz <= radius + 1; dz++) {
                    if (!shape.inFootprint(dx, dz)) {
                        continue;
                    }
                    cursor.set(center.getX() + dx, y, center.getZ() + dz);
                    boolean member = members.contains(cursor);
                    if (!shape.isInterior(dx, dz) || (solid && y == center.getY())) {
                        if (!member) {
                            return false;
                        }
                    } else if (!solid) {
                        if (member || !isOpen(level.getBlockState(cursor))) {
                            return false;
                        }
                    } else if (!member && !(level.getBlockState(cursor).getBlock() instanceof ControlRodBlock)
                            && !moving.plugs(cursor)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static boolean isOpen(BlockState state) {
        return state.isAir() || state.is(INTERNALS);
    }

    static Layer layerAt(Level level, BlockPos pos) {
        int limit = footprintCount(MAX_RADIUS, 0);
        Set<BlockPos> cells = new HashSet<>();
        Deque<BlockPos> frontier = new ArrayDeque<>();
        cells.add(pos.immutable());
        frontier.add(pos.immutable());
        while (!frontier.isEmpty()) {
            BlockPos cell = frontier.poll();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = cell.relative(direction);
                if (!cells.contains(next) && isVat(level, next)) {
                    if (cells.size() >= limit) {
                        return null;
                    }
                    cells.add(next);
                    frontier.add(next);
                }
            }
        }

        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos cell : cells) {
            minX = Math.min(minX, cell.getX());
            minZ = Math.min(minZ, cell.getZ());
            maxX = Math.max(maxX, cell.getX());
            maxZ = Math.max(maxZ, cell.getZ());
        }
        int width = maxX - minX + 1;
        int radius = (width - 3) / 2;
        if (maxZ - minZ + 1 != width || width % 2 == 0 || radius < MIN_RADIUS || radius > MAX_RADIUS) {
            return null;
        }

        BlockPos center = new BlockPos(minX + radius + 1, pos.getY(), minZ + radius + 1);
        int bevel = bevelOf(cells, center, radius, pos.getY());
        if (bevel < 0) {
            return null;
        }
        boolean full = cells.size() == footprintCount(radius, bevel);
        if (!full && cells.size() != wallCount(radius, bevel)) {
            return null;
        }
        for (BlockPos cell : cells) {
            int dx = cell.getX() - center.getX();
            int dz = cell.getZ() - center.getZ();
            if (full ? !inFootprint(dx, dz, radius, bevel) : !isWall(dx, dz, radius, bevel)) {
                return null;
            }
        }
        return new Layer(center, radius, bevel, full);
    }

    record Layer(BlockPos center, int radius, int bevel, boolean full) {
    }

    static SteelVatBlockEntity vatAt(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SteelVatBlockEntity vat ? vat : null;
    }
}
