package net.multyfora.sta.reactor;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.ContraptionHandler;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MovingControlRods {

    public static final MovingControlRods NONE = new MovingControlRods(Map.of());

    public static final double PLUGGED = 0.99D;

    private final Map<BlockPos, Double> cover;

    private MovingControlRods(Map<BlockPos, Double> cover) {
        this.cover = cover;
    }

    public static MovingControlRods within(Level level, AABB area) {
        Map<BlockPos, Double> cover = new HashMap<>();
        for (WeakReference<AbstractContraptionEntity> reference : ContraptionHandler.loadedContraptions.get(level)
                .values()) {
            AbstractContraptionEntity entity = reference.get();
            if (entity == null || !entity.isAlive() || !entity.getBoundingBox().intersects(area.inflate(1.0D))) {
                continue;
            }
            Contraption contraption = entity.getContraption();
            if (contraption == null) {
                continue;
            }
            for (Map.Entry<BlockPos, StructureBlockInfo> block : contraption.getBlocks().entrySet()) {
                if (block.getValue().state().getBlock() instanceof ControlRodBlock) {
                    Vec3 centre = entity.toGlobalVector(Vec3.atCenterOf(block.getKey()), 1.0F);
                    spread(cover, centre.subtract(0.5D, 0.5D, 0.5D));
                }
            }
        }
        return cover.isEmpty() ? NONE : new MovingControlRods(cover);
    }

    private static void spread(Map<BlockPos, Double> cover, Vec3 corner) {
        int x = Mth.floor(corner.x);
        int y = Mth.floor(corner.y);
        int z = Mth.floor(corner.z);
        for (int dx = 0; dx <= 1; dx++) {
            for (int dy = 0; dy <= 1; dy++) {
                for (int dz = 0; dz <= 1; dz++) {
                    double share = overlap(corner.x, x + dx) * overlap(corner.y, y + dy) * overlap(corner.z, z + dz);
                    if (share > 1.0E-3D) {
                        cover.merge(new BlockPos(x + dx, y + dy, z + dz), share, Double::sum);
                    }
                }
            }
        }
    }

    private static double overlap(double start, int cell) {
        return Mth.clamp(Math.min(start + 1.0D, cell + 1.0D) - Math.max(start, cell), 0.0D, 1.0D);
    }

    public double at(BlockPos pos) {
        return Math.min(1.0D, cover.getOrDefault(pos, 0.0D));
    }

    public boolean plugs(BlockPos pos) {
        return at(pos) >= PLUGGED;
    }
}
