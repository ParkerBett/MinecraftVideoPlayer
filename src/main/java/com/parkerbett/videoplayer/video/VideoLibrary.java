package com.parkerbett.videoplayer.video;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Discovers videos in the active game directory. */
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
                    .filter(path -> !Files.isSymbolicLink(path))
                    .filter(Files::isRegularFile)
                    .filter(path -> isSupportedVideoName(path.getFileName().toString()))
                    .sorted(Comparator.comparing(path ->
                            path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        }
    }

    /** Validates a filename without touching the filesystem. */
    public static boolean isSupportedVideoName(String filename) {
        if (filename == null || filename.isBlank() || !filename.equals(filename.strip())
                || filename.equals(".") || filename.equals("..")
                || filename.contains("/") || filename.contains("\\")
                || filename.indexOf(0) >= 0) {
            return false;
        }

        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) {
            return false;
        }

        return SUPPORTED_EXTENSIONS.contains(
                filename.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /** Resolves a video by filename only, rejecting links and directories. */
    public static Optional<Path> findVideo(String filename) throws IOException {
        if (!isSupportedVideoName(filename)) {
            return Optional.empty();
        }

        Path candidate = VIDEO_DIRECTORY.resolve(filename).normalize();
        if (!candidate.getParent().equals(VIDEO_DIRECTORY.normalize())
                || Files.isSymbolicLink(candidate)
                || !Files.isRegularFile(candidate)) {
            return Optional.empty();
        }

        return Optional.of(candidate);
    }
}
