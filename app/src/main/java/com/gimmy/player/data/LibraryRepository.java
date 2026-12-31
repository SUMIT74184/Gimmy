package com.gimmy.player.data;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import androidx.lifecycle.MutableLiveData;
import androidx.room.Room;
import com.gimmy.player.account.Account;
import com.gimmy.player.sync.SyncWorker;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LibraryRepository {
    private static LibraryRepository instance;
    private final Context context;
    private final ContentResolver resolver;
    private final ExecutorService scanner = Executors.newSingleThreadExecutor();
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private String scannedVersion;
    private final LibraryDatabase database;
    public final LibraryDatabase.LibraryDao dao;
    public final SyncDao sync;
    public final MutableLiveData<List<Track>> scanned = new MutableLiveData<>();
    public final MutableLiveData<String> status = new MutableLiveData<>();

    public static synchronized LibraryRepository get(Context context) {
        if (instance == null) instance = new LibraryRepository(context.getApplicationContext());
        return instance;
    }

    private LibraryRepository(Context context) {
        this.context = context;
        resolver = context.getContentResolver();
        database = Room.databaseBuilder(context, LibraryDatabase.class, "library.db")
                .addMigrations(LibraryDatabase.ADD_HISTORY, LibraryDatabase.ADD_SYNC).build();
        dao = database.library();
        sync = database.sync();
    }

    public static String musicPermission() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    public static boolean hasMusicAccess(Context context) {
        return context.checkSelfPermission(musicPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    public void scan(boolean granted) {
        scan(granted, true);
    }

    /** Skips the query when Android reports that no media changed since the last scan. */
    public void scanIfChanged(boolean granted) {
        scan(granted, false);
    }

    private void scan(boolean granted, boolean always) {
        if (!granted) scanned.setValue(Collections.emptyList());
        scanner.execute(() -> {
            String version = granted ? mediaVersion() : "";
            if (!always && version != null && version.equals(scannedVersion)) return;
            List<Track> result = new ArrayList<>();
            boolean complete = !granted || readDevice(result);
            String previous = scannedVersion;
            scannedVersion = complete ? version : null;
            scanned.postValue(result);
            // A song from the account may have arrived on this phone. Opening the app syncs by itself.
            if (granted && previous != null && !previous.equals(version)) SyncWorker.changed(context);
        });
    }

    private boolean readDevice(List<Track> result) {
        if (Build.VERSION.SDK_INT < 29) return scanVolume("external", result);
        boolean complete = true;
        for (String volume : MediaStore.getExternalVolumeNames(context)) complete &= scanVolume(volume, result);
        return complete;
    }

    /** Every song on this phone, read now, with original files before copies. Call from a worker. */
    public List<Track> tracks() {
        List<Track> result = new ArrayList<>();
        if (hasMusicAccess(context)) readDevice(result);
        result.addAll(sync.imports());
        return result;
    }

    /** Identifies the current media index, or null where Android cannot report changes. */
    private String mediaVersion() {
        if (Build.VERSION.SDK_INT < 30) return null;
        try {
            StringBuilder version = new StringBuilder();
            for (String volume : MediaStore.getExternalVolumeNames(context)) {
                version.append(volume).append(' ').append(MediaStore.getVersion(context, volume)).append(' ')
                        .append(MediaStore.getGeneration(context, volume)).append('\n');
            }
            return version.toString();
        } catch (RuntimeException unavailable) {
            // A storage card can be removed between listing and reading it.
            return null;
        }
    }

    private boolean scanVolume(String volume, List<Track> result) {
        Uri collection = MediaStore.Audio.Media.getContentUri(volume);
        List<String> columns = new ArrayList<>(java.util.Arrays.asList("_id", "title", "artist", "album",
                "album_id", "duration", "_size", "_display_name"));
        if (Build.VERSION.SDK_INT >= 29) columns.add("relative_path");
        if (Build.VERSION.SDK_INT >= 30) columns.add("genre");
        try (Cursor cursor = resolver.query(collection, columns.toArray(new String[0]),
                "is_music != 0", null, null)) {
            if (cursor == null) return false;
            while (cursor.moveToNext()) {
                Track track = new Track();
                track.uri = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString();
                track.title = clean(cursor.getString(1));
                if (track.title.isEmpty()) track.title = clean(cursor.getString(7));
                if (track.title.isEmpty()) track.title = "Untitled track";
                track.artist = clean(cursor.getString(2));
                track.album = clean(cursor.getString(3));
                long albumId = cursor.getLong(4);
                if (albumId > 0) {
                    track.artwork = ContentUris.withAppendedId(
                            Uri.parse("content://media/" + volume + "/audio/albumart"), albumId).toString();
                }
                track.duration = cursor.getLong(5);
                track.size = cursor.getLong(6);
                if (Build.VERSION.SDK_INT >= 29) track.folder = clean(cursor.getString(8));
                if (Build.VERSION.SDK_INT >= 30) track.genre = clean(cursor.getString(9));
                result.add(track);
            }
            return true;
        } catch (RuntimeException failed) {
            status.postValue("Some device music could not be read. Check music access and refresh.");
            return false;
        }
    }

    public void importDocuments(List<Uri> uris, boolean folder) {
        if (uris.isEmpty()) return;
        status.setValue("Reading selected music…");
        writer.execute(() -> {
            List<Track> tracks = new ArrayList<>();
            int skipped = 0;
            for (Uri uri : uris) {
                boolean hadGrant = resolver.getPersistedUriPermissions().stream()
                        .anyMatch(grant -> grant.isReadPermission() && grant.getUri().equals(uri));
                int previousCount = tracks.size();
                try {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    if (folder) {
                        readTree(uri, tracks);
                    } else {
                        Track track = readDocument(uri, "");
                        if (track != null) tracks.add(track);
                    }
                } catch (RuntimeException unavailable) {
                    // A provider can revoke a grant or remove a document while it is being indexed.
                }
                if (tracks.size() == previousCount) {
                    skipped++;
                    if (!hadGrant) {
                        try {
                            resolver.releasePersistableUriPermission(uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } catch (SecurityException ignored) {
                            // The provider did not retain a read grant.
                        }
                    }
                }
            }
            try {
                dao.saveImports(tracks);
                status.postValue(tracks.size() + " tracks indexed"
                        + (skipped == 0 ? "." : " · " + skipped + " selections had no readable audio."));
            } catch (RuntimeException failed) {
                status.postValue("The library could not save this import.");
            }
        });
    }

    private void readTree(Uri root, List<Track> tracks) {
        record Folder(String id, String path) {}
        String rootId = DocumentsContract.getTreeDocumentId(root);
        ArrayDeque<Folder> pending = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        pending.add(new Folder(rootId, documentName(
                DocumentsContract.buildDocumentUriUsingTree(root, rootId))));
        String[] columns = {"document_id", "mime_type", "_display_name"};
        while (!pending.isEmpty()) {
            Folder current = pending.removeFirst();
            if (!seen.add(current.id())) continue;
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(root, current.id());
            try (Cursor cursor = resolver.query(children, columns, null, null, null)) {
                if (cursor == null) continue;
                while (cursor.moveToNext()) {
                    String id = cursor.getString(0);
                    String mime = cursor.getString(1);
                    if (id == null || mime == null) continue;
                    if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                        pending.add(new Folder(id, current.path() + "/" + clean(cursor.getString(2))));
                    } else if (mime.startsWith("audio/") || mime.equals("application/ogg")
                            || mime.equals("application/octet-stream")) {
                        Track track = readDocument(
                                DocumentsContract.buildDocumentUriUsingTree(root, id), current.path());
                        if (track != null) tracks.add(track);
                    }
                }
            } catch (RuntimeException unavailable) {
                // Continue with other folders if the provider cannot list this one.
            }
        }
    }

    private String documentName(Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return clean(cursor.getString(0));
        } catch (RuntimeException ignored) {
            // A track with valid audio can still have no display name.
        }
        return "";
    }

    private Track readDocument(Uri uri, String folder) {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) return null;
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(context, uri);
            if (!"yes".equals(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                    || "yes".equals(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))) {
                return null;
            }
            Track track = new Track();
            track.uri = uri.toString();
            track.folder = folder;
            track.title = metadata(reader, MediaMetadataRetriever.METADATA_KEY_TITLE);
            if (track.title.isEmpty()) track.title = documentName(uri);
            if (track.title.isEmpty()) track.title = "Untitled track";
            track.artist = metadata(reader, MediaMetadataRetriever.METADATA_KEY_ARTIST);
            track.album = metadata(reader, MediaMetadataRetriever.METADATA_KEY_ALBUM);
            track.genre = metadata(reader, MediaMetadataRetriever.METADATA_KEY_GENRE);
            String duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (duration != null) track.duration = Long.parseLong(duration);
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.SIZE}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) track.size = cursor.getLong(0);
            } catch (RuntimeException ignored) {
                // Some providers cannot report a size.
            }
            return track;
        } catch (RuntimeException unavailable) {
            return null;
        } finally {
            try {
                reader.release();
            } catch (Exception ignored) {
                // Some providers close the source early.
            }
        }
    }

    private static String metadata(MediaMetadataRetriever reader, int key) {
        return clean(reader.extractMetadata(key));
    }

    private static String clean(String value) {
        return value == null || value.equals("<unknown>") ? "" : value.trim();
    }

    public void recordPlay(String uri) {
        long time = System.currentTimeMillis();
        write(() -> dao.recordHistory(uri, time), SyncWorker::played);
    }

    /** Runs an edit, then lets the account know about it. */
    private void write(Runnable edit, java.util.function.Consumer<Context> notify) {
        writer.execute(() -> {
            edit.run();
            notify.accept(context);
        });
    }

    /** Clears history here and, when someone is signed in, on their other devices. */
    public void clearHistory() {
        write(() -> {
            forgetHistory();
            if (Account.signedIn(context)) Account.preferences(context).edit().putBoolean("clear_history", true).apply();
        }, SyncWorker::changed);
    }

    /** Clears history on this phone only. Call from a worker. */
    public void forgetHistory() {
        database.runInTransaction(() -> {
            dao.clearHistory();
            sync.forgetPlays();
        });
    }

    public void clearPersonalData() {
        writer.execute(this::forgetPersonalData);
    }

    /** Clears favourites, playlists and history on this phone only. Call from a worker. */
    public void forgetPersonalData() {
        database.runInTransaction(() -> {
            dao.clearPersonalData();
            sync.forgetSynced();
            sync.forgetLinks();
        });
    }

    public void favourite(String uri, boolean selected) {
        write(() -> {
            if (selected) {
                LibraryDatabase.Favourite favourite = new LibraryDatabase.Favourite();
                favourite.uri = uri;
                dao.favourite(favourite);
            } else {
                dao.unfavourite(uri);
            }
        }, SyncWorker::changed);
    }

    public void createPlaylist(String name, String firstTrack) {
        write(() -> {
            LibraryDatabase.Playlist playlist = new LibraryDatabase.Playlist();
            playlist.name = name;
            long id = dao.createPlaylist(playlist);
            if (firstTrack != null) insertPlaylistTrack(id, firstTrack);
        }, SyncWorker::changed);
    }

    public void addToPlaylist(long id, String uri) {
        write(() -> insertPlaylistTrack(id, uri), SyncWorker::changed);
    }

    private void insertPlaylistTrack(long id, String uri) {
        LibraryDatabase.PlaylistTrack entry = new LibraryDatabase.PlaylistTrack();
        entry.playlistId = id;
        entry.uri = uri;
        entry.addedAt = System.currentTimeMillis();
        dao.addToPlaylist(entry);
    }

    public void removeFromPlaylist(long id, String uri) {
        write(() -> dao.removeFromPlaylist(id, uri), SyncWorker::changed);
    }

    public void deletePlaylist(long id) {
        write(() -> dao.deletePlaylist(id), SyncWorker::changed);
    }
}
