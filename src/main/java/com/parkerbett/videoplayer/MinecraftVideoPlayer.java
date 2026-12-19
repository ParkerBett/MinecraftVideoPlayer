package com.parkerbett.videoplayer;

import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.item.ModCreativeTabs;
import com.parkerbett.videoplayer.block.entity.ModBlockEntities;
import com.parkerbett.videoplayer.video.VideoLibrary;
import com.parkerbett.videoplayer.network.ModNetworking;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MinecraftVideoPlayer implements ModInitializer {
    public static final String MOD_ID = "minecraft_video_player";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModBlocks.initialize();
        ModCreativeTabs.initialize();
        ModBlockEntities.initialize();
        ModNetworking.initialize();
        try {
            VideoLibrary.initialize();
            LOGGER.info("Video library directory: {}", VideoLibrary.getVideoDirectory());
        } catch (Exception exception) {
            LOGGER.error("Could not initialise the server video library directory", exception);
        }
        LOGGER.info("Minecraft Video Player initialised");
    }
}
