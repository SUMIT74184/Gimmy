package com.gimmy.player.sync;

import com.gimmy.player.data.Track;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What this phone tells the account, in the form the database function apply_library_changes expects. */
final class Changes {
    record Entry(String playlist, String key, long addedAt) {}
    record Plays(String key, int count, long last) {}

    /** Details of songs the account may not know yet, by key. */
    final Map<String, Track> songs = new LinkedHashMap<>();
    final List<String> addFavourites = new ArrayList<>();
    final List<String> removeFavourites = new ArrayList<>();
    final Map<String, String> addPlaylists = new LinkedHashMap<>();
    final List<String> removePlaylists = new ArrayList<>();
    final List<Entry> addEntries = new ArrayList<>();
    final List<Entry> removeEntries = new ArrayList<>();
    final List<Plays> plays = new ArrayList<>();

    boolean isEmpty() {
        return addFavourites.isEmpty() && removeFavourites.isEmpty() && addPlaylists.isEmpty()
                && removePlaylists.isEmpty() && addEntries.isEmpty() && removeEntries.isEmpty() && plays.isEmpty();
    }

    JSONObject json() throws JSONException {
        JSONArray details = new JSONArray();
        for (Map.Entry<String, Track> song : songs.entrySet()) {
            Track track = song.getValue();
            details.put(new JSONObject().put("key", song.getKey()).put("title", track.title)
                    .put("artist", track.artist).put("album", track.album).put("genre", track.genre)
                    .put("duration_ms", track.duration).put("size_bytes", track.size));
        }
        JSONArray playlists = new JSONArray();
        for (Map.Entry<String, String> playlist : addPlaylists.entrySet()) {
            playlists.put(new JSONObject().put("id", playlist.getKey()).put("name", playlist.getValue()));
        }
        JSONArray history = new JSONArray();
        for (Plays song : plays) {
            history.put(new JSONObject().put("key", song.key()).put("plays", song.count())
                    .put("last_played_at", song.last()));
        }
        return new JSONObject().put("songs", details).put("favorites_added", new JSONArray(addFavourites))
                .put("favorites_removed", new JSONArray(removeFavourites)).put("playlists_added", playlists)
                .put("playlists_removed", new JSONArray(removePlaylists))
                .put("playlist_songs_added", entries(addEntries)).put("playlist_songs_removed", entries(removeEntries))
                .put("plays", history);
    }

    private static JSONArray entries(List<Entry> entries) throws JSONException {
        JSONArray result = new JSONArray();
        for (Entry entry : entries) {
            result.put(new JSONObject().put("playlist", entry.playlist()).put("key", entry.key())
                    .put("added_at", entry.addedAt()));
        }
        return result;
    }
}
