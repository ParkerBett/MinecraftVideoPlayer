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

/**
 * Discovers videos in the active game directory.
 *
 * This class lives in the common source set so the same folder convention
 * can be used by clients and dedicated servers.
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

    /**
     * Resolves a video by its filename only. Paths, directories, unsupported
     * formats, and symbolic links are rejected so callers can safely use this
     * method when handling screen selections or future streaming requests.
     */
    public static Optional<Path> findVideo(String filename) throws IOException {
        if (filename == null || filename.isBlank()) {
            return Optional.empty();
        }

        String safeName = filename.strip();
        if (!safeName.equals(filename) || safeName.equals(".") || safeName.equals("..")
                || safeName.contains("/") || safeName.contains("\\")
                || safeName.indexOf('\0') >= 0) {
            return Optional.empty();
        }

        Path candidate = VIDEO_DIRECTORY.resolve(safeName).normalize();
        if (!candidate.getParent().equals(VIDEO_DIRECTORY.normalize())
                || Files.isSymbolicLink(candidate)
                || !Files.isRegularFile(candidate)
                || !hasSupportedExtension(candidate)) {
            return Optional.empty();
        }

        return Optional.of(candidate);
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
