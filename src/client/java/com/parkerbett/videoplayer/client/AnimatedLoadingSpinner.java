package com.parkerbett.videoplayer.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Client-thread GIF decoder and small looping GPU texture for the buffering indicator. */
public final class AnimatedLoadingSpinner {
    private static final Identifier RESOURCE = Identifier.fromNamespaceAndPath(
            "minecraft_video_player", "textures/gui/spinner.gif");
    private static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath(
            "minecraft_video_player", "dynamic/loading_spinner");
    private static final long DEFAULT_FRAME_NANOS = 100_000_000L;

    private static DynamicTexture texture;
    private static List<BufferedImage> frames = List.of();
    private static int width;
    private static int height;
    private static int currentFrame;
    private static long nextFrameAt;

    private AnimatedLoadingSpinner() {}

    public static Identifier texture() {
        Minecraft minecraft = Minecraft.getInstance();
        if (texture == null && minecraft.isSameThread()) {
            load(minecraft);
        }
        return TEXTURE_ID;
    }

    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (texture == null) {
            load(minecraft);
            return;
        }
        if (frames.size() < 2 || System.nanoTime() < nextFrameAt) {
            return;
        }
        currentFrame = (currentFrame + 1) % frames.size();
        uploadFrame(frames.get(currentFrame));
    }

    private static void load(Minecraft minecraft) {
        if (!minecraft.isSameThread()) return;
        try {
            var resource = minecraft.getResourceManager().getResource(RESOURCE).orElseThrow();
            try (InputStream input = resource.open();
                 ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
                Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
                if (!readers.hasNext()) throw new IllegalStateException("No GIF reader is available");
                ImageReader reader = readers.next();
                try {
                    reader.setInput(imageInput, false, false);
                    int count = reader.getNumImages(true);
                    List<BufferedImage> loaded = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        loaded.add(reader.read(i));
                    }
                    if (loaded.isEmpty()) throw new IllegalStateException("The loading GIF has no frames");
                    frames = List.copyOf(loaded);
                    width = frames.getFirst().getWidth();
                    height = frames.getFirst().getHeight();
                    texture = new DynamicTexture("Parker's Cinema Screens loading spinner", width, height, true);
                    minecraft.getTextureManager().register(TEXTURE_ID, texture);
                    uploadFrame(frames.getFirst());
                } finally {
                    reader.dispose();
                }
            }
        } catch (Exception exception) {
            MinecraftVideoPlayerClient.LOGGER.error("Could not load the animated loading spinner", exception);
        }
    }

    private static void uploadFrame(BufferedImage frame) {
        if (texture == null) return;
        NativeImage pixels = texture.getPixels();
        if (pixels == null) return;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int sx = Math.min(frame.getWidth() - 1, x);
                int sy = Math.min(frame.getHeight() - 1, y);
                pixels.setPixel(x, y, frame.getRGB(sx, sy));
            }
        }
        texture.upload();
        nextFrameAt = System.nanoTime() + DEFAULT_FRAME_NANOS;
    }
}
