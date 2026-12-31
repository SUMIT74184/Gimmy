package com.gimmy.player.sync;

import com.gimmy.player.data.Track;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Names a song in a way that is the same on every phone: its length in seconds, and a hash of its title and artist.
 * The album is left out because Android fills in a folder name when a file has none.
 */
record SongKey(long seconds, String name) {
    /** Readers can disagree by a moment about the length of the same file. */
    static final long TOLERANCE = 2;

    static SongKey of(Track track) {
        return new SongKey(Math.round(track.duration / 1000.0), hash(plain(track.artist) + '\n'
                + plain(track.title).replaceFirst("\\.(mp3|m4a|flac|ogg|opus|wav|aac|wma|aiff|m4b)$", "")));
    }

    /** Returns null for text that is not a song key. */
    static SongKey parse(String text) {
        int split = text.indexOf('-');
        if (split < 1) return null;
        try {
            return new SongKey(Long.parseLong(text.substring(0, split)), text.substring(split + 1));
        } catch (NumberFormatException unknown) {
            return null;
        }
    }

    String text() {
        return seconds + "-" + name;
    }

    private static String plain(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder text = new StringBuilder(32);
            for (int i = 0; i < 16; i++) text.append(String.format(Locale.ROOT, "%02x", digest[i]));
            return text.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
