package com.gimmy.player.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.widget.CompoundButton;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import com.gimmy.player.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.progressindicator.LinearProgressIndicator;

public final class AppearanceActivity extends ScreenActivity {
    private static final int[] MODES = {R.id.mode_system, R.id.mode_light, R.id.mode_dark, R.id.mode_black};
    private static final int[] MODE_NAMES = {R.string.mode_system, R.string.mode_light, R.string.mode_dark,
            R.string.mode_black};
    private static final String[] NAMES = {"Gimmy brown", "Grey", "Black and white", "Red", "Orange", "Amber",
            "Lime", "Teal", "Cyan", "Blue", "Purple", "Pink"};
    private static final int[] PRESETS = {0, Appearance.GREY, 1, Appearance.accent(3, false), Appearance.accent(6, false),
            Appearance.accent(9, false), Appearance.accent(13, false), Appearance.accent(18, false),
            Appearance.accent(22, false), Appearance.accent(26, false),
            Appearance.accent(31, false), Appearance.accent(35, false)};
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable save = this::saveCustom;
    private SeekBar hue;
    private CompoundButton soft;
    private boolean unsaved;

    static String describe(Context context) {
        return context.getString(MODE_NAMES[Appearance.saved(context)]) + " · " + name(Appearance.accent(context));
    }

    private static String name(int accent) {
        for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i] == accent) return NAMES[i];
        return "Custom colour";
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        show(R.layout.screen_appearance);
        RadioGroup modes = findViewById(R.id.modes);
        modes.check(MODES[Appearance.saved(this)]);
        modes.setOnCheckedChangeListener((group, id) -> {
            for (int mode = 0; mode < MODES.length; mode++) if (MODES[mode] == id) {
                Appearance.saveMode(this, mode);
                recreate();
            }
        });
        int accent = Appearance.accent(this);
        swatches(accent);
        preview(accent);
        hue = findViewById(R.id.hue);
        soft = findViewById(R.id.soft);
        soft.setChecked(Appearance.soft(accent));
        soft.setOnCheckedChangeListener((view, value) -> {
            // Brown, neutral and grey have no softer version until a colour is picked on the slider.
            if (Appearance.hue(Appearance.accent(this)) >= 0) saveCustom();
            else showHues();
        });
        hue.setProgress(Math.max(0, Appearance.hue(accent)));
        showHues();
        hue.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;

            @Override public void onProgressChanged(SeekBar bar, int position, boolean user) {
                if (!user) return;
                preview(custom());
                handler.removeCallbacks(save);
                unsaved = true;
                // Keyboard and TalkBack steps have no release event, so they save after a pause.
                if (!dragging) handler.postDelayed(save, 1000);
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                handler.removeCallbacks(save);
                saveCustom();
            }
        });
    }

    @Override protected void onStop() {
        handler.removeCallbacks(save);
        if (unsaved) Appearance.saveAccent(this, custom());
        unsaved = false;
        super.onStop();
    }

    private int custom() {
        return Appearance.accent(hue.getProgress(), soft.isChecked());
    }

    private void saveCustom() {
        choose(custom());
    }

    private void choose(int accent) {
        unsaved = false;
        if (accent == Appearance.accent(this)) return;
        Appearance.saveAccent(this, accent);
        recreate();
    }

    private void swatches(int selected) {
        GridLayout grid = findViewById(R.id.swatches);
        int size = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48, getResources().getDisplayMetrics()));
        for (int i = 0; i < PRESETS.length; i++) {
            int accent = PRESETS[i];
            ImageButton swatch = new ImageButton(this);
            swatch.setBackgroundResource(R.drawable.swatch);
            swatch.setBackgroundTintList(ColorStateList.valueOf(Appearance.color(this, accent)));
            swatch.setScaleType(ImageView.ScaleType.CENTER);
            swatch.setContentDescription(NAMES[i]);
            swatch.setSelected(accent == selected);
            if (accent == selected) {
                swatch.setImageResource(R.drawable.ic_check);
                swatch.setColorFilter(MaterialColors.getColor(swatch, com.google.android.material.R.attr.colorOnPrimary));
            }
            swatch.setOnClickListener(view -> choose(accent));
            GridLayout.LayoutParams cell = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            cell.width = size;
            cell.height = size;
            cell.setGravity(android.view.Gravity.CENTER);
            grid.addView(swatch, cell);
        }
    }

    private void showHues() {
        int[] colors = new int[Appearance.HUES];
        for (int i = 0; i < colors.length; i++) colors[i] = Appearance.color(this, Appearance.accent(i, soft.isChecked()));
        GradientDrawable track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors);
        float density = getResources().getDisplayMetrics().density;
        track.setCornerRadius(6 * density);
        track.setSize(-1, Math.round(12 * density));
        hue.setProgressDrawable(track);
        hue.setThumbTintList(ColorStateList.valueOf(MaterialColors.getColor(hue,
                com.google.android.material.R.attr.colorOnSurface)));
    }

    private void preview(int accent) {
        int color = Appearance.color(this, accent);
        MaterialButton play = findViewById(R.id.preview_play);
        play.setBackgroundTintList(ColorStateList.valueOf(color));
        ((LinearProgressIndicator) findViewById(R.id.preview_progress)).setIndicatorColor(color);
        ((TextView) findViewById(R.id.preview_name)).setText(name(accent));
    }
}
