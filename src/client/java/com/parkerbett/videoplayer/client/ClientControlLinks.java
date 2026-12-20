package com.parkerbett.videoplayer.client;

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
import java.util.HexFormat;
import java.util.Locale;
import java.util.Properties;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side mirror of server-persisted control links, retained across world loads. */
public final class ClientControlLinks {
    private record LinkKey(ResourceKey<Level> dimension, long position) {}
    private static final ConcurrentHashMap<LinkKey, BlockPos> LINKED_CONTROLS = new ConcurrentHashMap<>();
    private static Path loadedFile;

    private ClientControlLinks() {}

    public static void loadCurrentWorld() {
        loadedFile = null;
        ensureLoaded();
    }

    public static void setLinked(BlockPos controlPosition, BlockPos screenPosition) {
        ensureLoaded();
        LinkKey key = new LinkKey(currentDimension(), controlPosition.asLong());
        if (screenPosition == null) LINKED_CONTROLS.remove(key);
        else LINKED_CONTROLS.put(key, screenPosition.immutable());
        save();
    }

    public static boolean isLinked(BlockPos controlPosition) {
        return getLinkedScreen(controlPosition).isPresent();
    }

    public static Optional<BlockPos> getLinkedScreen(BlockPos controlPosition) {
        ensureLoaded();
        if (Minecraft.getInstance().level == null) return Optional.empty();
        return Optional.ofNullable(LINKED_CONTROLS.get(
                new LinkKey(currentDimension(), controlPosition.asLong())));
    }

    public static void clear() {
        LINKED_CONTROLS.clear();
        loadedFile = null;
    }

    private static ResourceKey<Level> currentDimension() {
        return Minecraft.getInstance().level.dimension();
    }

    private static void ensureLoaded() {
        Optional<Path> file = selectionFile();
        if (file.isEmpty()) return;
        if (file.get().equals(loadedFile)) return;
        LINKED_CONTROLS.clear();
        loadedFile = file.get();
        if (!Files.isRegularFile(loadedFile)) return;
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(loadedFile)) {
            properties.load(input);
            for (String key : properties.stringPropertyNames()) {
                int split = key.lastIndexOf('|');
                if (split <= 0) continue;
                try {
                    Identifier dimension = Identifier.parse(key.substring(0, split));
                    long position = Long.parseLong(key.substring(split + 1));
                    long target = Long.parseLong(properties.getProperty(key));
                    LINKED_CONTROLS.put(new LinkKey(ResourceKey.create(Registries.DIMENSION, dimension), position),
                            BlockPos.of(target));
                } catch (RuntimeException ignored) {
                }
            }
        } catch (IOException exception) {
            loadedFile = null;
            MinecraftVideoPlayerClient.LOGGER.warn("Could not load saved control links", exception);
        }
    }

    private static void save() {
        Optional<Path> file = selectionFile();
        if (file.isEmpty()) return;
        Properties properties = new Properties();
        LINKED_CONTROLS.forEach((key, target) -> properties.setProperty(
                key.dimension().identifier() + "|" + key.position(), Long.toString(target.asLong())));
        try {
            Files.createDirectories(file.get().getParent());
            try (OutputStream output = Files.newOutputStream(file.get())) {
                properties.store(output, "Minecraft Video Player control links");
            }
            loadedFile = file.get();
        } catch (IOException exception) {
            MinecraftVideoPlayerClient.LOGGER.warn("Could not save control links", exception);
        }
    }

    private static Optional<Path> selectionFile() {
        Minecraft minecraft = Minecraft.getInstance();
        String identity;
        if (minecraft.isLocalServer() && minecraft.getSingleplayerServer() != null) {
            identity = "singleplayer:" + minecraft.getSingleplayerServer().getWorldPath(LevelResource.ROOT)
                    .toAbsolutePath().normalize();
        } else {
            ServerData server = minecraft.getCurrentServer();
            if (server == null || server.ip == null || server.ip.isBlank()) return Optional.empty();
            identity = "multiplayer:" + server.ip.trim().toLowerCase(Locale.ROOT);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return Optional.of(FabricLoader.getInstance().getConfigDir().resolve("minecraft_video_player")
                    .resolve("links").resolve(HexFormat.of().formatHex(digest) + ".properties"));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }
}
