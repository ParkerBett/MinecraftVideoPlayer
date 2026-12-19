package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ControlBlock;
import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import com.parkerbett.videoplayer.block.entity.ModBlockEntities;
import com.parkerbett.videoplayer.video.VideoLibrary;
import com.parkerbett.videoplayer.video.VideoPlaybackManager;
import com.parkerbett.videoplayer.network.ControlActionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.parkerbett.videoplayer.video.VideoTextureManager;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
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
                    || player.isSpectator()) {
                return InteractionResult.PASS;
            }

            BlockPos position = hitResult.getBlockPos();
            Minecraft minecraft = Minecraft.getInstance();
            if (level.getBlockState(position).is(ModBlocks.VIDEO_SCREEN)) {
                minecraft.gui.setScreen(new VideoLibraryScreen(position, minecraft.gui.screen()));
                return InteractionResult.SUCCESS;
            }

            if (level.getBlockState(position).getBlock() instanceof ControlBlock) {
                if (!(level.getBlockEntity(position) instanceof ControlBlockEntity control)) {
                    return InteractionResult.PASS;
                }

                if (player.isShiftKeyDown() || control.getLinkedScreen().isEmpty()) {
                    minecraft.gui.setScreen(new ControlLinkScreen(position, minecraft.gui.screen()));
                } else {
                    ClientPlayNetworking.send(new ControlActionPayload(position.asLong()));
                }
                return InteractionResult.SUCCESS;
            }

            return InteractionResult.PASS;
        });

        ModNetworkingClient.initialize();

        LevelExtractionEvents.END_EXTRACTION.register(
                context -> VideoTextureManager.uploadPendingFrames()
        );

        ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> ClientScreenSelections.loadCurrentWorld()
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            VideoPlaybackManager.stopAll();
            ClientScreenSelections.clear();
            ScreenLayoutCache.clear();
            VideoTextureManager.clear();
        });
    }
}
