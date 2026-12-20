package net.multyfora.sta.reactor;

import java.util.Locale;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.vat.SteelVatBlockEntity;
import net.multyfora.sta.vat.SteelVatStructure;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder(SplittheAtom.MODID)
public class ControlRodDriveTest {

    private static final BlockPos CENTER = new BlockPos(7, 2, 7);
    private static final int ROD_DX = 1;
    private static final int LID = 4;
    private static final int STROKE = 3;
    private static final int EXTEND = -64;

    @GameTest(template = "empty16x32x16", timeoutTicks = 900)
    public static void aPistonDrivesRodsThroughASealedLid(GameTestHelper helper) {
        build(helper);
        for (int y = 1; y < LID; y++) {
            helper.setBlock(CENTER.offset(0, y, 0), SplittheAtom.FUEL_ROD.get());
        }
        for (int y = LID; y <= LID + STROKE; y++) {
            helper.setBlock(rod(y), SplittheAtom.CONTROL_ROD.get());
        }
        BlockPos piston = rod(LID + STROKE + 1);
        helper.setBlock(piston, AllBlocks.STICKY_MECHANICAL_PISTON.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
        for (int i = 1; i <= STROKE; i++) {
            helper.setBlock(piston.above(i), AllBlocks.PISTON_EXTENSION_POLE.getDefaultState()
                    .setValue(BlockStateProperties.FACING, Direction.DOWN));
        }
        BlockPos motor = piston.east();
        helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.WEST));
        drive(helper, motor, 0);

        double full = 3.0D * ReactorTuning.ROD_POWER;
        double inserted = full * (1.0D - ReactorTuning.CONTROL_ABSORPTION_SIDE);
        int[] phase = { 0 };
        boolean[] moved = { false };
        double[] lowestWithdrawing = { Double.MAX_VALUE };
        double[] highestWithdrawing = { 0.0D };

        helper.runAfterDelay(5L, () -> controller(helper).getTank()
                .fill(new FluidStack(Fluids.WATER, full()), FluidAction.EXECUTE));
        helper.runAfterDelay(45L, () -> {
            SteelVatBlockEntity vat = controller(helper);
            helper.assertTrue(vat.isSealed(), "a control rod in the lid's hole should seal it like the rest");
            helper.assertTrue(near(vat.getCore().power(), full),
                    "pulled out, the rods shouldn't touch the core, expected " + full + " got " + power(vat));
            phase[0] = 1;
            drive(helper, motor, EXTEND);
        });

