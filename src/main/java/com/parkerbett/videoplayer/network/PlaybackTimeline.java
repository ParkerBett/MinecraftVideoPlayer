package com.parkerbett.videoplayer.network;

/**
 * Server-side monotonic playback clock for one screen. It stores positions in
 * microseconds and uses nanoTime only on the server, never across machines.
 */
public final class PlaybackTimeline {
    private long positionMicros;
    private long startedAtNanos;
    private boolean playing;

    public boolean isPlaying() {
        return this.playing;
    }

    public long positionAt(long nowNanos) {
        if (!this.playing) {
            return this.positionMicros;
        }
        return this.positionMicros + Math.max(0L, nowNanos - this.startedAtNanos) / 1_000L;
    }

    public void play(long nowNanos) {
        if (!this.playing) {
            this.startedAtNanos = nowNanos;
            this.playing = true;
        }
    }

    public void pause(long nowNanos) {
        this.positionMicros = this.positionAt(nowNanos);
        this.playing = false;
    }

    public void stop() {
        this.positionMicros = 0L;
        this.startedAtNanos = 0L;
        this.playing = false;
    }

    public void seek(long nowNanos, long offsetMicros) {
        this.positionMicros = Math.max(0L, this.positionAt(nowNanos) + offsetMicros);
        if (this.playing) {
            this.startedAtNanos = nowNanos;
        }
    }
}
