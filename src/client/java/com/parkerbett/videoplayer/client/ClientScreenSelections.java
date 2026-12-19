package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.video.VideoLibrary;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-local video choices. A multiplayer server must not overwrite a
 * player's local file selection with another player's library configuration.
 * Selections are persisted separately for each singleplayer world or server.
 */
public final class ClientScreenSelections {
    private record ScreenKey(ResourceKey<Level> dimension, long position) {
    }

    private static final Map<ScreenKey, String> SELECTED_VIDEOS = new ConcurrentHashMap<>();
    private static Path loadedFile;

    private ClientScreenSelections() {
    }

    public static void select(BlockPos pos, String filename) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        ensureLoaded();

        if (filename != null && !filename.isBlank() && !VideoLibrary.isSupportedVideoName(filename)) {
            return;
        }

        ScreenKey key = new ScreenKey(minecraft.level.dimension(), pos.asLong());
        if (filename == null || filename.isBlank()) {
            SELECTED_VIDEOS.remove(key);
        } else {
            SELECTED_VIDEOS.put(key, filename);
        }
        saveCurrentWorld();
    }

    public static Optional<String> getSelected(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return Optional.empty();
        }
        if (loadedFile == null) {
            ensureLoaded();
        }

        ScreenKey key = new ScreenKey(minecraft.level.dimension(), pos.asLong());
        return Optional.ofNullable(SELECTED_VIDEOS.get(key));
    }

    public static void loadCurrentWorld() {
        loadedFile = null;
        ensureLoaded();
    }

    public static void clear() {
        SELECTED_VIDEOS.clear();
        loadedFile = null;
    }

    private static void ensureLoaded() {
        Optional<Path> file = getSelectionFile();
        if (file.isEmpty() || file.get().equals(loadedFile)) {
            return;
        }

        SELECTED_VIDEOS.clear();
        loadedFile = file.get();
        if (!Files.isRegularFile(loadedFile)) {
            return;
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(loadedFile)) {
            properties.load(input);
        } catch (IOException exception) {
            loadedFile = null;
            MinecraftVideoPlayerClient.LOGGER.warn("Could not load saved video screen selections", exception);
            return;
        }

        for (String key : properties.stringPropertyNames()) {
            int separator = key.lastIndexOf('|');
            if (separator <= 0 || separator == key.length() - 1) {
                continue;
            }

            try {
                Identifier dimensionId = Identifier.parse(key.substring(0, separator));
                long position = Long.parseLong(key.substring(separator + 1));
                String filename = properties.getProperty(key);
                if (VideoLibrary.isSupportedVideoName(filename)) {
                    ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimensionId);
                    SELECTED_VIDEOS.put(new ScreenKey(dimension, position), filename);
                }
            } catch (RuntimeException exception) {
                MinecraftVideoPlayerClient.LOGGER.warn("Ignoring an invalid saved video selection entry: {}", key);
            }
        }
    }

    private static void saveCurrentWorld() {
        ensureLoaded();
        Optional<Path> file = getSelectionFile();
        if (file.isEmpty()) {
            return;
        }
        loadedFile = file.get();

        Properties properties = new Properties();
        for (Map.Entry<ScreenKey, String> entry : SELECTED_VIDEOS.entrySet()) {
            String key = entry.getKey().dimension().identifier()
                    + "|" + entry.getKey().position();
            properties.setProperty(key, entry.getValue());
        }

        try {
            Files.createDirectories(file.get().getParent());
            try (OutputStream output = Files.newOutputStream(file.get())) {
                properties.store(output, "Minecraft Video Player local screen selections");
            }
        } catch (IOException exception) {
            MinecraftVideoPlayerClient.LOGGER.warn("Could not save video screen selections", exception);
        }
    }

    private static Optional<Path> getSelectionFile() {
        Minecraft minecraft = Minecraft.getInstance();
        String identity;

        if (minecraft.isLocalServer() && minecraft.getSingleplayerServer() != null) {
            identity = "singleplayer:"
                    + minecraft.getSingleplayerServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize();
        } else {
            ServerData server = minecraft.getCurrentServer();
            if (server == null || server.ip == null || server.ip.isBlank()) {
                return Optional.empty();
            }
            identity = "multiplayer:" + server.ip.trim().toLowerCase(Locale.ROOT);
        }

        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(StandardCharsets.UTF_8));
            String filename = HexFormat.of().formatHex(digest) + ".properties";
            return Optional.of(
                    FabricLoader.getInstance().getConfigDir()
                            .resolve("minecraft_video_player")
                            .resolve("selections")
                            .resolve(filename)
            );
        } catch (NoSuchAlgorithmException exception) {
            MinecraftVideoPlayerClient.LOGGER.error("SHA-256 is unavailable; video selections will not persist", exception);
            return Optional.empty();
        }
    }
}
