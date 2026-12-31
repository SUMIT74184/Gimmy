package com.gimmy.player.sync;

import com.gimmy.player.data.LibraryDatabase.PlayHistory;
import com.gimmy.player.data.LibraryDatabase.Playlist;
import com.gimmy.player.data.LibraryDatabase.PlaylistTrack;
import com.gimmy.player.data.SyncDao;
import com.gimmy.player.data.SyncDao.Synced;
import com.gimmy.player.data.Track;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Combines this phone's library with the account's. Each side is compared with what they agreed on last time, so
 * additions and removals from both are kept. It only works out the edits; LibrarySync sends and saves them.
 */
final class LibraryMerge {
    static final String FAVOURITE = "favourite";
    static final String PLAYLIST = "playlist";
    static final String PLAYS = "plays";
    final Changes changes = new Changes();
    final SyncDao.Update update = new SyncDao.Update();
    private final SyncDao.Snapshot local;
    private final Remote remote;
    private final SongIndex songs;
    private final Set<String> accountSongs = new HashSet<>();
    private final Map<String, Map<String, Synced>> agreed = new HashMap<>();

    LibraryMerge(SyncDao.Snapshot local, Remote remote, Collection<Track> tracks, Supplier<String> newId) {
        this.local = local;
        this.remote = remote;
        Set<String> keys = remote.songKeys();
        for (Synced item : local.synced) if (!item.scope.equals(PLAYLIST)) keys.add(item.item);
        songs = new SongIndex(tracks, local.links, keys);
        for (String key : keys) accountSongs.add(songs.song(key));
        for (Synced item : local.synced) {
            String name = item.scope.equals(PLAYLIST) ? item.item : songs.song(item.item);
            Synced joined = agreed.computeIfAbsent(item.scope, scope -> new HashMap<>())
                    .computeIfAbsent(name, id -> new Synced());
            joined.item = name;
            joined.here |= item.here;
            joined.others += item.others;
        }
        favourites();
        playlists(newId);
        plays();
        links();
    }

    private Map<String, Synced> agreed(String scope) {
        return agreed.getOrDefault(scope, Map.of());
    }

    /** Which items stay, and which of this phone's additions and removals the account has to hear about. */
    private static final class Items {
        final Set<String> kept;
        final Set<String> send = new LinkedHashSet<>();
        final Set<String> withdraw = new LinkedHashSet<>();

        Items(Set<String> here, Map<String, Synced> agreed, Set<String> there) {
            kept = new LinkedHashSet<>(there);
            for (String item : here) {
                Synced before = agreed.get(item);
                if (before != null && before.here) continue;
                if (kept.add(item)) send.add(item);
            }
            for (Synced before : agreed.values()) {
                if (before.here && !here.contains(before.item) && kept.remove(before.item)) withdraw.add(before.item);
            }
        }
    }

