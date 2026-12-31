package com.gimmy.player.ui;

import android.app.Application;
import androidx.lifecycle.*;
import com.gimmy.player.data.*;
import java.util.*;
import java.util.concurrent.*;

public final class LibraryViewModel extends AndroidViewModel {
    final LibraryRepository repository;
    final MediatorLiveData<List<Track>> visible = new MediatorLiveData<>();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> pending;
    private List<Track> device = Collections.emptyList(), imports = Collections.emptyList();
    Set<String> favourites = Collections.emptySet();
    boolean favouritesOnly;
    String query = "";
    private volatile int generation;
    private static final int SOURCES = 5;
    private int loaded;
    final LiveData<List<LibraryDatabase.Playlist>> playlists;
    private List<LibraryDatabase.PlaylistTrack> memberships = Collections.emptyList();
    private long playlist;
    private List<LibraryDatabase.PlayHistory> history = Collections.emptyList();
    static boolean usesHistory(String group) {
        return group.equals("Recently played") || group.equals("Most played");
    }
    private String group = "", value = "";

    static String field(Track t, String group) {
        return switch (group) {
            case "Artist" -> t.artist;
            case "Album" -> t.album;
            case "Genre" -> t.genre;
            case "Folder" -> t.folder;
            default -> "";
        };
    }

    List<Track> importedTracks() { return imports; }
    boolean isFavourite(String uri) { return favourites.contains(uri); }

    void select(String query, String group, String value, long playlist, boolean favouritesOnly) {
        boolean typing = !query.equals(this.query);
        this.query = query;
        this.group = group;
        this.value = value;
        this.playlist = playlist;
        this.favouritesOnly = favouritesOnly;
        refresh(typing ? 80 : 0);
    }

    public LibraryViewModel(Application app) {
        super(app);
        repository = LibraryRepository.get(app);
        playlists = repository.dao.playlists();
        source(0, repository.dao.history(), value -> history = value);
        source(1, repository.dao.playlistTracks(), value -> memberships = value);
        source(2, repository.scanned, value -> device = value);
        source(3, repository.dao.imports(), value -> imports = value);
        source(4, repository.dao.favourites(), value -> favourites = new HashSet<>(value));
    }

    private <T> void source(int index, LiveData<T> data, java.util.function.Consumer<T> store) {
        visible.addSource(data, value -> {
            loaded |= 1 << index;
            store.accept(value);
            refresh(16);
        });
    }

    /** Publishes the filtered list after a delay in milliseconds, so changes that arrive together run once. */
    private void refresh(int delay) {
        // An empty list means "no songs" only after every source has answered.
        boolean complete = loaded == (1 << SOURCES) - 1;
        int version = ++generation;
        if (pending != null) pending.cancel(false);
        List<Track> scanned = device, saved = imports;
        String filter = query.trim().toLowerCase(Locale.ROOT);
        Set<String> allowed = favouritesOnly ? favourites : null;
        String column = group, category = value;
        long selected = playlist;
        List<LibraryDatabase.PlaylistTrack> entries = memberships;
        List<LibraryDatabase.PlayHistory> playbackHistory = history;
        pending = worker.schedule(() -> {
            Map<String,Track> unique = new HashMap<>();
            Map<String,Long> ranking = new HashMap<>();
            if (usesHistory(column)) for (LibraryDatabase.PlayHistory entry : playbackHistory)
                ranking.put(entry.uri,column.equals("Most played") ? entry.plays : entry.lastPlayed);
            Set<String> members = new HashSet<>();
            if (selected != 0) for (LibraryDatabase.PlaylistTrack entry : entries)
                if (entry.playlistId == selected) members.add(entry.uri);
            for (List<Track> source : Arrays.asList(scanned, saved)) {
                for (Track track : source) {
                    if (version != generation) return;
                    if ((allowed == null || allowed.contains(track.uri)) && (selected == 0 || members.contains(track.uri))
                            && (column.isEmpty() || (usesHistory(column) ? ranking.containsKey(track.uri) : field(track, column).equalsIgnoreCase(category)))
                            && matches(track, filter))
                        unique.put(track.uri, track);
                }
            }
            List<Track> result = new ArrayList<>(unique.values());
            result.sort(Comparator.comparing(t -> t.title, String.CASE_INSENSITIVE_ORDER));
            if (usesHistory(column)) result.sort(Comparator.comparingLong((Track t) -> ranking.get(t.uri)).reversed());
            if (version == generation && (complete || !result.isEmpty())) visible.postValue(result);
        }, delay, TimeUnit.MILLISECONDS);
    }

    static boolean matches(Track track, String filter) {
        return filter.isEmpty() || track.title.toLowerCase(Locale.ROOT).contains(filter)
                || track.artist.toLowerCase(Locale.ROOT).contains(filter)
                || track.album.toLowerCase(Locale.ROOT).contains(filter);
    }

    @Override protected void onCleared() { generation++; worker.shutdownNow(); }
}
