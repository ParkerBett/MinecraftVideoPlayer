package com.parkerbett.videoplayer.video;

import com.parkerbett.videoplayer.client.ClientScreenSelections;
import com.parkerbett.videoplayer.client.MinecraftVideoPlayerClient;
import com.parkerbett.videoplayer.network.PlaybackFinishedPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.util.ArrayDeque;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Client-local playback sessions, one independent decoder per assembled screen. */
public final class VideoPlaybackManager {
    private static final int MAX_CONCURRENT_SESSIONS = 8;
    private static final long NO_SEEK_REQUEST = Long.MIN_VALUE;
    private static final long SKIP_INTERVAL_MICROS = 10_000_000L;
    private static final Map<ScreenKey, PlaybackSession> SESSIONS = new ConcurrentHashMap<>();

    private VideoPlaybackManager() {
    }

    /** Starts the selected local video, or resumes it if it is already paused. */
    public static boolean play(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        return play(dimension, screenAnchor, 0L);
    }

    public static boolean play(ResourceKey<Level> dimension, BlockPos screenAnchor, long startAtMicros) {
        ScreenKey key = new ScreenKey(dimension, screenAnchor);
        PlaybackSession existing = SESSIONS.get(key);
        if (existing != null) {
            existing.seekTo(startAtMicros);
            existing.resume();
            return true;
        }

        Optional<String> selected = ClientScreenSelections.getSelected(screenAnchor);
        if (selected.isEmpty()) {
            return false;
        }

        final Path file;
        try {
            Optional<Path> found = VideoLibrary.findVideo(selected.get());
            if (found.isEmpty()) {
                return false;
            }
            file = found.get();
        } catch (IOException exception) {
            MinecraftVideoPlayerClient.LOGGER.error("Could not locate the selected video", exception);
            return false;
        }

        if (SESSIONS.size() >= MAX_CONCURRENT_SESSIONS) {
            MinecraftVideoPlayerClient.LOGGER.warn(
                    "Cannot start another video: the client already has {} active playback sessions",
                    MAX_CONCURRENT_SESSIONS
            );
            return false;
        }

        // Remove any still preview before the live decoder starts, so the
        // thumbnail cannot satisfy the first-frame buffering check.
        VideoThumbnailManager.clear(dimension, screenAnchor);
        PlaybackSession session = new PlaybackSession(key, file, startAtMicros);
        PlaybackSession previous = SESSIONS.putIfAbsent(key, session);
        if (previous != null) {
            previous.resume();
            return true;
        }

        session.start();
        return true;
    }

