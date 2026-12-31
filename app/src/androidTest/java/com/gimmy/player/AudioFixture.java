package com.gimmy.player;

import java.nio.*;
import java.nio.charset.StandardCharsets;

public final class AudioFixture {
    // A generated silent WAV exercises the decoder without shipping a recording.
    public static byte[] silence() {
        int bytes = 48000 * 2 * 10;
        ByteBuffer wav = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + bytes)
                .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
                .putShort((short)1).putShort((short)1).putInt(48000).putInt(96000)
                .putShort((short)2).putShort((short)16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes);
        return wav.array();
    }

}
