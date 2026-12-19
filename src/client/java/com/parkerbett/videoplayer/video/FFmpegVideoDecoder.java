package com.parkerbett.videoplayer.video;

import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Client-side FFmpeg decoder for local video files.
 *
 * Decoding is synchronous by design. Call this class from a dedicated worker
 * thread, never from a render callback or the Minecraft tick thread.
 */
public final class FFmpegVideoDecoder implements AutoCloseable {
    public static final int MAX_FRAME_WIDTH = 1920;
    public static final int MAX_FRAME_HEIGHT = 1080;

    private FFmpegFrameGrabber grabber;
    private Java2DFrameConverter converter;
    private VideoMetadata metadata;

    public synchronized VideoMetadata open(Path file) throws IOException {
        this.close();

        if (file == null || Files.isSymbolicLink(file) || !Files.isRegularFile(file)) {
            throw new IOException("The selected video is not a regular local file");
        }

        FFmpegFrameGrabber candidate = new FFmpegFrameGrabber(file.toFile());
        try {
            candidate.start();
            if (!candidate.hasVideo()) {
                throw new IOException("The selected file does not contain a video stream");
            }

            int width = candidate.getImageWidth();
            int height = candidate.getImageHeight();
            if (width <= 0 || height <= 0) {
                throw new IOException("The video stream has invalid dimensions");
            }

            this.grabber = candidate;
            this.converter = new Java2DFrameConverter();
            this.metadata = new VideoMetadata(
                    width,
                    height,
                    Math.max(0L, candidate.getLengthInTime()),
                    Math.max(0.0, candidate.getFrameRate()),
                    candidate.hasAudio(),
                    Math.max(0, candidate.getAudioChannels()),
                    Math.max(0, candidate.getSampleRate())
            );
            return this.metadata;
        } catch (IOException exception) {
            closeQuietly(candidate);
            throw exception;
        } catch (Exception exception) {
            closeQuietly(candidate);
            throw new IOException("FFmpeg could not open the selected video", exception);
        }
    }

    /** Returns the next decoded video frame, or null when the video reaches its end. */
    public synchronized DecodedVideoFrame readNextFrame() throws IOException {
        if (this.grabber == null || this.converter == null) {
            throw new IOException("No video is currently open");
        }

        try {
            Frame decoded = this.grabber.grabImage();
            if (decoded == null || decoded.image == null) {
                return null;
            }

            BufferedImage image = this.converter.convert(decoded);
            if (image == null) {
                return null;
            }

            image = fitFrame(image);
            int[] pixels = image.getRGB(
                    0,
                    0,
                    image.getWidth(),
                    image.getHeight(),
                    null,
                    0,
                    image.getWidth()
            );
            return new DecodedVideoFrame(
                    image.getWidth(),
                    image.getHeight(),
                    decoded.timestamp,
                    pixels
            );
        } catch (Exception exception) {
            throw new IOException("FFmpeg failed while decoding a video frame", exception);
        }
    }

    public synchronized void seekTo(long timestampMicros) throws IOException {
        if (this.grabber == null) {
            throw new IOException("No video is currently open");
        }

        long target = Math.max(0L, timestampMicros);
        if (this.metadata != null && this.metadata.durationMicros() > 0L) {
            target = Math.min(target, this.metadata.durationMicros());
        }

        try {
            this.grabber.setVideoTimestamp(target);
        } catch (Exception exception) {
            throw new IOException("FFmpeg could not seek to the requested position", exception);
        }
    }

    public synchronized VideoMetadata getMetadata() {
        return this.metadata;
    }

    public synchronized long getCurrentTimestampMicros() {
        return this.grabber == null ? 0L : Math.max(0L, this.grabber.getTimestamp());
    }

    public synchronized boolean isOpen() {
        return this.grabber != null;
    }

    @Override
    public synchronized void close() {
        if (this.converter != null) {
            this.converter.close();
            this.converter = null;
        }

        if (this.grabber != null) {
            closeQuietly(this.grabber);
            this.grabber = null;
        }

        this.metadata = null;
    }

    private static BufferedImage fitFrame(BufferedImage source) {
        double scale = Math.min(
                1.0,
                Math.min(
                        (double) MAX_FRAME_WIDTH / source.getWidth(),
                        (double) MAX_FRAME_HEIGHT / source.getHeight()
                )
        );

        if (scale >= 1.0) {
            return source;
        }

        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        try {
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR
            );
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return scaled;
    }

    private static void closeQuietly(FFmpegFrameGrabber grabber) {
        try {
            grabber.close();
        } catch (Exception ignored) {
            // Preserve the original open/decode failure.
        }
    }
}