    /** True while the first few frames are being decoded for a new playback session. */
    public static boolean isBuffering(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null || !session.running) {
            return false;
        }
        // Keep the branded loading screen visible until the first real video
        // frame has completed its GPU upload. Do not impose an artificial delay:
        // the first frame should replace the loading screen as soon as it is ready.
        if (session.buffering
                && VideoTextureManager.getTexture(dimension, screenAnchor).isPresent()) {
            session.buffering = false;
            FFmpegAudioPlayer audio = session.audioPlayer;
            if (audio != null && !session.paused) {
                audio.resume();
            }
        }
        return session.buffering;
    }

    /** Returns whether a decoder session currently owns this screen. */
    public static boolean isActive(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        return session != null && session.running;
    }

    public static boolean pause(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null) {
            return false;
        }
        session.pause();
        return true;
    }

    public static boolean resume(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null) {
            return false;
        }
        session.resume();
        return true;
    }

    public static boolean pauseAt(ResourceKey<Level> dimension, BlockPos screenAnchor, long positionMicros) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null) {
            return false;
        }
        session.seekTo(positionMicros);
        session.pause();
        return true;
    }

    public static boolean seekTo(ResourceKey<Level> dimension, BlockPos screenAnchor, long positionMicros) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null) {
            return false;
        }
        session.seekTo(positionMicros);
        return true;
    }

    public static boolean syncTo(ResourceKey<Level> dimension, BlockPos screenAnchor, long positionMicros) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null || !session.running || session.isPaused() || session.videoFinished) {
            return false;
        }

        long driftMicros = positionMicros - session.currentTimestampMicros.get();
        if (Math.abs(driftMicros) > 300_000L) {
            session.seekTo(positionMicros);
        }
        return true;
    }

    /** Starts a late-joining viewer at the server's current position, or corrects an existing session. */
    public static boolean syncOrStart(ResourceKey<Level> dimension, BlockPos screenAnchor, long positionMicros) {
        if (syncTo(dimension, screenAnchor, positionMicros)) {
            return true;
        }

        ScreenKey key = new ScreenKey(dimension, screenAnchor);
        PlaybackSession existing = SESSIONS.get(key);
        if (existing != null) {
            stop(dimension, screenAnchor);
        }
        return play(dimension, screenAnchor, positionMicros);
    }

    public static boolean togglePause(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null) {
            return false;
        }
        session.togglePause();
        return true;
    }

    public static boolean stop(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        ScreenKey key = new ScreenKey(dimension, screenAnchor);
        PlaybackSession session = SESSIONS.remove(key);
        if (session == null) {
            VideoThumbnailManager.clear(dimension, screenAnchor);
            return false;
        }
        session.stop();
        VideoThumbnailManager.clear(dimension, screenAnchor);
        return true;
    }

    public static boolean skipForward(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        return seekBy(dimension, screenAnchor, SKIP_INTERVAL_MICROS);
    }

    public static boolean skipBackward(ResourceKey<Level> dimension, BlockPos screenAnchor) {
        return seekBy(dimension, screenAnchor, -SKIP_INTERVAL_MICROS);
    }

    public static void stopAll() {
        for (Map.Entry<ScreenKey, PlaybackSession> entry : SESSIONS.entrySet()) {
            if (SESSIONS.remove(entry.getKey(), entry.getValue())) {
                entry.getValue().stop();
            }
        }
    }

    private static boolean seekBy(ResourceKey<Level> dimension, BlockPos screenAnchor, long offsetMicros) {
        PlaybackSession session = SESSIONS.get(new ScreenKey(dimension, screenAnchor));
        if (session == null) {
            return false;
        }
        session.seekBy(offsetMicros);
        return true;
    }

    private record ScreenKey(ResourceKey<Level> dimension, BlockPos position) {
        private ScreenKey {
            position = position.immutable();
        }
    }

    private static final class PlaybackSession implements Runnable {
        private final ScreenKey key;
        private final Path file;
        private final long initialStartAtMicros;
            private final Object monitor = new Object();
        private final AtomicLong requestedSeek = new AtomicLong(NO_SEEK_REQUEST);
        private final AtomicLong currentTimestampMicros = new AtomicLong();
        private volatile boolean running = true;
        private volatile boolean paused;
        private volatile boolean buffering = true;
        private volatile boolean videoFinished;
        private volatile long durationMicros;
        private volatile FFmpegAudioPlayer audioPlayer;
        private Thread thread;

        private PlaybackSession(ScreenKey key, Path file, long startAtMicros) {
            this.key = key;
            this.file = file;
            this.initialStartAtMicros = Math.max(0L, startAtMicros);
            this.requestedSeek.set(this.initialStartAtMicros);
            this.currentTimestampMicros.set(this.initialStartAtMicros);
        }

        private void start() {
            this.thread = new Thread(this, "MinecraftVideoPlayer-" + this.key.position().asLong());
            this.thread.setDaemon(true);
            this.thread.start();
        }

        private boolean isPaused() {
            return this.paused;
        }

        private void pause() {
            synchronized (this.monitor) {
                this.paused = true;
                FFmpegAudioPlayer audio = this.audioPlayer;
                if (audio != null) {
                    audio.pause();
                }
                this.monitor.notifyAll();
            }
        }

        private void resume() {
            synchronized (this.monitor) {
                this.paused = false;
                FFmpegAudioPlayer audio = this.audioPlayer;
                if (audio != null) {
                    audio.resume();
                }
                this.monitor.notifyAll();
            }
        }

        private void togglePause() {
            synchronized (this.monitor) {
                this.paused = !this.paused;
                FFmpegAudioPlayer audio = this.audioPlayer;
                if (audio != null) {
                    if (this.paused) {
                        audio.pause();
                    } else {
                        audio.resume();
                    }
                }
                this.monitor.notifyAll();
            }
        }

        private void seekBy(long offsetMicros) {
            this.seekTo(this.currentTimestampMicros.get() + offsetMicros);
        }

        private void seekTo(long positionMicros) {
            long target = Math.max(0L, positionMicros);
            if (this.durationMicros > 0L) {
                target = Math.min(target, this.durationMicros);
            }
            this.currentTimestampMicros.set(target);
            this.requestedSeek.set(target);
            FFmpegAudioPlayer audio = this.audioPlayer;
            if (audio != null) {
                audio.seekTo(target);
            }
            synchronized (this.monitor) {
                this.monitor.notifyAll();
            }
        }

        private void stop() {
            this.running = false;
            synchronized (this.monitor) {
                this.monitor.notifyAll();
            }
            FFmpegAudioPlayer audio = this.audioPlayer;
            if (audio != null) {
                audio.stop();
            }
            if (this.thread != null) {
                this.thread.interrupt();
            }
        }

        @Override
        public void run() {
            boolean decoderFailed = false;
            try (FFmpegVideoDecoder decoder = new FFmpegVideoDecoder()) {
                VideoMetadata metadata = decoder.open(this.file);
                this.durationMicros = metadata.durationMicros();
                if (metadata.hasAudio()) {
                    try {
                        FFmpegAudioPlayer audio = new FFmpegAudioPlayer(this.file);
                        if (audio.start()) {
                            this.audioPlayer = audio;
                            // Keep audio silent until the initial video frames are ready.
                            audio.pause();
                        }
                    } catch (IOException exception) {
                        MinecraftVideoPlayerClient.LOGGER.warn(
                                "Video audio is unavailable; continuing with silent playback", exception
                        );
                    }
                }

                FFmpegAudioPlayer audio = this.audioPlayer;
                long pendingAudioSeek = this.requestedSeek.getAndSet(NO_SEEK_REQUEST);
                if (pendingAudioSeek != NO_SEEK_REQUEST && pendingAudioSeek > 0L) {
                    // A fresh play starts at the decoder's natural first frame.
                    // Seeking to timestamp zero can land on a later keyframe in
                    // some containers, which makes the opening moment disappear.
                    decoder.seekTo(pendingAudioSeek);
                    if (audio != null) {
                        audio.seekTo(pendingAudioSeek);
                    }
                }

                ArrayDeque<DecodedVideoFrame> initialBuffer = new ArrayDeque<>();
                boolean reachedEndWhileBuffering = false;
                final long targetBufferedDurationMicros = 1_000_000L;
                long bufferedDurationMicros = 0L;
                long firstBufferedTimestampMicros = -1L;
                long lastBufferedTimestampMicros = -1L;
                while (this.running && bufferedDurationMicros < targetBufferedDurationMicros) {
                    DecodedVideoFrame bufferedFrame = decoder.readNextFrame();
                    if (bufferedFrame == null) {
                        reachedEndWhileBuffering = true;
                        break;
                    }
                    if (firstBufferedTimestampMicros < 0L) {
                        firstBufferedTimestampMicros = bufferedFrame.timestampMicros();
                    }
                    lastBufferedTimestampMicros = bufferedFrame.timestampMicros();
                    initialBuffer.addLast(bufferedFrame);
                    bufferedDurationMicros = Math.max(
                            0L, lastBufferedTimestampMicros - firstBufferedTimestampMicros
                    );
                }
                // Audio remains paused until the first video frame has been
                // uploaded to the GPU. The renderer releases buffering and starts
                // audio together, preventing sound from running ahead of a blank screen.
                long firstTimestamp = -1L;
                long playbackStartNanos = 0L;
                long pausedDurationNanos = 0L;

                while (this.running) {
                    long seek = this.requestedSeek.getAndSet(NO_SEEK_REQUEST);
                    if (seek != NO_SEEK_REQUEST) {
                        decoder.seekTo(seek);
                        firstTimestamp = -1L;
                        playbackStartNanos = System.nanoTime();
                        pausedDurationNanos = 0L;
                        this.currentTimestampMicros.set(seek);
                    }

                    DecodedVideoFrame frame = initialBuffer.pollFirst();
                    if (frame == null && !reachedEndWhileBuffering) {
                        frame = decoder.readNextFrame();
                    }
                    if (frame == null) {
                        break;
                    }

                    if (firstTimestamp < 0L) {
                        firstTimestamp = frame.timestampMicros();
                        playbackStartNanos = System.nanoTime();
                        pausedDurationNanos = 0L;
                    }

                    long relativeMicros = Math.max(0L, frame.timestampMicros() - firstTimestamp);
                    long dueNanos = playbackStartNanos + relativeMicros * 1_000L;
                    long[] pausedDuration = {pausedDurationNanos};
                    if (!this.waitUntil(dueNanos, pausedDuration)) {
                        pausedDurationNanos = pausedDuration[0];
                        continue;
                    }
                    pausedDurationNanos = pausedDuration[0];

                    if (!this.running || this.requestedSeek.get() != NO_SEEK_REQUEST) {
                        continue;
                    }

                    // If FFmpeg falls behind (for example on a large or complex
                    // video), do not rapidly upload every obsolete frame. Audio
                    // continues on its own clock, so discard frames that are
                    // already more than one frame interval behind that clock.
                    // This lets the decoder catch up without a visible burst of
                    // stale frames after a freeze.
                    long elapsedPlaybackMicros = Math.max(
                            0L,
                            System.nanoTime() - playbackStartNanos - pausedDurationNanos
                    ) / 1_000L;
                    long expectedTimestampMicros = firstTimestamp + elapsedPlaybackMicros;
                    long frameIntervalMicros = metadata.framesPerSecond() > 0.0
                            ? Math.max(1L, Math.round(1_000_000.0 / metadata.framesPerSecond()))
                            : 50_000L;
                    if (frame.timestampMicros() + frameIntervalMicros * 3L < expectedTimestampMicros) {
                        continue;
                    }

                    VideoTextureManager.submitFrame(
                            this.key.dimension(),
                            this.key.position(),
                            frame
                    );
                    this.currentTimestampMicros.set(frame.timestampMicros());
                }
                this.videoFinished = true;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } catch (Exception exception) {
                decoderFailed = true;
                MinecraftVideoPlayerClient.LOGGER.error(
                        "Video playback failed for {}", this.file.getFileName(), exception
                );
            } finally {
                FFmpegAudioPlayer audio = this.audioPlayer;
                if (audio != null) {
                    if (this.running && !decoderFailed) {
                        try {
                            audio.awaitFinished();
                        } catch (InterruptedException exception) {
                            Thread.currentThread().interrupt();
                            audio.stop();
                        }
                    } else {
                        audio.stop();
                    }
                }
                if (this.videoFinished && this.running && !decoderFailed && this.durationMicros > 0L) {
                    Minecraft.getInstance().execute(() -> {
                        if (Minecraft.getInstance().getConnection() != null) {
                            ClientPlayNetworking.send(new PlaybackFinishedPayload(
                                    this.key.position().asLong(),
                                    this.durationMicros
                            ));
                        }
                    });
                }
                this.running = false;
                SESSIONS.remove(this.key, this);
                if (decoderFailed) {
                    VideoTextureManager.release(this.key.dimension(), this.key.position());
                }
            }
        }

        private boolean waitUntil(long dueNanos, long[] pausedDurationNanos) throws InterruptedException {
            synchronized (this.monitor) {
                while (this.running) {
                    if (this.paused) {
                        long pauseStarted = System.nanoTime();
                        while (this.running && this.paused
                                && this.requestedSeek.get() == NO_SEEK_REQUEST) {
                            this.monitor.wait();
                        }
                        if (!this.running) {
                            return false;
                        }
                        pausedDurationNanos[0] += System.nanoTime() - pauseStarted;
                    }

                    if (this.requestedSeek.get() != NO_SEEK_REQUEST) {
                        return false;
                    }

                    long remainingNanos = dueNanos + pausedDurationNanos[0] - System.nanoTime();
                    if (remainingNanos <= 0L) {
                        return true;
                    }

                    long waitMillis = Math.max(1L, Math.min(10L, remainingNanos / 1_000_000L));
                    this.monitor.wait(waitMillis);
                }
            }
            return false;
        }
    }
}
