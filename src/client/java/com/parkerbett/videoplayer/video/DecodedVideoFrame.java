package com.parkerbett.videoplayer.video;

/** A decoded frame containing an owned ARGB pixel buffer. */
public final class DecodedVideoFrame {
    private final int width;
    private final int height;
    private final long timestampMicros;
    private final int[] argbPixels;

    public DecodedVideoFrame(int width, int height, long timestampMicros, int[] argbPixels) {
        if (width <= 0 || height <= 0 || (long) width * height != argbPixels.length) {
            throw new IllegalArgumentException("Frame dimensions do not match its pixel buffer");
        }
        this.width = width;
        this.height = height;
        this.timestampMicros = Math.max(0L, timestampMicros);
        this.argbPixels = argbPixels;
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    public long timestampMicros() {
        return this.timestampMicros;
    }

    /** Returns a defensive copy for consumers outside the video package. */
    public int[] copyArgbPixels() {
        return this.argbPixels.clone();
    }

    int[] pixelsForUpload() {
        return this.argbPixels;
    }
}
