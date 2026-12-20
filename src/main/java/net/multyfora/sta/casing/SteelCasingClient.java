package net.multyfora.sta.casing;

import com.simibubi.create.CreateClient;
import com.simibubi.create.content.decoration.encasing.EncasedCTBehaviour;
import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import com.simibubi.create.foundation.block.connected.CTModel;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour;
import com.simibubi.create.foundation.block.connected.SimpleCTBehaviour;

import org.jetbrains.annotations.Nullable;

import net.multyfora.sta.SplittheAtom;
import net.multyfora.sta.reactor.ControlRodGuideBlock;
import net.multyfora.sta.vat.SteelVatBlock;
import net.multyfora.sta.vat.SteelVatStructure;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@OnlyIn(Dist.CLIENT)
public class SteelCasingClient {

    public static final CTSpriteShiftEntry CASING = CTSpriteShifter.getCT(
            AllCTTypes.OMNIDIRECTIONAL,
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/steel_casing"),
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/steel_casing_connected"));

    public static final ConnectedTextureBehaviour BEHAVIOUR = new EncasedCTBehaviour(CASING);

    public static final CTSpriteShiftEntry REACTOR_CASING = CTSpriteShifter.getCT(
            AllCTTypes.OMNIDIRECTIONAL,
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_casing"),
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_casing_connected"));

    public static final CTSpriteShiftEntry REACTOR_TOP = CTSpriteShifter.getCT(
            AllCTTypes.OMNIDIRECTIONAL,
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_casing"),
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_casing_top_connected"));

    public static final CTSpriteShiftEntry REACTOR_BOTTOM = CTSpriteShifter.getCT(
            AllCTTypes.OMNIDIRECTIONAL,
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_casing"),
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_casing_bottom_connected"));

    public static final CTSpriteShiftEntry REACTOR_GLASS = CTSpriteShifter.getCT(
            AllCTTypes.OMNIDIRECTIONAL,
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_glass_casing"),
            ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "block/reactor_glass_casing_connected"));

    private static SteelVatStructure.Part partOf(BlockState state) {
        if (state.getBlock() instanceof ControlRodGuideBlock) {
            return SteelVatStructure.Part.LID;
        }
        return state.hasProperty(SteelVatBlock.PART) ? state.getValue(SteelVatBlock.PART) : SteelVatStructure.Part.WALL;
    }

    private static boolean casing(BlockState state) {
        return state.is(SplittheAtom.STEEL_VAT.get()) || state.getBlock() instanceof ControlRodGuideBlock;
    }

    private static class ReactorCasingCTBehaviour extends ConnectedTextureBehaviour.Base {

        @Override
        public CTSpriteShiftEntry getShift(BlockState state, Direction direction, @Nullable TextureAtlasSprite sprite) {
            if (direction.getAxis() != Direction.Axis.Y) {
                return state.getBlock() instanceof ControlRodGuideBlock ? null : REACTOR_CASING;
            }
            return switch (partOf(state)) {
                case LID -> REACTOR_TOP;
                case FLOOR -> REACTOR_BOTTOM;
                case WALL -> REACTOR_CASING;
            };
        }

        @Override
        public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
                BlockPos otherPos, Direction face) {
            if (isBeingBlocked(state, reader, pos, otherPos, face) || !casing(state) || !casing(other)) {
                return false;
            }
            return face.getAxis() != Direction.Axis.Y || partOf(state) == partOf(other);
        }
    }

    public static void onClientSetup(FMLClientSetupEvent event) {
        CreateClient.CASING_CONNECTIVITY.makeCasing(SplittheAtom.STEEL_CASING.get(), CASING);
        CreateClient.MODEL_SWAPPER.getCustomBlockModels()
                .register(ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "steel_casing"),
                        model -> new CTModel(model, BEHAVIOUR));
        CreateClient.MODEL_SWAPPER.getCustomBlockModels()
                .register(ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "steel_vat"),
                        model -> new CTModel(model, new ReactorCasingCTBehaviour()));
        CreateClient.MODEL_SWAPPER.getCustomBlockModels()
                .register(ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "control_rod_guide"),
                        model -> new CTModel(model, new ReactorCasingCTBehaviour()));
        CreateClient.MODEL_SWAPPER.getCustomBlockModels()
                .register(ResourceLocation.fromNamespaceAndPath(SplittheAtom.MODID, "reactor_glass_casing"),
                        model -> new CTModel(model, new SimpleCTBehaviour(REACTOR_GLASS)));
    }
}
