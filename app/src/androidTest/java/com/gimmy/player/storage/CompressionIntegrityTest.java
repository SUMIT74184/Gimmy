package com.gimmy.player.storage;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gimmy.player.AudioFixture;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class CompressionIntegrityTest {
    @Test public void aacRoundTripPreservesDurationAndOriginal() throws Exception {
        assumeTrue(AudioEncoder.canEncode(false,64000));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File source = File.createTempFile("fixture-", ".wav",context.getCacheDir());
        File output = File.createTempFile("encoded-", ".m4a",context.getCacheDir());
        byte[] original = AudioFixture.silence();
        try {
            Files.write(source.toPath(), original);
            AudioEncoder.encode(context,Uri.fromFile(source),output,false,64000,10000,() -> false,p -> {});
            MediaMetadataRetriever reader = new MediaMetadataRetriever();
            try {
                reader.setDataSource(output.getAbsolutePath());
                assertEquals("yes",reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
                long duration = Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                assertEquals(10000, duration, 300);
            } finally { reader.release(); }
            assertArrayEquals(original, Files.readAllBytes(source.toPath()));
        } finally { Files.deleteIfExists(source.toPath()); Files.deleteIfExists(output.toPath()); }
    }
}
