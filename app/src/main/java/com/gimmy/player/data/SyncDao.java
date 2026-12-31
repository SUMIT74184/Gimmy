package com.gimmy.player.data;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Entity;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import androidx.room.Transaction;
import java.util.ArrayList;
import java.util.List;

/**
 * What the account and this phone agreed on after their last sync. Comparing the library with it tells an item that
 * was added here from one that was removed elsewhere.
 */
@Dao
public interface SyncDao {
    /** An item in the account: a favourite, a playlist, a song in a playlist, or a song's plays. */
    @Entity(primaryKeys = {"scope", "item"})
    class Synced {
        /** "favourite", "playlist", "plays", or a playlist's cloud ID for the songs in it. */
        @NonNull public String scope = "";
        /** A song key, or a playlist's cloud ID in the "playlist" scope. */
        @NonNull public String item = "";
        /** False for a song that is in the account but not on this phone. */
        public boolean here;
        /** Plays from other devices that are included in the count on this phone. */
        public int others;
    }

    /** Remembers which song a file was, for when the file is removed or its storage card is out. */
    @Entity
    class SongLink {
        @PrimaryKey @NonNull public String uri = "";
        @NonNull public String songKey = "";
    }

    /** Everything a sync compares, read at one moment. */
    class Snapshot {
        public List<String> favourites = new ArrayList<>();
        public List<LibraryDatabase.Playlist> playlists = new ArrayList<>();
        public List<LibraryDatabase.PlaylistTrack> entries = new ArrayList<>();
        public List<LibraryDatabase.PlayHistory> plays = new ArrayList<>();
        public List<Synced> synced = new ArrayList<>();
        public List<SongLink> links = new ArrayList<>();
    }

    /** Edits that bring this phone up to date. Playlists that are new here have the ID 0 until they are saved. */
    class Update {
        public final List<String> addFavourites = new ArrayList<>();
        public final List<String> removeFavourites = new ArrayList<>();
        public final List<LibraryDatabase.Playlist> savePlaylists = new ArrayList<>();
        public final List<Long> removePlaylists = new ArrayList<>();
        /** Songs to add, by the playlist's cloud ID. */
        public final List<Entry> addEntries = new ArrayList<>();
        public final List<Entry> removeEntries = new ArrayList<>();
        /** The change in plays for a file, with the time it was last played. */
        public final List<LibraryDatabase.PlayHistory> plays = new ArrayList<>();
        public final List<Synced> synced = new ArrayList<>();
        public final List<SongLink> links = new ArrayList<>();
    }

    record Entry(String playlist, String uri, long addedAt) {}

    @Query("SELECT uri FROM Favourite") List<String> favourites();
    @Query("SELECT * FROM Playlist ORDER BY id") List<LibraryDatabase.Playlist> playlists();
    @Query("SELECT * FROM PlaylistTrack ORDER BY addedAt, uri") List<LibraryDatabase.PlaylistTrack> entries();
    @Query("SELECT * FROM PlayHistory") List<LibraryDatabase.PlayHistory> plays();
    @Query("SELECT * FROM Synced") List<Synced> synced();
    @Query("SELECT * FROM SongLink") List<SongLink> links();
    @Query("SELECT * FROM Track") List<Track> imports();

    @Transaction default Snapshot snapshot() {
        Snapshot result = new Snapshot();
        result.favourites = favourites();
        result.playlists = playlists();
        result.entries = entries();
        result.plays = plays();
        result.synced = synced();
        result.links = links();
        return result;
    }

    @Query("INSERT OR IGNORE INTO Favourite (uri) VALUES (:uri)") void addFavourite(String uri);
    @Query("DELETE FROM Favourite WHERE uri = :uri") void removeFavourite(String uri);
    @Insert long createPlaylist(LibraryDatabase.Playlist playlist);
    @Query("UPDATE Playlist SET cloudId = :cloudId, name = :name WHERE id = :id")
    void updatePlaylist(long id, String cloudId, String name);
    @Query("DELETE FROM Playlist WHERE id = :id") void removePlaylist(long id);
    // Finds the playlist again because it can be deleted while the sync is on the network.
    @Query("INSERT OR IGNORE INTO PlaylistTrack (playlistId, uri, addedAt) "
            + "SELECT id, :uri, :addedAt FROM Playlist WHERE cloudId = :playlist")
    void addEntry(String playlist, String uri, long addedAt);
    @Query("DELETE FROM PlaylistTrack WHERE uri = :uri AND playlistId IN (SELECT id FROM Playlist WHERE cloudId = :playlist)")
    void removeEntry(String playlist, String uri);
    @Query("INSERT OR IGNORE INTO PlayHistory (uri, plays, lastPlayed) VALUES (:uri, 0, 0)") void startPlays(String uri);
    @Query("UPDATE PlayHistory SET plays = MAX(0, plays + :change), lastPlayed = MAX(lastPlayed, :lastPlayed) WHERE uri = :uri")
    void changePlays(String uri, int change, long lastPlayed);
    @Query("DELETE FROM PlayHistory WHERE plays <= 0") void removeEmptyPlays();
    @Query("DELETE FROM Synced") void forgetSynced();
    @Query("DELETE FROM Synced WHERE scope = 'plays'") void forgetPlays();
    @Query("DELETE FROM SongLink") void forgetLinks();
    @Query("UPDATE Playlist SET cloudId = NULL") void unlinkPlaylists();
    @Query("SELECT EXISTS(SELECT 1 FROM Favourite) OR EXISTS(SELECT 1 FROM Playlist) OR EXISTS(SELECT 1 FROM PlayHistory)")
    boolean hasLibrary();

    /** Treats everything here as new, so that it can be added to a different account. */
    @Transaction default void detach() {
        forgetSynced();
        unlinkPlaylists();
    }
    @Insert(onConflict = OnConflictStrategy.REPLACE) void saveSynced(List<Synced> items);
    @Insert(onConflict = OnConflictStrategy.REPLACE) void saveLinks(List<SongLink> links);

    @Transaction default void apply(Update update) {
        // Removals come first, because an address that is given up for one song can be added for another.
        update.removeFavourites.forEach(this::removeFavourite);
        update.addFavourites.forEach(this::addFavourite);
        update.removePlaylists.forEach(this::removePlaylist);
        for (LibraryDatabase.Playlist playlist : update.savePlaylists) {
            if (playlist.id == 0) createPlaylist(playlist);
            else updatePlaylist(playlist.id, playlist.cloudId, playlist.name);
        }
        update.removeEntries.forEach(entry -> removeEntry(entry.playlist(), entry.uri()));
        update.addEntries.forEach(entry -> addEntry(entry.playlist(), entry.uri(), entry.addedAt()));
        for (LibraryDatabase.PlayHistory change : update.plays) {
            startPlays(change.uri);
            changePlays(change.uri, change.plays, change.lastPlayed);
        }
        removeEmptyPlays();
        forgetSynced();
        saveSynced(update.synced);
        forgetLinks();
        saveLinks(update.links);
    }
}
