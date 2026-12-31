package com.gimmy.player.sync;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Follows the rules of apply_library_changes and library_state without a server. */
final class FakeAccount {
    final Set<String> songs = new TreeSet<>();
    final Set<String> favourites = new TreeSet<>();
    final Map<String, Remote.Playlist> playlists = new LinkedHashMap<>();
    final Map<String, Map<String, Remote.Plays>> plays = new HashMap<>();

    Remote state(String device) {
        Remote remote = new Remote();
        remote.favourites.addAll(favourites);
        playlists.forEach((id, list) -> remote.playlists.put(id,
                new Remote.Playlist(list.name(), new LinkedHashMap<>(list.songs()))));
        plays.forEach((other, counts) -> {
            if (other.equals(device)) counts.forEach((key, count) -> remote.own.put(key, count.count()));
            else counts.forEach((key, count) -> remote.plays.merge(key, count, Remote.Plays::plus));
        });
        return remote;
    }

    void apply(String device, Changes changes) {
        songs.addAll(changes.songs.keySet());
        favourites.removeAll(changes.removeFavourites);
        for (String key : changes.addFavourites) if (songs.contains(key)) favourites.add(key);
        playlists.keySet().removeAll(changes.removePlaylists);
        changes.addPlaylists.forEach((id, name) ->
                playlists.putIfAbsent(id, new Remote.Playlist(name, new LinkedHashMap<>())));
        for (Changes.Entry entry : changes.removeEntries) {
            if (playlists.containsKey(entry.playlist())) playlists.get(entry.playlist()).songs().remove(entry.key());
        }
        for (Changes.Entry entry : changes.addEntries) {
            if (playlists.containsKey(entry.playlist()) && songs.contains(entry.key()))
                playlists.get(entry.playlist()).songs().putIfAbsent(entry.key(), entry.addedAt());
        }
        for (Changes.Plays play : changes.plays) {
            if (songs.contains(play.key())) plays.computeIfAbsent(device, id -> new HashMap<>())
                    .put(play.key(), new Remote.Plays(play.count(), play.last()));
        }
    }

    void sync(Phone phone) {
        LibraryMerge merge = phone.merge(state(phone.id));
        apply(phone.id, merge.changes);
        phone.apply(merge.update);
    }
}
