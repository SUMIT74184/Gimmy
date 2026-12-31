package com.gimmy.player.ui;

import android.content.Context;

final class Appearance {
    private static final int DARK = 2;

    private Appearance() {}

    static int saved(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getInt("theme", DARK);
    }
}
