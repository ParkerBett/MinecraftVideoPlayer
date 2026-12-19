package com.parkerbett.videoplayer.video;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Owns the GPU textures used by video screens.
 *
 * Decoder threads only submit their latest frame. Texture creation and upload
 * happen during the client tick, outside the render pass.
 */
public final class VideoTextureManager {
    private static final ConcurrentHashMap<ScreenKey, DecodedVideoFrame> PENDING_FRAMES =
            new ConcurrentHashMap<>();
    private static final Map<ScreenKey, TextureEntry> TEXTURES = new HashMap<>();
    private static final AtomicLong NEXT_TEXTURE_ID = new AtomicLong();
    private static final int MAX_ACTIVE_TEXTURES = 16;

    private VideoTextureManager() {
    }

    public static void submitFrame(ResourceKey<Level> dimension, BlockPos screenAnchor,
                                   DecodedVideoFrame frame) {
        if (dimension == null || screenAnchor == null || frame == null) {
            return;
        }
        PENDING_FRAMES.put(new ScreenKey(dimension, screenAnchor.asLong()), frame);
    }

    /** Must be called on the client thread during a tick, not during rendering. */
    public static void uploadPendingFrames() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            PENDING_FRAMES.clear();
            return;
        }

        for (Map.Entry<ScreenKey, DecodedVideoFrame> pending : PENDING_FRAMES.entrySet()) {
            ScreenKey key = pending.getKey();
            DecodedVideoFrame frame = pending.getValue();
            if (PENDING_FRAMES.remove(key, frame)) {
                uploadFrame(minecraft, key, frame);
            }
        }
    }

    public static Optional<Identifier> getTexture(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        TextureEntry entry = TEXTURES.get(new ScreenKey(dimension, screenAnchor.asLong()));
        if (entry == null) {
            return Optional.empty();
        }
        entry.markUsed();
        return Optional.of(entry.identifier());
    }

    public static Optional<VideoTextureSize> getSize(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        TextureEntry entry = TEXTURES.get(new ScreenKey(dimension, screenAnchor.asLong()));
        if (entry == null) {
            return Optional.empty();
        }
        entry.markUsed();
        return Optional.of(new VideoTextureSize(entry.width(), entry.height()));
    }

    public static void release(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        Minecraft minecraft = Minecraft.getInstance();
        Runnable releaseTask = () -> {
            ScreenKey key = new ScreenKey(dimension, screenAnchor.asLong());
            PENDING_FRAMES.remove(key);
            TextureEntry entry = TEXTURES.remove(key);
            if (entry != null) {
                minecraft.getTextureManager().release(entry.identifier());
            }
        };
        if (minecraft.isSameThread()) {
            releaseTask.run();
        } else {
            minecraft.execute(releaseTask);
        }
    }

    public static void clear() {
        Minecraft minecraft = Minecraft.getInstance();
        Runnable clearTask = () -> {
            PENDING_FRAMES.clear();
            for (TextureEntry entry : TEXTURES.values()) {
                minecraft.getTextureManager().release(entry.identifier());
            }
            TEXTURES.clear();
        };
        if (minecraft.isSameThread()) {
            clearTask.run();
        } else {
            minecraft.execute(clearTask);
        }
    }

    private static void uploadFrame(Minecraft minecraft, ScreenKey key, DecodedVideoFrame frame) {
        TextureEntry entry = TEXTURES.get(key);
        if (entry == null || entry.width() != frame.width() || entry.height() != frame.height()) {
            if (entry != null) {
                minecraft.getTextureManager().release(entry.identifier());
            }

            if (TEXTURES.size() >= MAX_ACTIVE_TEXTURES) {
                evictLeastRecentlyUsed(minecraft);
            }

            Identifier identifier = Identifier.fromNamespaceAndPath(
                    "minecraft_video_player",
                    "dynamic/screen_" + NEXT_TEXTURE_ID.incrementAndGet()
            );
            DynamicTexture texture = new DynamicTexture(
                    "Minecraft Video Player",
                    frame.width(),
                    frame.height(),
                    true
            );
            minecraft.getTextureManager().register(identifier, texture);
            entry = new TextureEntry(identifier, texture, frame.width(), frame.height());
            TEXTURES.put(key, entry);
        }
        entry.markUsed();

        NativeImage pixels = entry.texture().getPixels();
        if (pixels == null) {
            return;
        }

        int[] argb = frame.pixelsForUpload();
        int index = 0;
        for (int y = 0; y < frame.height(); y++) {
            for (int x = 0; x < frame.width(); x++) {
                pixels.setPixel(x, y, argb[index++]);
            }
        }
        entry.texture().upload();
    }

    private static void evictLeastRecentlyUsed(Minecraft minecraft) {
        ScreenKey oldestKey = null;
        TextureEntry oldestEntry = null;
        for (Map.Entry<ScreenKey, TextureEntry> candidate : TEXTURES.entrySet()) {
            if (oldestEntry == null || candidate.getValue().lastUsedNanos() < oldestEntry.lastUsedNanos()) {
                oldestKey = candidate.getKey();
                oldestEntry = candidate.getValue();
            }
        }
        if (oldestKey != null && oldestEntry != null) {
            TEXTURES.remove(oldestKey);
            PENDING_FRAMES.remove(oldestKey);
            minecraft.getTextureManager().release(oldestEntry.identifier());
        }
    }

    private record ScreenKey(ResourceKey<Level> dimension, long position) {
    }

    private static final class TextureEntry {
        private final Identifier identifier;
        private final DynamicTexture texture;
        private final int width;
        private final int height;
        private long lastUsedNanos = System.nanoTime();

        private TextureEntry(Identifier identifier, DynamicTexture texture, int width, int height) {
            this.identifier = identifier;
            this.texture = texture;
            this.width = width;
            this.height = height;
        }

        private Identifier identifier() {
            return this.identifier;
        }

        private DynamicTexture texture() {
            return this.texture;
        }

        private int width() {
            return this.width;
        }

        private int height() {
            return this.height;
        }

        private long lastUsedNanos() {
            return this.lastUsedNanos;
        }

        private void markUsed() {
            this.lastUsedNanos = System.nanoTime();
        }
    }

    public record VideoTextureSize(int width, int height) {
        public double aspectRatio() {
            return this.height == 0 ? 1.0 : (double) this.width / this.height;
        }
    }
}
