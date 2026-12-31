package com.gimmy.player.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.view.View;
import android.view.Window;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.gimmy.player.R;

/** The saved mode and accent colour. */
public final class Appearance {
    static final int DARK = 2;
    static final int BLACK = 3;
    /** The accents array holds brown, neutral, a vivid and a soft set with one entry per 10 degrees of hue, then grey. */
    static final int HUES = 36;
    private static final int FIRST_HUE = 2;
    static final int GREY = FIRST_HUE + 2 * HUES;

    private Appearance() {}

    private static SharedPreferences preferences(Context context) {
        // Asking an activity for preferences makes it look up the folder on disk. The application already knows it.
        return context.getApplicationContext().getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    static int saved(Context context) {
        return preferences(context).getInt("theme", DARK);
    }

    static int accent(Context context) {
        int accent = preferences(context).getInt("accent", 0);
        return accent < 0 || accent > GREY ? 0 : accent;
    }

    static int accent(int hue, boolean soft) {
        return FIRST_HUE + (soft ? HUES : 0) + hue;
    }

    /** The position on the hue slider, or -1 for brown, neutral and grey. */
    static int hue(int accent) {
        return accent < FIRST_HUE || accent == GREY ? -1 : (accent - FIRST_HUE) % HUES;
    }

    static boolean soft(int accent) {
        return accent >= FIRST_HUE + HUES && accent != GREY;
    }

    /**
     * Sets the day or night mode for every screen. Calling this before the first activity starts matters:
     * changing the mode from inside an activity makes AppCompat create that activity a second time.
     */
    public static void applyMode(Context context) {
        AppCompatDelegate.setDefaultNightMode(switch (saved(context)) {
            case 1 -> AppCompatDelegate.MODE_NIGHT_NO;
            case DARK, BLACK -> AppCompatDelegate.MODE_NIGHT_YES;
            default -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        });
    }

    static void saveMode(Context context, int mode) {
        preferences(context).edit().putInt("theme", mode).apply();
        applyMode(context);
    }

    static void saveAccent(Context context, int accent) {
        preferences(context).edit().putInt("accent", accent).apply();
    }

    /** Identifies what a screen was drawn with, so it can tell when the choice has changed. */
    static int signature(Context context) {
        return saved(context) * 1000 + accent(context);
    }

    /** Call before {@code super.onCreate}. */
    static void apply(Activity activity) {
        activity.setTheme(saved(activity) == BLACK ? R.style.Theme_Gimmy_Black : R.style.Theme_Gimmy);
        activity.getTheme().applyStyle(style(activity, accent(activity)), true);
    }

    /** Draws behind the system bars with icons that stay readable. */
    static void edgeToEdge(Window window, View root) {
        WindowCompat.setDecorFitsSystemWindows(window, false);
        boolean night = (root.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, root);
        bars.setAppearanceLightStatusBars(!night);
        bars.setAppearanceLightNavigationBars(!night);
    }

    /** The colour an accent has in the current mode. */
    static int color(Context context, int accent) {
        // The first entry keeps the theme's own brown, which is not in its style.
        if (accent == 0) return context.getColor(R.color.accent);
        TypedArray colors = context.obtainStyledAttributes(style(context, accent),
                new int[]{androidx.appcompat.R.attr.colorPrimary});
        try {
            return colors.getColor(0, 0);
        } finally {
            colors.recycle();
        }
    }

    private static int style(Context context, int accent) {
        TypedArray styles = context.getResources().obtainTypedArray(R.array.accents);
        try {
            return styles.getResourceId(accent, 0);
        } finally {
            styles.recycle();
        }
    }
}
