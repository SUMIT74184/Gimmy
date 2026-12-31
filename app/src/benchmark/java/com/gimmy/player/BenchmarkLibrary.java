package com.gimmy.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.gimmy.player.data.LibraryRepository;
import com.gimmy.player.data.Track;
import java.util.ArrayList;
import java.util.List;

/** Fills the library with track records for measuring. The records have no audio behind them. */
public final class BenchmarkLibrary extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        int count = intent.getIntExtra("count", 10000);
        PendingResult result = goAsync();
        new Thread(() -> {
            List<Track> tracks = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Track track = new Track();
                track.uri = "content://com.gimmy.benchmark/" + i;
                track.title = "Benchmark track " + Integer.toString(i * 7919 % 46656, 36);
                track.artist = "Artist " + i % 400;
                track.album = "Album " + i % 900;
                track.genre = "Genre " + i % 12;
                track.duration = 120000 + i % 240 * 1000L;
                track.size = track.duration * 16;
                tracks.add(track);
            }
            LibraryRepository.get(context).dao.saveImports(tracks);
            result.setResultCode(count);
            result.finish();
        }).start();
    }
}
