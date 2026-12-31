package com.gimmy.player.sync;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The account's library, as the database function library_state returns it. */
final class Remote {
    record Playlist(String name, Map<String, Long> songs) {}
    record Plays(int count, long last) {
        Plays plus(Plays other) { return new Plays(count + other.count, Math.max(last, other.last)); }
    }

    String name = "";
    /** When history was last cleared for the whole account, or an empty string. */
    String historyCleared = "";
    final Set<String> favourites = new LinkedHashSet<>();
    final Map<String, Playlist> playlists = new LinkedHashMap<>();
    /** Plays on the account's other devices. */
    final Map<String, Plays> plays = new LinkedHashMap<>();
    /** What this phone last reported. It can differ from what the phone remembers if a reply was lost. */
    final Map<String, Integer> own = new LinkedHashMap<>();

    static Remote from(JSONObject state) throws JSONException {
        Remote remote = new Remote();
        remote.name = state.optString("name");
        remote.historyCleared = state.isNull("history_cleared_at") ? "" : state.getString("history_cleared_at");
        JSONArray favourites = state.getJSONArray("favorites");
        for (int i = 0; i < favourites.length(); i++) remote.favourites.add(favourites.getString(i));
        JSONArray playlists = state.getJSONArray("playlists");
        for (int i = 0; i < playlists.length(); i++) {
            JSONObject playlist = playlists.getJSONObject(i);
            JSONArray entries = playlist.getJSONArray("songs");
            Map<String, Long> songs = new LinkedHashMap<>();
            for (int j = 0; j < entries.length(); j++) {
                songs.put(entries.getJSONObject(j).getString("key"), entries.getJSONObject(j).getLong("added_at"));
            }
            remote.playlists.put(playlist.getString("id"), new Playlist(playlist.getString("name"), songs));
        }
        JSONArray plays = state.getJSONArray("plays");
        for (int i = 0; i < plays.length(); i++) {
            JSONObject song = plays.getJSONObject(i);
            remote.plays.put(song.getString("key"), new Plays(song.getInt("plays"), song.getLong("last_played_at")));
        }
        JSONArray own = state.getJSONArray("own_plays");
        for (int i = 0; i < own.length(); i++) {
            remote.own.put(own.getJSONObject(i).getString("key"), own.getJSONObject(i).getInt("plays"));
        }
        return remote;
    }

    Set<String> songKeys() {
        Set<String> keys = new LinkedHashSet<>(favourites);
        playlists.values().forEach(playlist -> keys.addAll(playlist.songs().keySet()));
        keys.addAll(plays.keySet());
        keys.addAll(own.keySet());
        return keys;
    }
}
