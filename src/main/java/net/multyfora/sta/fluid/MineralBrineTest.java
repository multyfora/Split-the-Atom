package net.multyfora.sta.fluid;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.FluidReactions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.multyfora.sta.SplittheAtom;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder(SplittheAtom.MODID)
public class MineralBrineTest {

    @GameTest(template = "empty3x3x4")
    public static void onlyMechanicalDrillsCanHoldBrine(GameTestHelper helper) {
        Block drill = AllBlocks.MECHANICAL_DRILL.get();
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            if (state.hasProperty(Brinelogging.BRINELOGGED) != state.is(drill)) {
                helper.fail("Unexpected brine property on " + state);
            }
        }
        helper.assertTrue(!drill.defaultBlockState().getValue(Brinelogging.BRINELOGGED), "drills should start dry");
        for (Block block : java.util.List.of(Blocks.OAK_SLAB, Blocks.COBBLESTONE_WALL, AllBlocks.SHAFT.get(), drill)) {
            BlockState state = block.defaultBlockState();
            helper.assertTrue(state.hasProperty(BlockStateProperties.WATERLOGGED), "expected a waterloggable block");
            helper.assertTrue(state.setValue(BlockStateProperties.WATERLOGGED, true).getFluidState().is(Fluids.WATER),
                    "ordinary waterlogging should still work");
            if (block != drill && block instanceof LiquidBlockContainer container) {
                helper.assertTrue(!container.canPlaceLiquid(null, helper.getLevel(), BlockPos.ZERO, state, StaFluids.MINERAL_BRINE.get()),
                        "non-drills should reject brine");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty3x3x4")
    public static void flowingLavaBesideBrineSetsPegmatite(GameTestHelper helper) {
        floor(helper);
        BlockPos brine = new BlockPos(0, 2, 1);
        BlockPos lava = new BlockPos(1, 2, 1);
        helper.setBlock(brine, StaFluids.MINERAL_BRINE_BLOCK.get().defaultBlockState());
        helper.setBlock(lava, Fluids.FLOWING_LAVA.getFlowing(4, false).createLegacyBlock());
        helper.succeedWhen(() -> helper.assertBlockPresent(SplittheAtom.PEGMATITE.get(), lava));
    }

    @GameTest(template = "empty3x3x4")
    public static void lavaSourceBesideBrineSetsObsidian(GameTestHelper helper) {
        floor(helper);
        BlockPos brine = new BlockPos(0, 2, 1);
        BlockPos lava = new BlockPos(1, 2, 1);
        helper.setBlock(brine, StaFluids.MINERAL_BRINE_BLOCK.get().defaultBlockState());
        helper.setBlock(lava, Blocks.LAVA.defaultBlockState());
        helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.OBSIDIAN, lava));
    }

