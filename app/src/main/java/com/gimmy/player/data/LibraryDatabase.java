package com.gimmy.player.data;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Database;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import androidx.room.RoomDatabase;
import java.util.List;

@Database(entities = {Track.class, LibraryDatabase.Favourite.class,
        LibraryDatabase.Playlist.class, LibraryDatabase.PlaylistTrack.class,
        LibraryDatabase.PlayHistory.class}, version = 2)
public abstract class LibraryDatabase extends RoomDatabase {
    // Early builds used version 1 both before and after local playback history was added.
    static final androidx.room.migration.Migration ADD_HISTORY = new androidx.room.migration.Migration(1,2) {
        @Override public void migrate(androidx.sqlite.db.SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS PlayHistory (uri TEXT NOT NULL PRIMARY KEY, "
                    + "lastPlayed INTEGER NOT NULL, plays INTEGER NOT NULL)");
        }
    };
    public abstract LibraryDao library();

    @Entity
    public static class Favourite {
        @PrimaryKey @NonNull public String uri = "";
    }

    @Entity
    public static class Playlist {
        @PrimaryKey(autoGenerate = true) public long id;
        @NonNull public String name = "";
    }

    @Entity(primaryKeys = {"playlistId", "uri"}, foreignKeys = @ForeignKey(
            entity = Playlist.class, parentColumns = "id", childColumns = "playlistId",
            onDelete = ForeignKey.CASCADE))
    public static class PlaylistTrack {
        public long playlistId;
        @NonNull public String uri = "";
        public long addedAt;
    }

    @Entity
    public static class PlayHistory {
        @PrimaryKey @NonNull public String uri = "";
        public long lastPlayed;
        public int plays;
    }

    @Dao
    public interface LibraryDao {
        @Query("SELECT * FROM PlayHistory")
        LiveData<List<PlayHistory>> history();

        @Insert(onConflict = OnConflictStrategy.IGNORE)
        void insertHistory(PlayHistory item);

        @Query("UPDATE PlayHistory SET plays = plays + 1, lastPlayed = :time WHERE uri = :uri")
        void incrementHistory(String uri, long time);

        @androidx.room.Transaction
        default void recordHistory(String uri, long time) {
            PlayHistory item = new PlayHistory();
            item.uri = uri;
            insertHistory(item);
            incrementHistory(uri, time);
        }

        @Query("SELECT * FROM Track")
        LiveData<List<Track>> imports();

        @Insert(onConflict = OnConflictStrategy.REPLACE)
        void saveImports(List<Track> tracks);
 
        @Query("DELETE FROM Track WHERE uri = :uri")
        void removeImport(String uri);

        @Query("SELECT uri FROM Favourite")
        LiveData<List<String>> favourites();

        @Insert(onConflict = OnConflictStrategy.IGNORE)
        void favourite(Favourite favourite);

        @Query("DELETE FROM Favourite WHERE uri = :uri")
        void unfavourite(String uri);

        @Insert
        long createPlaylist(Playlist playlist);

        @Query("SELECT * FROM Playlist ORDER BY name COLLATE NOCASE, id")
        LiveData<List<Playlist>> playlists();

        @Query("SELECT * FROM PlaylistTrack ORDER BY addedAt, uri")
        LiveData<List<PlaylistTrack>> playlistTracks();

        @Insert(onConflict = OnConflictStrategy.IGNORE)
        void addToPlaylist(PlaylistTrack track);

        @Query("DELETE FROM PlaylistTrack WHERE playlistId = :id AND uri = :uri")
        void removeFromPlaylist(long id, String uri);

        @Query("DELETE FROM Playlist WHERE id = :id")
        void deletePlaylist(long id);
    }
}
