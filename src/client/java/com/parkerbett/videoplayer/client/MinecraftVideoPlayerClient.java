package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.client.video.VideoLibrary;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MinecraftVideoPlayerClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("minecraft_video_player/client");

    @Override
    public void onInitializeClient() {
        try {
            VideoLibrary.initialize();
            LOGGER.info("Minecraft Video Player client initialised; video directory: {}",
                    VideoLibrary.getVideoDirectory());
        } catch (Exception exception) {
            LOGGER.error("Could not initialise the video library directory", exception);
        }
    }
}
