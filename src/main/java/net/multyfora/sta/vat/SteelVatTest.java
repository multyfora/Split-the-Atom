package net.multyfora.sta.vat;

import net.multyfora.sta.SplittheAtom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;

@GameTestHolder(SplittheAtom.MODID)
public class SteelVatTest {

    private static final BlockPos CENTER = new BlockPos(7, 2, 7);

    @GameTest(template = "empty16x32x16")
    public static void smallDiamondFormsAndFillsThroughItsPorts(GameTestHelper helper) {
        build(helper, CENTER, 1, 4);
        BlockPos input = CENTER.offset(-2, 2, 0);
        BlockPos output = CENTER.offset(0, 1, 2);

        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity wall = vatAt(helper, CENTER.offset(1, 3, -1));
            helper.assertTrue(wall != null && wall.isFormed(), "a radius 1 diamond four high should form");
            SteelVatBlockEntity controller = wall.getControllerBE();
            helper.assertTrue(controller != null && controller.getBlockPos().equals(helper.absolutePos(CENTER)),
                    "the floor's centre should lead, got " + (controller == null ? null : controller.getBlockPos()));
            int capacity = 5 * 3 * FluidTankBlockEntity.getCapacityMultiplier();
            helper.assertTrue(controller.getTank().getCapacity() == capacity,
                    "capacity should be the five-block cross three high, expected " + capacity + " got "
                            + controller.getTank().getCapacity());

            helper.assertTrue(handlerAt(helper, CENTER.offset(-2, 3, 0)) == null,
                    "a plain wall block should not expose the vat's fluid");
            IFluidHandler in = handlerAt(helper, input);
            helper.assertTrue(in != null, "the upper middle of a side should be an input");
            int filled = in.fill(new FluidStack(Fluids.WATER, 5000), FluidAction.EXECUTE);
            helper.assertTrue(filled == 5000, "the input should take the water, took " + filled);
            helper.assertTrue(in.drain(1000, FluidAction.SIMULATE).isEmpty(), "the input should not drain");

            IFluidHandler out = handlerAt(helper, output);
            helper.assertTrue(out != null, "the lower middle of a side should be an output");
            helper.assertTrue(out.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.SIMULATE) == 0,
                    "the output should not fill");
            helper.assertTrue(out.drain(2000, FluidAction.EXECUTE).getAmount() == 2000,
                    "the output should let water out");
            helper.assertTrue(controller.getTank().getFluidAmount() == 3000,
                    "the controller should hold what is left, reading " + controller.getTank().getFluidAmount());
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void portsSitInTheMiddleOfEverySide(GameTestHelper helper) {
        build(helper, CENTER, 3, 6);

        helper.runAfterDelay(5L, () -> {
            helper.assertTrue(vatAt(helper, CENTER).isController(), "a radius 3 diamond six high should form");
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos middle = CENTER.relative(side, 4);
                helper.assertTrue(vatAt(helper, middle.above(2)).getPort() == SteelVatStructure.Port.OUTPUT,
                        "the " + side + " side should have its output two up");
                helper.assertTrue(vatAt(helper, middle.above(3)).getPort() == SteelVatStructure.Port.INPUT,
                        "the " + side + " side should have its input three up");
                helper.assertTrue(vatAt(helper, middle.above(4)).getPort() == SteelVatStructure.Port.NONE
                        && vatAt(helper, middle.relative(side.getClockWise()).above(3)).getPort()
                                == SteelVatStructure.Port.NONE,
                        "nothing else on the " + side + " side should be a port");
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void wrenchMovesNozzlesAlongTheirFace(GameTestHelper helper) {
        build(helper, CENTER, 2, 0, 6);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                helper.setBlock(CENTER.offset(dx, 6, dz), SplittheAtom.STEEL_VAT.get().defaultBlockState());
            }
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.simibubi.create.AllItems.WRENCH.get()));
        BlockPos middle = CENTER.relative(Direction.WEST, 3);
        BlockPos output = middle.above(2);
        BlockPos input = middle.above(3);
        BlockPos moved = middle.above(5).south(2);

        helper.runAfterDelay(5L, () -> {
            helper.assertTrue(vatAt(helper, CENTER).isController(), "a closed square vat should form");
            helper.assertTrue(part(helper, CENTER.offset(1, 6, 1)) == SteelVatStructure.Part.LID
                    && part(helper, CENTER.offset(1, 0, 1)) == SteelVatStructure.Part.FLOOR
                    && part(helper, middle.above(1)) == SteelVatStructure.Part.WALL,
                    "the lid, floor and walls should each know which they are");

            wrench(helper, player, output);
            helper.assertTrue(NozzleWrench.selected(helper.getLevel(), player) != null,
                    "wrenching a nozzle should pick it up");
            wrench(helper, player, CENTER.relative(Direction.NORTH, 3).above(4));
            helper.assertTrue(vatAt(helper, output).getPort() == SteelVatStructure.Port.OUTPUT,
                    "another face should not take the nozzle");

            wrench(helper, player, output);
            wrench(helper, player, moved);
            helper.assertTrue(vatAt(helper, moved).getPort() == SteelVatStructure.Port.OUTPUT
                    && helper.getBlockState(moved).getValue(SteelVatBlock.FACING) == Direction.WEST,
                    "the output should move to the clicked block on its face and face out");
            helper.assertTrue(vatAt(helper, output).getPort() == SteelVatStructure.Port.NONE
                    && helper.getBlockState(output).getValue(SteelVatBlock.PORT) == SteelVatStructure.Port.NONE,
                    "and leave its old block plain");
            helper.assertTrue(vatAt(helper, input).getPort() == SteelVatStructure.Port.INPUT
                    && vatAt(helper, CENTER.relative(Direction.EAST, 3).above(2)).getPort()
                            == SteelVatStructure.Port.OUTPUT,
                    "the input and the other faces should stay put");

            wrench(helper, player, input);
            wrench(helper, player, moved);
            helper.assertTrue(vatAt(helper, moved).getPort() == SteelVatStructure.Port.INPUT
                    && vatAt(helper, input).getPort() == SteelVatStructure.Port.OUTPUT,
                    "moving a nozzle onto the other one should swap them");
            helper.succeed();
        });
    }

