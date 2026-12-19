package com.parkerbett.videoplayer.video;

/** Basic metadata read from a local video file. Times are expressed in microseconds. */
public record VideoMetadata(
        int width,
        int height,
        long durationMicros,
        double framesPerSecond,
        boolean hasAudio,
        int audioChannels,
        int sampleRate
) {
}
