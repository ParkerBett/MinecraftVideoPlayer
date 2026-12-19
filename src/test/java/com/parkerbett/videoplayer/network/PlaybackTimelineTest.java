package com.parkerbett.videoplayer.network;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaybackTimelineTest {
    @Test
    void advancesWhilePlaying() {
        PlaybackTimeline timeline = new PlaybackTimeline();
        timeline.play(1_000_000_000L);

        assertTrue(timeline.isPlaying());
        assertEquals(1_250_000L, timeline.positionAt(2_250_000_000L));
    }

    @Test
    void pauseFreezesPositionAndResumeContinuesFromThere() {
        PlaybackTimeline timeline = new PlaybackTimeline();
        timeline.play(0L);
        timeline.pause(1_500_000_000L);

        assertFalse(timeline.isPlaying());
        assertEquals(1_500_000L, timeline.positionAt(8_000_000_000L));

        timeline.play(8_000_000_000L);
        assertEquals(2_000_000L, timeline.positionAt(8_500_000_000L));
    }

    @Test
    void seekingPreservesPlayingStateAndClampsAtZero() {
        PlaybackTimeline timeline = new PlaybackTimeline();
        timeline.play(0L);
        timeline.seek(1_000_000_000L, 10_000_000L);

        assertTrue(timeline.isPlaying());
        assertEquals(11_500_000L, timeline.positionAt(1_500_000_000L));

        timeline.seek(1_500_000_000L, -20_000_000L);
        assertEquals(0L, timeline.positionAt(1_500_000_000L));
        assertTrue(timeline.isPlaying());
    }

    @Test
    void stopResetsTheTimeline() {
        PlaybackTimeline timeline = new PlaybackTimeline();
        timeline.play(0L);
        timeline.seek(1_000_000_000L, 5_000_000L);
        timeline.stop();

        assertFalse(timeline.isPlaying());
        assertEquals(0L, timeline.positionAt(9_000_000_000L));
    }
}
