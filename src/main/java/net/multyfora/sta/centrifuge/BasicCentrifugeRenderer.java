package net.multyfora.sta.centrifuge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;


import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

public class BasicCentrifugeRenderer extends KineticBlockEntityRenderer<BasicCentrifugeBlockEntity> {

    public static final PartialModel BASIN_MODEL = PartialModel.of(ResourceLocation.fromNamespaceAndPath("sta", "block/basic_centrifuge_basin"));
    public static final ModelResourceLocation LID_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("sta", "block/basic_centrifuge_lid"));

    private static final float OPEN_ANGLE = 110.0F;
    private static final double HINGE_X = 0.5D;
    private static final double HINGE_Y = 15.0D / 16.0D;
    private static final double HINGE_Z = 15.1D / 16.0D;

    public BasicCentrifugeRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }


    @Override
    public void renderSafe(BasicCentrifugeBlockEntity blockEntity, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockState state = blockEntity.getBlockState();
        RandomSource random = RandomSource.create(42L);
        RenderType renderType = RenderType.cutoutMipped();

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(blockEntity.renderAngle(partialTick)));
        poseStack.translate(-0.5D, -0.5D, -0.5D);
        poseStack.popPose();

        SuperByteBuffer cog = CachedBuffers.partialFacing(BASIN_MODEL, state);
        RenderType type = getRenderType(blockEntity, state);
        renderRotatingBuffer(blockEntity, cog, poseStack, bufferSource.getBuffer(type), packedLight);

        float lidAngle = OPEN_ANGLE * blockEntity.lidProgress(partialTick);
        poseStack.pushPose();
        poseStack.translate(HINGE_X, HINGE_Y, HINGE_Z);
        poseStack.mulPose(Axis.XP.rotationDegrees(lidAngle));
        poseStack.translate(-HINGE_X, -HINGE_Y, -HINGE_Z);
        renderModel(minecraft, LID_MODEL, state, poseStack, bufferSource, renderType, random, packedLight,
                packedOverlay);
        poseStack.popPose();
    }

    private void renderModel(Minecraft minecraft, ModelResourceLocation location, BlockState state, PoseStack poseStack,
            MultiBufferSource bufferSource, RenderType renderType, RandomSource random, int packedLight,
            int packedOverlay) {
        BakedModel model = minecraft.getModelManager().getModel(location);
        var vertexConsumer = bufferSource.getBuffer(renderType);
        PoseStack.Pose pose = poseStack.last();
        for (Direction direction : Direction.values()) {
            for (BakedQuad quad : model.getQuads(state, direction, random, ModelData.EMPTY, renderType)) {
                vertexConsumer.putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, 1.0F, packedLight, packedOverlay);
            }
        }
        for (BakedQuad quad : model.getQuads(state, null, random, ModelData.EMPTY, renderType)) {
            vertexConsumer.putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, 1.0F, packedLight, packedOverlay);
        }
    }

}
