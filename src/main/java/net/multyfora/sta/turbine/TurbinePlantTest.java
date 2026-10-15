package net.multyfora.sta.turbine;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.TurbinePlantDemo;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.pump.IndustrialPumpBlock;
import net.multyfora.sta.pump.IndustrialPumpBlockEntity;
import net.multyfora.sta.tank.ReinforcedFluidTank;
import net.multyfora.sta.tank.ReinforcedTankBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;

@GameTestHolder(SplittheAtom.MODID)
public class TurbinePlantTest {

    private static final BlockPos BASE = new BlockPos(3, 0, 9);
    private static final Direction FORWARD = Direction.NORTH;
    private static final Direction RIGHT = Direction.EAST;

    private static SmallTurbineBlockEntity turbine(GameTestHelper helper) {
        return turbineAt(helper, BASE.offset(0, 6, 0));
    }

    private static SmallTurbineBlockEntity turbineAt(GameTestHelper helper, BlockPos relative) {
        BlockEntity blockEntity = helper.getLevel().getBlockEntity(helper.absolutePos(relative));
        return blockEntity instanceof SmallTurbineBlockEntity turbine ? turbine : null;
    }

    private static String boilerState(GameTestHelper helper) {
        if (!(helper.getLevel().getBlockEntity(helper.absolutePos(BASE.offset(-1, 1, -1)))
                instanceof net.multyfora.sta.tank.ReinforcedTankBlockEntity tank)) {
            return ", boiler missing";
        }
        var inventory = tank.vessel().vesselInventory();
        return ", boiler water " + (inventory == null ? -1 : inventory.getFluidAmount())
                + " mB, steam " + (inventory == null ? -1 : inventory.getSteamAmount())
                + " mB, columns " + tank.vessel().getHeaterColumns();
    }

    private static String feedState(GameTestHelper helper) {
        BlockEntity feed = helper.getLevel().getBlockEntity(helper.absolutePos(BASE.offset(1, 5, 0)));
        if (feed instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity kinetic) {
            return ", feed pump " + kinetic.getSpeed() + " rpm";
        }
        return ", feed pump missing";
    }

    private static String condenserState(GameTestHelper helper) {
        if (!(helper.getLevel().getBlockEntity(helper.absolutePos(BASE.offset(1, 6, -1)))
                instanceof net.multyfora.sta.tank.ReinforcedTankBlockEntity tank)) {
            return ", condenser missing";
        }
        var inventory = tank.vessel().vesselInventory();
        return ", condenser water " + (inventory == null ? -1 : inventory.getFluidAmount())
                + " mB, steam " + (inventory == null ? -1 : inventory.getSteamAmount())
                + " mB, temp " + tank.vessel().getTemperature()
                + " K, condensing " + tank.vessel().isCondensing()
                + ", rate " + tank.vessel().condenseRate(Math.max(0.0D,
                        tank.vessel().getBoilingPoint() - tank.vessel().getTemperature()));
    }

    @GameTest(template = "empty9x9x12", timeoutTicks = 600)
    public static void aBentPipeVentsFromItsOpenEnd(GameTestHelper helper) {
        BlockPos tankPos = new BlockPos(3, 1, 5);
        BlockPos pumpPos = new BlockPos(3, 2, 5);
        buildVentRun(helper, tankPos, pumpPos, false);

        ReinforcedTankBlockEntity tank = tankAt(helper, tankPos);
        helper.assertTrue(tank != null, "the tank should exist");
        int before = tank.getSteamAmount();

        helper.runAfterDelay(300L, () -> {
            helper.assertTrue(tank.getSteamAmount() < before,
                    "the open end of the bent run should vent the tank, holds " + tank.getSteamAmount()
                            + " of " + before + " mB");
            helper.succeed();
        });
    }

    @GameTest(template = "empty9x9x12", timeoutTicks = 600)
    public static void aBentPipeWithABlockedEndDoesNotVent(GameTestHelper helper) {
        BlockPos tankPos = new BlockPos(3, 1, 5);
        BlockPos pumpPos = new BlockPos(3, 2, 5);
        buildVentRun(helper, tankPos, pumpPos, true);

        ReinforcedTankBlockEntity tank = tankAt(helper, tankPos);
        helper.assertTrue(tank != null, "the tank should exist");
        int before = tank.getSteamAmount();

        helper.runAfterDelay(300L, () -> {
            helper.assertTrue(tank.getSteamAmount() == before,
                    "a blocked end should not vent at the bend, holds " + tank.getSteamAmount() + " of "
                            + before + " mB");
            helper.succeed();
        });
    }

    private static void buildVentRun(GameTestHelper helper, BlockPos tankPos, BlockPos pumpPos,
            boolean blocked) {
        helper.setBlock(tankPos, SplittheAtom.REINFORCED_TANK.get().defaultBlockState());
        helper.setBlock(pumpPos, SplittheAtom.INDUSTRIAL_PUMP.get().defaultBlockState()
                .setValue(IndustrialPumpBlock.FACING, Direction.UP));
        helper.setBlock(new BlockPos(3, 3, 5), SplittheAtom.REINFORCED_FLUID_PIPE.get().defaultBlockState());
        helper.setBlock(new BlockPos(3, 3, 4), SplittheAtom.REINFORCED_FLUID_PIPE.get().defaultBlockState());
        helper.setBlock(new BlockPos(2, 3, 4), SplittheAtom.REINFORCED_FLUID_PIPE.get().defaultBlockState());
        if (blocked) {
            helper.setBlock(new BlockPos(1, 3, 4), Blocks.STONE.defaultBlockState());
        }

        ReinforcedTankBlockEntity tank = tankAt(helper, tankPos);
        helper.assertTrue(tank != null, "the tank should have a block entity");
        ReinforcedFluidTank contents = tank.vesselInventory();
        contents.fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE);
        contents.vaporise(4000);
        tank.setPressure(HeatTuning.AMBIENT_PRESSURE);
        tank.setTemperature(400.0D);