        helper.onEachTick(() -> {
            SteelVatBlockEntity vat = controller(helper);
            if (vat == null) {
                return;
            }
            vat.charge(HeatTuning.TANK_MAX_PRESSURE);
            if (phase[0] == 0) {
                return;
            }
            helper.assertTrue(vat.isSealed(), "the vat came unsealed in phase " + phase[0]);
            helper.assertTrue(vat.getPressure() >= HeatTuning.TANK_MAX_PRESSURE - 1.0D,
                    "and lost its pressure in phase " + phase[0] + ", it is at " + vat.getPressure() + " kPa");
            boolean moving = !helper.getLevel().getEntitiesOfClass(AbstractContraptionEntity.class,
                    vat.getShape().bounds()).isEmpty();
            moved[0] |= moving;

            if (phase[0] == 1 && !moving && moved[0] && columnAt(helper, 1)) {
                phase[0] = 2;
                helper.runAfterDelay(ReactorTuning.SCAN_INTERVAL + 5L, () -> {
                    helper.assertTrue(near(vat.getCore().power(), inserted), "pushed all the way in, the rods "
                            + "should take half, expected " + inserted + " got " + power(vat));
                    moved[0] = false;
                    phase[0] = 3;
                    drive(helper, motor, -EXTEND);
                });
            } else if (phase[0] == 3 && moving) {
                lowestWithdrawing[0] = Math.min(lowestWithdrawing[0], vat.getCore().power());
                highestWithdrawing[0] = Math.max(highestWithdrawing[0], vat.getCore().power());
            } else if (phase[0] == 3 && !moving && moved[0] && columnAt(helper, LID)) {
                phase[0] = 4;
                helper.assertTrue(lowestWithdrawing[0] < full - 1.0D, "the core shouldn't surge to full power the "
                        + "moment the piston lifts its rods, it never read below " + lowestWithdrawing[0]);
                helper.assertTrue(highestWithdrawing[0] > lowestWithdrawing[0] + 1.0D,
                        "and should climb as they come out, it only read " + lowestWithdrawing[0] + " to "
                                + highestWithdrawing[0]);
                helper.runAfterDelay(ReactorTuning.SCAN_INTERVAL + 5L, () -> {
                    helper.assertTrue(near(vat.getCore().power(), full),
                            "pulled back out, the core is back to full, expected " + full + " got " + power(vat));
                    for (int y = 1; y < LID; y++) {
                        helper.setBlock(CENTER.offset(0, y, 0), Blocks.AIR);
                    }
                    helper.succeed();
                });
            }
        });
    }

    @GameTest(template = "empty16x32x16", timeoutTicks = 1200)
    public static void rodsSlideThroughAGuideWithoutBreakingTheSeal(GameTestHelper helper) {
        int stroke = 4;
        build(helper);
        helper.setBlock(rod(LID), SplittheAtom.CONTROL_ROD_GUIDE.get());
        for (int y = 1; y < LID; y++) {
            helper.setBlock(CENTER.offset(0, y, 0), SplittheAtom.FUEL_ROD.get());
        }
        for (int y = LID + 1; y <= LID + stroke; y++) {
            helper.setBlock(rod(y), SplittheAtom.CONTROL_ROD.get());
        }
        BlockPos piston = rod(LID + stroke + 1);
        helper.setBlock(piston, AllBlocks.STICKY_MECHANICAL_PISTON.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
        for (int i = 1; i <= stroke; i++) {
            helper.setBlock(piston.above(i), AllBlocks.PISTON_EXTENSION_POLE.getDefaultState()
                    .setValue(BlockStateProperties.FACING, Direction.DOWN));
        }
        BlockPos motor = piston.east();
        helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.WEST));
        drive(helper, motor, 0);

        double full = 3.0D * ReactorTuning.ROD_POWER;
        double inserted = full * (1.0D - ReactorTuning.CONTROL_ABSORPTION_SIDE);
        int[] phase = { 0 };
        boolean[] moved = { false };

        helper.runAfterDelay(5L, () -> controller(helper).getTank()
                .fill(new FluidStack(Fluids.WATER, full()), FluidAction.EXECUTE));
        helper.runAfterDelay(45L, () -> {
            SteelVatBlockEntity vat = controller(helper);
            helper.assertTrue(vat.isSealed(), "an empty guide should seal the lid");
            helper.assertTrue(near(vat.getCore().power(), full),
                    "with the rods above the lid the core runs free, expected " + full + " got " + power(vat));
            phase[0] = 1;
            drive(helper, motor, EXTEND);
        });

        helper.onEachTick(() -> {
            SteelVatBlockEntity vat = controller(helper);
            if (vat == null) {
                return;
            }
            vat.charge(HeatTuning.TANK_MAX_PRESSURE);
            if (phase[0] == 0 || phase[0] == 4) {
                return;
            }
            helper.assertTrue(vat.isSealed(), "the vat came unsealed in phase " + phase[0]);
            helper.assertTrue(vat.getPressure() >= HeatTuning.TANK_MAX_PRESSURE - 1.0D,
                    "and lost its pressure in phase " + phase[0] + ", it is at " + vat.getPressure() + " kPa");
            boolean moving = !helper.getLevel().getEntitiesOfClass(AbstractContraptionEntity.class,
                    vat.getShape().bounds().expandTowards(0, stroke + 2, 0)).isEmpty();
            moved[0] |= moving;

            if (phase[0] == 1 && !moving && moved[0]) {
                phase[0] = 2;
                for (int y = 1; y < LID; y++) {
                    helper.assertBlockPresent(SplittheAtom.CONTROL_ROD.get(), rod(y));
                }
                helper.assertTrue(ControlRodGuideBlock.holdsRod(helper.getBlockState(rod(LID))),
                        "the rod passing through the lid should sit in the guide");
                helper.assertBlockPresent(SplittheAtom.CONTROL_ROD_GUIDE.get(), rod(LID));
                helper.runAfterDelay(ReactorTuning.SCAN_INTERVAL + 5L, () -> {
                    helper.assertTrue(near(vat.getCore().power(), inserted), "pushed through the guide, the rods "
                            + "should take their share, expected " + inserted + " got " + power(vat));
                    moved[0] = false;
                    phase[0] = 3;
                    drive(helper, motor, -EXTEND);
                });
            } else if (phase[0] == 3 && !moving && moved[0]) {
                phase[0] = 4;
                helper.assertBlockPresent(SplittheAtom.CONTROL_ROD_GUIDE.get(), rod(LID));
                helper.assertTrue(!ControlRodGuideBlock.holdsRod(helper.getBlockState(rod(LID))),
                        "drawn back out, the guide should be empty again");
                for (int y = LID + 1; y <= LID + stroke; y++) {
                    helper.assertBlockPresent(SplittheAtom.CONTROL_ROD.get(), rod(y));
                }
                helper.assertTrue(vat.isSealed(), "and the lid should still be sealed");
                helper.runAfterDelay(ReactorTuning.SCAN_INTERVAL + 5L, () -> {
                    helper.assertTrue(near(vat.getCore().power(), full),
                            "pulled back out, the core is back to full, expected " + full + " got " + power(vat));
                    for (int y = 1; y < LID; y++) {
                        helper.setBlock(CENTER.offset(0, y, 0), Blocks.AIR);
                    }
                    helper.succeed();
                });
            }
        });
    }

    @GameTest(template = "empty16x32x16", timeoutTicks = 900)
    public static void aLongRodColumnStillCountsWhileItsContraptionIsFarAway(GameTestHelper helper) {
        build(helper);
        for (int y = 1; y < LID; y++) {
            helper.setBlock(CENTER.offset(0, y, 0), SplittheAtom.FUEL_ROD.get());
        }
        int top = LID + 22;
        for (int y = LID; y <= top; y++) {
            helper.setBlock(rod(y), SplittheAtom.CONTROL_ROD.get());
        }
        BlockPos piston = rod(top + 1);
        helper.setBlock(piston, AllBlocks.STICKY_MECHANICAL_PISTON.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
        for (int i = 1; i <= STROKE; i++) {
            helper.setBlock(piston.above(i), AllBlocks.PISTON_EXTENSION_POLE.getDefaultState()
                    .setValue(BlockStateProperties.FACING, Direction.DOWN));
        }
        BlockPos motor = piston.east();
        helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.WEST));
        drive(helper, motor, 0);

        double full = 3.0D * ReactorTuning.ROD_POWER;
        boolean[] started = { false };
        int[] seen = { 0 };
        double[] lowest = { Double.MAX_VALUE };

        helper.runAfterDelay(5L, () -> controller(helper).getTank()
                .fill(new FluidStack(Fluids.WATER, full()), FluidAction.EXECUTE));
        helper.runAfterDelay(45L, () -> {
            helper.assertTrue(controller(helper).isSealed(), "the rod column should seal the lid's hole");
            started[0] = true;
            drive(helper, motor, EXTEND / 4);
        });

        helper.onEachTick(() -> {
            SteelVatBlockEntity vat = controller(helper);
            if (vat == null || !started[0]) {
                return;
            }
            vat.charge(HeatTuning.TANK_MAX_PRESSURE);
            boolean moving = !helper.getLevel().getEntitiesOfClass(AbstractContraptionEntity.class,
                    new AABB(helper.absolutePos(CENTER)).inflate(4.0D, 32.0D, 4.0D)).isEmpty();
            if (!moving) {
                return;
            }
            seen[0]++;
            helper.assertTrue(vat.isSealed(), "the vat came unsealed while its rods rode a far-anchored contraption");
            if (seen[0] > ReactorTuning.SCAN_INTERVAL + 5) {
                lowest[0] = Math.min(lowest[0], vat.getCore().power());
            }
        });

        helper.runAfterDelay(400L, () -> {
            helper.assertTrue(seen[0] > ReactorTuning.SCAN_INTERVAL + 5, "the piston never moved the rods");
            helper.assertTrue(lowest[0] < full - 1.0D,
                    "the moving rods should hold the core down, it never read below " + lowest[0]);
            for (int y = 1; y < LID; y++) {
                helper.setBlock(CENTER.offset(0, y, 0), Blocks.AIR);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16", timeoutTicks = 200)
    public static void aFormedVatWontRideAContraption(GameTestHelper helper) {
        build(helper);
        helper.setBlock(rod(LID), SplittheAtom.CONTROL_ROD.get());
        for (int y = 1; y < LID; y++) {
            helper.setBlock(rod(y), SplittheAtom.CONTROL_ROD.get());
        }
        BlockPos piston = rod(LID + 1);
        helper.setBlock(piston, AllBlocks.MECHANICAL_PISTON.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true));
        helper.setBlock(piston.above(), AllBlocks.PISTON_EXTENSION_POLE.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN));
        BlockPos motor = piston.east();
        helper.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(CreativeMotorBlock.FACING, Direction.WEST));
        drive(helper, motor, 0);
        helper.runAfterDelay(10L, () -> drive(helper, motor, EXTEND));

        helper.runAfterDelay(120L, () -> {
            helper.assertTrue(controller(helper).isController() && controller(helper).isSealed(),
                    "the vat should still stand sealed");
            for (int y = 1; y <= LID; y++) {
                helper.assertBlockPresent(SplittheAtom.CONTROL_ROD.get(), rod(y));
            }
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(AbstractContraptionEntity.class,
                    controller(helper).getShape().bounds()).isEmpty(), "and the piston stalled, not moved it");
            helper.succeed();
        });
    }

    private static boolean columnAt(GameTestHelper helper, int bottom) {
        for (int y = bottom; y <= bottom + STROKE; y++) {
            if (!(helper.getBlockState(rod(y)).getBlock() instanceof ControlRodBlock)) {
                return false;
            }
        }
        return true;
    }

    private static void drive(GameTestHelper helper, BlockPos motor, int rpm) {
        if (helper.getBlockEntity(motor) instanceof CreativeMotorBlockEntity creative) {
            creative.generatedSpeed.setValue(rpm);
        }
    }

    private static boolean near(double power, double expected) {
        return Math.abs(power - expected) < Math.max(1.0D, expected * 1.0E-3D);
    }

    private static String power(SteelVatBlockEntity vat) {
        return String.format(Locale.ROOT, "%.1f", vat.getCore().power());
    }

    private static BlockPos rod(int y) {
        return CENTER.offset(ROD_DX, y, 0);
    }

    private static SteelVatBlockEntity controller(GameTestHelper helper) {
        return helper.getBlockEntity(CENTER) instanceof SteelVatBlockEntity vat ? vat : null;
    }

    private static int full() {
        return 15 * FluidTankBlockEntity.getCapacityMultiplier();
    }

    private static void build(GameTestHelper helper) {
        int radius = 1;
        for (int y = 0; y <= LID; y++) {
            for (int dx = -radius - 1; dx <= radius + 1; dx++) {
                for (int dz = -radius - 1; dz <= radius + 1; dz++) {
                    boolean part = y == 0 || y == LID ? SteelVatStructure.inFootprint(dx, dz, radius)
                            : SteelVatStructure.isWall(dx, dz, radius);
                    if (!part || (y == LID && dx == ROD_DX && dz == 0)) {
                        continue;
                    }
                    helper.setBlock(CENTER.offset(dx, y, dz), y == LID
                            ? SplittheAtom.REACTOR_GLASS_CASING.get() : SplittheAtom.STEEL_VAT.get());
                }
            }
        }
    }
}
