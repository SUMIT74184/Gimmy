package com.gimmy.player.sync;

import com.gimmy.player.data.LibraryDatabase.PlayHistory;
import com.gimmy.player.data.LibraryDatabase.Playlist;
import com.gimmy.player.data.LibraryDatabase.PlaylistTrack;
import com.gimmy.player.data.SyncDao;
import com.gimmy.player.data.Track;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/** A phone's library in memory. It applies updates the way SyncDao does. */
final class Phone {
    final String id = UUID.randomUUID().toString();
    final String prefix;
    final List<Track> tracks = new ArrayList<>();
    final Set<String> favourites = new LinkedHashSet<>();
    final Map<Long, Playlist> playlists = new TreeMap<>();
    final Map<Long, Map<String, Long>> entries = new HashMap<>();
    final Map<String, PlayHistory> plays = new HashMap<>();
    List<SyncDao.Synced> synced = new ArrayList<>();
    final Map<String, SyncDao.SongLink> links = new HashMap<>();
    private long nextPlaylist = 1;

    Phone(String prefix) { this.prefix = prefix; }

    /** Adds a file and returns its address, which differs on every phone. */
    String add(String title, String artist, long duration) {
        Track track = new Track();
        track.uri = "content://" + prefix + "/" + tracks.size();
        track.title = title;
        track.artist = artist;
        track.duration = duration;
        tracks.add(track);
        return track.uri;
    }

    long playlist(String name) {
        Playlist playlist = new Playlist();
        playlist.id = nextPlaylist++;
        playlist.name = name;
        playlists.put(playlist.id, playlist);
        entries.put(playlist.id, new HashMap<>());
        return playlist.id;
    }

    void play(String uri, int times, long at) {
        PlayHistory entry = plays.computeIfAbsent(uri, song -> new PlayHistory());
        entry.uri = uri;
        entry.plays += times;
        entry.lastPlayed = Math.max(entry.lastPlayed, at);
    }

    SyncDao.Snapshot snapshot() {
        SyncDao.Snapshot result = new SyncDao.Snapshot();
        result.favourites.addAll(favourites);
        result.playlists.addAll(playlists.values());
        entries.forEach((playlist, songs) -> songs.forEach((uri, time) -> {
            PlaylistTrack entry = new PlaylistTrack();
            entry.playlistId = playlist;
            entry.uri = uri;
            entry.addedAt = time;
            result.entries.add(entry);
        }));
        result.plays.addAll(plays.values());
        result.synced.addAll(synced);
        result.links.addAll(links.values());
        return result;
    }

    LibraryMerge merge(Remote remote) {
        return new LibraryMerge(snapshot(), remote, tracks, () -> UUID.randomUUID().toString());
    }

    void apply(SyncDao.Update update) {
        favourites.removeAll(update.removeFavourites);
        favourites.addAll(update.addFavourites);
        update.removePlaylists.forEach(id -> { playlists.remove(id); entries.remove(id); });
        for (Playlist playlist : update.savePlaylists) {
            if (playlist.id == 0) playlist.id = playlist(playlist.name);
            if (playlists.containsKey(playlist.id)) playlists.put(playlist.id, playlist);
        }
        update.removeEntries.forEach(entry -> songs(entry.playlist()).remove(entry.uri()));
        update.addEntries.forEach(entry -> songs(entry.playlist()).putIfAbsent(entry.uri(), entry.addedAt()));
        for (PlayHistory change : update.plays) play(change.uri, change.plays, change.lastPlayed);
        plays.values().removeIf(entry -> entry.plays <= 0);
        synced = new ArrayList<>(update.synced);
        links.clear();
        update.links.forEach(link -> links.put(link.uri, link));
    }

    private Map<String, Long> songs(String cloudId) {
        return playlists.values().stream().filter(playlist -> cloudId.equals(playlist.cloudId)).findFirst()
                .map(playlist -> entries.get(playlist.id)).orElseGet(HashMap::new);
    }

    private String title(String uri) {
        return tracks.stream().filter(track -> track.uri.equals(uri)).findFirst().orElseThrow().title;
    }

    /** The library in terms of song titles, for comparing phones. */
    String describe() {
        Set<String> liked = new TreeSet<>();
        favourites.forEach(uri -> liked.add(title(uri)));
        Set<String> lists = new TreeSet<>();
        playlists.values().forEach(playlist -> {
            Set<String> songs = new TreeSet<>();
            entries.get(playlist.id).keySet().forEach(uri -> songs.add(title(uri)));
            lists.add(playlist.name + "/" + playlist.cloudId + songs);
        });
        Map<String, Integer> counts = new TreeMap<>();
        plays.values().forEach(entry -> { if (entry.plays > 0) counts.merge(title(entry.uri), entry.plays, Integer::sum); });
        return liked + "\n" + lists + "\n" + counts;
    }
}
