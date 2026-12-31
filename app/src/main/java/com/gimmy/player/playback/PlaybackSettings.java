package com.gimmy.player.playback;

import android.content.Context;
import android.content.SharedPreferences;

/** Playback choices shared by the Settings screen and the playback service. */
public final class PlaybackSettings {
    static final String OFFLOAD = "offload";

    private PlaybackSettings() {}

    /** Uses the application, so every caller shares one copy that is already in memory. */
    static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public static boolean offload(Context context) {
        return preferences(context).getBoolean(OFFLOAD, false);
    }

    public static void setOffload(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(OFFLOAD, enabled).apply();
    }
}
