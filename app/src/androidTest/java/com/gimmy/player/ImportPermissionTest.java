package com.gimmy.player;

import android.content.Context;
import android.net.Uri;
import androidx.lifecycle.Observer;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gimmy.player.data.LibraryRepository;
import org.junit.Test;
import java.util.Collections;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public class ImportPermissionTest {
    @Test public void missingDocumentGrantFinishesWithoutIndexing() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        LibraryRepository repository = LibraryRepository.get(context);
        CountDownLatch finished = new CountDownLatch(1);
        Observer<String> status = text -> {
            if (text != null && text.startsWith("0 tracks indexed")) finished.countDown();
        };
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                repository.importDocuments(Collections.singletonList(Uri.parse(
                        "content://com.gimmy.missing.provider/document/absent")),false);
                repository.status.observeForever(status);
            });
            assertTrue(finished.await(10,TimeUnit.SECONDS));
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> repository.status.removeObserver(status));
        }
    }
}
