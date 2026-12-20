package com.parkerbett.videoplayer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import com.parkerbett.videoplayer.block.entity.ScreenBlockEntity;
import com.parkerbett.videoplayer.video.ScreenLayout;
import com.parkerbett.videoplayer.video.VideoTextureManager;
import com.parkerbett.videoplayer.video.VideoPlaybackManager;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * Draws one tile of the shared video texture on each screen block. Rendering
 * per block keeps frustum culling correct even for large connected screens.
 */
public final class VideoScreenRenderer implements BlockEntityRenderer<ScreenBlockEntity, VideoScreenRenderState> {
    public VideoScreenRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public VideoScreenRenderState createRenderState() {
        return new VideoScreenRenderState();
    }

    @Override
    public void extractRenderState(
            ScreenBlockEntity blockEntity,
            VideoScreenRenderState state,
            float partialTicks,
            Vec3 cameraPosition,
            ModelFeatureRenderer.CrumblingOverlay breakProgress
    ) {
        BlockEntityRenderer.super.extractRenderState(
                blockEntity, state, partialTicks, cameraPosition, breakProgress
        );
        state.visible = false;
        state.buffering = false;
        state.loadingIcon = false;

        Level level = blockEntity.getLevel();
        if (level == null) {
            return;
        }

        Optional<ScreenLayout> foundLayout = ScreenLayoutCache.discover(
                level, blockEntity.getBlockPos()
        );
        if (foundLayout.isEmpty()) {
            return;
        }

        ScreenLayout layout = foundLayout.get();
        BlockPos controller = layout.controllerPos();
        state.facing = layout.facing();
        if (VideoPlaybackManager.isBuffering(level.dimension(), controller)) {
            state.visible = true;
            state.buffering = true;
            // The transparent text logo sits over the screen's pure-black block texture.
            state.texture = Identifier.fromNamespaceAndPath("minecraft_video_player", "textures/gui/minecraft_text_logo.png");
            int horizontalIndex = layout.horizontalIndex(blockEntity.getBlockPos());
            int verticalIndex = layout.verticalIndex(blockEntity.getBlockPos());
            state.loadingIcon = horizontalIndex == layout.width() / 2
                    && verticalIndex == layout.height() / 2;
            state.left = 0.0F;
            state.right = 1.0F;
            state.bottom = 0.0F;
            state.top = 1.0F;
            state.uLeft = (float) (horizontalIndex + 1) / layout.width();
            state.uRight = (float) horizontalIndex / layout.width();
            state.vTop = 1.0F - (float) (verticalIndex + 1) / layout.height();
            state.vBottom = 1.0F - (float) verticalIndex / layout.height();
            state.loadingPhase = (System.nanoTime() % 1_200_000_000L) / 1_200_000_000.0F;
            return;
        }

        // The live texture is the source of truth while playing. Do not gate
        // rendering on the picker selection cache: that cache can be refreshed
        // or cleared independently of an already-running playback session.
        Optional<Identifier> texture = VideoTextureManager.getTexture(
                level.dimension(), controller
        );
        Optional<VideoTextureManager.VideoTextureSize> textureSize =
                VideoTextureManager.getSize(level.dimension(), controller);
        if (texture.isEmpty() || textureSize.isEmpty()) {
            return;
        }

        double screenWidth = layout.width();
        double screenHeight = layout.height();
        double screenAspect = screenWidth / screenHeight;
        double videoAspect = textureSize.get().aspectRatio();

        double displayWidth;
        double displayHeight;
        double displayLeft;
        double displayBottom;

        if (videoAspect >= screenAspect) {
            displayWidth = screenWidth;
            displayHeight = displayWidth / videoAspect;
            displayLeft = 0.0;
            displayBottom = (screenHeight - displayHeight) / 2.0;
        } else {
            displayHeight = screenHeight;
            displayWidth = displayHeight * videoAspect;
            displayLeft = (screenWidth - displayWidth) / 2.0;
            displayBottom = 0.0;
        }

        int horizontalIndex = layout.horizontalIndex(blockEntity.getBlockPos());
        int verticalIndex = layout.verticalIndex(blockEntity.getBlockPos());

        double localLeft = Math.max(0.0, displayLeft - horizontalIndex);
        double localRight = Math.min(1.0, displayLeft + displayWidth - horizontalIndex);
        double localBottom = Math.max(0.0, displayBottom - verticalIndex);
        double localTop = Math.min(1.0, displayBottom + displayHeight - verticalIndex);

        if (localLeft >= localRight || localBottom >= localTop) {
            return;
        }

        state.texture = texture.get();
        state.facing = layout.facing();
        // The model's local +X axis points opposite the viewer-facing screen
        // right direction. Mirror each tile's geometry and U coordinates so
        // neighbouring blocks form one correctly ordered continuous image.
        state.left = (float) (1.0 - localRight);
        state.right = (float) (1.0 - localLeft);
        state.bottom = (float) localBottom;
        state.top = (float) localTop;
        state.uLeft = (float) ((horizontalIndex + localRight - displayLeft) / displayWidth);
        state.uRight = (float) ((horizontalIndex + localLeft - displayLeft) / displayWidth);
        state.vTop = (float) (1.0 - (verticalIndex + localTop - displayBottom) / displayHeight);
        state.vBottom = (float) (1.0 - (verticalIndex + localBottom - displayBottom) / displayHeight);
        state.visible = true;
    }

