package com.parkerbett.videoplayer.client.video;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Discovers video files stored in the active Minecraft instance.
 *
 * Decoding is deliberately kept separate from file discovery so the video
 * backend can be added without changing the on-disk library contract.
 */
public final class VideoLibrary {
    private static final Set<String> SUPPORTED_EXTENSIONS =
            Set.of("mp4", "m4v", "mkv", "webm", "mov", "avi");

    private static final Path VIDEO_DIRECTORY =
            FabricLoader.getInstance().getGameDir().resolve("video_player");

    private VideoLibrary() {
    }

    public static void initialize() throws IOException {
        Files.createDirectories(VIDEO_DIRECTORY);
    }

    public static Path getVideoDirectory() {
        return VIDEO_DIRECTORY;
    }

    public static List<Path> findVideos() throws IOException {
        if (Files.notExists(VIDEO_DIRECTORY)) {
            initialize();
        }

        try (Stream<Path> files = Files.list(VIDEO_DIRECTORY)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(VideoLibrary::hasSupportedExtension)
                    .sorted(Comparator.comparing(path ->
                            path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        }
    }

    private static boolean hasSupportedExtension(Path path) {
        String filename = path.getFileName().toString();
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return false;
        }
        return SUPPORTED_EXTENSIONS.contains(
                filename.substring(dot + 1).toLowerCase(Locale.ROOT));
    }
}
