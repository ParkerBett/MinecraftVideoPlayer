package com.parkerbett.videoplayer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-local video choices. A multiplayer server must not overwrite a
 * player's local file selection with another player's library configuration.
 */
public final class ClientScreenSelections {
    private record ScreenKey(ResourceKey<Level> dimension, long position) {
    }

    private static final Map<ScreenKey, String> SELECTED_VIDEOS = new ConcurrentHashMap<>();

    private ClientScreenSelections() {
    }

    public static void select(BlockPos pos, String filename) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }

        ScreenKey key = new ScreenKey(minecraft.level.dimension(), pos.asLong());
        if (filename == null || filename.isBlank()) {
            SELECTED_VIDEOS.remove(key);
        } else {
            SELECTED_VIDEOS.put(key, filename);
        }
    }

    public static Optional<String> getSelected(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return Optional.empty();
        }

        ScreenKey key = new ScreenKey(minecraft.level.dimension().location(), pos.asLong());
        return Optional.ofNullable(SELECTED_VIDEOS.get(key));
    }

    public static void clear() {
        SELECTED_VIDEOS.clear();
    }
}
