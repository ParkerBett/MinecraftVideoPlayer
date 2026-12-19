package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.entity.ModBlockEntities;
import com.parkerbett.videoplayer.video.VideoLibrary;
import com.parkerbett.videoplayer.video.VideoPlaybackManager;
import com.parkerbett.videoplayer.video.VideoTextureManager;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MinecraftVideoPlayerClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("minecraft_video_player/client");

    @Override
    public void onInitializeClient() {
        BlockEntityRenderers.register(ModBlockEntities.VIDEO_SCREEN, VideoScreenRenderer::new);
        try {
            VideoLibrary.initialize();
            LOGGER.info("Minecraft Video Player client initialised; video directory: {}",
                    VideoLibrary.getVideoDirectory());
        } catch (Exception exception) {
            LOGGER.error("Could not initialise the video library directory", exception);
        }

        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (!level.isClientSide()
                    || hand != InteractionHand.MAIN_HAND
                    || player.isSpectator()
                    || !level.getBlockState(hitResult.getBlockPos()).is(ModBlocks.VIDEO_SCREEN)) {
                return InteractionResult.PASS;
            }

            Minecraft minecraft = Minecraft.getInstance();
            minecraft.gui.setScreen(new VideoLibraryScreen(hitResult.getBlockPos(), minecraft.gui.screen()));
            return InteractionResult.SUCCESS;
        });

        LevelExtractionEvents.END_EXTRACTION.register(
                context -> VideoTextureManager.uploadPendingFrames()
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            VideoPlaybackManager.stopAll();
            ClientScreenSelections.clear();
            ScreenLayoutCache.clear();
            VideoTextureManager.clear();
        });
    }
}
