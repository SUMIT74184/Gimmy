package com.gimmy.player.ui;

import org.junit.Test;
import static org.junit.Assert.*;
import com.gimmy.player.data.Track;

public class LibrarySearchTest {
    @Test public void searchIncludesAlbumAndArtistWithMissingTitle() {
        Track track = new Track();
        track.artist = "River";
        track.album = "Night";
        assertTrue(LibraryViewModel.matches(track, "river"));
        assertTrue(LibraryViewModel.matches(track, "night"));
        assertFalse(LibraryViewModel.matches(track, "missing"));
    }
}
