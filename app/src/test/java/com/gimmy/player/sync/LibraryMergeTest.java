package com.gimmy.player.sync;

import com.gimmy.player.data.Track;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class LibraryMergeTest {
    private final FakeAccount account = new FakeAccount();

    @Test public void sameSongIsRecognisedOnEveryPhone() {
        Track first = new Track(), second = new Track();
        first.title = "Blue  Monday";
        first.artist = "New Order";
        first.duration = 447_600;
        second.title = "blue monday.mp3";
        second.artist = "NEW ORDER ";
        second.duration = 447_600;
        second.album = "Downloads";
        assertEquals(SongKey.of(first), SongKey.of(second));
        assertEquals(SongKey.of(first), SongKey.parse(SongKey.of(first).text()));
        second.title = "Blue Monday 88";
        assertNotEquals(SongKey.of(first), SongKey.of(second));
        assertNull(SongKey.parse("not a key"));
    }

    @Test public void libraryReachesASecondPhone() {
        Phone old = new Phone("old"), fresh = new Phone("new");
        String song = old.add("One", "Artist", 200_400);
        String other = old.add("Only here", "Artist", 90_000);
        old.favourites.add(song);
        long gym = old.playlist("Gym");
        old.entries.get(gym).put(song, 5L);
        old.entries.get(gym).put(other, 6L);
        old.play(song, 3, 100);
        account.sync(old);
        // Readers can disagree slightly about a file's length.
        String copy = fresh.add("One", "Artist", 201_600);
        account.sync(fresh);
        assertEquals(Set.of(copy), fresh.favourites);
        assertEquals("Gym", fresh.playlists.get(1L).name);
        assertEquals(Map.of(copy, 5L), fresh.entries.get(1L));
        assertEquals(3, fresh.plays.get(copy).plays);

        // The song this phone lacked appears in the playlist once its file does, and was never removed for others.
        String arrived = fresh.add("Only here", "Artist", 90_000);
        account.sync(fresh);
        assertEquals(Set.of(copy, arrived), fresh.entries.get(1L).keySet());
        account.sync(old);
        assertEquals(Set.of(song, other), old.entries.get(gym).keySet());
    }

    @Test public void removalsReachOtherPhonesAndEditsMeanwhileSurvive() {
        Phone a = new Phone("a"), b = new Phone("b");
        for (Phone phone : List.of(a, b)) for (String title : List.of("One", "Two", "Three")) phone.add(title, "", 1000);
        a.favourites.addAll(Set.of("content://a/0", "content://a/1"));
        long list = a.playlist("Mix");
        a.entries.get(list).put("content://a/0", 1L);
        account.sync(a);
        account.sync(b);
        a.favourites.remove("content://a/0");
        b.favourites.add("content://b/2");
        a.playlists.remove(list);
        a.entries.remove(list);
        account.sync(a);
        account.sync(b);
        account.sync(a);
        assertEquals(Set.of("content://b/1", "content://b/2"), b.favourites);
        assertEquals(Set.of("content://a/1", "content://a/2"), a.favourites);
        assertTrue(b.playlists.isEmpty());
        assertTrue("Nothing is left to send", a.merge(account.state(a.id)).changes.isEmpty());
    }

    @Test public void missingFilesAreNotTakenForRemovals() {
        Phone a = new Phone("a"), b = new Phone("b");
        String song = a.add("One", "", 1000);
        b.add("One", "", 1000);
        a.favourites.add(song);
        account.sync(a);
        account.sync(b);
        // The storage card is out, or music access was turned off.
        a.tracks.clear();
        account.sync(a);
        account.sync(b);
        assertEquals(Set.of(song), a.favourites);
        assertEquals(1, b.favourites.size());
        // Android rebuilds its music list: the song has a new address, and its old one belongs to another song.
        a.play(song, 2, 5);
        assertEquals(song, a.add("Another", "", 9000));
        String moved = a.add("One", "", 1000);
        account.sync(a);
        assertEquals(Set.of(moved), a.favourites);
        assertEquals(Set.of(moved), a.plays.keySet());
        // The other song can be used normally afterwards.
        a.favourites.add(song);
        account.sync(a);
        assertEquals(Set.of(song, moved), a.favourites);
        a.favourites.remove(song);
        a.favourites.remove(moved);
        account.sync(a);
        account.sync(b);
        assertTrue(b.favourites.isEmpty());
    }

    @Test public void editingTagsKeepsASongInItsPlaylists() {
        Phone a = new Phone("a"), b = new Phone("b");
        String song = a.add("One", "Artist", 100_000);
        String copy = b.add("One", "Artist", 100_000);
        a.favourites.add(song);
        account.sync(a);
        account.sync(b);
        a.tracks.get(0).title = "One (Remastered)";
        account.sync(a);
        account.sync(b);
        assertEquals(Set.of(song), a.favourites);
        assertEquals(Set.of(copy), b.favourites);
    }

    @Test public void playlistsWithTheSameNameJoinWhenAPhoneFirstSignsIn() {
        Phone a = new Phone("a"), b = new Phone("b");
        for (Phone phone : List.of(a, b)) for (String title : List.of("One", "Two")) phone.add(title, "", 1000);
        a.entries.get(a.playlist("Gym")).put("content://a/0", 1L);
        b.entries.get(b.playlist("gym ")).put("content://b/1", 2L);
        account.sync(a);
        account.sync(b);
        account.sync(a);
        assertEquals(1, a.playlists.size());
        assertEquals(1, b.playlists.size());
        assertEquals(2, a.entries.get(1L).size());
        assertEquals(2, b.entries.get(1L).size());
    }

    @Test public void anInterruptedSyncCanSimplyRunAgain() {
        Phone a = new Phone("a");
        String song = a.add("One", "", 1000);
        a.favourites.add(song);
        a.play(song, 4, 10);
        a.entries.get(a.playlist("Mix")).put(song, 1L);
        // The account received the changes, but the phone never saved the result.
        account.apply(a.id, a.merge(account.state(a.id)).changes);
        account.sync(a);
        account.sync(a);
        assertEquals(1, account.playlists.size());
        assertEquals(4, a.plays.get(song).plays);
        assertEquals(1, a.playlists.size());
        assertEquals(4, account.state("another device").plays.values().iterator().next().count());
    }

    @Test public void filesTheAccountCannotDescribeStayUntouched() {
        Phone a = new Phone("a");
        a.favourites.add("content://gone/1");
        account.sync(a);
        account.sync(a);
        assertEquals(Set.of("content://gone/1"), a.favourites);
        assertTrue(account.favourites.isEmpty());
    }

    @Test public void phonesAlwaysAgreeInTheEnd() {
        for (int seed = 0; seed < 300; seed++) {
            FakeAccount shared = new FakeAccount();
            Random random = new Random(seed);
            List<Phone> phones = List.of(new Phone("a"), new Phone("b"), new Phone("c"));
            // Each phone lists the same songs in a different order, and one has a second copy of each.
            for (Phone phone : phones) {
                List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5));
                java.util.Collections.shuffle(order, random);
                for (int song : order) phone.add("Song " + song, "Artist", 60_000 * (song + 1) + random.nextInt(900));
                if (phone.prefix.equals("c")) for (int song : order) phone.add("Song " + song, "Artist", 60_000L * (song + 1));
            }
            int played = 0;
            for (int step = 0; step < 60; step++) {
                Phone phone = phones.get(random.nextInt(3));
                String uri = phone.tracks.get(random.nextInt(phone.tracks.size())).uri;
                List<Long> lists = new ArrayList<>(phone.playlists.keySet());
                long list = lists.isEmpty() ? 0 : lists.get(random.nextInt(lists.size()));
                switch (random.nextInt(9)) {
                    case 0 -> phone.favourites.add(uri);
                    case 1 -> phone.favourites.remove(uri);
                    case 2 -> phone.playlist("List " + random.nextInt(4));
                    case 3 -> { if (list != 0) phone.entries.get(list).put(uri, (long) step); }
                    case 4 -> { if (list != 0) phone.entries.get(list).remove(uri); }
                    case 5 -> { if (list != 0 && random.nextInt(3) == 0) { phone.playlists.remove(list); phone.entries.remove(list); } }
                    case 6 -> { phone.play(uri, 1, step); played++; }
                    case 7 -> shared.sync(phone);
                    // Sent, but the phone lost its connection before saving the answer.
                    default -> shared.apply(phone.id, phone.merge(shared.state(phone.id)).changes);
                }
            }
            for (int round = 0; round < 2; round++) phones.forEach(shared::sync);
            String expected = phones.get(0).describe();
            for (Phone phone : phones) {
                assertEquals("Seed " + seed, expected, phone.describe());
                assertEquals("Seed " + seed, played, phone.plays.values().stream().mapToInt(entry -> entry.plays).sum());
                assertTrue("Seed " + seed, phone.merge(shared.state(phone.id)).changes.isEmpty());
            }
        }
    }
}
