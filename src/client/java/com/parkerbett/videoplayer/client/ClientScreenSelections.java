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
    private static final Map<ScreenKey, String> SCREEN_NAMES = new ConcurrentHashMap<>();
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
        ensureLoaded();

        ScreenKey key = new ScreenKey(minecraft.level.dimension(), pos.asLong());
        return Optional.ofNullable(SELECTED_VIDEOS.get(key));
    }

    /** Saves a client-local display name for an assembled screen. */
    public static void setName(BlockPos pos, String name) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        ensureLoaded();
        ScreenKey key = new ScreenKey(minecraft.level.dimension(), pos.asLong());
        String safeName = name == null ? "" : name.trim();
        if (safeName.length() > 32) safeName = safeName.substring(0, 32);
        if (safeName.isBlank()) SCREEN_NAMES.remove(key); else SCREEN_NAMES.put(key, safeName);
        saveCurrentWorld();
    }

    public static Optional<String> getName(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return Optional.empty();
        ensureLoaded();
        return Optional.ofNullable(SCREEN_NAMES.get(new ScreenKey(minecraft.level.dimension(), pos.asLong())));
    }

    public static java.util.List<NamedScreen> getNamedScreens() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return java.util.List.of();
        ensureLoaded();
        return SCREEN_NAMES.entrySet().stream()
                .filter(entry -> entry.getKey().dimension().equals(minecraft.level.dimension()))
                .map(entry -> new NamedScreen(BlockPos.of(entry.getKey().position()), entry.getValue()))
                .sorted(java.util.Comparator.comparing(NamedScreen::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public record NamedScreen(BlockPos position, String name) {
        public NamedScreen { position = position.immutable(); }
    }
    public static void loadCurrentWorld() {
        loadedFile = null;
        ensureLoaded();
    }

    public static void clear() {
        SELECTED_VIDEOS.clear();
        SCREEN_NAMES.clear();
        loadedFile = null;
    }

    /** Deletes all locally persisted screen names and video selections for every world/server. */
    public static int clearAllSaved() throws IOException {
        Path directory = FabricLoader.getInstance().getConfigDir()
                .resolve("minecraft_video_player")
                .resolve("selections");
        int deleted = 0;
        if (Files.isDirectory(directory)) {
            try (var files = Files.list(directory)) {
                for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".properties")).toList()) {
                    if (Files.isRegularFile(file) && Files.deleteIfExists(file)) {
                        deleted++;
                    }
                }
            }
        }
        clear();
        return deleted;
    }

    private static void ensureLoaded() {
        Optional<Path> file = getSelectionFile();
        if (file.isEmpty()) {
            SELECTED_VIDEOS.clear();
            SCREEN_NAMES.clear();
            loadedFile = null;
            return;
        }
        if (file.get().equals(loadedFile)) {
            return;
        }

        SELECTED_VIDEOS.clear();
        SCREEN_NAMES.clear();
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
            String propertyKey = key;
            boolean isName = propertyKey.startsWith("name|");
            if (propertyKey.startsWith("name|") || propertyKey.startsWith("video|")) {
                propertyKey = propertyKey.substring(propertyKey.indexOf('|') + 1);
            }
            int separator = propertyKey.lastIndexOf('|');
            if (separator <= 0 || separator == propertyKey.length() - 1) continue;
            try {
                Identifier dimensionId = Identifier.parse(propertyKey.substring(0, separator));
                long position = Long.parseLong(propertyKey.substring(separator + 1));
                String value = properties.getProperty(key);
                ScreenKey screenKey = new ScreenKey(ResourceKey.create(Registries.DIMENSION, dimensionId), position);
                if (isName) {
                    if (value != null && !value.isBlank() && value.length() <= 32) SCREEN_NAMES.put(screenKey, value);
                } else if (VideoLibrary.isSupportedVideoName(value)) {
                    SELECTED_VIDEOS.put(screenKey, value);
                }
            } catch (RuntimeException exception) {
                MinecraftVideoPlayerClient.LOGGER.warn("Ignoring an invalid saved screen entry: {}", key);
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
            String key = "video|" + entry.getKey().dimension().identifier()
                    + "|" + entry.getKey().position();
            properties.setProperty(key, entry.getValue());
        }
        for (Map.Entry<ScreenKey, String> entry : SCREEN_NAMES.entrySet()) {
            String key = "name|" + entry.getKey().dimension().identifier()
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
