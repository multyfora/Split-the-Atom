package net.multyfora.sta;


import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.decoration.encasing.EncasingRegistry;
import com.simibubi.create.content.decoration.encasing.CasingBlock;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyItem;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.createmod.ponder.foundation.PonderIndex;
import net.multyfora.sta.flashlight.FlashlightBeams;
import net.multyfora.sta.flashlight.FlashlightClient;
import net.multyfora.sta.flashlight.FlashlightRegistry;
import net.multyfora.sta.burns.SteamBurns;
import net.multyfora.sta.compat.computercraft.ComputerCraftCompat;
import net.multyfora.sta.compat.sable.SableCompat;
import net.multyfora.sta.bomb.BombChunkLoading;
import net.multyfora.sta.bomb.BombConfig;
import net.multyfora.sta.bomb.BombFuse;
import net.multyfora.sta.bomb.BombFuseItem;
import net.multyfora.sta.bomb.NuclearBombBlock;
import net.multyfora.sta.ponder.PonderExport;
import net.multyfora.sta.ponder.StaPonderPlugin;
import net.multyfora.sta.bomb.NuclearBombBlockEntity;
import net.multyfora.sta.bomb.NuclearBombClient;
import net.multyfora.sta.bomb.NuclearBombFootprintBlock;
import net.multyfora.sta.bomb.NuclearBombItem;
import net.multyfora.sta.bomb.NuclearBombPartBlock;
import net.multyfora.sta.bomb.NuclearBombRenderer;
import net.multyfora.sta.bomb.NuclearBombStandBlock;
import net.multyfora.sta.bomb.NuclearBombTier;
import net.multyfora.sta.accumulator.AccumulatorBlock;
import net.multyfora.sta.accumulator.AccumulatorBlockEntity;
import net.multyfora.sta.accumulator.AccumulatorItem;
import net.multyfora.sta.accumulator.HorizontalAccumulatorBlock;
import net.multyfora.sta.cable.CableBlock;
import net.multyfora.sta.cable.CableBlockEntity;
import net.multyfora.sta.cable.CableClient;
import net.multyfora.sta.cable.CableConnectorBlock;
import net.multyfora.sta.cable.CableConnectorBlockEntity;
import net.multyfora.sta.cable.CableJunctionBlock;
import net.multyfora.sta.cable.CableJunctionBlockEntity;
import net.multyfora.sta.cable.CableModel;
import net.multyfora.sta.cable.EncasedCableBlock;
import net.multyfora.sta.cable.SteelCables;
import net.multyfora.sta.compat.simulated.SimulatedBombAssembly;
import net.multyfora.sta.compat.simulated.SteelCableClient;
import net.multyfora.sta.compat.simulated.SteelCableItem;
import net.multyfora.sta.casing.SteelCasingClient;
import net.multyfora.sta.vat.NozzleWrench;
import net.multyfora.sta.vat.NozzleWrenchClient;
import net.multyfora.sta.palette.PegmatitePalette;
import net.multyfora.sta.palette.PegmatitePaletteClient;
import net.multyfora.sta.turbine.TurbineCasingBlock;
import net.multyfora.sta.turbine.TurbineClient;
import net.multyfora.sta.hologram.StaHints;
import net.multyfora.sta.turbine.TurbineExhaustHoodBlock;
import net.multyfora.sta.turbine.TurbineGeneratorBlockEntity;
import net.multyfora.sta.turbine.TurbinePart;
import net.multyfora.sta.turbine.TurbinePortBlock;
import net.multyfora.sta.turbine.TurbinePortBlockEntity;
import net.multyfora.sta.turbine.TurbineRotorBlock;
import net.multyfora.sta.turbine.TurbineRotorBlockEntity;
import net.multyfora.sta.turbine.TurbineSteamChestBlock;
import net.multyfora.sta.turbine.TurbineSteamChestBlockEntity;
import net.multyfora.sta.turbine.TurbineVanesBlock;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import net.multyfora.sta.centrifuge.BasicCentrifugeBlock;
import net.multyfora.sta.cherenkov.CherenkovClient;
import net.multyfora.sta.nuke.NukeClient;
import net.multyfora.sta.centrifuge.BasicCentrifugeBlockEntity;
import net.multyfora.sta.centrifuge.CentrifugeArmPoint;
import net.multyfora.sta.display.StaDisplaySources;
import net.multyfora.sta.generator.GeneratorBlock;
import net.multyfora.sta.generator.GeneratorBlockEntity;
import net.multyfora.sta.generator.GeneratorClient;
import net.multyfora.sta.generator.GeneratorItem;
import net.multyfora.sta.fuel.Burnup;
import net.multyfora.sta.fuel.Enrichment;
import net.multyfora.sta.fuel.EnrichmentShapedRecipe;
import net.multyfora.sta.fuel.FuelGrappleBlock;
import net.multyfora.sta.fuel.FuelGrappleBlockEntity;
import net.multyfora.sta.fuel.FuelGrappleItem;
import net.multyfora.sta.fuel.FuelGrappleRenderer;
import net.multyfora.sta.fuel.FuelRodBlock;
import net.multyfora.sta.fuel.FuelRodBlockEntity;
import net.multyfora.sta.fuel.FuelRodClient;
import net.multyfora.sta.fuel.FuelRodRenderer;
import net.multyfora.sta.centrifuge.BasicCentrifugeRenderer;
import net.multyfora.sta.condenser.CondenserBlock;
import net.multyfora.sta.condenser.CondenserBlockEntity;
import net.multyfora.sta.condenser.CondenserClient;
import net.multyfora.sta.tower.CoolingTowerBasinBlock;
import net.multyfora.sta.tower.CoolingTowerBlockEntity;
import net.multyfora.sta.tower.CoolingTowerClient;
import net.multyfora.sta.tower.CoolingTowerDemo;
import net.multyfora.sta.tower.CoolingTowerSprayBlock;
import net.multyfora.sta.tower.SteamEmitterBlock;
import net.multyfora.sta.tower.SteamEmitterBlockEntity;
import net.multyfora.sta.tower.DraftSite;
import net.multyfora.sta.fluid.MineralBrineClientExtensions;
import net.multyfora.sta.fluid.Brinelogging;
import net.multyfora.sta.fluid.MineralBrineInteractions;
import net.multyfora.sta.fluid.StaFluids;
import net.multyfora.sta.fluid.UraniumSolutionClientExtensions;
import net.multyfora.sta.heat.HeatTuning;
import net.multyfora.sta.instrument.InstrumentClient;
import net.multyfora.sta.instrument.Instruments;
import net.multyfora.sta.siren.SirenClient;
import net.multyfora.sta.siren.Sirens;
import net.multyfora.sta.heat.WaterHeat;
import net.multyfora.sta.particle.StaParticleRegistration;
import net.multyfora.sta.particle.StaParticles;
import net.multyfora.sta.pressuriser.PressuriserBlock;
import net.multyfora.sta.pressuriser.PressuriserBlockEntity;
import net.multyfora.sta.pressuriser.PressuriserClient;
import net.multyfora.sta.pipe.EncasedReinforcedPipeBlock;
import net.multyfora.sta.pipe.ReinforcedFluidPipeBlock;
import net.multyfora.sta.pipe.ReinforcedFluidPipeBlockEntity;
import net.multyfora.sta.pipe.ReinforcedPipeModel;
import net.multyfora.sta.pump.IndustrialPumpBlock;
import net.multyfora.sta.pump.IndustrialPumpBlockEntity;
import net.multyfora.sta.pump.IndustrialPumpRenderer;
import net.multyfora.sta.radiation.DispersibleItem;
import net.multyfora.sta.radiation.IrradiateHitAction;
import net.multyfora.sta.radiation.RadiationClient;
import net.multyfora.sta.radiation.RadiationConfig;
import net.multyfora.sta.radiation.RadiationRegistry;
import net.multyfora.sta.radiation.RadiationSources;
import net.multyfora.sta.radiation.NuclearWasteItem;
import net.multyfora.sta.radiation.WasteDrumBlock;
import net.multyfora.sta.radiation.WasteDrumBlockEntity;
import net.multyfora.sta.radiation.WasteDrumItem;
import net.multyfora.sta.reactor.ControlRodBlock;
import net.multyfora.sta.reactor.ControlRodGuideBlock;
import net.multyfora.sta.reactor.EncasedHeatPipeBlock;
import net.multyfora.sta.reactor.HeatPipeBlockEntity;
import net.multyfora.sta.reactor.ReactorHeatPipeBlock;
import net.multyfora.sta.reactor.HydrogenClouds;
import net.multyfora.sta.reactor.corium.CoriumBlock;
import net.multyfora.sta.reactor.corium.CoriumBlockEntity;
import net.multyfora.sta.tank.ReinforcedTankBlock;
import net.multyfora.sta.tank.ReinforcedTankBlockEntity;
import net.multyfora.sta.tank.ReinforcedTankItem;
import net.multyfora.sta.tank.ReinforcedTankModel;
import net.multyfora.sta.tank.ReinforcedTankRenderer;
import net.multyfora.sta.vat.ReactorGlassCasingBlock;
import net.multyfora.sta.vat.SteelVatBlock;
import net.multyfora.sta.vat.SteelVatBlockEntity;
import net.multyfora.sta.vat.SteelVatItem;
import net.multyfora.sta.vat.SteelVatRenderer;
import net.multyfora.sta.worldgen.DepositEnabledCondition;
import net.multyfora.sta.worldgen.StaFeatures;
import net.multyfora.sta.worldgen.WorldgenConfig;

