package com.parkerbett.videoplayer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import com.parkerbett.videoplayer.video.VideoThumbnailManager;
import com.parkerbett.videoplayer.video.VideoTextureManager;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Draws the selected video's still preview on the controller's small built-in monitor. */
public final class ControllerMonitorRenderer implements BlockEntityRenderer<ControlBlockEntity, VideoScreenRenderState> {
    public ControllerMonitorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public VideoScreenRenderState createRenderState() { return new VideoScreenRenderState(); }

    @Override
    public void extractRenderState(ControlBlockEntity entity, VideoScreenRenderState state, float partialTicks,
                                   Vec3 cameraPosition, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTicks, cameraPosition, breakProgress);
        state.visible = false;
        if (entity.getLevel() == null || !entity.getBlockState().is(ModBlocks.SCREEN_CONTROLLER)) return;
        BlockPos screen = entity.getLinkedScreen().orElseGet(() ->
                ClientControlLinks.getLinkedScreen(entity.getBlockPos()).orElse(null));
        if (screen == null) return;
        String filename = ClientScreenSelections.getSelected(screen).orElseGet(() ->
                com.parkerbett.videoplayer.video.ScreenLayout.discover(entity.getLevel(), screen)
                        .flatMap(layout -> ClientScreenSelections.getSelected(layout.controllerPos()))
                        .orElse(null));
        if (filename == null) return;
        VideoThumbnailManager.request(entity.getLevel().dimension(), entity.getBlockPos(), filename);
        var texture = VideoTextureManager.getTexture(entity.getLevel().dimension(), entity.getBlockPos());
        var size = VideoTextureManager.getSize(entity.getLevel().dimension(), entity.getBlockPos());
        if (texture.isEmpty() || size.isEmpty()) return;

        double aspect = size.get().aspectRatio();
        double monitorAspect = 10.0 / 7.0;
        double width = 10.0 / 16.0;
        double height = 7.0 / 16.0;
        double drawWidth = width, drawHeight = height;
        if (aspect > monitorAspect) drawHeight = width / aspect;
        else drawWidth = height * aspect;
        double left = 8.0 / 16.0 - drawWidth / 2.0;
        double bottom = 8.5 / 16.0 - drawHeight / 2.0;

        state.texture = texture.get();
        state.facing = entity.getBlockState().getValue(com.parkerbett.videoplayer.block.ControlBlock.FACING);
        state.left = (float) left;
        state.right = (float) (left + drawWidth);
        state.bottom = (float) bottom;
        state.top = (float) (bottom + drawHeight);
        state.uLeft = 0; state.uRight = 1; state.vTop = 0; state.vBottom = 1;
        state.visible = true;
    }

    @Override
    public void submit(VideoScreenRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        if (!state.visible || state.texture == null || state.facing == null) return;
        poseStack.pushPose();
        switch (state.facing) {
            case NORTH -> { poseStack.translate(1, 0, 1); poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(180))); }
            case EAST -> { poseStack.translate(1, 0, 0); poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(-90))); }
            case WEST -> { poseStack.translate(0, 0, 1); poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(90))); }
            default -> {}
        }
        poseStack.translate(0, 0, 3.0 / 16.0 + 0.002);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityCutout(state.texture),
                (pose, buffer) -> {
                    vertex(buffer, pose, state.left, state.top, 0, 0);
                    vertex(buffer, pose, state.right, state.top, 1, 0);
                    vertex(buffer, pose, state.right, state.bottom, 1, 1);
                    vertex(buffer, pose, state.left, state.bottom, 0, 1);
                });
        poseStack.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v) {
        buffer.addVertex(pose, x, y, 0).setColor(0xFFFFFFFF).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
                .setNormal(pose, 0, 0, -1);
    }
}
