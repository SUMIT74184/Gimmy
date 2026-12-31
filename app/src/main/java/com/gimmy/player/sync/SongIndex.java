package com.gimmy.player.sync;

import com.gimmy.player.data.SyncDao;
import com.gimmy.player.data.Track;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Translates between files on this phone and songs in the account. Phones can measure the same file a moment apart, so
 * keys with the same title and artist whose lengths nearly match are one song, named by the shortest of them.
 */
final class SongIndex {
    private final Map<String, String> songs = new HashMap<>();
    private final Map<String, String> saved = new HashMap<>();
    private final Map<String, String> files = new HashMap<>();
    private final Map<String, List<Track>> tracks = new HashMap<>();

    /** Earlier tracks are preferred when a song has several files, so list original files before copies. */
    SongIndex(Collection<Track> available, Collection<SyncDao.SongLink> links, Collection<String> accountKeys) {
        Map<String, String> linked = new HashMap<>();
        Map<Track, SongKey> own = new HashMap<>();
        List<SongKey> all = new ArrayList<>();
        for (SyncDao.SongLink link : links) linked.put(link.uri, link.songKey);
        for (Track track : available) own.put(track, SongKey.of(track));
        all.addAll(own.values());
        for (Collection<String> keys : List.of(linked.values(), accountKeys)) {
            for (String text : keys) {
                SongKey key = SongKey.parse(text);
                if (key != null) all.add(key);
            }
        }
        join(all);
        linked.forEach((uri, key) -> saved.put(uri, song(key)));
        for (Track track : available) {
            SongKey key = own.get(track);
            SongKey before = linked.containsKey(track.uri) ? SongKey.parse(linked.get(track.uri)) : null;
            // Editing a file's tags leaves its length alone, so it is still the song it was. A file with another title
            // and another length is a different song that Android gave an old address.
            boolean edited = before != null && Math.abs(before.seconds() - key.seconds()) <= SongKey.TOLERANCE;
            String song = song(edited ? before.text() : key.text());
            files.put(track.uri, song);
            saved.putIfAbsent(track.uri, song);
            tracks.computeIfAbsent(song, id -> new ArrayList<>()).add(track);
        }
    }

    /** Joins lengths that follow each other closely. Learning about more keys only ever joins songs. */
    private void join(List<SongKey> keys) {
        Map<String, TreeSet<Long>> lengths = new HashMap<>();
        for (SongKey key : keys) lengths.computeIfAbsent(key.name(), name -> new TreeSet<>()).add(key.seconds());
        lengths.forEach((name, sorted) -> {
            long first = sorted.first(), previous = first;
            for (long seconds : sorted) {
                if (seconds - previous > SongKey.TOLERANCE) first = seconds;
                previous = seconds;
                songs.put(new SongKey(seconds, name).text(), new SongKey(first, name).text());
            }
        });
    }

    /** The song that a key from the account or an earlier sync stands for. */
    String song(String key) {
        return songs.getOrDefault(key, key);
    }

    /** The song a favourite, playlist entry or play was saved for, or null when the file was never seen. */
    String saved(String uri) {
        return saved.get(uri);
    }

    /** The song a file holds now. */
    String file(String uri) {
        return files.get(uri);
    }

    List<Track> files(String song) {
        return tracks.getOrDefault(song, Collections.emptyList());
    }

    /** True when the file is here and still holds the song it was saved for. */
    boolean available(String uri) {
        return files.containsKey(uri) && files.get(uri).equals(saved.get(uri));
    }

    /** True when a different song now has this file's address. */
    boolean replaced(String uri) {
        return files.containsKey(uri) && !available(uri);
    }
}
