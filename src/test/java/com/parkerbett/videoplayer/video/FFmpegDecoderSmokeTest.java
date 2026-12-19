package com.parkerbett.videoplayer.video;

import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.FrameGrabber;
import org.bytedeco.javacv.Frame;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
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
                assertTrue(metadata.hasAudio(), "The generated test video should contain audio");

                DecodedVideoFrame firstFrame = decoder.readNextFrame();
                assertNotNull(firstFrame, "FFmpeg should return a video frame");
                assertEquals(64, firstFrame.width());
                assertEquals(64, firstFrame.height());
                assertEquals(64 * 64, firstFrame.copyArgbPixels().length);
            }

            try (FFmpegFrameGrabber audioGrabber = new FFmpegFrameGrabber(video.toFile())) {
                audioGrabber.setSampleMode(FrameGrabber.SampleMode.SHORT);
                audioGrabber.start();
                Frame audioFrame = audioGrabber.grabSamples();
                assertNotNull(audioFrame, "FFmpeg should return an audio frame");
                assertNotNull(audioFrame.samples, "The decoded audio frame should contain samples");
                assertTrue(audioFrame.samples.length > 0);
                assertTrue(audioFrame.samples[0] instanceof ShortBuffer,
                        "The audio decoder should return 16-bit samples");
                assertTrue(((ShortBuffer) audioFrame.samples[0]).remaining() > 0);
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
            recorder.setAudioCodec(avcodec.AV_CODEC_ID_AAC);
            recorder.setAudioChannels(2);
            recorder.setSampleRate(44_100);
            recorder.setAudioBitrate(128_000);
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

                ShortBuffer audio = ShortBuffer.allocate(1_470 * 2);
                for (int sample = 0; sample < 1_470; sample++) {
                    short value = (short) (Math.sin(2.0 * Math.PI * 440.0 * sample / 44_100.0) * 8_000.0);
                    audio.put(value);
                    audio.put(value);
                }
                audio.flip();
                recorder.recordSamples(44_100, 2, audio);
            }
        }
    }
}
