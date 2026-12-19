package com.parkerbett.videoplayer.video;

import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.Frame;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Generates a tiny MP4 and verifies that the bundled FFmpeg decoder can read it. */
class FFmpegDecoderSmokeTest {
    @Test
    void decodesGeneratedVideo() throws Exception {
        Path video = Files.createTempFile("minecraft-video-player-smoke-", ".mp4");

        try {
            createTestVideo(video);

            try (FFmpegVideoDecoder decoder = new FFmpegVideoDecoder()) {
                VideoMetadata metadata = decoder.open(video);
                assertEquals(64, metadata.width());
                assertEquals(64, metadata.height());
                assertTrue(metadata.durationMicros() > 0L);

                DecodedVideoFrame firstFrame = decoder.readNextFrame();
                assertNotNull(firstFrame, "FFmpeg should return a video frame");
                assertEquals(64, firstFrame.width());
                assertEquals(64, firstFrame.height());
                assertEquals(64 * 64, firstFrame.copyArgbPixels().length);
            }
        } finally {
            Files.deleteIfExists(video);
        }
    }

    private static void createTestVideo(Path output) throws Exception {
        try (FFmpegFrameRecorder recorder = new FFmpegFrameRecorder(output.toFile(), 64, 64);
             Frame frame = new Frame(64, 64, Frame.DEPTH_UBYTE, 3)) {
            recorder.setFormat("mp4");
            recorder.setVideoCodec(avcodec.AV_CODEC_ID_MPEG4);
            recorder.setFrameRate(30.0);
            recorder.start();

            ByteBuffer pixels = (ByteBuffer) frame.image[0];
            for (int frameIndex = 0; frameIndex < 8; frameIndex++) {
                pixels.clear();
                for (int y = 0; y < 64; y++) {
                    for (int x = 0; x < 64; x++) {
                        pixels.put((byte) (x * 4));
                        pixels.put((byte) (y * 4));
                        pixels.put((byte) (frameIndex * 30));
                    }
                }
                pixels.flip();
                recorder.record(frame);
            }
        }
    }
}
