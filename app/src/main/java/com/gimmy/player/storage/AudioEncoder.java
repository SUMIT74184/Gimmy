package com.gimmy.player.storage;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

final class AudioEncoder {
    private static final long WAIT_US = 10000;
    private static final String OPUS = MediaFormat.MIMETYPE_AUDIO_OPUS;
    private static final String AAC = MediaFormat.MIMETYPE_AUDIO_AAC;
    private static final long MAX_STALL_NS = 15_000_000_000L;

    private AudioEncoder() {}

    static boolean canEncode(boolean opus, int bitrate) {
        if (opus && Build.VERSION.SDK_INT < 29) return false;
        return encoderName(encoderFormat(opus, bitrate, 48000, 2)) != null
                || encoderName(encoderFormat(opus, bitrate, 44100, 2)) != null
                || encoderName(encoderFormat(opus, bitrate, 48000, 1)) != null;
    }

    private static String encoderName(MediaFormat format) {
        return new MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format);
    }

    private static MediaFormat encoderFormat(boolean opus, int bitrate, int rate, int channels) {
        MediaFormat format = MediaFormat.createAudioFormat(opus ? OPUS : AAC, rate, channels);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        if (!opus) format.setInteger(MediaFormat.KEY_AAC_PROFILE, 2);
        return format;
    }

    static void encode(Context context, Uri source, File destination, boolean opus, int bitrate,
            long durationMs, BooleanSupplier stopped, IntConsumer progress) throws IOException {
        if (opus && Build.VERSION.SDK_INT < 29) throw new IOException("Opus requires Android 10.");
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        try {
            extractor.setDataSource(context, source, null);
            MediaFormat input = selectAudio(extractor);
            decoder = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME));
            decoder.configure(input, null, null, 0);
            decoder.start();
            muxer = new MediaMuxer(destination.getAbsolutePath(), opus
                    ? MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG : MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo pcmInfo = new MediaCodec.BufferInfo();
            MediaCodec.BufferInfo outputInfo = new MediaCodec.BufferInfo();
            boolean inputEnded = false;
            boolean outputEnded = false;
            int pcmIndex = -1;
            int pcmConsumed = 0;
            int samplesPerSecond = 0;
            int bytesPerFrame = 0;
            int muxerTrack = -1;
            int lastPercentage = -1;
            long lastProgress = System.nanoTime();
            while (!outputEnded) {
                if (stopped.getAsBoolean()) throw new IOException("Cancelled");
                boolean advanced = false;
                if (!inputEnded) {
                    int index = decoder.dequeueInputBuffer(0);
                    if (index >= 0) {
                        ByteBuffer buffer = decoder.getInputBuffer(index);
                        if (buffer == null) throw new IOException("Decoder buffer unavailable.");
                        buffer.clear();
                        int size = extractor.readSampleData(buffer, 0);
                        inputEnded = size < 0;
                        decoder.queueInputBuffer(index, 0, Math.max(0, size),
                                inputEnded ? 0 : extractor.getSampleTime(),
                                inputEnded ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                        if (!inputEnded) extractor.advance();
                        advanced = true;
                    }
                }
                if (pcmIndex < 0) {
                    int index = decoder.dequeueOutputBuffer(pcmInfo, WAIT_US);
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat pcm = decoder.getOutputFormat();
                        int rate = pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        int channels = pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        int encoding = pcm.containsKey(MediaFormat.KEY_PCM_ENCODING)
                                ? pcm.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
                        if (encoding != AudioFormat.ENCODING_PCM_16BIT || channels > 2) {
                            throw new IOException("This source requires stereo or mono 16-bit decoder output.");
                        }
                        if (encoder != null) {
                            if (rate != samplesPerSecond || channels * 2 != bytesPerFrame) {
                                throw new IOException("Audio format changes during playback.");
                            }
                        } else {
                            samplesPerSecond = rate;
                            bytesPerFrame = channels * 2;
                            MediaFormat format = encoderFormat(opus, bitrate, rate, channels);
                            String name = encoderName(format);
                            if (name == null) throw new IOException("The encoder does not support this sample rate.");
                            encoder = MediaCodec.createByCodecName(name);
                            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                            encoder.start();
                        }
                        advanced = true;
                    } else if (index >= 0) {
                        pcmIndex = index;
                        pcmConsumed = 0;
                        advanced = true;
                    }
                }
                if (encoder != null && pcmIndex >= 0) {
                    int index = encoder.dequeueInputBuffer(0);
                    if (index >= 0) {
                        ByteBuffer target = encoder.getInputBuffer(index);
                        ByteBuffer pcm = decoder.getOutputBuffer(pcmIndex);
                        if (target == null || pcm == null) throw new IOException("Audio buffers unavailable.");
                        target.clear();
                        int remaining = pcmInfo.size - pcmConsumed;
                        int length = Math.min(remaining, target.remaining() / bytesPerFrame * bytesPerFrame);
                        if (remaining > 0 && length == 0) throw new IOException("Encoder buffer too small.");
                        long time = Math.max(0, pcmInfo.presentationTimeUs)
                                + pcmConsumed / bytesPerFrame * 1_000_000L / samplesPerSecond;
                        if (length > 0) {
                            pcm.limit(pcmInfo.offset + pcmConsumed + length);
                            pcm.position(pcmInfo.offset + pcmConsumed);
                            target.put(pcm);
                        }
                        boolean complete = length == remaining;
                        int flags = complete ? pcmInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0;
                        encoder.queueInputBuffer(index, 0, length, time, flags);
                        pcmConsumed += length;
                        if (complete) {
                            decoder.releaseOutputBuffer(pcmIndex, false);
                            pcmIndex = -1;
                        }
                        advanced = true;
                    }
                }
                if (encoder != null) {
                    int index = encoder.dequeueOutputBuffer(outputInfo, 0);
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        muxerTrack = muxer.addTrack(encoder.getOutputFormat());
                        muxer.start();
                        advanced = true;
                    } else if (index >= 0) {
                        if (outputInfo.size > 0 && (outputInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            ByteBuffer packet = encoder.getOutputBuffer(index);
                            if (packet == null || muxerTrack < 0) throw new IOException("Encoded audio unavailable.");
                            muxer.writeSampleData(muxerTrack, packet, outputInfo);
                        }
                        outputEnded = (outputInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        encoder.releaseOutputBuffer(index, false);
                        if (durationMs > 0) {
                            int percentage = (int) Math.min(99, outputInfo.presentationTimeUs / 10.0 / durationMs);
                            if (percentage > lastPercentage) {
                                lastPercentage = percentage;
                                progress.accept(percentage);
                            }
                        }
                        advanced = true;
                    }
                }
                if (advanced) lastProgress = System.nanoTime();
                if (System.nanoTime() - lastProgress > MAX_STALL_NS) throw new IOException("Audio codec stalled.");
            }
            if (muxerTrack < 0) throw new IOException("No audio was produced.");
            muxer.stop();
        } finally {
            release(decoder);
            release(encoder);
            extractor.release();
            if (muxer != null) muxer.release();
        }
        verify(destination, opus, durationMs);
    }

    private static MediaFormat selectAudio(MediaExtractor extractor) throws IOException {
        for (int index = 0; index < extractor.getTrackCount(); index++) {
            MediaFormat format = extractor.getTrackFormat(index);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                extractor.selectTrack(index);
                return format;
            }
        }
        throw new IOException("No supported audio track was found.");
    }

    private static void verify(File file, boolean opus, long expectedDuration) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaMetadataRetriever metadata = new MediaMetadataRetriever();
        try {
            if (file.length() == 0) throw new IOException("The encoded copy is empty.");
            extractor.setDataSource(file.getAbsolutePath());
            MediaFormat format = selectAudio(extractor);
            if (!(opus ? OPUS : AAC).equals(format.getString(MediaFormat.KEY_MIME))
                    || extractor.getSampleTime() < 0) {
                throw new IOException("The encoded copy failed verification.");
            }
            metadata.setDataSource(file.getAbsolutePath());
            String duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (duration == null) throw new IOException("Output duration could not be verified.");
            long actual = Long.parseLong(duration);
            if (actual <= 0 || (expectedDuration > 0
                    && Math.abs(actual - expectedDuration) > Math.max(1500, expectedDuration / 50))) {
                throw new IOException("Output duration differs from the source.");
            }
        } finally {
            extractor.release();
            metadata.release();
        }
    }

    private static void release(MediaCodec codec) {
        if (codec != null) codec.release();
    }
}
