package com.parkerbett.videoplayer.video;

import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.FrameGrabber;
import com.parkerbett.videoplayer.client.MinecraftVideoPlayerClient;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Path;

/** Plays the audio stream from a local video using Java Sound. */
public final class FFmpegAudioPlayer implements AutoCloseable {
    private static final long NO_SEEK_REQUEST = Long.MIN_VALUE;

    private final Path file;
    private final Object monitor = new Object();

    private volatile boolean running;
    private volatile boolean paused;
    private volatile long requestedSeek = NO_SEEK_REQUEST;
    private FFmpegFrameGrabber grabber;
    private SourceDataLine outputLine;
    private Thread thread;

    public FFmpegAudioPlayer(Path file) {
        this.file = file;
    }

    /**
     * Opens the audio stream and starts output. Returns false when the file has
     * no audio stream. An unavailable system audio line is reported as IOException.
     */
    public boolean start() throws IOException {
        FFmpegFrameGrabber candidate = new FFmpegFrameGrabber(this.file.toFile());
        SourceDataLine candidateLine = null;
        try {
            candidate.setSampleMode(FrameGrabber.SampleMode.SHORT);
            candidate.start();
            if (!candidate.hasAudio()) {
                closeQuietly(candidate);
                return false;
            }

            int sampleRate = candidate.getSampleRate();
            int channels = candidate.getAudioChannels();
            if (sampleRate <= 0 || channels <= 0) {
                throw new IOException("The audio stream has invalid format information");
            }

            AudioFormat format = new AudioFormat(sampleRate, 16, channels, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
            candidateLine = (SourceDataLine) AudioSystem.getLine(info);
            int bufferSize = Math.max(sampleRate * channels * 2 / 5, format.getFrameSize() * 512);
            candidateLine.open(format, bufferSize);
            candidateLine.start();

            this.grabber = candidate;
            this.outputLine = candidateLine;
            this.running = true;
            this.thread = new Thread(this::decodeAndPlay, "MinecraftVideoPlayer-Audio");
            this.thread.setDaemon(true);
            this.thread.start();
            return true;
        } catch (Exception exception) {
            closeQuietly(candidate);
            if (candidateLine != null) {
                candidateLine.close();
            }
            if (exception instanceof IOException ioException) {
                throw ioException;
            }
            throw new IOException("Could not start video audio output", exception);
        }
    }

    public void pause() {
        synchronized (this.monitor) {
            this.paused = true;
            if (this.outputLine != null) {
                this.outputLine.stop();
            }
            this.monitor.notifyAll();
        }
    }

    public void resume() {
        synchronized (this.monitor) {
            this.paused = false;
            if (this.outputLine != null) {
                this.outputLine.start();
            }
            this.monitor.notifyAll();
        }
    }

    public void seekTo(long timestampMicros) {
        this.requestedSeek = Math.max(0L, timestampMicros);
        if (this.outputLine != null) {
            this.outputLine.flush();
        }
        synchronized (this.monitor) {
            this.monitor.notifyAll();
        }
    }

    public boolean isRunning() {
        return this.running;
    }

    public void awaitFinished() throws InterruptedException {
        if (this.thread != null) {
            this.thread.join();
        }
    }

    public void stop() {
        this.running = false;
        if (this.outputLine != null) {
            this.outputLine.stop();
            this.outputLine.flush();
        }
        synchronized (this.monitor) {
            this.monitor.notifyAll();
        }
        if (this.thread != null) {
            this.thread.interrupt();
        } else {
            this.closeResources();
        }
    }

    @Override
    public void close() {
        this.stop();
    }

    private void decodeAndPlay() {
        try {
            while (this.running) {
                waitWhilePaused();
                if (!this.running) {
                    break;
                }

                long seek = this.requestedSeek;
                if (seek != NO_SEEK_REQUEST) {
                    this.requestedSeek = NO_SEEK_REQUEST;
                    this.grabber.setAudioTimestamp(seek);
                    this.outputLine.flush();
                }

                Frame frame = this.grabber.grabSamples();
                if (frame == null) {
                    break;
                }
                if (frame.samples == null || frame.samples.length == 0
                        || !(frame.samples[0] instanceof ShortBuffer sampleBuffer)) {
                    continue;
                }

                ShortBuffer samples = sampleBuffer.duplicate();
                byte[] pcm = new byte[samples.remaining() * Short.BYTES];
                ByteBuffer bytes = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
                while (samples.hasRemaining()) {
                    bytes.putShort(samples.get());
                }

                int offset = 0;
                while (offset < pcm.length && this.running) {
                    waitWhilePaused();
                    if (!this.running || this.requestedSeek != NO_SEEK_REQUEST) {
                        break;
                    }
                    int written = this.outputLine.write(pcm, offset, pcm.length - offset);
                    if (written <= 0) {
                        break;
                    }
                    offset += written;
                }
            }

            if (this.running && this.outputLine != null) {
                this.outputLine.drain();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            MinecraftVideoPlayerClient.LOGGER.warn(
                    "Audio playback stopped; video playback will continue", exception
            );
        } finally {
            this.running = false;
            this.closeResources();
        }
    }

    private void waitWhilePaused() throws InterruptedException {
        synchronized (this.monitor) {
            while (this.running && this.paused && this.requestedSeek == NO_SEEK_REQUEST) {
                this.monitor.wait();
            }
        }
    }

    private void closeResources() {
        if (this.outputLine != null) {
            this.outputLine.stop();
            this.outputLine.flush();
            this.outputLine.close();
            this.outputLine = null;
        }
        if (this.grabber != null) {
            closeQuietly(this.grabber);
            this.grabber = null;
        }
    }

    private static void closeQuietly(FFmpegFrameGrabber grabber) {
        try {
            grabber.close();
        } catch (Exception ignored) {
            // Preserve the original playback error.
        }
    }
}
