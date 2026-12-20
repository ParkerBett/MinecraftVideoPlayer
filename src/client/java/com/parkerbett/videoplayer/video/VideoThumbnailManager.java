package com.parkerbett.videoplayer.video;

import com.parkerbett.videoplayer.client.MinecraftVideoPlayerClient;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.Locale;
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

                DecodedVideoFrame frame = loadCustomThumbnail(filename);
                if (frame == null) {
                    try (FFmpegVideoDecoder decoder = new FFmpegVideoDecoder()) {
                        decoder.open(file);
                        frame = decoder.readNextFrame();
                    }
                }
                if (frame != null && filename.equals(REQUESTED.get(key))) {
                    VideoTextureManager.submitFrame(dimension, screenAnchor, frame);
                }
            } catch (IOException | RuntimeException exception) {
                MinecraftVideoPlayerClient.LOGGER.debug(
                        "Could not create a thumbnail for {}", filename, exception
                );
            }
        });
    }


    /** Loads a same-name PNG/JPG/JPEG preview when one exists beside the video. */
    private static DecodedVideoFrame loadCustomThumbnail(String videoFilename) throws IOException {
        String base = videoFilename.substring(0, videoFilename.lastIndexOf('.'));
        Path directory = VideoLibrary.getVideoDirectory();
        for (String extension : new String[] { ".png", ".jpg", ".jpeg" }) {
            Path candidate = directory.resolve(base + extension);
            if (java.nio.file.Files.isSymbolicLink(candidate)
                    || !java.nio.file.Files.isRegularFile(candidate)) continue;
            BufferedImage image = ImageIO.read(candidate.toFile());
            if (image == null) continue;
            int width = image.getWidth();
            int height = image.getHeight();
            int maxWidth = FFmpegVideoDecoder.MAX_FRAME_WIDTH;
            int maxHeight = FFmpegVideoDecoder.MAX_FRAME_HEIGHT;
            double scale = Math.min(1.0, Math.min((double) maxWidth / width, (double) maxHeight / height));
            if (scale < 1.0) {
                int scaledWidth = Math.max(1, (int) Math.round(width * scale));
                int scaledHeight = Math.max(1, (int) Math.round(height * scale));
                BufferedImage scaled = new BufferedImage(scaledWidth, scaledHeight, BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D graphics = scaled.createGraphics();
                try {
                    graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                            java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    graphics.drawImage(image, 0, 0, scaledWidth, scaledHeight, null);
                } finally {
                    graphics.dispose();
                }
                image = scaled;
                width = scaledWidth;
                height = scaledHeight;
            }
            int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
            return new DecodedVideoFrame(width, height, 0L, pixels);
        }
        return null;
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