    @GameTest(template = "empty3x3x4")
    public static void lavaMeetingBrineInAPipeSetsPegmatite(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        FluidReactions.handlePipeFlowCollision(helper.getLevel(), pos,
                new FluidStack(Fluids.LAVA, 1000), new FluidStack(StaFluids.MINERAL_BRINE.get(), 1000));
        helper.assertTrue(helper.getLevel().getBlockState(pos).is(SplittheAtom.PEGMATITE.get()),
                "lava meeting brine in a pipe should leave pegmatite");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x4")
    public static void pipeSpillsBetweenLavaAndBrineSetPegmatite(GameTestHelper helper) {
        BlockPos first = helper.absolutePos(new BlockPos(0, 2, 1));
        BlockPos second = helper.absolutePos(new BlockPos(2, 2, 1));
        FluidReactions.handlePipeSpillCollision(helper.getLevel(), first, Fluids.LAVA,
                StaFluids.MINERAL_BRINE.get().defaultFluidState());
        FluidReactions.handlePipeSpillCollision(helper.getLevel(), second, StaFluids.MINERAL_BRINE.get(),
                Fluids.FLOWING_LAVA.getFlowing(4, false));
        helper.assertTrue(helper.getLevel().getBlockState(first).is(SplittheAtom.PEGMATITE.get()),
                "a lava pipe spilling into brine should leave pegmatite");
        helper.assertTrue(helper.getLevel().getBlockState(second).is(SplittheAtom.PEGMATITE.get()),
                "a brine pipe spilling into flowing lava should leave pegmatite");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x4")
    public static void drillPlacedIntoBrineIsBrinelogged(GameTestHelper helper) {
        floor(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        helper.getLevel().setBlockAndUpdate(pos, StaFluids.MINERAL_BRINE_BLOCK.get().defaultBlockState());
        ItemStack stack = AllBlocks.MECHANICAL_DRILL.asStack();
        BlockPlaceContext context = new BlockPlaceContext(helper.getLevel(), helper.makeMockPlayer(GameType.CREATIVE),
                InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        ((BlockItem) stack.getItem()).place(context);
        BlockState state = helper.getLevel().getBlockState(pos);
        helper.assertTrue(AllBlocks.MECHANICAL_DRILL.has(state), "the drill should be placed");
        helper.assertTrue(Brinelogging.isLogged(state), "a drill placed into brine should be brinelogged");
        helper.assertTrue(Brinelogging.isBrineSource(state.getFluidState()), "a brinelogged drill should hold brine");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x4")
    public static void brineBucketLogsAndUnlogsADrill(GameTestHelper helper) {
        floor(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 3, 1));
        BlockState drill = AllBlocks.MECHANICAL_DRILL.getDefaultState();
        helper.getLevel().setBlockAndUpdate(pos, drill);
        LiquidBlockContainer container = (LiquidBlockContainer) drill.getBlock();
        helper.assertTrue(container.canPlaceLiquid(null, helper.getLevel(), pos, drill, StaFluids.MINERAL_BRINE.get()),
                "a drill should accept brine");
        container.placeLiquid(helper.getLevel(), pos, drill, StaFluids.MINERAL_BRINE.get().getSource(false));
        helper.assertTrue(Brinelogging.isLogged(helper.getLevel().getBlockState(pos)), "the bucket should brinelog the drill");
        ItemStack picked = ((net.minecraft.world.level.block.BucketPickup) drill.getBlock())
                .pickupBlock(null, helper.getLevel(), pos, helper.getLevel().getBlockState(pos));
        helper.assertTrue(picked.is(StaFluids.MINERAL_BRINE_BUCKET.get()), "picking up should give a brine bucket");
        BlockState after = helper.getLevel().getBlockState(pos);
        helper.assertTrue(!after.getValue(BlockStateProperties.WATERLOGGED) && !after.getValue(Brinelogging.BRINELOGGED),
                "picking up should empty the drill");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x4")
    public static void drainingWaterloggedClearsBrine(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockState logged = Brinelogging.log(AllBlocks.MECHANICAL_DRILL.getDefaultState());
        BlockState drained = logged.setValue(BlockStateProperties.WATERLOGGED, false);
        helper.assertTrue(drained.getValue(Brinelogging.BRINELOGGED), "setValue should change only the property it names");
        helper.getLevel().setBlockAndUpdate(pos, drained);
        helper.assertTrue(!helper.getLevel().getBlockState(pos).getValue(Brinelogging.BRINELOGGED),
                "placing a drained state should clear brine");
        helper.getLevel().setBlockAndUpdate(pos, helper.getLevel().getBlockState(pos).setValue(BlockStateProperties.WATERLOGGED, true));
        helper.assertTrue(!Brinelogging.isLogged(helper.getLevel().getBlockState(pos)), "refilling with water should give water");
        java.util.Set<BlockState> combos = java.util.Set.of(AllBlocks.MECHANICAL_DRILL.get().defaultBlockState());
        for (var property : AllBlocks.MECHANICAL_DRILL.get().getStateDefinition().getProperties()) {
            combos = combos.stream().flatMap(state -> property.getAllValues()
                    .map(value -> sta$with(state, value))).collect(java.util.stream.Collectors.toSet());
        }
        helper.assertTrue(combos.size() == AllBlocks.MECHANICAL_DRILL.get().getStateDefinition().getPossibleStates().size(),
                "every property combination should be its own state");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x4", timeoutTicks = 200)
    public static void brineloggedDrillSetsPegmatiteFromFlowingLava(GameTestHelper helper) {
        floor(helper);
        BlockPos drill = new BlockPos(0, 2, 1);
        BlockPos lava = new BlockPos(1, 2, 1);
        helper.setBlock(drill, Brinelogging.log(AllBlocks.MECHANICAL_DRILL.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.EAST)));
        helper.setBlock(lava, Fluids.FLOWING_LAVA.getFlowing(4, false).createLegacyBlock());
        helper.succeedWhen(() -> helper.assertBlockPresent(SplittheAtom.PEGMATITE.get(), lava));
    }

    @GameTest(template = "empty3x3x4", timeoutTicks = 200)
    public static void brineloggedDrillSpillsBrine(GameTestHelper helper) {
        floor(helper);
        BlockPos drill = new BlockPos(0, 2, 1);
        BlockPos beside = new BlockPos(1, 2, 1);
        helper.setBlock(drill, Brinelogging.log(AllBlocks.MECHANICAL_DRILL.getDefaultState()));
        helper.setBlock(drill.above(), Blocks.STONE);
        helper.succeedWhen(() -> helper.assertTrue(
                helper.getLevel().getFluidState(helper.absolutePos(beside)).getType().isSame(StaFluids.MINERAL_BRINE.get()),
                "brine should flow out of a brinelogged drill"));
    }

    @GameTest(template = "empty3x3x4")
    public static void brineOverLimestoneOrCalciteMixesFluorite(GameTestHelper helper) {
        var recipe = helper.getLevel().getRecipeManager()
                .byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "mixing/raw_fluorite"))
                .map(holder -> holder.value()).orElse(null);
        helper.assertTrue(recipe instanceof com.simibubi.create.content.kinetics.mixer.MixingRecipe, "sta:mixing/raw_fluorite did not load");
        var mixing = (com.simibubi.create.content.kinetics.mixer.MixingRecipe) recipe;
        var stone = mixing.getIngredients().get(0);
        helper.assertTrue(stone.test(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "limestone")))), "limestone should be accepted");
        helper.assertTrue(stone.test(new ItemStack(Blocks.CALCITE)), "calcite should be accepted");
        helper.assertTrue(mixing.getFluidIngredients().get(0).test(new FluidStack(StaFluids.MINERAL_BRINE.get(), 100)), "brine should be the fluid");
        helper.assertTrue(mixing.getResultItem(helper.getLevel().registryAccess()).is(SplittheAtom.RAW_FLUORITE.get()), "should make raw fluorite");
        helper.succeed();
    }

    @GameTest(template = "empty3x3x4")
    public static void hauntingZincMakesZirconium(GameTestHelper helper) {
        var recipe = helper.getLevel().getRecipeManager()
                .byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "haunting/zirconium_ingot"))
                .map(holder -> holder.value()).orElse(null);
        helper.assertTrue(recipe instanceof com.simibubi.create.content.kinetics.fan.processing.HauntingRecipe, "sta:haunting/zirconium_ingot did not load");
        var haunting = (com.simibubi.create.content.kinetics.fan.processing.HauntingRecipe) recipe;
        helper.assertTrue(haunting.getIngredients().get(0).test(new ItemStack(com.simibubi.create.AllItems.ZINC_INGOT.get())), "zinc ingot should be accepted");
        helper.assertTrue(haunting.getResultItem(helper.getLevel().registryAccess()).is(SplittheAtom.ZIRCONIUM_INGOT.get()), "should make a zirconium ingot");
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE.defaultBlockState());
                helper.setBlock(new BlockPos(x, 2, z), z == 1 ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState());
            }
        }
    }

    private static <T extends Comparable<T>> BlockState sta$with(BlockState state, net.minecraft.world.level.block.state.properties.Property.Value<T> value) {
        return state.setValue(value.property(), value.value());
    }
}
