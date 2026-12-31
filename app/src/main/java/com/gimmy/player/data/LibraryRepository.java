package com.gimmy.player.data;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import androidx.lifecycle.MutableLiveData;
import androidx.room.Room;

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
    public final LibraryDatabase.LibraryDao dao;
    public final MutableLiveData<List<Track>> scanned = new MutableLiveData<>(Collections.emptyList());
    public final MutableLiveData<String> status = new MutableLiveData<>();

    public static synchronized LibraryRepository get(Context context) {
        if (instance == null) instance = new LibraryRepository(context.getApplicationContext());
        return instance;
    }

    private LibraryRepository(Context context) {
        this.context = context;
        resolver = context.getContentResolver();
        dao = Room.databaseBuilder(context, LibraryDatabase.class, "library.db")
                .addMigrations(LibraryDatabase.ADD_HISTORY).build().library();
    }

    public void scan(boolean granted) {
        if (!granted) scanned.setValue(Collections.emptyList());
        scanner.execute(() -> {
            List<Track> result = new ArrayList<>();
            if (granted) {
                if (Build.VERSION.SDK_INT >= 29) {
                    for (String volume : MediaStore.getExternalVolumeNames(context)) {
                        scanVolume(volume, result);
                    }
                } else {
                    scanVolume("external", result);
                }
            }
            scanned.postValue(result);
        });
    }

    private void scanVolume(String volume, List<Track> result) {
        Uri collection = MediaStore.Audio.Media.getContentUri(volume);
        List<String> columns = new ArrayList<>(java.util.Arrays.asList("_id", "title", "artist", "album",
                "album_id", "duration", "_size", "_display_name"));
        if (Build.VERSION.SDK_INT >= 29) columns.add("relative_path");
        if (Build.VERSION.SDK_INT >= 30) columns.add("genre");
        try (Cursor cursor = resolver.query(collection, columns.toArray(new String[0]),
                "is_music != 0", null, null)) {
            if (cursor == null) return;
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
        } catch (RuntimeException failed) {
            status.postValue("Some device music could not be read. Check music access and refresh.");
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
        writer.execute(() -> dao.recordHistory(uri, time));
    }

    public void favourite(String uri, boolean selected) {
        writer.execute(() -> {
            if (selected) {
                LibraryDatabase.Favourite favourite = new LibraryDatabase.Favourite();
                favourite.uri = uri;
                dao.favourite(favourite);
            } else {
                dao.unfavourite(uri);
            }
        });
    }

    public void createPlaylist(String name, String firstTrack) {
        writer.execute(() -> {
            LibraryDatabase.Playlist playlist = new LibraryDatabase.Playlist();
            playlist.name = name;
            long id = dao.createPlaylist(playlist);
            if (firstTrack != null) insertPlaylistTrack(id, firstTrack);
        });
    }

    public void addToPlaylist(long id, String uri) {
        writer.execute(() -> insertPlaylistTrack(id, uri));
    }

    private void insertPlaylistTrack(long id, String uri) {
        LibraryDatabase.PlaylistTrack entry = new LibraryDatabase.PlaylistTrack();
        entry.playlistId = id;
        entry.uri = uri;
        entry.addedAt = System.currentTimeMillis();
        dao.addToPlaylist(entry);
    }

    public void removeFromPlaylist(long id, String uri) {
        writer.execute(() -> dao.removeFromPlaylist(id, uri));
    }

    public void deletePlaylist(long id) {
        writer.execute(() -> dao.deletePlaylist(id));
    }
}