    private static void wrench(GameTestHelper helper, Player player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        UseOnContext context = new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND,
                player.getMainHandItem(), new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        NozzleWrench.use(helper.getLevel().getBlockState(pos), context);
    }

    private static SteelVatStructure.Part part(GameTestHelper helper, BlockPos relative) {
        return helper.getBlockState(relative).getValue(SteelVatBlock.PART);
    }

    @GameTest(template = "empty16x32x16")
    public static void largestDiamondForms(GameTestHelper helper) {
        build(helper, CENTER, 5, 6);

        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity center = vatAt(helper, CENTER);
            helper.assertTrue(center != null && center.isController(), "a radius 5 diamond should form");
            helper.assertTrue(center.getRadius() == 5 && center.getHeight() == 6,
                    "and know its size, reading radius " + center.getRadius() + " height " + center.getHeight());
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void diamondsOutsideTheSizeLimitsStayLoose(GameTestHelper helper) {
        build(helper, CENTER, 1, 3);
        BlockPos tooWide = CENTER.above(6);
        build(helper, tooWide, 6, 4);

        helper.runAfterDelay(5L, () -> {
            helper.assertTrue(!vatAt(helper, CENTER).isFormed(), "three high is too short for both ports");
            helper.assertTrue(!vatAt(helper, tooWide).isFormed(), "radius 6 is above the maximum");
            helper.assertTrue(handlerAt(helper, CENTER.offset(-2, 1, 0)) == null,
                    "a loose block should not hold fluid");
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void everyBevelFromDiamondToSquareForms(GameTestHelper helper) {
        int[] interiors = { 49, 45, 37, 25 };
        for (int bevel = 0; bevel <= 3; bevel++) {
            build(helper, CENTER.above(5 * bevel), 3, bevel, 4);
        }

        helper.runAfterDelay(5L, () -> {
            for (int bevel = 0; bevel <= 3; bevel++) {
                BlockPos floor = CENTER.above(5 * bevel);
                SteelVatBlockEntity controller = vatAt(helper, floor);
                helper.assertTrue(controller != null && controller.isController(),
                        "a radius 3 vat with bevel " + bevel + " should form");
                helper.assertTrue(controller.getRadius() == 3 && controller.getBevel() == bevel,
                        "and read its shape back, radius " + controller.getRadius() + " bevel "
                                + controller.getBevel() + " for bevel " + bevel);
                int capacity = interiors[bevel] * 3 * FluidTankBlockEntity.getCapacityMultiplier();
                helper.assertTrue(controller.getTank().getCapacity() == capacity,
                        "bevel " + bevel + " should hold " + capacity + " got " + controller.getTank().getCapacity());
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos middle = floor.relative(side, 4);
                    helper.assertTrue(handlerAt(helper, middle.above(1)) != null
                                    && handlerAt(helper, middle.above(2)) != null,
                            "bevel " + bevel + " should have both ports on its " + side + " side");
                }
            }
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void squareCupForms(GameTestHelper helper) {
        BlockPos corner = CENTER.offset(-2, 0, -2);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 5; x++) {
                for (int z = 0; z < 5; z++) {
                    boolean rim = x == 0 || z == 0 || x == 4 || z == 4;
                    if (y == 0 || rim) {
                        helper.setBlock(corner.offset(x, y, z), SplittheAtom.STEEL_VAT.get().defaultBlockState());
                    }
                }
            }
        }

        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity controller = vatAt(helper, CENTER);
            helper.assertTrue(controller != null && controller.isController() && controller.getBevel() == 0,
                    "a plain square cup is a vat with no bevel");
            helper.assertTrue(controller.getTank().getCapacity() == 9 * 3 * FluidTankBlockEntity.getCapacityMultiplier(),
                    "holding its three by three inside, got " + controller.getTank().getCapacity());
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void wallsMustKeepTheFloorsBevel(GameTestHelper helper) {
        build(helper, CENTER, 3, 3, 5);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                BlockPos ring = CENTER.offset(dx, 2, dz);
                boolean wall = SteelVatStructure.isWall(dx, dz, 3, 2);
                helper.setBlock(ring, wall ? SplittheAtom.STEEL_VAT.get().defaultBlockState()
                        : Blocks.AIR.defaultBlockState());
            }
        }

        helper.runAfterDelay(5L, () -> {
            helper.assertTrue(!vatAt(helper, CENTER).isFormed(),
                    "a ring with a different bevel from the floor should not form");
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void filledInteriorDoesNotForm(GameTestHelper helper) {
        build(helper, CENTER, 2, 4);
        BlockPos inside = CENTER.offset(1, 1, -1);
        helper.setBlock(inside, SplittheAtom.STEEL_VAT.get().defaultBlockState());

        helper.runAfterDelay(5L, () -> {
            helper.assertTrue(!vatAt(helper, CENTER).isFormed(), "a diamond with a pillar on its floor is not hollow");
            helper.setBlock(inside, Blocks.AIR.defaultBlockState());
            helper.runAfterDelay(5L, () -> {
                helper.assertTrue(vatAt(helper, CENTER).isFormed(), "taking the pillar out should form it");
                helper.setBlock(inside, Blocks.STONE.defaultBlockState());
                helper.runAfterDelay(30L, () -> {
                    helper.assertTrue(!vatAt(helper, CENTER).isFormed(),
                            "a foreign block dropped inside should unform it on the next check");
                    helper.setBlock(inside, Blocks.AIR.defaultBlockState());
                    helper.runAfterDelay(30L, () -> {
                        helper.assertTrue(vatAt(helper, CENTER).isFormed(),
                                "clearing it out again should let the floor re-form it");
                        helper.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void breakingTheWallSpillsTheFluid(GameTestHelper helper) {
        build(helper, CENTER, 2, 4);
        BlockPos step = CENTER.offset(-2, 2, -1);

        helper.runAfterDelay(5L, () -> {
            IFluidHandler handler = handlerAt(helper, CENTER.offset(-3, 2, 0));
            helper.assertTrue(handler != null, "the vat should form first");
            handler.fill(new FluidStack(Fluids.WATER, 7000), FluidAction.EXECUTE);

            helper.setBlock(step, Blocks.AIR.defaultBlockState());
            helper.runAfterDelay(5L, () -> {
                helper.assertTrue(!vatAt(helper, CENTER).isFormed(), "a gap in the diagonal should unform the vat");
                helper.assertTrue(handlerAt(helper, CENTER.offset(-3, 2, 0)) == null,
                        "and stop exposing its fluid");
                helper.assertTrue(vatAt(helper, CENTER).getTank().isEmpty(), "and lose what it held");

                helper.setBlock(step, SplittheAtom.STEEL_VAT.get().defaultBlockState());
                helper.runAfterDelay(5L, () -> {
                    SteelVatBlockEntity controller = vatAt(helper, CENTER);
                    helper.assertTrue(controller.isController(), "patching the wall should re-form it");
                    helper.assertTrue(controller.getTank().isEmpty(),
                            "the water should have spilled when the wall broke, reading "
                                    + controller.getTank().getFluidAmount());
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void aHoleHighUpLeavesAShorterVat(GameTestHelper helper) {
        build(helper, CENTER, 1, 6);
        BlockPos hole = CENTER.offset(2, 4, 0);

        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity controller = vatAt(helper, CENTER);
            helper.assertTrue(controller.isController() && controller.getHeight() == 6, "the six high vat should form");
            controller.getTank().fill(new FluidStack(Fluids.WATER, controller.getTank().getCapacity()),
                    FluidAction.EXECUTE);

            helper.setBlock(hole, Blocks.AIR.defaultBlockState());
            helper.runAfterDelay(5L, () -> {
                int shorter = 5 * 3 * FluidTankBlockEntity.getCapacityMultiplier();
                helper.assertTrue(controller.isController() && controller.getHeight() == 4,
                        "a hole in the fifth layer should leave a vat four high, it is " + controller.getHeight());
                helper.assertTrue(controller.getTank().getCapacity() == shorter,
                        "holding only what fits below the hole, " + controller.getTank().getCapacity() + " mB");
                helper.assertTrue(controller.getTank().getFluidAmount() == shorter,
                        "so the water drops to the new top, it holds " + controller.getTank().getFluidAmount() + " mB");
                helper.assertTrue(!vatAt(helper, CENTER.offset(-2, 4, 0)).isFormed()
                                && !vatAt(helper, CENTER.offset(-2, 5, 0)).isFormed(),
                        "and the walls left standing above the hole are no longer part of it");

                helper.setBlock(hole, SplittheAtom.STEEL_VAT.get().defaultBlockState());
                helper.runAfterDelay(5L, () -> {
                    helper.assertTrue(controller.getHeight() == 6, "patching the hole should restore the full vat");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void placingOnAFloorBuildsTheWallRing(GameTestHelper helper) {
        build(helper, CENTER, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(SplittheAtom.STEEL_VAT_ITEM.get(), 64);

        placeOnTop(helper, player, stack, CENTER.offset(2, 0, 0));
        helper.assertTrue(stack.getCount() == 64 - 16, "a radius 1 ring is 16 blocks, " + stack.getCount() + " left");
        placeOnTop(helper, player, stack, CENTER.offset(-1, 1, -1));
        helper.assertTrue(stack.getCount() == 64 - 32, "a second ring should go on the first, "
                + stack.getCount() + " left");
        placeOnTop(helper, player, stack, CENTER.offset(0, 2, 2));
        helper.assertTrue(stack.getCount() == 64 - 48, "and a third on the second, " + stack.getCount() + " left");
        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity controller = vatAt(helper, CENTER);
            helper.assertTrue(controller.isController() && controller.getHeight() == 4,
                    "the floor and three rings should form a vat four high");
            placeOnTop(helper, player, stack, CENTER.offset(-2, 3, 0));
            helper.assertTrue(stack.getCount() == 0, "a formed vat should take another ring, "
                    + stack.getCount() + " left");
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void ringsFollowABeveledFloor(GameTestHelper helper) {
        build(helper, CENTER, 2, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(SplittheAtom.STEEL_VAT_ITEM.get(), 64);

        placeOnTop(helper, player, stack, CENTER.offset(3, 0, 2));
        helper.assertTrue(stack.getCount() == 64 - 24, "a radius 2 ring with bevel 1 is 24 blocks, "
                + stack.getCount() + " left");
        helper.assertTrue(SteelVatStructure.isVat(helper.getLevel(), helper.absolutePos(CENTER.offset(-3, 1, -2))),
                "the ring should keep the floor's corners");
        placeOnTop(helper, player, stack, CENTER.offset(-3, 1, 0));
        stack.setCount(64);
        placeOnTop(helper, player, stack, CENTER.offset(0, 2, 3));
        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity controller = vatAt(helper, CENTER);
            helper.assertTrue(controller.isController() && controller.getHeight() == 4 && controller.getBevel() == 1,
                    "the floor and three rings should form a beveled vat four high");
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void tooFewBlocksPlacesJustOne(GameTestHelper helper) {
        build(helper, CENTER, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(SplittheAtom.STEEL_VAT_ITEM.get(), 10);

        placeOnTop(helper, player, stack, CENTER.offset(0, 0, -2));
        helper.assertTrue(stack.getCount() == 9, "without 15 more in hand only the clicked block goes down");
        helper.assertTrue(!SteelVatStructure.isVat(helper.getLevel(), helper.absolutePos(CENTER.offset(0, 1, 2))),
                "the far side should still be empty");
        helper.succeed();
    }

    @GameTest(template = "empty16x32x16")
    public static void placingOnTheInsideOfTheFloorBuildsNothing(GameTestHelper helper) {
        build(helper, CENTER, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(SplittheAtom.STEEL_VAT_ITEM.get(), 64);

        placeOnTop(helper, player, stack, CENTER.offset(1, 0, 0));
        helper.assertTrue(stack.getCount() == 63, "a block on the inner floor is not a wall");
        helper.succeed();
    }

    @GameTest(template = "empty16x32x16")
    public static void glassAndSteelCasingsMixFreely(GameTestHelper helper) {
        build(helper, CENTER, 2, 5, (dx, y, dz) -> (dx + dz + y) % 2 == 0);
        BlockPos input = CENTER.offset(-3, 2, 0);
        BlockPos output = CENTER.offset(0, 1, 3);

        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity controller = vatAt(helper, CENTER);
            helper.assertTrue(controller != null && controller.isController(),
                    "a checkerboard of glass and steel should form, led by the glass floor centre");
            helper.assertTrue(helper.getBlockState(CENTER).is(SplittheAtom.REACTOR_GLASS_CASING.get()),
                    "the controller under test should be glass");
            int capacity = 13 * 4 * FluidTankBlockEntity.getCapacityMultiplier();
            helper.assertTrue(controller.getTank().getCapacity() == capacity,
                    "a mixed vat should hold as much as a steel one, expected " + capacity + " got "
                            + controller.getTank().getCapacity());
            for (BlockPos port : new BlockPos[] { input, output }) {
                SteelVatBlockEntity part = vatAt(helper, port);
                helper.assertTrue(part != null && part.getControllerBE() == controller,
                        "every casing should point at the same controller, " + port + " did not");
            }

            IFluidHandler in = handlerAt(helper, input);
            helper.assertTrue(in != null && in.fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE) == 4000,
                    "the input should take water whichever casing it is");
            IFluidHandler out = handlerAt(helper, output);
            helper.assertTrue(out != null && out.drain(1000, FluidAction.EXECUTE).getAmount() == 1000,
                    "the output should let water out whichever casing it is");
            helper.assertTrue(controller.getTank().getFluidAmount() == 3000,
                    "the controller should hold what is left, reading " + controller.getTank().getFluidAmount());
            helper.succeed();
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void swappingSteelForGlassReforms(GameTestHelper helper) {
        build(helper, CENTER, 1, 4);
        BlockPos wall = CENTER.offset(1, 2, 1);

        helper.runAfterDelay(5L, () -> {
            helper.assertTrue(vatAt(helper, CENTER).isController(), "the steel vat should form first");
            helper.setBlock(wall, SplittheAtom.REACTOR_GLASS_CASING.get().defaultBlockState());
            helper.runAfterDelay(5L, () -> {
                SteelVatBlockEntity glass = vatAt(helper, wall);
                helper.assertTrue(glass != null && glass.isFormed() && vatAt(helper, CENTER).isController(),
                        "a glass casing in place of a steel one should keep the vat whole");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty16x32x16")
    public static void glassRingsStackOnASteelFloor(GameTestHelper helper) {
        build(helper, CENTER, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack steel = new ItemStack(SplittheAtom.STEEL_VAT_ITEM.get(), 64);
        ItemStack glass = new ItemStack(SplittheAtom.REACTOR_GLASS_CASING_ITEM.get(), 64);

        placeOnTop(helper, player, glass, CENTER.offset(2, 0, 0));
        helper.assertTrue(glass.getCount() == 64 - 16, "a glass ring should go on a steel floor, "
                + glass.getCount() + " left");
        placeOnTop(helper, player, steel, CENTER.offset(-1, 1, -1));
        helper.assertTrue(steel.getCount() == 64 - 16, "a steel ring should go on a glass one, "
                + steel.getCount() + " left");
        placeOnTop(helper, player, glass, CENTER.offset(0, 2, 2));
        helper.assertTrue(glass.getCount() == 64 - 32, "and glass again on that, " + glass.getCount() + " left");
        helper.runAfterDelay(5L, () -> {
            SteelVatBlockEntity controller = vatAt(helper, CENTER);
            helper.assertTrue(controller.isController() && controller.getHeight() == 4,
                    "alternating rings should form a vat four high");
            helper.assertTrue(helper.getBlockState(CENTER.offset(0, 3, 2)).is(SplittheAtom.REACTOR_GLASS_CASING.get()),
                    "the top ring should be glass");
            helper.succeed();
        });
    }

    private static void placeOnTop(GameTestHelper helper, Player player, ItemStack stack, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos target = helper.absolutePos(relative);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(target).add(0, 0.5, 0), Direction.UP, target, false)));
    }

    private static void build(GameTestHelper helper, BlockPos center, int radius, int height) {
        build(helper, center, radius, radius, height, (dx, y, dz) -> false);
    }

    private static void build(GameTestHelper helper, BlockPos center, int radius, int bevel, int height) {
        build(helper, center, radius, bevel, height, (dx, y, dz) -> false);
    }

    private static void build(GameTestHelper helper, BlockPos center, int radius, int height, GlassAt glassAt) {
        build(helper, center, radius, radius, height, glassAt);
    }

    private interface GlassAt {
        boolean test(int dx, int y, int dz);
    }

    private static void build(GameTestHelper helper, BlockPos center, int radius, int bevel, int height,
            GlassAt glassAt) {
        for (int y = 0; y < height; y++) {
            for (int dx = -radius - 1; dx <= radius + 1; dx++) {
                for (int dz = -radius - 1; dz <= radius + 1; dz++) {
                    boolean part = y == 0 ? SteelVatStructure.inFootprint(dx, dz, radius, bevel)
                            : SteelVatStructure.isWall(dx, dz, radius, bevel);
                    if (part) {
                        Block block = glassAt.test(dx, y, dz) ? SplittheAtom.REACTOR_GLASS_CASING.get()
                                : SplittheAtom.STEEL_VAT.get();
                        helper.setBlock(center.offset(dx, y, dz), block.defaultBlockState());
                    }
                }
            }
        }
    }

    private static SteelVatBlockEntity vatAt(GameTestHelper helper, BlockPos relative) {
        return SteelVatStructure.vatAt(helper.getLevel(), helper.absolutePos(relative));
    }

    private static IFluidHandler handlerAt(GameTestHelper helper, BlockPos relative) {
        return helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(relative), null);
    }
}
