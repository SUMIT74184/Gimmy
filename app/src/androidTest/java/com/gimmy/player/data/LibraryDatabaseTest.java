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

    @Test public void deletingAccountDataKeepsImportedMusic() throws Exception {
        LibraryDatabase.LibraryDao library = database.library();
        Track track = new Track();
        track.uri = "content://test/audio/1";
        library.saveImports(List.of(track));
        library.recordHistory(track.uri, 1);
        library.recordHistory(track.uri, 2);
        LibraryDatabase.Favourite favourite = new LibraryDatabase.Favourite();
        favourite.uri = track.uri;
        library.favourite(favourite);
        library.createPlaylist(new LibraryDatabase.Playlist());
        assertArrayEquals(new int[]{1, 1, 1, 2}, stats(library));
        library.clearPersonalData();
        assertArrayEquals(new int[]{0, 0, 0, 0}, stats(library));
        try (var cursor = database.query("SELECT COUNT(*) FROM Track", null)) {
            assertTrue(cursor.moveToFirst());
            assertEquals(1, cursor.getInt(0));
        }
    }

    private int[] stats(LibraryDatabase.LibraryDao library) throws Exception {
        var result = new java.util.concurrent.CompletableFuture<LibraryDatabase.Stats>();
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var data = library.stats();
        androidx.lifecycle.Observer<LibraryDatabase.Stats> observer = result::complete;
        instrumentation.runOnMainSync(() -> data.observeForever(observer));
        try {
            LibraryDatabase.Stats stats = result.get(10, java.util.concurrent.TimeUnit.SECONDS);
            return new int[]{stats.favourites, stats.playlists, stats.played, stats.plays};
        } finally {
            instrumentation.runOnMainSync(() -> data.removeObserver(observer));
        }
    }
}
