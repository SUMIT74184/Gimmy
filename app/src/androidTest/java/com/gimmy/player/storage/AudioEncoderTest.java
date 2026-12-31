package com.gimmy.player.storage;

import android.content.Context;
import android.net.Uri;
import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class AudioEncoderTest {
    @Test public void aacOutputIsVerifiedAndSourceRetained() throws Exception {
        checkCopy(false);
    }

    @Test public void opusOutputIsVerifiedOnCompatibleDevices() throws Exception {
        checkCopy(true);
    }

    private void checkCopy(boolean opus) throws Exception {
        assumeTrue(CompressionWorker.supported(opus, 64));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File copies = CompressionWorker.copies(context);
        assertTrue(copies.isDirectory() || copies.mkdirs());
        File input = File.createTempFile("test-signal-", ".wav", copies);
        File output = File.createTempFile("test-compressed-", opus ? ".opus" : ".m4a", context.getCacheDir());
        try {
            int sampleRate = 48000;
            int pcmBytes = sampleRate * 2 * 3;
            ByteBuffer wav = ByteBuffer.allocate(44 + pcmBytes).order(ByteOrder.LITTLE_ENDIAN);
            wav.put(new byte[]{'R', 'I', 'F', 'F'}).putInt(36 + pcmBytes);
            wav.put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '}).putInt(16);
            wav.putShort((short) 1).putShort((short) 1).putInt(sampleRate).putInt(sampleRate * 2);
            wav.putShort((short) 2).putShort((short) 16);
            wav.put(new byte[]{'d', 'a', 't', 'a'}).putInt(pcmBytes);
            for (int i = 0; i < sampleRate * 3; i++) {
                wav.putShort((short) (1000 * Math.sin(2.0 * Math.PI * 440 * i / sampleRate)));
            }
            Files.write(input.toPath(), wav.array());
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".audio", input);
            AudioEncoder.encode(context, uri, output, opus, 64000, 3000, () -> false, ignored -> {});
            assertTrue(output.length() > 0);
            assertTrue(output.length() < input.length());
            assertArrayEquals(wav.array(), Files.readAllBytes(input.toPath()));
        } finally {
            Files.deleteIfExists(input.toPath());
            Files.deleteIfExists(output.toPath());
        }
    }
}