    @Override
    public void submit(
            VideoScreenRenderState state,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CameraRenderState camera
    ) {
        if (!state.visible || state.texture == null || state.facing == null) {
            return;
        }

        poseStack.pushPose();
        switch (state.facing) {
            case SOUTH -> {
                poseStack.translate(1.0, 0.0, 1.0);
                poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(180.0F)));
            }
            case EAST -> {
                poseStack.translate(1.0, 0.0, 0.0);
                poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(-90.0F)));
            }
            case WEST -> {
                poseStack.translate(0.0, 0.0, 1.0);
                poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(90.0F)));
            }
            default -> {
            }
        }
        poseStack.translate(0.0, 0.0, -0.025);

        submitNodeCollector.submitCustomGeometry(
                poseStack,
                RenderTypes.entityCutout(state.texture),
                (pose, buffer) -> submitQuad(pose, buffer, state)
        );
        if (state.buffering) {
            if (state.loadingIcon) {
                Identifier iconTexture = Identifier.fromNamespaceAndPath(
                        "minecraft_video_player", "textures/gui/cinema_icon.png"
                );
                submitNodeCollector.submitCustomGeometry(
                        poseStack,
                        RenderTypes.entityCutout(iconTexture),
                        (pose, buffer) -> submitPlainQuad(pose, buffer, 0.38F, 0.66F, 0.62F, 0.90F)
                );
            }
            Identifier barTexture = Identifier.fromNamespaceAndPath("minecraft", "textures/block/light_blue_concrete.png");
            float barWidth = 0.16F;
            float barLeft = 0.42F + state.loadingPhase * 0.42F;
            if (barLeft + barWidth > 0.875F) {
                barLeft = 0.125F + (barLeft + barWidth - 0.875F);
            }
            float left = barLeft;
            submitNodeCollector.submitCustomGeometry(
                    poseStack,
                    RenderTypes.entityCutout(barTexture),
                    (pose, buffer) -> submitPlainQuad(pose, buffer, left, 0.47F, left + barWidth, 0.53F)
            );
        }
        poseStack.popPose();
    }

    private static void submitQuad(
            PoseStack.Pose pose,
            VertexConsumer buffer,
            VideoScreenRenderState state
    ) {
        // The placed screen model fills its complete block space.
        float left = state.left;
        float right = state.right;
        float bottom = state.bottom;
        float top = state.top;
        vertex(buffer, pose, left, top, state.uLeft, state.vTop);
        vertex(buffer, pose, right, top, state.uRight, state.vTop);
        vertex(buffer, pose, right, bottom, state.uRight, state.vBottom);
        vertex(buffer, pose, left, bottom, state.uLeft, state.vBottom);
    }

    private static void submitPlainQuad(
            PoseStack.Pose pose,
            VertexConsumer buffer,
            float left,
            float bottom,
            float right,
            float top
    ) {
        vertex(buffer, pose, left, top, 0.0F, 0.0F);
        vertex(buffer, pose, right, top, 1.0F, 0.0F);
        vertex(buffer, pose, right, bottom, 1.0F, 1.0F);
        vertex(buffer, pose, left, bottom, 0.0F, 1.0F);
    }

    private static void vertex(
            VertexConsumer buffer,
            PoseStack.Pose pose,
            float x,
            float y,
            float u,
            float v
    ) {
        buffer.addVertex(pose, x, y, 0.0F)
                .setColor(0xFFFFFFFF)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(pose, 0.0F, 0.0F, -1.0F);
    }
}