import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.Rarity;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(SplittheAtom.MODID)
public class SplittheAtom {
    public static final String MODID = "sta";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);


    public static final DeferredBlock<Block> DEEPSLATE_URANIUM_ORE = BLOCKS.register("deepslate_uranium_ore",
            ()-> new DropExperienceBlock(UniformInt.of(2, 4),
                    BlockBehaviour.Properties.of().strength(3f).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE)));

    public static final DeferredItem<BlockItem> DEEPSLATE_URANIUM_ORE_ITEM = ITEMS.registerItem(
            "deepslate_uranium_ore", properties -> new BlockItem(DEEPSLATE_URANIUM_ORE.get(), properties));

    public static final DeferredItem<Item> RAW_URANIUM_ITEM = ITEMS.registerItem(
            "raw_uranium", Item::new);

    public static final DeferredBlock<CasingBlock> STEEL_CASING = BLOCKS.register("steel_casing",
            ()-> new CasingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).mapColor(MapColor.COLOR_BLACK).sound(SoundType.COPPER)));

    public static  final DeferredItem<BlockItem> STEEL_CASING_ITEM = ITEMS.registerItem(
            "steel_casing", properties -> new BlockItem(STEEL_CASING.get(), properties));

    public static final DeferredBlock<SteelVatBlock> STEEL_VAT = BLOCKS.register("steel_vat",
            () -> new SteelVatBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).mapColor(MapColor.COLOR_BLACK)
                    .strength(5.0F, 1200.0F).sound(SoundType.COPPER)));

    public static final DeferredItem<SteelVatItem> STEEL_VAT_ITEM = ITEMS.registerItem(
            "steel_vat", properties -> new SteelVatItem(STEEL_VAT.get(), properties));

    public static final DeferredBlock<ReactorGlassCasingBlock> REACTOR_GLASS_CASING = BLOCKS.register("reactor_glass_casing",
            () -> new ReactorGlassCasingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).mapColor(MapColor.NONE)
                    .sound(SoundType.GLASS).noOcclusion().isValidSpawn(Blocks::never).isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)));

    public static final DeferredItem<SteelVatItem> REACTOR_GLASS_CASING_ITEM = ITEMS.registerItem(
            "reactor_glass_casing", properties -> new SteelVatItem(REACTOR_GLASS_CASING.get(), properties));

    public static final DeferredBlock<ControlRodGuideBlock> CONTROL_ROD_GUIDE = BLOCKS.register("control_rod_guide",
            () -> new ControlRodGuideBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).mapColor(MapColor.COLOR_BLACK)
                    .sound(SoundType.COPPER).noOcclusion().isValidSpawn(Blocks::never)
                    .isRedstoneConductor((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)));

    public static final DeferredItem<BlockItem> CONTROL_ROD_GUIDE_ITEM = ITEMS.registerItem(
            "control_rod_guide", properties -> new BlockItem(CONTROL_ROD_GUIDE.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteelVatBlockEntity>> STEEL_VAT_ENTITY =
            BLOCK_ENTITIES.register("steel_vat", () -> BlockEntityType.Builder
                    .of(SteelVatBlockEntity::new, STEEL_VAT.get(), REACTOR_GLASS_CASING.get(), CONTROL_ROD_GUIDE.get())
                    .build(null));

    public static final DeferredBlock<FuelRodBlock> FUEL_ROD = BLOCKS.register("fuel_rod",
            () -> new FuelRodBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));

    public static final DeferredItem<BlockItem> FUEL_ROD_ITEM = ITEMS.registerItem(
            "fuel_rod", properties -> new BlockItem(FUEL_ROD.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FuelRodBlockEntity>> FUEL_ROD_ENTITY =
            BLOCK_ENTITIES.register("fuel_rod", () -> BlockEntityType.Builder
                    .of(FuelRodBlockEntity::new, FUEL_ROD.get())
                    .build(null));

    public static final DeferredBlock<FuelGrappleBlock> FUEL_GRAPPLE = BLOCKS.register("fuel_grapple",
            () -> new FuelGrappleBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).mapColor(MapColor.COLOR_GRAY)
                    .sound(SoundType.NETHERITE_BLOCK).noOcclusion().isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)));

    public static final DeferredItem<FuelGrappleItem> FUEL_GRAPPLE_ITEM = ITEMS.registerItem(
            "fuel_grapple", properties -> new FuelGrappleItem(FUEL_GRAPPLE.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FuelGrappleBlockEntity>> FUEL_GRAPPLE_ENTITY =
            BLOCK_ENTITIES.register("fuel_grapple", () -> BlockEntityType.Builder
                    .of(FuelGrappleBlockEntity::new, FUEL_GRAPPLE.get())
                    .build(null));

    public static final DeferredBlock<CoriumBlock> CORIUM = BLOCKS.register("corium",
            () -> new CoriumBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(50.0F, 1200.0F)
                    .requiresCorrectToolForDrops().sound(SoundType.BASALT).lightLevel(CoriumBlock::light)));

    public static final DeferredItem<BlockItem> CORIUM_ITEM = ITEMS.registerItem(
            "corium", properties -> new BlockItem(CORIUM.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoriumBlockEntity>> CORIUM_ENTITY =
            BLOCK_ENTITIES.register("corium", () -> BlockEntityType.Builder
                    .of(CoriumBlockEntity::new, CORIUM.get())
                    .build(null));

    public static final DeferredBlock<ControlRodBlock> CONTROL_ROD = BLOCKS.register("control_rod",
            () -> new ControlRodBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));

    public static final DeferredItem<BlockItem> CONTROL_ROD_ITEM = ITEMS.registerItem(
            "control_rod", properties -> new BlockItem(CONTROL_ROD.get(), properties));

    public static final DeferredBlock<ReactorHeatPipeBlock> REACTOR_HEAT_PIPE = BLOCKS.register("reactor_heat_pipe",
            () -> new ReactorHeatPipeBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion()));

    public static final DeferredItem<BlockItem> REACTOR_HEAT_PIPE_ITEM = ITEMS.registerItem(
            "reactor_heat_pipe", properties -> new BlockItem(REACTOR_HEAT_PIPE.get(), properties));

    public static final DeferredBlock<EncasedHeatPipeBlock> ENCASED_HEAT_PIPE = BLOCKS.register(
            "copper_encased_heat_pipe", () -> new EncasedHeatPipeBlock(AllBlocks.COPPER_CASING::get,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).sound(SoundType.COPPER)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeatPipeBlockEntity>> HEAT_PIPE_ENTITY =
            BLOCK_ENTITIES.register("reactor_heat_pipe", () -> BlockEntityType.Builder
                    .<HeatPipeBlockEntity>of((pos, state) -> new HeatPipeBlockEntity(
                            SplittheAtom.HEAT_PIPE_ENTITY.get(), pos, state), REACTOR_HEAT_PIPE.get())
                    .build(null));

    public static final DeferredItem<Item> FUEL_PELLET = ITEMS.registerSimpleItem("fuel_pellet");

    public static final DeferredItem<Item> ZIRCONIUM_INGOT = ITEMS.registerSimpleItem("zirconium_ingot");

    public static final DeferredItem<Item> STEEL_INGOT = ITEMS.registerSimpleItem("steel_ingot");

    public static final DeferredItem<Item> STEEL_SHEET = ITEMS.registerSimpleItem("steel_sheet");

    public static final DeferredBlock<Block> URANIUM_ORE = BLOCKS.register("uranium_ore",
            () -> new DropExperienceBlock(UniformInt.of(2, 4), BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE)));

    public static final DeferredItem<BlockItem> URANIUM_ORE_ITEM = ITEMS.registerSimpleBlockItem(URANIUM_ORE);

    public static final DeferredBlock<Block> PEGMATITE = BLOCKS.register("pegmatite",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.GRANITE).mapColor(MapColor.TERRACOTTA_WHITE)));

    public static final DeferredItem<BlockItem> PEGMATITE_ITEM = ITEMS.registerSimpleBlockItem(PEGMATITE);

    public static final DeferredBlock<Block> URANIUM_BEARING_PEGMATITE = BLOCKS.register("uranium_bearing_pegmatite",
            () -> new DropExperienceBlock(UniformInt.of(2, 4),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE).mapColor(MapColor.TERRACOTTA_WHITE)));

    public static final DeferredItem<BlockItem> URANIUM_BEARING_PEGMATITE_ITEM =
            ITEMS.registerSimpleBlockItem(URANIUM_BEARING_PEGMATITE);

    public static final DeferredItem<Item> HEAVY_MINERAL_GRIT = ITEMS.registerSimpleItem("heavy_mineral_grit");

    public static final DeferredItem<Item> URANINITE_TRACES = ITEMS.registerSimpleItem("uraninite_traces");

    public static final DeferredBlock<Block> FLUORITE_ORE = BLOCKS.register("fluorite_ore",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE)));

    public static final DeferredItem<BlockItem> FLUORITE_ORE_ITEM = ITEMS.registerSimpleBlockItem(FLUORITE_ORE);

    public static final DeferredItem<Item> RAW_FLUORITE = ITEMS.registerSimpleItem("raw_fluorite");

    public static final DeferredBlock<Block> ZIRCONIUM_ORE = BLOCKS.register("zirconium_ore",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE)));

    public static final DeferredItem<BlockItem> ZIRCONIUM_ORE_ITEM = ITEMS.registerSimpleBlockItem(ZIRCONIUM_ORE);

    public static final DeferredItem<Item> RAW_ZIRCONIUM = ITEMS.registerSimpleItem("raw_zirconium");

    public static final DeferredBlock<Block> RAW_URANIUM_BLOCK = BLOCKS.register("raw_uranium_block",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.RAW_IRON_BLOCK).mapColor(MapColor.COLOR_GRAY)));

    public static final DeferredItem<BlockItem> RAW_URANIUM_BLOCK_ITEM = ITEMS.registerSimpleBlockItem(RAW_URANIUM_BLOCK);

    public static final DeferredBlock<Block> RAW_FLUORITE_BLOCK = BLOCKS.register("raw_fluorite_block",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.RAW_IRON_BLOCK).mapColor(MapColor.COLOR_PURPLE)));

    public static final DeferredItem<BlockItem> RAW_FLUORITE_BLOCK_ITEM = ITEMS.registerSimpleBlockItem(RAW_FLUORITE_BLOCK);

    public static final DeferredBlock<Block> RAW_ZIRCONIUM_BLOCK = BLOCKS.register("raw_zirconium_block",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.RAW_IRON_BLOCK).mapColor(MapColor.CLAY)));

    public static final DeferredItem<BlockItem> RAW_ZIRCONIUM_BLOCK_ITEM = ITEMS.registerSimpleBlockItem(RAW_ZIRCONIUM_BLOCK);

    public static final DeferredItem<DispersibleItem> CRUSHED_URANIUM_ORE = ITEMS.registerItem("crushed_uranium_ore",
            DispersibleItem::new);

    public static final DeferredItem<DispersibleItem> YELLOWCAKE = ITEMS.registerItem("yellowcake", DispersibleItem::new);

    public static final DeferredItem<Item> CRUSHED_FLUORITE = ITEMS.registerSimpleItem("crushed_fluorite");

    public static final DeferredItem<Item> FLUORIDE = ITEMS.registerSimpleItem("fluoride");

    public static final DeferredItem<DispersibleItem> URANIUM_HEXAFLUORIDE = ITEMS.registerItem("uranium_hexafluoride",
            DispersibleItem::new);

    public static final DeferredItem<DispersibleItem> URANIUM_OXIDE_POWDER = ITEMS.registerItem("uranium_oxide_powder",
            DispersibleItem::new);

    public static final DeferredItem<NuclearWasteItem> NUCLEAR_WASTE = ITEMS.registerItem("nuclear_waste",
            NuclearWasteItem::new);

    public static final DeferredBlock<WasteDrumBlock> NUCLEAR_WASTE_DRUM = BLOCKS.register("nuclear_waste_drum",
            WasteDrumBlock::new);

    public static final DeferredItem<WasteDrumItem> NUCLEAR_WASTE_DRUM_ITEM = ITEMS.register("nuclear_waste_drum",
            () -> new WasteDrumItem(NUCLEAR_WASTE_DRUM.get(), new Item.Properties().stacksTo(16)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WasteDrumBlockEntity>> NUCLEAR_WASTE_DRUM_ENTITY =
            BLOCK_ENTITIES.register("nuclear_waste_drum", () -> BlockEntityType.Builder
                    .of(WasteDrumBlockEntity::new, NUCLEAR_WASTE_DRUM.get())
                    .build(null));


    public static final DeferredBlock<ReinforcedTankBlock> REINFORCED_TANK = BLOCKS.register(
            "reinforced_tank", () -> new ReinforcedTankBlock());

    public static final DeferredItem<ReinforcedTankItem> REINFORCED_TANK_ITEM = ITEMS.registerItem(
            "reinforced_tank", ReinforcedTankItem::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReinforcedTankBlockEntity>> REINFORCED_TANK_ENTITY =
            BLOCK_ENTITIES.register("reinforced_tank", () -> BlockEntityType.Builder
                    .of(ReinforcedTankBlockEntity::new, REINFORCED_TANK.get())
                    .build(null));

    public static final DeferredBlock<ReinforcedFluidPipeBlock> REINFORCED_FLUID_PIPE = BLOCKS.register(
            "reinforced_fluid_pipe", () -> new ReinforcedFluidPipeBlock());

    public static final DeferredBlock<EncasedReinforcedPipeBlock> ENCASED_REINFORCED_FLUID_PIPE = BLOCKS.register(
            "encased_reinforced_fluid_pipe", () -> new EncasedReinforcedPipeBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion()));

    public static final DeferredItem<BlockItem> REINFORCED_FLUID_PIPE_ITEM = ITEMS.registerItem(
            "reinforced_fluid_pipe",
            properties -> new BlockItem(REINFORCED_FLUID_PIPE.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReinforcedFluidPipeBlockEntity>> REINFORCED_FLUID_PIPE_ENTITY =
            BLOCK_ENTITIES.register("reinforced_fluid_pipe", () -> BlockEntityType.Builder
                    .of(ReinforcedFluidPipeBlockEntity::new, REINFORCED_FLUID_PIPE.get(),
                            ENCASED_REINFORCED_FLUID_PIPE.get())
                    .build(null));

    public static final DeferredBlock<PressuriserBlock> PRESSURISER = BLOCKS.register(
            "pressuriser", () -> new PressuriserBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                            .strength(5.0F, 6.0F)
                            .sound(SoundType.NETHERITE_BLOCK)
                            .noOcclusion()
                            .pushReaction(PushReaction.BLOCK)
                            .isRedstoneConductor((state, level, pos) -> false)
                            .isSuffocating((state, level, pos) -> false)
                            .isViewBlocking((state, level, pos) -> false)));

    public static final DeferredItem<BlockItem> PRESSURISER_ITEM = ITEMS.registerItem(
            "pressuriser", properties -> new BlockItem(PRESSURISER.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PressuriserBlockEntity>> PRESSURISER_ENTITY =
            BLOCK_ENTITIES.register("pressuriser", () -> BlockEntityType.Builder
                    .of(PressuriserBlockEntity::new, PRESSURISER.get())
                    .build(null));

    public static final DeferredBlock<CondenserBlock> CONDENSER = BLOCKS.register("condenser",
            () -> new CondenserBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                    .strength(5.0F, 6.0F)
                    .sound(SoundType.NETHERITE_BLOCK)
                    .noOcclusion()
                    .isValidSpawn(Blocks::never)));

    public static final DeferredItem<BlockItem> CONDENSER_ITEM = ITEMS.registerSimpleBlockItem(CONDENSER);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CondenserBlockEntity>> CONDENSER_ENTITY =
            BLOCK_ENTITIES.register("condenser", () -> BlockEntityType.Builder
                    .of(CondenserBlockEntity::new, CONDENSER.get())
                    .build(null));

    public static final DeferredBlock<CoolingTowerSprayBlock> COOLING_TOWER_SPRAY = BLOCKS.register(
            "cooling_tower_spray", () -> new CoolingTowerSprayBlock(coolingTowerProperties()));

    public static final DeferredBlock<CoolingTowerBasinBlock> COOLING_TOWER_BASIN = BLOCKS.register(
            "cooling_tower_basin", () -> new CoolingTowerBasinBlock(coolingTowerProperties()));

    public static final DeferredItem<BlockItem> COOLING_TOWER_SPRAY_ITEM =
            ITEMS.registerSimpleBlockItem(COOLING_TOWER_SPRAY);

    public static final DeferredItem<BlockItem> COOLING_TOWER_BASIN_ITEM =
            ITEMS.registerSimpleBlockItem(COOLING_TOWER_BASIN);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoolingTowerBlockEntity>> COOLING_TOWER_ENTITY =
            BLOCK_ENTITIES.register("cooling_tower", () -> BlockEntityType.Builder
                    .of(CoolingTowerBlockEntity::new, COOLING_TOWER_SPRAY.get(), COOLING_TOWER_BASIN.get())
                    .build(null));

    public static final DeferredBlock<SteamEmitterBlock> STEAM_EMITTER = BLOCKS.register(
            "steam_emitter", () -> new SteamEmitterBlock(BlockBehaviour.Properties.of()
                    .noCollission()
                    .noLootTable()
                    .replaceable()
                    .noOcclusion()
                    .isValidSpawn(Blocks::never)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamEmitterBlockEntity>> STEAM_EMITTER_ENTITY =
            BLOCK_ENTITIES.register("steam_emitter", () -> BlockEntityType.Builder
                    .of(SteamEmitterBlockEntity::new, STEAM_EMITTER.get())
                    .build(null));

    public static final DeferredBlock<BasicCentrifugeBlock> BASIC_CENTRIFUGE = BLOCKS.register(
            "basic_centrifuge", () -> new BasicCentrifugeBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));

    public static final DeferredItem<BlockItem> BASIC_CENTRIFUGE_ITEM = ITEMS.registerItem(
            "basic_centrifuge", properties -> new BlockItem(BASIC_CENTRIFUGE.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BasicCentrifugeBlockEntity>> BASIC_CENTRIFUGE_ENTITY =
            BLOCK_ENTITIES.register("basic_centrifuge", () -> BlockEntityType.Builder
                    .of(BasicCentrifugeBlockEntity::new, BASIC_CENTRIFUGE.get())
                    .build(null));

    public static final DeferredBlock<IndustrialPumpBlock> INDUSTRIAL_PUMP = BLOCKS.register(
            "industrial_pump", () -> new IndustrialPumpBlock());

    public static final DeferredItem<BlockItem> INDUSTRIAL_PUMP_ITEM = ITEMS.registerItem(
            "industrial_pump", properties -> new BlockItem(INDUSTRIAL_PUMP.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<IndustrialPumpBlockEntity>> INDUSTRIAL_PUMP_ENTITY =
            BLOCK_ENTITIES.register("industrial_pump", () -> BlockEntityType.Builder
                    .of(IndustrialPumpBlockEntity::new, INDUSTRIAL_PUMP.get())
                    .build(null));

    public static final DeferredBlock<TurbineVanesBlock> TURBINE_HP_VANES = BLOCKS.register(
            "turbine_hp_vanes", () -> new TurbineVanesBlock(TurbinePart.HP_VANES, turbineProperties()));

    public static final DeferredItem<BlockItem> TURBINE_HP_VANES_ITEM = ITEMS.registerSimpleBlockItem(TURBINE_HP_VANES);

    public static final DeferredBlock<TurbineRotorBlock> TURBINE_HP_STAGE = BLOCKS.register(
            "turbine_hp_stage", () -> new TurbineRotorBlock(TurbinePart.HP_ROTOR, turbineProperties()));

    public static final DeferredItem<BlockItem> TURBINE_HP_STAGE_ITEM = ITEMS.registerSimpleBlockItem(TURBINE_HP_STAGE);

    public static final DeferredBlock<TurbineRotorBlock> TURBINE_LP_STAGE = BLOCKS.register(
            "turbine_lp_stage", () -> new TurbineRotorBlock(TurbinePart.LP_ROTOR, turbineProperties()));

    public static final DeferredItem<BlockItem> TURBINE_LP_STAGE_ITEM = ITEMS.registerSimpleBlockItem(TURBINE_LP_STAGE);

    public static final DeferredBlock<TurbineVanesBlock> TURBINE_LP_VANES = BLOCKS.register(
            "turbine_lp_vanes", () -> new TurbineVanesBlock(TurbinePart.LP_VANES, turbineProperties()));

    public static final DeferredItem<BlockItem> TURBINE_LP_VANES_ITEM = ITEMS.registerSimpleBlockItem(TURBINE_LP_VANES);

    public static final DeferredBlock<TurbineSteamChestBlock> TURBINE_STEAM_CHEST = BLOCKS.register(
            "turbine_steam_chest", () -> new TurbineSteamChestBlock(turbineProperties().noLootTable()));

    public static final DeferredBlock<TurbineExhaustHoodBlock> TURBINE_EXHAUST_HOOD = BLOCKS.register(
            "turbine_exhaust_hood", () -> new TurbineExhaustHoodBlock(turbineProperties().noLootTable()));

    public static final DeferredBlock<TurbineCasingBlock> TURBINE_CASING = BLOCKS.register(
            "turbine_casing", () -> new TurbineCasingBlock(turbineProperties().noLootTable().dynamicShape()));

    public static final DeferredBlock<TurbinePortBlock> TURBINE_STEAM_INLET = BLOCKS.register(
            "turbine_steam_inlet", () -> new TurbinePortBlock(TurbinePortBlock.Role.INLET,
                    turbineProperties().noLootTable()));

    public static final DeferredBlock<TurbinePortBlock> TURBINE_STEAM_EXHAUST = BLOCKS.register(
            "turbine_steam_exhaust", () -> new TurbinePortBlock(TurbinePortBlock.Role.EXHAUST,
                    turbineProperties().noLootTable()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineSteamChestBlockEntity>> TURBINE_STEAM_CHEST_ENTITY =
            BLOCK_ENTITIES.register("turbine_steam_chest", () -> BlockEntityType.Builder
                    .of(TurbineSteamChestBlockEntity::new, TURBINE_STEAM_CHEST.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineRotorBlockEntity>> TURBINE_ROTOR_ENTITY =
            BLOCK_ENTITIES.register("turbine_rotor", () -> BlockEntityType.Builder
                    .of(TurbineRotorBlockEntity::new, TURBINE_HP_STAGE.get(), TURBINE_LP_STAGE.get(),
                            TURBINE_HP_VANES.get(), TURBINE_LP_VANES.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineGeneratorBlockEntity>> TURBINE_GENERATOR_ENTITY =
            BLOCK_ENTITIES.register("turbine_generator", () -> BlockEntityType.Builder
                    .of(TurbineGeneratorBlockEntity::new, TURBINE_EXHAUST_HOOD.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbinePortBlockEntity>> TURBINE_PORT_ENTITY =
            BLOCK_ENTITIES.register("turbine_port", () -> BlockEntityType.Builder
                    .of(TurbinePortBlockEntity::new, TURBINE_STEAM_INLET.get(), TURBINE_STEAM_EXHAUST.get())
                    .build(null));

    public static final DeferredBlock<GeneratorBlock> ELECTRIC_GENERATOR = BLOCKS.register(
            "electric_generator", () -> new GeneratorBlock(turbineProperties()));

    public static final DeferredItem<GeneratorItem> ELECTRIC_GENERATOR_ITEM = ITEMS.registerItem(
            "electric_generator", properties -> new GeneratorItem(ELECTRIC_GENERATOR.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GeneratorBlockEntity>> ELECTRIC_GENERATOR_ENTITY =
            BLOCK_ENTITIES.register("electric_generator", () -> BlockEntityType.Builder
                    .of(GeneratorBlockEntity::new, ELECTRIC_GENERATOR.get())
                    .build(null));

    public static final DeferredBlock<CableBlock> CABLE = BLOCKS.register("cable",
            () -> new CableBlock(false, cableProperties()));

    public static final DeferredBlock<CableBlock> INSULATED_CABLE = BLOCKS.register("insulated_cable",
            () -> new CableBlock(true, cableProperties().mapColor(MapColor.COLOR_GREEN).sound(SoundType.WET_GRASS)));

    public static final DeferredBlock<CableConnectorBlock> CABLE_CONNECTOR = BLOCKS.register("cable_connector",
            () -> new CableConnectorBlock(cableProperties().mapColor(MapColor.TERRACOTTA_YELLOW)));

    public static final DeferredBlock<CableJunctionBlock> CABLE_SPLITTER = BLOCKS.register("cable_splitter",
            () -> new CableJunctionBlock(false, junctionProperties()));

    public static final DeferredBlock<CableJunctionBlock> CABLE_MERGER = BLOCKS.register("cable_merger",
            () -> new CableJunctionBlock(true, junctionProperties()));

    public static final List<DeferredBlock<EncasedCableBlock>> ENCASED_CABLES = List.of(
            encasedCable("andesite", AllBlocks.ANDESITE_CASING::get, SoundType.WOOD),
            encasedCable("copper", AllBlocks.COPPER_CASING::get, SoundType.COPPER),
            encasedCable("brass", AllBlocks.BRASS_CASING::get, SoundType.WOOD),
            encasedCable("steel", () -> SplittheAtom.STEEL_CASING.get(), SoundType.COPPER),
            encasedCable("railway", AllBlocks.RAILWAY_CASING::get, SoundType.NETHERITE_BLOCK),
            encasedCable("shadow_steel", AllBlocks.SHADOW_STEEL_CASING::get, SoundType.WOOD),
            encasedCable("refined_radiance", AllBlocks.REFINED_RADIANCE_CASING::get, SoundType.WOOD));

    public static final DeferredItem<BlockItem> CABLE_ITEM = ITEMS.registerSimpleBlockItem(CABLE);

    public static final DeferredItem<BlockItem> INSULATED_CABLE_ITEM = ITEMS.registerSimpleBlockItem(INSULATED_CABLE);

    public static final DeferredItem<BlockItem> CABLE_CONNECTOR_ITEM = ITEMS.registerSimpleBlockItem(CABLE_CONNECTOR);

    public static final DeferredItem<BlockItem> CABLE_SPLITTER_ITEM = ITEMS.registerSimpleBlockItem(CABLE_SPLITTER);

    public static final DeferredItem<BlockItem> CABLE_MERGER_ITEM = ITEMS.registerSimpleBlockItem(CABLE_MERGER);

    public static final DeferredItem<Item> STEEL_CABLE = SteelCables.LOADED
            ? ITEMS.register("steel_cable", SteelCableItem::bare) : null;

    public static final DeferredItem<Item> INSULATED_STEEL_CABLE = SteelCables.LOADED
            ? ITEMS.register("insulated_steel_cable", SteelCableItem::insulated) : null;

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableConnectorBlockEntity>> CABLE_CONNECTOR_ENTITY =
            BLOCK_ENTITIES.register("cable_connector", () -> BlockEntityType.Builder
                    .<CableConnectorBlockEntity>of((pos, state) -> new CableConnectorBlockEntity(
                            SplittheAtom.CABLE_CONNECTOR_ENTITY.get(), pos, state), CABLE_CONNECTOR.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableBlockEntity>> CABLE_ENTITY =
            BLOCK_ENTITIES.register("cable", () -> BlockEntityType.Builder
                    .<CableBlockEntity>of((pos, state) -> new CableBlockEntity(SplittheAtom.CABLE_ENTITY.get(), pos,
                            state), CABLE.get(), INSULATED_CABLE.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CableJunctionBlockEntity>> CABLE_JUNCTION_ENTITY =
            BLOCK_ENTITIES.register("cable_junction", () -> BlockEntityType.Builder
                    .<CableJunctionBlockEntity>of((pos, state) -> new CableJunctionBlockEntity(
                            SplittheAtom.CABLE_JUNCTION_ENTITY.get(), pos, state), CABLE_SPLITTER.get(),
                            CABLE_MERGER.get())
                    .build(null));

    public static final DeferredBlock<AccumulatorBlock> ACCUMULATOR = BLOCKS.register("accumulator",
            () -> new AccumulatorBlock(junctionProperties().strength(3.0F, 6.0F)
                    .isRedstoneConductor((state, level, pos) -> false)));

    public static final DeferredItem<AccumulatorItem> ACCUMULATOR_ITEM = ITEMS.registerItem("accumulator",
            properties -> new AccumulatorItem(ACCUMULATOR.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AccumulatorBlockEntity>> ACCUMULATOR_ENTITY =
            BLOCK_ENTITIES.register("accumulator", () -> BlockEntityType.Builder
                    .<AccumulatorBlockEntity>of((pos, state) -> new AccumulatorBlockEntity(
                            SplittheAtom.ACCUMULATOR_ENTITY.get(), pos, state), ACCUMULATOR.get())
                    .build(null));

    public static final DeferredBlock<HorizontalAccumulatorBlock> HORIZONTAL_ACCUMULATOR = BLOCKS.register(
            "horizontal_accumulator", () -> new HorizontalAccumulatorBlock(junctionProperties().strength(3.0F, 6.0F)
                    .isRedstoneConductor((state, level, pos) -> false)));

    public static final DeferredItem<AccumulatorItem> HORIZONTAL_ACCUMULATOR_ITEM = ITEMS.registerItem(
            "horizontal_accumulator", properties -> new AccumulatorItem(HORIZONTAL_ACCUMULATOR.get(), properties));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AccumulatorBlockEntity>> HORIZONTAL_ACCUMULATOR_ENTITY =
            BLOCK_ENTITIES.register("horizontal_accumulator", () -> BlockEntityType.Builder
                    .<AccumulatorBlockEntity>of((pos, state) -> new AccumulatorBlockEntity(
                            SplittheAtom.HORIZONTAL_ACCUMULATOR_ENTITY.get(), pos, state), HORIZONTAL_ACCUMULATOR.get())
                    .build(null));

    public static final DeferredBlock<NuclearBombBlock> NUCLEAR_BOMB_SMALL = BLOCKS.register("nuclear_bomb_small",
            () -> new NuclearBombBlock(NuclearBombTier.SMALL, bombProperties()));

    public static final DeferredBlock<NuclearBombBlock> NUCLEAR_BOMB_MEDIUM = BLOCKS.register("nuclear_bomb_medium",
            () -> new NuclearBombBlock(NuclearBombTier.MEDIUM, bombProperties()));

    public static final DeferredBlock<NuclearBombBlock> NUCLEAR_BOMB_LARGE = BLOCKS.register("nuclear_bomb_large",
            () -> new NuclearBombBlock(NuclearBombTier.LARGE, bombProperties()));

    public static final DeferredBlock<NuclearBombStandBlock> NUCLEAR_BOMB_STAND_SMALL = BLOCKS.register("nuclear_bomb_stand_small",
            () -> new NuclearBombStandBlock(NuclearBombTier.SMALL_STAND, standProperties()));

    public static final DeferredBlock<NuclearBombStandBlock> NUCLEAR_BOMB_STAND_MEDIUM = BLOCKS.register("nuclear_bomb_stand_medium",
            () -> new NuclearBombStandBlock(NuclearBombTier.MEDIUM_STAND, standProperties()));

    public static final DeferredBlock<NuclearBombStandBlock> NUCLEAR_BOMB_STAND_LARGE = BLOCKS.register("nuclear_bomb_stand_large",
            () -> new NuclearBombStandBlock(NuclearBombTier.LARGE_STAND, standProperties()));

    public static final DeferredBlock<NuclearBombPartBlock> NUCLEAR_BOMB_PART = BLOCKS.register("nuclear_bomb_part",
            () -> new NuclearBombPartBlock(bombProperties().noLootTable()));

    public static final DeferredItem<NuclearBombItem> NUCLEAR_BOMB_SMALL_ITEM = ITEMS.registerItem("nuclear_bomb_small",
            properties -> new NuclearBombItem(NUCLEAR_BOMB_SMALL.get(), properties.stacksTo(1)));

    public static final DeferredItem<NuclearBombItem> NUCLEAR_BOMB_MEDIUM_ITEM = ITEMS.registerItem("nuclear_bomb_medium",
            properties -> new NuclearBombItem(NUCLEAR_BOMB_MEDIUM.get(), properties.stacksTo(1)));

    public static final DeferredItem<NuclearBombItem> NUCLEAR_BOMB_LARGE_ITEM = ITEMS.registerItem("nuclear_bomb_large",
            properties -> new NuclearBombItem(NUCLEAR_BOMB_LARGE.get(), properties.stacksTo(1)));

    public static final DeferredItem<NuclearBombItem> NUCLEAR_BOMB_STAND_SMALL_ITEM = ITEMS.registerItem("nuclear_bomb_stand_small",
            properties -> new NuclearBombItem(NUCLEAR_BOMB_STAND_SMALL.get(), properties));

    public static final DeferredItem<NuclearBombItem> NUCLEAR_BOMB_STAND_MEDIUM_ITEM = ITEMS.registerItem("nuclear_bomb_stand_medium",
            properties -> new NuclearBombItem(NUCLEAR_BOMB_STAND_MEDIUM.get(), properties));

    public static final DeferredItem<NuclearBombItem> NUCLEAR_BOMB_STAND_LARGE_ITEM = ITEMS.registerItem("nuclear_bomb_stand_large",
            properties -> new NuclearBombItem(NUCLEAR_BOMB_STAND_LARGE.get(), properties));

    public static final DeferredItem<BombFuseItem> TIMED_FUSE = ITEMS.registerItem("timed_fuse",
            properties -> new BombFuseItem(BombFuse.TIMED, properties.stacksTo(16)));

    public static final DeferredItem<BombFuseItem> ALTITUDE_FUSE = ITEMS.registerItem("altitude_fuse",
            properties -> new BombFuseItem(BombFuse.ALTITUDE, properties.stacksTo(16)));

    public static final DeferredItem<BombFuseItem> IMPACT_FUSE = ITEMS.registerItem("impact_fuse",
            properties -> new BombFuseItem(BombFuse.IMPACT, properties.stacksTo(16)));

    public static final ResourceKey<JukeboxSong> GEIGER_SONG = ResourceKey.create(Registries.JUKEBOX_SONG,
            ResourceLocation.fromNamespaceAndPath(MODID, "geiger"));

    public static final DeferredItem<Item> MUSIC_DISC_GEIGER = ITEMS.registerSimpleItem("music_disc_geiger",
            new Item.Properties().stacksTo(1).rarity(Rarity.RARE).jukeboxPlayable(GEIGER_SONG));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NuclearBombBlockEntity>> NUCLEAR_BOMB_ENTITY =
            BLOCK_ENTITIES.register("nuclear_bomb", () -> BlockEntityType.Builder
                    .of(NuclearBombBlockEntity::new, NUCLEAR_BOMB_SMALL.get(), NUCLEAR_BOMB_MEDIUM.get(),
                            NUCLEAR_BOMB_LARGE.get())
                    .build(null));


    public static final DeferredItem<Item> DEPLETED_URANIUM_TAMPER = ITEMS.registerSimpleItem("depleted_uranium_tamper");

    public static final DeferredItem<Item> HIGH_EXPLOSIVE = ITEMS.registerSimpleItem("high_explosive");

    public static final DeferredItem<Item> EXPLOSIVE_LENS = ITEMS.registerSimpleItem("explosive_lens");

    public static final DeferredItem<Item> NEUTRON_INITIATOR = ITEMS.registerSimpleItem("neutron_initiator");

    public static final DeferredItem<Item> FIRING_SET = ITEMS.registerSimpleItem("firing_set");

    public static final DeferredItem<Item> URANIUM_PIT = ITEMS.registerSimpleItem("uranium_pit");

    public static final DeferredItem<Item> FUSION_SECONDARY = ITEMS.registerSimpleItem("fusion_secondary");

    public static final DeferredItem<SequencedAssemblyItem> UNFINISHED_WARHEAD_PART = ITEMS.registerItem(
            "unfinished_warhead_part", SequencedAssemblyItem::new);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB =
            CREATIVE_MODE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.sta.main"))
                    .icon(() -> NUCLEAR_WASTE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(URANIUM_ORE_ITEM.get());
                        output.accept(DEEPSLATE_URANIUM_ORE_ITEM.get());
                        output.accept(URANIUM_BEARING_PEGMATITE_ITEM.get());
                        output.accept(FLUORITE_ORE_ITEM.get());
                        output.accept(ZIRCONIUM_ORE_ITEM.get());
                        output.accept(RAW_URANIUM_ITEM.get());
                        output.accept(RAW_FLUORITE.get());
                        output.accept(RAW_ZIRCONIUM.get());
                        output.accept(RAW_URANIUM_BLOCK_ITEM.get());
                        output.accept(RAW_FLUORITE_BLOCK_ITEM.get());
                        output.accept(RAW_ZIRCONIUM_BLOCK_ITEM.get());
                        output.accept(StaFluids.MINERAL_BRINE_BUCKET.get());
                        output.accept(PEGMATITE_ITEM.get());
                        PegmatitePalette.addToTab(output);
                        output.accept(HEAVY_MINERAL_GRIT.get());
                        output.accept(URANINITE_TRACES.get());
                        output.accept(CRUSHED_URANIUM_ORE.get());
                        output.accept(StaFluids.URANIUM_SOLUTION_BUCKET.get());
                        output.accept(YELLOWCAKE.get());
                        output.accept(CRUSHED_FLUORITE.get());
                        output.accept(FLUORIDE.get());
                        output.accept(URANIUM_HEXAFLUORIDE.get());
                        output.accept(URANIUM_OXIDE_POWDER.get());
                        output.accept(FUEL_PELLET.get());
                        output.accept(ZIRCONIUM_INGOT.get());
                        output.accept(STEEL_INGOT.get());
                        output.accept(STEEL_SHEET.get());
                        output.accept(FUEL_ROD_ITEM.get());
                        output.accept(CONTROL_ROD_ITEM.get());
                        output.accept(CONTROL_ROD_GUIDE_ITEM.get());
                        output.accept(FUEL_GRAPPLE_ITEM.get());
                        output.accept(REACTOR_HEAT_PIPE_ITEM.get());
                        output.accept(REACTOR_GLASS_CASING_ITEM.get());
                        output.accept(NUCLEAR_WASTE.get());
                        output.accept(CORIUM_ITEM.get());
                        output.accept(NUCLEAR_WASTE_DRUM_ITEM.get());
                        output.accept(REINFORCED_TANK_ITEM.get());
                        output.accept(PRESSURISER_ITEM.get());
                        output.accept(REINFORCED_FLUID_PIPE_ITEM.get());
                        output.accept(INDUSTRIAL_PUMP_ITEM.get());
                        output.accept(STEEL_CASING_ITEM.get());
                        output.accept(TURBINE_HP_VANES_ITEM.get());
                        output.accept(TURBINE_HP_STAGE_ITEM.get());
                        output.accept(TURBINE_LP_VANES_ITEM.get());
                        output.accept(TURBINE_LP_STAGE_ITEM.get());
                        output.accept(ELECTRIC_GENERATOR_ITEM.get());
                        output.accept(CABLE_ITEM.get());
                        output.accept(INSULATED_CABLE_ITEM.get());
                        output.accept(CABLE_CONNECTOR_ITEM.get());
                        output.accept(CABLE_SPLITTER_ITEM.get());
                        output.accept(CABLE_MERGER_ITEM.get());
                        if (STEEL_CABLE != null) {
                            output.accept(STEEL_CABLE.get());
                            output.accept(INSULATED_STEEL_CABLE.get());
                        }
                        output.accept(ACCUMULATOR_ITEM.get());
                        output.accept(HORIZONTAL_ACCUMULATOR_ITEM.get());
                        Instruments.addToTab(output);
                        Sirens.addToTab(output);
                        output.accept(CONDENSER_ITEM.get());
                        output.accept(COOLING_TOWER_SPRAY_ITEM.get());
                        output.accept(COOLING_TOWER_BASIN_ITEM.get());
                        output.accept(BASIC_CENTRIFUGE_ITEM.get());
                        output.accept(STEEL_VAT_ITEM.get());
                        output.accept(DEPLETED_URANIUM_TAMPER.get());
                        output.accept(HIGH_EXPLOSIVE.get());
                        output.accept(EXPLOSIVE_LENS.get());
                        output.accept(NEUTRON_INITIATOR.get());
                        output.accept(FIRING_SET.get());
                        output.accept(URANIUM_PIT.get());
                        output.accept(FUSION_SECONDARY.get());
                        output.accept(NUCLEAR_BOMB_SMALL_ITEM.get());
                        output.accept(NUCLEAR_BOMB_MEDIUM_ITEM.get());
                        output.accept(NUCLEAR_BOMB_LARGE_ITEM.get());
                        output.accept(NUCLEAR_BOMB_STAND_SMALL_ITEM.get());
                        output.accept(NUCLEAR_BOMB_STAND_MEDIUM_ITEM.get());
                        output.accept(NUCLEAR_BOMB_STAND_LARGE_ITEM.get());
                        output.accept(TIMED_FUSE.get());
                        output.accept(ALTITUDE_FUSE.get());
                        output.accept(IMPACT_FUSE.get());
                        RadiationRegistry.addToTab(output);
                        FlashlightRegistry.addToTab(output);
                        output.accept(MUSIC_DISC_GEIGER.get());
                    })
                    .build());

    public SplittheAtom(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::commonSetup);
        BombChunkLoading.register(modEventBus);
        modContainer.registerConfig(ModConfig.Type.CLIENT, StaClientConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.COMMON, RadiationConfig.SPEC, "sta-radiation.toml");
        modContainer.registerConfig(ModConfig.Type.COMMON, WorldgenConfig.SPEC, "sta-worldgen.toml");
        modContainer.registerConfig(ModConfig.Type.SERVER, BombConfig.SPEC, "sta-bombs.toml");
        if (FMLEnvironment.dist.isClient()) {
            StaVisualsPrompt.register(modContainer);
            modEventBus.addListener(SplittheAtom::onRegisterRenderers);
            modEventBus.addListener(SplittheAtom::onModelBake);
            modEventBus.addListener(SplittheAtom::onRegisterAdditionalModels);
            modEventBus.addListener(SplittheAtom::onRegisterClientExtensions);
            StaParticleRegistration.registerClientHooks(modEventBus);
            CherenkovClient.registerClientHooks(modEventBus);
            NukeClient.registerClientHooks(modEventBus);
            RadiationClient.registerClientHooks(modEventBus);
            FlashlightClient.registerClientHooks(modEventBus);
            modEventBus.addListener(TurbineClient::onClientSetup);
            StaHints.register();
            modEventBus.addListener(CoolingTowerClient::registerBlockColors);
            modEventBus.addListener(CondenserClient::registerBlockColors);
            modEventBus.addListener(CondenserClient::registerItemColors);
            modEventBus.addListener(FuelRodClient::registerBlockColors);
            modEventBus.addListener(FuelRodClient::registerItemColors);
            modEventBus.addListener(PressuriserClient::onClientSetup);
            modEventBus.addListener(GeneratorClient::onClientSetup);
            modEventBus.addListener(CableClient::onClientSetup);
            if (SteelCables.LOADED) {
                SteelCableClient.init();
            }
            modEventBus.addListener(SteelCasingClient::onClientSetup);
            modEventBus.addListener(PegmatitePaletteClient::onClientSetup);
            modEventBus.addListener(UraniumSolutionClientExtensions::onClientSetup);
            modEventBus.addListener(MineralBrineClientExtensions::onClientSetup);
            modEventBus.addListener(NuclearBombClient::onRegisterClientExtensions);
            NuclearBombClient.init();
            NozzleWrenchClient.init();
            PonderIndex.addPlugin(new StaPonderPlugin());
        }

        Instruments.init();
        NozzleWrench.init();
        Sirens.init();
        PegmatitePalette.init();
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        StaFeatures.FEATURES.register(modEventBus);
        DepositEnabledCondition.CONDITIONS.register(modEventBus);
        StaFluids.FLUIDS.register(modEventBus);
        StaFluids.FLUID_TYPES.register(modEventBus);
        StaFluids.BLOCKS.register(modEventBus);
        StaFluids.ITEMS.register(modEventBus);
        StaParticles.PARTICLES.register(modEventBus);
        StaSounds.SOUNDS.register(modEventBus);
        Enrichment.DATA_COMPONENTS.register(modEventBus);
        Burnup.DATA_COMPONENTS.register(modEventBus);
        EnrichmentShapedRecipe.RECIPE_SERIALIZERS.register(modEventBus);
        RadiationRegistry.register(modEventBus);
        FlashlightRegistry.register(modEventBus);
        SteamBurns.register(modEventBus);
        CentrifugeArmPoint.register(modEventBus);
        StaDisplaySources.register(modEventBus);
        IrradiateHitAction.register(modEventBus);

        modEventBus.addListener(ReinforcedTankBlockEntity::registerCapabilities);
        modEventBus.addListener(TurbinePortBlockEntity::registerCapabilities);
        modEventBus.addListener(BasicCentrifugeBlockEntity::registerCapabilities);
        modEventBus.addListener(WasteDrumBlockEntity::registerCapabilities);
        modEventBus.addListener(SteelVatBlockEntity::registerCapabilities);
        modEventBus.addListener(CondenserBlockEntity::registerCapabilities);
        modEventBus.addListener(CoolingTowerBlockEntity::registerCapabilities);
        modEventBus.addListener(PressuriserBlock::registerCapabilities);
        modEventBus.addListener(GeneratorBlockEntity::registerCapabilities);
        modEventBus.addListener(CableConnectorBlockEntity::registerCapabilities);
        modEventBus.addListener(AccumulatorBlockEntity::registerCapabilities);
        if (ModList.get().isLoaded("computercraft")) {
            ComputerCraftCompat.init(modEventBus);
        }

        NeoForge.EVENT_BUS.addListener(StaCommands::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(Enrichment::onTooltip);
        NeoForge.EVENT_BUS.addListener(SplittheAtom::onLevelTick);
        NeoForge.EVENT_BUS.addListener(SplittheAtom::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(HydrogenClouds::onLevelTick);
        NeoForge.EVENT_BUS.addListener(HydrogenClouds::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(DraftSite::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(SteamBurns::onLevelUnload);
        SableCompat.registerEvents();
    }

    private static BlockBehaviour.Properties coolingTowerProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                .strength(5.0F, 6.0F)
                .noOcclusion()
                .isValidSpawn(Blocks::never);
    }

    private static BlockBehaviour.Properties turbineProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                .strength(5.0F, 6.0F)
                .sound(SoundType.NETHERITE_BLOCK)
                .noOcclusion()
                .isValidSpawn(Blocks::never)
                .isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false)
                .isViewBlocking((state, level, pos) -> false);
    }

    private static BlockBehaviour.Properties cableProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
                .strength(1.5F, 4.0F)
                .noOcclusion()
                .isValidSpawn(Blocks::never)
                .isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false)
                .isViewBlocking((state, level, pos) -> false);
    }

    private static BlockBehaviour.Properties junctionProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE)
                .mapColor(MapColor.TERRACOTTA_BROWN)
                .sound(SoundType.WOOD)
                .noOcclusion();
    }

    private static DeferredBlock<EncasedCableBlock> encasedCable(String casing, Supplier<? extends Block> block,
            SoundType sound) {
        return BLOCKS.register(casing + "_encased_cable", () -> new EncasedCableBlock(block,
                BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).mapColor(MapColor.PODZOL).sound(sound)));
    }

    private static BlockBehaviour.Properties bombProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                .strength(12.0F, 600.0F)
                .sound(SoundType.NETHERITE_BLOCK)
                .noOcclusion()
                .forceSolidOn()
                .pushReaction(PushReaction.BLOCK)
                .isValidSpawn(Blocks::never)
                .isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false)
                .isViewBlocking((state, level, pos) -> false);
    }

    private static BlockBehaviour.Properties standProperties() {
        return bombProperties().strength(4.0F, 12.0F).sound(SoundType.WOOD);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(REINFORCED_TANK_ENTITY.get(), ReinforcedTankRenderer::new);
        event.registerBlockEntityRenderer(BASIC_CENTRIFUGE_ENTITY.get(), BasicCentrifugeRenderer::new);
        event.registerBlockEntityRenderer(INDUSTRIAL_PUMP_ENTITY.get(), IndustrialPumpRenderer::new);
        event.registerBlockEntityRenderer(STEEL_VAT_ENTITY.get(), SteelVatRenderer::new);
        event.registerBlockEntityRenderer(FUEL_ROD_ENTITY.get(), FuelRodRenderer::new);
        event.registerBlockEntityRenderer(FUEL_GRAPPLE_ENTITY.get(), FuelGrappleRenderer::new);
        TurbineClient.registerRenderers(event);
        PressuriserClient.registerRenderers(event);
        GeneratorClient.registerRenderers(event);
        if (SteelCables.LOADED) {
            SteelCableClient.registerRenderers(event);
        }
        event.registerBlockEntityRenderer(NUCLEAR_BOMB_ENTITY.get(), NuclearBombRenderer::new);
        InstrumentClient.registerRenderers(event);
        SirenClient.registerRenderers(event);
    }

    private static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        event.register(BasicCentrifugeRenderer.BASIN_MODEL);
        event.register(BasicCentrifugeRenderer.COG_MODEL);
        event.register(BasicCentrifugeRenderer.LID_MODEL);
        IndustrialPumpRenderer.registerAdditionalModels(event);
        FuelRodRenderer.registerAdditionalModels(event);
        FuelGrappleRenderer.registerAdditionalModels(event);
        ReinforcedPipeModel.registerAdditionalModels(event);
        TurbineClient.registerAdditionalModels(event);
        GeneratorClient.registerAdditionalModels(event);
        NuclearBombRenderer.registerAdditionalModels(event);
        InstrumentClient.registerAdditionalModels(event);
        SirenClient.registerAdditionalModels(event);
    }

    private static void onModelBake(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        int wrapped = 0;
        for (var state : REINFORCED_TANK.get().getStateDefinition().getPossibleStates()) {
            ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
            BakedModel model = models.get(location);
            if (model != null) {
                models.put(location, new ReinforcedTankModel(model));
                wrapped++;
            }
        }
        for (Block pipe : List.of(REINFORCED_FLUID_PIPE.get(), ENCASED_REINFORCED_FLUID_PIPE.get())) {
            for (var state : pipe.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = models.get(location);
                if (model != null && !(model instanceof ReinforcedPipeModel)) {
                    models.put(location, ReinforcedPipeModel.withAO(model));
                    wrapped++;
                }
            }
        }
        for (Block cable : List.of(CABLE.get(), INSULATED_CABLE.get(), REACTOR_HEAT_PIPE.get())) {
            for (var state : cable.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = models.get(location);
                if (model != null && !(model instanceof CableModel)) {
                    models.put(location, new CableModel(model));
                    wrapped++;
                }
            }
        }
        LOGGER.debug("Wrapped {} sta block models", wrapped);
    }

    private static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {

            @Override
            public int getTintColor() {
                return StaFluids.STEAM_TINT;
            }

            @Override
            public ResourceLocation getStillTexture() {
                return StaFluids.STEAM_TEXTURE;
            }

            @Override
            public ResourceLocation getFlowingTexture() {
                return StaFluids.STEAM_TEXTURE;
            }
        }, StaFluids.STEAM_TYPE.get());
        event.registerFluidType(new UraniumSolutionClientExtensions(), StaFluids.URANIUM_SOLUTION_TYPE.get());
        event.registerFluidType(new MineralBrineClientExtensions(), StaFluids.MINERAL_BRINE_TYPE.get());
    }

    private static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            WaterHeat.tick(level);
            SteamBurns.tick(level);
            ReactorPlantDemo.tick(level);
            net.multyfora.sta.reactor.ReactorScenarios.tick(level);
            BigReactorPlantDemo.tick(level);
            CoolingTowerDemo.tick(level);
            if (level.dimension() == Level.OVERWORLD) {
                PonderExport.tick(level);
                BurstDemo.tick(level);
                SteamDemo.tick(level);
            }
        }
    }

    private static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            WaterHeat.clearPending(level);
            ReactorPlantDemo.clear(level);
            net.multyfora.sta.reactor.ReactorScenarios.clear(level);
            BigReactorPlantDemo.clear(level);
            CoolingTowerDemo.clear(level);
            FlashlightBeams.clear(level);
        }
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            SteelVatBlock.registerMovementChecks();
            ControlRodBlock.registerMovementChecks();
            ControlRodGuideBlock.registerMovementChecks();
            FuelGrappleBlock.registerMovementChecks();
            NuclearBombFootprintBlock.registerMovementChecks();
            if (ModList.get().isLoaded("simulated")) {
                SimulatedBombAssembly.register();
            }
            RadiationSources.bootstrap();
            MineralBrineInteractions.register();
            Brinelogging.refreshFluidCaches();
            BlockStressValues.IMPACTS.register(PRESSURISER.get(), () -> HeatTuning.PRESSURISER_STRESS_IMPACT);
            EncasingRegistry.addVariant(REINFORCED_FLUID_PIPE.get(), ENCASED_REINFORCED_FLUID_PIPE.get());
            EncasingRegistry.addVariant(REACTOR_HEAT_PIPE.get(), ENCASED_HEAT_PIPE.get());
        });
    }
}
