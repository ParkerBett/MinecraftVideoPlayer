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
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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

        PlaybackSession session = new PlaybackSession(key, file, startAtMicros);
        PlaybackSession previous = SESSIONS.putIfAbsent(key, session);
        if (previous != null) {
            previous.resume();
            return true;
        }

        session.start();
        return true;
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
            VideoTextureManager.release(dimension, screenAnchor);
            return false;
        }
        session.stop();
        VideoTextureManager.release(dimension, screenAnchor);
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
        private final long createdAtNanos = System.nanoTime();
        private final Object monitor = new Object();
        private final AtomicLong requestedSeek = new AtomicLong(NO_SEEK_REQUEST);
        private final AtomicLong seekGeneration = new AtomicLong();
        private final AtomicLong currentTimestampMicros = new AtomicLong();
        private volatile boolean running = true;
        private volatile boolean paused;
        private volatile boolean videoFinished;
        private volatile long durationMicros;
        private volatile FFmpegAudioPlayer audioPlayer;
        private volatile Thread thread;
        private volatile Thread decoderThread;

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
            this.seekGeneration.incrementAndGet();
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
            Thread decoder = this.decoderThread;
            if (decoder != null) {
                decoder.interrupt();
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
                            if (this.paused) {
                                audio.pause();
                            }
                        }
                    } catch (IOException exception) {
                        MinecraftVideoPlayerClient.LOGGER.warn(
                                "Video audio is unavailable; continuing with silent playback", exception
                        );
                    }
                }

                long elapsedSinceCommandMicros = Math.max(
                        0L, System.nanoTime() - this.createdAtNanos
                ) / 1_000L;
                long adjustedInitialPosition = this.initialStartAtMicros + elapsedSinceCommandMicros;
                if (this.running && this.requestedSeek.compareAndSet(
                        this.initialStartAtMicros, adjustedInitialPosition
                )) {
                    this.currentTimestampMicros.set(adjustedInitialPosition);
                }

                FFmpegAudioPlayer audio = this.audioPlayer;
                long pendingAudioSeek = this.requestedSeek.get();
                if (audio != null && pendingAudioSeek != NO_SEEK_REQUEST) {
                    audio.seekTo(pendingAudioSeek);
                }

                // Decode ahead on a dedicated producer thread. The playback
                // thread consumes from a small bounded queue, so FFmpeg never
                // needs to finish decoding a frame at the exact moment it is due.
                ArrayBlockingQueue<DecodedVideoFrame> frameBuffer = new ArrayBlockingQueue<>(4);
                AtomicBoolean decoderFinished = new AtomicBoolean(false);
                AtomicBoolean backgroundDecodeFailed = new AtomicBoolean(false);
                AtomicLong decoderGeneration = new AtomicLong(-1L);
                this.decoderThread = new Thread(() -> {
                    try {
                        while (this.running) {
                            long generation = this.seekGeneration.get();
                            if (generation != decoderGeneration.get()) {
                                long seekTarget = this.requestedSeek.get();
                                if (seekTarget != NO_SEEK_REQUEST) {
                                    decoder.seekTo(seekTarget);
                                    this.requestedSeek.compareAndSet(seekTarget, NO_SEEK_REQUEST);
                                }
                                frameBuffer.clear();
                                decoderGeneration.set(generation);
                            }

                            DecodedVideoFrame decodedFrame = decoder.readNextFrame();
                            if (decodedFrame == null) {
                                break;
                            }

                            // A seek may arrive while FFmpeg is decoding. Do not
                            // enqueue a frame from the previous playback position.
                            while (this.running
                                    && generation == this.seekGeneration.get()
                                    && !frameBuffer.offer(decodedFrame, 50L, TimeUnit.MILLISECONDS)) {
                                // Wait briefly for the consumer to make room.
                            }
                        }
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    } catch (Exception exception) {
                        backgroundDecodeFailed.set(true);
                        MinecraftVideoPlayerClient.LOGGER.error(
                                "Background video decoding failed for {}", this.file.getFileName(), exception
                        );
                    } finally {
                        decoderFinished.set(true);
                    }
                }, "MinecraftVideoPlayer-Decoder-" + this.key.position().asLong());
                this.decoderThread.setDaemon(true);
                this.decoderThread.start();

                long firstTimestamp = -1L;
                long playbackStartNanos = 0L;
                long pausedDurationNanos = 0L;
                long consumedGeneration = this.seekGeneration.get();

                while (this.running) {
                    long generation = this.seekGeneration.get();
                    if (generation != consumedGeneration) {
                        firstTimestamp = -1L;
                        playbackStartNanos = System.nanoTime();
                        pausedDurationNanos = 0L;
                        consumedGeneration = generation;
                    }

                    DecodedVideoFrame frame = frameBuffer.poll(50L, TimeUnit.MILLISECONDS);
                    if (frame == null) {
                        if (decoderFinished.get() && frameBuffer.isEmpty()) {
                            break;
                        }
                        continue;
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

                    if (!this.running || this.requestedSeek.get() != NO_SEEK_REQUEST
                            || generation != this.seekGeneration.get()) {
                        continue;
                    }

                    // If decoding still falls behind, discard frames that are
                    // already obsolete instead of displaying them in a burst.
                    long elapsedPlaybackMicros = Math.max(
                            0L,
                            System.nanoTime() - playbackStartNanos - pausedDurationNanos
                    ) / 1_000L;
                    long expectedTimestampMicros = firstTimestamp + elapsedPlaybackMicros;
                    long frameIntervalMicros = metadata.framesPerSecond() > 0.0
                            ? Math.max(1L, Math.round(1_000_000.0 / metadata.framesPerSecond()))
                            : 50_000L;
                    if (frame.timestampMicros() + frameIntervalMicros < expectedTimestampMicros) {
                        continue;
                    }

                    VideoTextureManager.submitFrame(
                            this.key.dimension(),
                            this.key.position(),
                            frame
                    );
                    this.currentTimestampMicros.set(frame.timestampMicros());
                }

                this.decoderThread.join();
                if (backgroundDecodeFailed.get()) {
                    decoderFailed = true;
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
