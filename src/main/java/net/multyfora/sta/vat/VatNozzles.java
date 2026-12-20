package net.multyfora.sta.vat;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

public final class VatNozzles {

    public record Spot(int lateral, int layer) {
    }

    public record Placed(Direction side, Spot spot) {
    }

    private final Map<Direction, Spot> output = new EnumMap<>(Direction.class);
    private final Map<Direction, Spot> input = new EnumMap<>(Direction.class);

    public boolean isEmpty() {
        return output.isEmpty() && input.isEmpty();
    }

    public void clear() {
        output.clear();
        input.clear();
    }

    private Map<Direction, Spot> moved(SteelVatStructure.Port port) {
        return port == SteelVatStructure.Port.OUTPUT ? output : input;
    }

    public static Spot defaultSpot(SteelVatStructure.Shape shape, SteelVatStructure.Port port) {
        return new Spot(0, port == SteelVatStructure.Port.OUTPUT ? shape.outputLayer() : shape.outputLayer() + 1);
    }

    public static int lateralLimit(SteelVatStructure.Shape shape) {
        return shape.bevel() == 0 ? shape.radius() : shape.radius() + 1 - shape.bevel();
    }

    public static boolean valid(SteelVatStructure.Shape shape, Spot spot) {
        return spot.layer() >= 1 && spot.layer() <= shape.height() - 1
                && Math.abs(spot.lateral()) <= lateralLimit(shape);
    }

    public Spot spot(SteelVatStructure.Shape shape, Direction side, SteelVatStructure.Port port) {
        Spot out = output.get(side);
        if (out == null || !valid(shape, out)) {
            out = defaultSpot(shape, SteelVatStructure.Port.OUTPUT);
        }
        if (port == SteelVatStructure.Port.OUTPUT) {
            return out;
        }
        Spot in = input.get(side);
        if (in == null || !valid(shape, in)) {
            in = defaultSpot(shape, SteelVatStructure.Port.INPUT);
        }
        if (in.equals(out)) {
            Spot fallback = defaultSpot(shape, SteelVatStructure.Port.INPUT);
            in = fallback.equals(out) ? defaultSpot(shape, SteelVatStructure.Port.OUTPUT) : fallback;
        }
        return in;
    }

    public static BlockPos position(SteelVatStructure.Shape shape, Direction side, Spot spot) {
        int reach = shape.radius() + 1;
        BlockPos face = shape.center().above(spot.layer()).relative(side, reach);
        return side.getAxis() == Direction.Axis.Z ? face.east(spot.lateral()) : face.south(spot.lateral());
    }

    @Nullable
    public static Placed placed(SteelVatStructure.Shape shape, BlockPos pos) {
        int dx = pos.getX() - shape.center().getX();
        int dz = pos.getZ() - shape.center().getZ();
        int layer = pos.getY() - shape.center().getY();
        int reach = shape.radius() + 1;
        Direction side;
        int lateral;
        if (Math.abs(dx) == reach) {
            side = dx > 0 ? Direction.EAST : Direction.WEST;
            lateral = dz;
        } else if (Math.abs(dz) == reach) {
            side = dz > 0 ? Direction.SOUTH : Direction.NORTH;
            lateral = dx;
        } else {
            return null;
        }
        Spot spot = new Spot(lateral, layer);
        return valid(shape, spot) ? new Placed(side, spot) : null;
    }

    public BlockPos at(SteelVatStructure.Shape shape, Direction side, SteelVatStructure.Port port) {
        return position(shape, side, spot(shape, side, port));
    }

    public List<BlockPos> ports(SteelVatStructure.Shape shape, SteelVatStructure.Port port) {
        if (port == SteelVatStructure.Port.NONE) {
            return List.of();
        }
        List<BlockPos> found = new ArrayList<>(4);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            found.add(at(shape, side, port));
        }
        return found;
    }

    public SteelVatStructure.Port portAt(SteelVatStructure.Shape shape, BlockPos pos) {
        Placed placed = placed(shape, pos);
        if (placed == null) {
            return SteelVatStructure.Port.NONE;
        }
        if (placed.spot().equals(spot(shape, placed.side(), SteelVatStructure.Port.OUTPUT))) {
            return SteelVatStructure.Port.OUTPUT;
        }
        return placed.spot().equals(spot(shape, placed.side(), SteelVatStructure.Port.INPUT))
                ? SteelVatStructure.Port.INPUT
                : SteelVatStructure.Port.NONE;
    }

    public boolean move(SteelVatStructure.Shape shape, BlockPos from, BlockPos to) {
        Placed source = placed(shape, from);
        Placed target = placed(shape, to);
        if (source == null || target == null || source.side() != target.side() || from.equals(to)) {
            return false;
        }
        SteelVatStructure.Port moving = portAt(shape, from);
        if (moving == SteelVatStructure.Port.NONE) {
            return false;
        }
        SteelVatStructure.Port other = moving == SteelVatStructure.Port.OUTPUT ? SteelVatStructure.Port.INPUT
                : SteelVatStructure.Port.OUTPUT;
        Direction side = source.side();
        Spot stays = spot(shape, side, other);
        moved(moving).put(side, target.spot());
        moved(other).put(side, stays.equals(target.spot()) ? source.spot() : stays);
        return true;
    }

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        for (SteelVatStructure.Port port : new SteelVatStructure.Port[] { SteelVatStructure.Port.OUTPUT,
                SteelVatStructure.Port.INPUT }) {
            moved(port).forEach((side, spot) -> tag.putIntArray(key(side, port),
                    new int[] { spot.lateral(), spot.layer() }));
        }
        return tag;
    }

    public void read(CompoundTag tag) {
        clear();
        for (SteelVatStructure.Port port : new SteelVatStructure.Port[] { SteelVatStructure.Port.OUTPUT,
                SteelVatStructure.Port.INPUT }) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int[] spot = tag.getIntArray(key(side, port));
                if (spot.length == 2) {
                    moved(port).put(side, new Spot(spot[0], spot[1]));
                }
            }
        }
    }

    private static String key(Direction side, SteelVatStructure.Port port) {
        return side.getSerializedName() + "_" + port.getSerializedName();
    }
}
