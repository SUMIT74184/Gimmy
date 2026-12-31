package com.gimmy.player;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gimmy.player.data.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class LibraryTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void installedAppHasNoNetworkAccess() {
        assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission(Manifest.permission.INTERNET));
    }

    @Test public void repeatedLargeImportKeepsOneRowPerUri() {
        LibraryDatabase db = Room.inMemoryDatabaseBuilder(context, LibraryDatabase.class).build();
        try {
            List<Track> tracks = new ArrayList<>();
            for (int i = 0; i < 10000; i++) {
                Track track = new Track();
                track.uri = "content://fixture/" + i;
                tracks.add(track);
            }
            db.library().saveImports(tracks);
            db.library().saveImports(tracks);
            try (android.database.Cursor cursor = db.query("SELECT count(*) FROM Track", null)) {
                assertTrue(cursor.moveToFirst());
                assertEquals(10000,cursor.getInt(0));
            }
        } finally { db.close(); }
    }
}
