package com.gimmy.player.data;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LibraryDatabaseTest {
    private LibraryDatabase database;

    @Before public void createDatabase() {
        database = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                LibraryDatabase.class).build();
    }

    @After public void closeDatabase() {
        database.close();
    }

    @Test public void largeImportAndIdempotentPlaylistMembership() {
        List<Track> tracks = new ArrayList<>();
        for (int index = 0; index < 10_000; index++) {
            Track track = new Track();
            track.uri = "content://test/audio/" + index;
            track.title = "Track " + index;
            tracks.add(track);
        }
        LibraryDatabase.LibraryDao library = database.library();
        library.saveImports(tracks);
        try (var cursor = database.query("SELECT COUNT(*) FROM Track", null)) {
            assertTrue(cursor.moveToFirst());
            assertEquals(10_000, cursor.getInt(0));
        }
        LibraryDatabase.Playlist playlist = new LibraryDatabase.Playlist();
        playlist.name = "Test playlist";
        LibraryDatabase.PlaylistTrack entry = new LibraryDatabase.PlaylistTrack();
        entry.playlistId = library.createPlaylist(playlist);
        entry.uri = tracks.get(0).uri;
        library.addToPlaylist(entry);
        library.addToPlaylist(entry);
        try (var cursor = database.query("SELECT COUNT(*) FROM PlaylistTrack", null)) {
            assertTrue(cursor.moveToFirst());
            assertEquals(1, cursor.getInt(0));
        }
        library.deletePlaylist(entry.playlistId);
        try (var cursor = database.query("SELECT COUNT(*) FROM PlaylistTrack", null)) {
            assertTrue(cursor.moveToFirst());
            assertEquals(0, cursor.getInt(0));
        }
    }

    @Test public void recordsPlayCountAndLastPlayback() {
        LibraryDatabase.LibraryDao library = database.library();
        library.recordHistory("content://test/audio/1", 1);
        library.recordHistory("content://test/audio/1", 2);
        try (var cursor = database.query("SELECT plays, lastPlayed FROM PlayHistory", null)) {
            assertTrue(cursor.moveToFirst());
            assertEquals(2, cursor.getInt(0));
            assertEquals(2, cursor.getLong(1));
        }
    }
}
