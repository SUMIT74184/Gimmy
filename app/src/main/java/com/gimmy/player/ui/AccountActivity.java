package com.gimmy.player.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.TextView;
import com.gimmy.player.R;
import com.gimmy.player.account.Account;
import com.gimmy.player.data.LibraryRepository;
import com.gimmy.player.sync.LibrarySync;
import com.gimmy.player.sync.SyncWorker;
import java.text.NumberFormat;

public final class AccountActivity extends ScreenActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        show(R.layout.screen_account);
        findViewById(R.id.account_manage).setOnClickListener(
                view -> startActivity(new Intent(this, ManageAccountActivity.class)));
        if (Account.signedIn(this)) {
            findViewById(R.id.account_sync_card).setVisibility(View.VISIBLE);
            LibrarySync.showLast(this);
            LibrarySync.status().observe(this, status -> {
                row(R.id.account_sync, R.drawable.ic_refresh, R.string.sync_now, describe(status),
                        () -> SyncWorker.now(this));
                // The name can arrive from another phone.
                if (!status.running()) Profile.bind(findViewById(R.id.screen_root));
            });
        }
        stat(R.id.stat_plays, R.string.play_counts, 0);
        stat(R.id.stat_played, R.string.tracks_played, 0);
        stat(R.id.stat_favourites, R.string.favourites, 0);
        stat(R.id.stat_playlists, R.string.playlists, 0);
        LibraryRepository.get(this).dao.stats().observe(this, stats -> {
            stat(R.id.stat_plays, R.string.play_counts, stats.plays);
            stat(R.id.stat_played, R.string.tracks_played, stats.played);
            stat(R.id.stat_favourites, R.string.favourites, stats.favourites);
            stat(R.id.stat_playlists, R.string.playlists, stats.playlists);
        });
    }

    @Override protected void onStart() {
        super.onStart();
        Profile.bind(findViewById(R.id.screen_root));
    }

    private static CharSequence describe(LibrarySync.Status status) {
        if (status.running()) return "Syncing…";
        if (status.problem() != null) return status.problem();
        long age = System.currentTimeMillis() - status.finished();
        if (status.finished() == 0) return "Playlists, favourites and history";
        if (age < DateUtils.MINUTE_IN_MILLIS) return "Saved just now";
        return "Saved " + DateUtils.getRelativeTimeSpanString(status.finished(), System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE);
    }

    private void stat(int id, int label, int value) {
        View row = findViewById(id);
        ((TextView) row.findViewById(R.id.stat_label)).setText(label);
        ((TextView) row.findViewById(R.id.stat_value)).setText(NumberFormat.getIntegerInstance().format(value));
    }
}