        helper.onEachTick(() -> {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pumpPos)) instanceof IndustrialPumpBlockEntity pump) {
                pump.setSpeed(32.0F);
            }
        });
    }

    private static ReinforcedTankBlockEntity tankAt(GameTestHelper helper, BlockPos relative) {
        return helper.getLevel().getBlockEntity(helper.absolutePos(relative))
                instanceof ReinforcedTankBlockEntity tank ? tank : null;
    }

    @GameTest(template = "empty9x9x12", timeoutTicks = 1600)
    public static void theStarterRigMakesStress(GameTestHelper helper) {
        TurbinePlantDemo.buildAt(helper.getLevel(), helper.absolutePos(BASE), FORWARD, RIGHT,
                TurbinePlantDemo.Settings.starter());

        helper.runAfterDelay(600L, () -> {
            SmallTurbineBlockEntity turbine = turbine(helper);
            helper.assertTrue(turbine != null, "the rig should have a turbine");
            helper.assertTrue(!turbine.isTripped(),
                    "the starter rig should not trip, exhaust " + turbine.getExhaustPressure() + " kPa");
            helper.assertTrue(turbine.getGeneratedSpeed() != 0.0F,
                    "the starter rig should turn, reading " + turbine.getGeneratedSpeed());
            helper.assertTrue(turbine.calculateAddedStressCapacity() > 60.0F,
                    "the starter rig should make useful stress, reading "
                            + turbine.calculateAddedStressCapacity() + " SU, rpm " + turbine.getGeneratedSpeed()
                            + ", kW " + turbine.getPowerKw() + ", steam " + turbine.getSteamRate()
                            + ", inlet " + turbine.getInletPressure() + " kPa / "
                            + turbine.getInletTemperature() + " K, quality " + turbine.getExhaustQuality()
                            + ", condenser " + turbine.getCondenserPressure() + " kPa");
            helper.succeed();
        });
    }

    @GameTest(template = "empty9x9x12", timeoutTicks = 2000)
    public static void theCascadeRigMakesTheMostStress(GameTestHelper helper) {
        TurbinePlantDemo.buildCascadeAt(helper.getLevel(), helper.absolutePos(BASE), FORWARD, RIGHT,
                TurbinePlantDemo.Settings.cascadeRig());

        helper.runAfterDelay(900L, () -> {
            SmallTurbineBlockEntity small = turbineAt(helper, BASE.offset(0, 6, 0));
            SmallTurbineBlockEntity big = turbineAt(helper, BASE.offset(0, 6, -1));
            helper.assertTrue(small != null && big != null, "both cascade turbines should exist");
            helper.assertTrue(!small.isTripped() && !big.isTripped(), "the cascade should not trip");
            helper.assertTrue(small.getGeneratedSpeed() != 0.0F && big.getGeneratedSpeed() != 0.0F,
                    "both turbines should turn, small " + small.getGeneratedSpeed() + ", big "
                            + big.getGeneratedSpeed());
            float total = small.calculateAddedStressCapacity() + big.calculateAddedStressCapacity();
            helper.assertTrue(total > 100.0F,
                    "the cascade should make plenty of stress, reading " + total + " SU, small "
                            + small.calculateAddedStressCapacity() + ", big "
                            + big.calculateAddedStressCapacity());
            helper.succeed();
        });
    }

    @GameTest(template = "empty9x9x12", timeoutTicks = 2000)
    public static void theEndgameRigMakesMoreStress(GameTestHelper helper) {
        TurbinePlantDemo.buildAt(helper.getLevel(), helper.absolutePos(BASE), FORWARD, RIGHT,
                TurbinePlantDemo.Settings.endgame());

        helper.runAfterDelay(900L, () -> {
            SmallTurbineBlockEntity turbine = turbine(helper);
            helper.assertTrue(turbine != null, "the rig should have a turbine");
            helper.assertTrue(!turbine.isTripped(),
                    "the endgame rig should not trip, exhaust " + turbine.getExhaustPressure() + " kPa");
            helper.assertTrue(Math.abs(turbine.getGeneratedSpeed()) == 108.0F,
                    "three columns and a 108 rpm pump should run the big turbine at 108 rpm, reading "
                            + turbine.getGeneratedSpeed() + ", kW " + turbine.getPowerKw() + ", steam "
                            + turbine.getSteamRate() + ", inlet " + turbine.getInletPressure() + " kPa / "
                            + turbine.getInletTemperature() + " K, exhaust " + turbine.getExhaustPressure()
                            + " kPa, condenser " + turbine.getCondenserPressure() + " kPa"
                            + boilerState(helper) + condenserState(helper) + feedState(helper));
            helper.assertTrue(turbine.calculateAddedStressCapacity() > 150.0F,
                    "the endgame rig should make plenty of stress, reading "
                            + turbine.calculateAddedStressCapacity() + " SU");
            helper.succeed();
        });
    }
}
