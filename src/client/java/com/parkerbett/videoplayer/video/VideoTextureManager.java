package com.parkerbett.videoplayer.video;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Owns the GPU textures used by video screens.
 *
 * Expensive ARGB-to-NativeImage pixel copies run on a dedicated worker. Only
 * texture creation, registration, and GPU uploads run on the Minecraft thread.
 * Each texture keeps only its newest waiting frame, so a slow upload cannot
 * create an ever-growing queue of stale video frames.
 */
public final class VideoTextureManager {
    private static final ConcurrentHashMap<ScreenKey, DecodedVideoFrame> PENDING_FRAMES =
            new ConcurrentHashMap<>();
    private static final Map<ScreenKey, TextureEntry> TEXTURES = new HashMap<>();
    private static final AtomicLong NEXT_TEXTURE_ID = new AtomicLong();
    private static final int MAX_ACTIVE_TEXTURES = 16;
    private static final ExecutorService PIXEL_WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "MinecraftVideoPlayer-TextureWorker");
        thread.setDaemon(true);
        return thread;
    });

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
                queueFrame(minecraft, key, frame);
            }
        }
    }

    public static Optional<Identifier> getTexture(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        TextureEntry entry = TEXTURES.get(new ScreenKey(dimension, screenAnchor.asLong()));
        if (entry == null || !entry.hasUploadedFrame) {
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
                disposeEntry(minecraft, entry);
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
                disposeEntry(minecraft, entry);
            }
            TEXTURES.clear();
        };
        if (minecraft.isSameThread()) {
            clearTask.run();
        } else {
            minecraft.execute(clearTask);
        }
    }

    private static void queueFrame(Minecraft minecraft, ScreenKey key, DecodedVideoFrame frame) {
        TextureEntry entry = TEXTURES.get(key);
        if (entry == null || entry.width() != frame.width() || entry.height() != frame.height()) {
            if (entry != null) {
                disposeEntry(minecraft, entry);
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
        entry.pendingFrame.set(frame);
        schedulePixelCopy(minecraft, key, entry);
    }

    private static void schedulePixelCopy(Minecraft minecraft, ScreenKey key, TextureEntry entry) {
        if (entry.disposed || !entry.processing.compareAndSet(false, true)) {
            return;
        }

        PIXEL_WORKER.execute(() -> {
            try {
                DecodedVideoFrame frame;
                while (!entry.disposed && (frame = entry.pendingFrame.getAndSet(null)) != null) {
                    synchronized (entry) {
                        if (entry.disposed) {
                            break;
                        }

                        NativeImage pixels = entry.texture().getPixels();
                        if (pixels == null) {
                            continue;
                        }

                        int[] argb = frame.pixelsForUpload();
                        int index = 0;
                        for (int y = 0; y < frame.height(); y++) {
                            for (int x = 0; x < frame.width(); x++) {
                                pixels.setPixel(x, y, argb[index++]);
                            }
                        }
                    }

                    // Coalesce GPU uploads too: only one client-thread upload can be queued per texture.
                    if (entry.uploadQueued.compareAndSet(false, true)) {
                        minecraft.execute(() -> {
                            synchronized (entry) {
                                try {
                                    if (!entry.disposed && TEXTURES.get(key) == entry) {
                                        entry.texture().upload();
                                        entry.hasUploadedFrame = true;
                                    }
                                } finally {
                                    entry.uploadQueued.set(false);
                                }
                            }
                        });
                    }
                }
            } finally {
                entry.processing.set(false);
                // A frame may have arrived between the final drain and clearing the flag.
                if (!entry.disposed && entry.pendingFrame.get() != null) {
                    schedulePixelCopy(minecraft, key, entry);
                }
            }
        });
    }

    private static void disposeEntry(Minecraft minecraft, TextureEntry entry) {
        synchronized (entry) {
            entry.disposed = true;
            entry.pendingFrame.set(null);
            minecraft.getTextureManager().release(entry.identifier());
        }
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
            disposeEntry(minecraft, oldestEntry);
        }
    }

    private record ScreenKey(ResourceKey<Level> dimension, long position) {
    }

    private static final class TextureEntry {
        private final Identifier identifier;
        private final DynamicTexture texture;
        private final int width;
        private final int height;
        private final AtomicReference<DecodedVideoFrame> pendingFrame = new AtomicReference<>();
        private final AtomicBoolean processing = new AtomicBoolean();
        private final AtomicBoolean uploadQueued = new AtomicBoolean();
        private volatile boolean disposed;
        private volatile boolean hasUploadedFrame;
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
