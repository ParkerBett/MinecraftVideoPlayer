package com.parkerbett.videoplayer.video;

import com.parkerbett.videoplayer.client.MinecraftVideoPlayerClient;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Decodes one still preview frame for each selected screen, without starting playback. */
public final class VideoThumbnailManager {
    private record ScreenKey(ResourceKey<Level> dimension, long position) {
    }

    private static final ConcurrentHashMap<ScreenKey, String> REQUESTED = new ConcurrentHashMap<>();
    private static final ExecutorService WORKER = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "MinecraftVideoPlayer-Thumbnail");
        thread.setDaemon(true);
        return thread;
    });

    private VideoThumbnailManager() {
    }

    public static void request(ResourceKey<Level> dimension, BlockPos screenAnchor, String filename) {
        if (dimension == null || screenAnchor == null || filename == null || filename.isBlank()) {
            return;
        }

        ScreenKey key = new ScreenKey(dimension, screenAnchor.asLong());
        String previous = REQUESTED.put(key, filename);
        if (filename.equals(previous)) {
            return;
        }
        if (previous != null) {
            VideoTextureManager.release(dimension, screenAnchor);
        }

        WORKER.execute(() -> {
            try {
                Path file = VideoLibrary.findVideo(filename).orElse(null);
                if (file == null) {
                    return;
                }

                try (FFmpegVideoDecoder decoder = new FFmpegVideoDecoder()) {
                    decoder.open(file);
                    DecodedVideoFrame frame = decoder.readNextFrame();
                    if (frame != null && filename.equals(REQUESTED.get(key))) {
                        VideoTextureManager.submitFrame(dimension, screenAnchor, frame);
                    }
                }
            } catch (IOException | RuntimeException exception) {
                MinecraftVideoPlayerClient.LOGGER.debug(
                        "Could not create a thumbnail for {}", filename, exception
                );
            }
        });
    }

    /** Prevents a late thumbnail decode from replacing the live playback texture. */
    public static void clear(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        if (dimension == null || screenAnchor == null) {
            return;
        }
        REQUESTED.remove(new ScreenKey(dimension, screenAnchor.asLong()));
        VideoTextureManager.release(dimension, screenAnchor);
    }
}
