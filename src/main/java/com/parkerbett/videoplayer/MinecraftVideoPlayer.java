package com.parkerbett.videoplayer;

import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.entity.ModBlockEntities;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MinecraftVideoPlayer implements ModInitializer {
    public static final String MOD_ID = "minecraft_video_player";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModBlocks.initialize();
        ModBlockEntities.initialize();
        LOGGER.info("Minecraft Video Player initialised");
    }
}