    /** The songs behind a list of files. Files the account cannot be told about yet are left alone. */
    private Map<String, List<String>> bySong(Collection<String> uris) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (String uri : uris) {
            String song = songs.saved(uri);
            if (song == null || songs.files(song).isEmpty() && !accountSongs.contains(song)) continue;
            result.computeIfAbsent(song, id -> new ArrayList<>()).add(uri);
        }
        return result;
    }

    private void describe(String song) {
        if (!songs.files(song).isEmpty()) changes.songs.put(song, songs.files(song).get(0));
    }

    /** Works out one set of songs: favourites, or one playlist. Returns the songs to add to the account. */
    private Set<String> songSet(String scope, Collection<String> uris, Set<String> keys, Consumer<String> withdraw,
            BiConsumer<String, String> add, Consumer<String> remove) {
        Map<String, List<String>> here = bySong(uris);
        Map<String, List<String>> there = new LinkedHashMap<>();
        for (String key : keys) there.computeIfAbsent(songs.song(key), song -> new ArrayList<>()).add(key);
        Items items = new Items(here.keySet(), agreed(scope), there.keySet());
        items.send.forEach(this::describe);
        items.withdraw.forEach(song -> there.get(song).forEach(withdraw));
        here.forEach((song, files) -> {
            if (!items.kept.contains(song)) files.forEach(remove);
        });
        for (String song : items.kept) {
            List<Track> files = songs.files(song);
            List<String> current = here.getOrDefault(song, List.of());
            boolean moved = !files.isEmpty() && current.stream().noneMatch(songs::available);
            // Without its own file, the entry would point at nothing or at a different song.
            current.stream().filter(uri -> moved || songs.replaced(uri)).forEach(remove);
            if (moved) add.accept(song, files.get(0).uri);
            agree(scope, song, !files.isEmpty() || current.stream().anyMatch(uri -> !songs.replaced(uri)));
        }
        return items.send;
    }

    private Synced agree(String scope, String item, boolean here) {
        Synced synced = new Synced();
        synced.scope = scope;
        synced.item = item;
        synced.here = here;
        update.synced.add(synced);
        return synced;
    }

    private void favourites() {
        changes.addFavourites.addAll(songSet(FAVOURITE, local.favourites, remote.favourites,
                changes.removeFavourites::add, (song, uri) -> update.addFavourites.add(uri), update.removeFavourites::add));
    }

    private void playlists(Supplier<String> newId) {
        Map<String, Playlist> here = new LinkedHashMap<>();
        for (Playlist playlist : local.playlists) if (playlist.cloudId != null) here.put(playlist.cloudId, playlist);
        Set<String> linked = new HashSet<>();
        for (Playlist playlist : local.playlists) {
            if (playlist.cloudId != null) continue;
            String id = sameName(playlist.name, here.keySet());
            Playlist saved = new Playlist();
            saved.id = playlist.id;
            saved.name = playlist.name;
            saved.cloudId = id == null ? newId.get() : id;
            here.put(saved.cloudId, saved);
            linked.add(saved.cloudId);
        }
        Items items = new Items(here.keySet(), agreed(PLAYLIST), remote.playlists.keySet());
        changes.removePlaylists.addAll(items.withdraw);
        here.forEach((id, playlist) -> {
            if (!items.kept.contains(id)) update.removePlaylists.add(playlist.id);
        });
        Map<Long, Map<String, Long>> entries = new HashMap<>();
        for (PlaylistTrack entry : local.entries) {
            entries.computeIfAbsent(entry.playlistId, id -> new LinkedHashMap<>()).put(entry.uri, entry.addedAt);
        }
        for (String id : items.kept) {
            Playlist playlist = here.get(id);
            Remote.Playlist account = remote.playlists.get(id);
            String name = account == null ? playlist.name : account.name();
            if (playlist == null || linked.contains(id) || !playlist.name.equals(name)) {
                Playlist saved = new Playlist();
                saved.id = playlist == null ? 0 : playlist.id;
                saved.cloudId = id;
                saved.name = name;
                update.savePlaylists.add(saved);
            }
            if (account == null) changes.addPlaylists.put(id, name);
            agree(PLAYLIST, id, true);
            Map<String, Long> added = playlist == null ? Map.of() : entries.getOrDefault(playlist.id, Map.of());
            Map<String, Long> there = account == null ? Map.of() : account.songs();
            Map<String, Long> times = new HashMap<>();
            added.forEach((uri, time) -> { if (songs.saved(uri) != null) times.merge(songs.saved(uri), time, Math::min); });
            there.forEach((key, time) -> times.merge(songs.song(key), time, Math::min));
            for (String song : songSet(id, added.keySet(), there.keySet(),
                    key -> changes.removeEntries.add(new Changes.Entry(id, key, 0)),
                    (song, uri) -> update.addEntries.add(new SyncDao.Entry(id, uri, times.get(song))),
                    uri -> update.removeEntries.add(new SyncDao.Entry(id, uri, 0)))) {
                changes.addEntries.add(new Changes.Entry(id, song, times.get(song)));
            }
        }
    }

    /** Joins playlists with the same name when a phone that already has a library first signs in. */
    private String sameName(String name, Set<String> taken) {
        for (Map.Entry<String, Remote.Playlist> playlist : remote.playlists.entrySet()) {
            if (playlist.getValue().name().trim().equalsIgnoreCase(name.trim()) && !taken.contains(playlist.getKey())
                    && !agreed(PLAYLIST).containsKey(playlist.getKey())) return playlist.getKey();
        }
        return null;
    }

    private void plays() {
        Map<String, PlayHistory> history = new HashMap<>();
        for (PlayHistory entry : local.plays) history.put(entry.uri, entry);
        Map<String, Remote.Plays> elsewhere = new LinkedHashMap<>();
        remote.plays.forEach((key, plays) -> elsewhere.merge(songs.song(key), plays, Remote.Plays::plus));
        Map<String, Map<String, Integer>> sent = new HashMap<>();
        remote.own.forEach((key, count) -> sent.computeIfAbsent(songs.song(key), song -> new HashMap<>()).put(key, count));
        Map<String, List<String>> here = bySong(history.keySet());
        Set<String> all = new LinkedHashSet<>(here.keySet());
        all.addAll(elsewhere.keySet());
        all.addAll(sent.keySet());
        for (String song : all) {
            List<String> uris = here.getOrDefault(song, List.of());
            int total = uris.stream().mapToInt(uri -> history.get(uri).plays).sum();
            long last = uris.stream().mapToLong(uri -> history.get(uri).lastPlayed).max().orElse(0);
            Synced before = agreed(PLAYS).get(song);
            // A count only drops when history is cleared, which empties the account too. Otherwise a file went missing.
            int mine = Math.max(total - (before == null ? 0 : before.others),
                    sent.getOrDefault(song, Map.of()).values().stream().mapToInt(Integer::intValue).sum());
            send(song, mine, last, sent.getOrDefault(song, Map.of()));

            List<Track> files = songs.files(song);
            String target = uris.stream().filter(songs::available).findFirst().orElse(files.isEmpty()
                    ? uris.stream().filter(uri -> !songs.replaced(uri)).findFirst().orElse(null) : files.get(0).uri);
            Remote.Plays others = elsewhere.getOrDefault(song, new Remote.Plays(0, 0));
            int counted = 0;
            for (String uri : uris) {
                // Plays saved for a file that moved follow the song to its new address.
                if (!songs.replaced(uri) && (songs.available(uri) || uri.equals(target))) counted += history.get(uri).plays;
                else change(uri, -history.get(uri).plays, 0);
            }
            if (target == null) continue;
            change(target, mine + others.count() - counted, Math.max(last, others.last()));
            agree(PLAYS, song, true).others = others.count();
        }
    }

    /** Reports this phone's own count under one key, and clears it from any other key for the same song. */
    private void send(String song, int mine, long last, Map<String, Integer> sent) {
        String key = sent.isEmpty() || sent.containsKey(song) ? song : sent.keySet().iterator().next();
        if (mine != sent.getOrDefault(key, 0)) {
            describe(song);
            // The details have to arrive under the key that the count uses.
            if (!key.equals(song) && changes.songs.containsKey(song)) changes.songs.put(key, changes.songs.get(song));
            changes.plays.add(new Changes.Plays(key, mine, last));
        }
        sent.forEach((other, count) -> {
            if (!other.equals(key) && count > 0) changes.plays.add(new Changes.Plays(other, 0, last));
        });
    }

    private void change(String uri, int plays, long last) {
        if (plays == 0) return;
        PlayHistory edit = new PlayHistory();
        edit.uri = uri;
        edit.plays = plays;
        edit.lastPlayed = last;
        update.plays.add(edit);
    }

    /** Remembers the song behind every entry that remains, so that it is still known when the file is missing. */
    private void links() {
        Set<String> uris = new LinkedHashSet<>(local.favourites);
        local.entries.forEach(entry -> uris.add(entry.uri));
        local.plays.forEach(entry -> uris.add(entry.uri));
        uris.addAll(update.addFavourites);
        update.addEntries.forEach(entry -> uris.add(entry.uri()));
        update.plays.forEach(entry -> uris.add(entry.uri));
        for (String uri : uris) {
            if (songs.saved(uri) == null) continue;
            SyncDao.SongLink link = new SyncDao.SongLink();
            link.uri = uri;
            // Every entry for a replaced file has just been removed, so the address now belongs to the new song.
            link.songKey = songs.replaced(uri) ? songs.file(uri) : songs.saved(uri);
            update.links.add(link);
        }
    }
}
