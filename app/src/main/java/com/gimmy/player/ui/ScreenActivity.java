package com.gimmy.player.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.gimmy.player.R;

/** Applies the chosen mode and accent, and redraws when they change while the screen is in the background. */
abstract class ScreenActivity extends AppCompatActivity {
    private int appearance;

    @Override protected void onCreate(Bundle state) {
        Appearance.apply(this);
        appearance = Appearance.signature(this);
        super.onCreate(state);
    }

    @Override protected void onStart() {
        super.onStart();
        if (appearance != Appearance.signature(this)) recreate();
    }

    /** Shows a scrolling screen with a back button and this activity's label as its title. */
    final void show(int layout) {
        setContentView(R.layout.activity_screen);
        getLayoutInflater().inflate(layout, findViewById(R.id.screen_content), true);
        View root = findViewById(R.id.screen_root);
        Appearance.edgeToEdge(getWindow(), root);
        padForSystemBars(root);
        TextView title = findViewById(R.id.screen_title);
        title.setText(getTitle());
        ViewCompat.setAccessibilityHeading(title, true);
        findViewById(R.id.screen_back).setOnClickListener(view -> finish());
    }

    static void padForSystemBars(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /** Fills in a setting_row. A null summary hides the second line. */
    final void row(int id, int icon, int title, CharSequence summary, Runnable action) {
        View row = findViewById(id);
        ImageView image = row.findViewById(R.id.row_icon);
        image.setImageResource(icon);
        image.setColorFilter(com.google.android.material.color.MaterialColors.getColor(row,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        ((TextView) row.findViewById(R.id.row_title)).setText(title);
        TextView detail = row.findViewById(R.id.row_summary);
        detail.setText(summary);
        detail.setVisibility(summary == null ? View.GONE : View.VISIBLE);
        row.setOnClickListener(view -> action.run());
    }
}
