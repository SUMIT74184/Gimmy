package com.gimmy.player.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.CompoundButton;
import com.gimmy.player.R;
import com.gimmy.player.data.LibraryRepository;
import com.gimmy.player.playback.PlaybackSettings;

public final class SettingsActivity extends ScreenActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        show(R.layout.screen_settings);
        CompoundButton offload = findViewById(R.id.settings_offload);
        offload.setChecked(PlaybackSettings.offload(this));
        offload.setOnCheckedChangeListener((view, value) -> PlaybackSettings.setOffload(this, value));
        row(R.id.settings_storage, R.drawable.ic_storage, R.string.storage_and_compression,
                "Quota, duplicates and smaller copies", () -> open(StorageActivity.class));
        row(R.id.settings_about, R.drawable.ic_info, R.string.about, About.version(this), () -> About.show(this));
        row(R.id.settings_licences, R.drawable.ic_library, R.string.open_source_licences, null,
                () -> About.licences(this));
    }

    @Override protected void onStart() {
        super.onStart();
        row(R.id.settings_account, R.drawable.ic_account, R.string.account, Profile.displayName(this),
                () -> open(AccountActivity.class));
        row(R.id.settings_appearance, R.drawable.ic_palette, R.string.appearance, AppearanceActivity.describe(this),
                () -> open(AppearanceActivity.class));
        // Android shows its own permission page, which can also turn access off again.
        row(R.id.settings_access, R.drawable.ic_library, R.string.music_access,
                LibraryRepository.hasMusicAccess(this) ? "Allowed" : "Not allowed · import files instead, or allow it here",
                () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))));
    }

    private void open(Class<?> screen) {
        startActivity(new Intent(this, screen));
    }
}
