package com.gimmy.player.ui;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import com.gimmy.player.R;
import com.google.android.material.navigation.NavigationView;

/** The navigation drawer. It is created after the first frame, so it adds nothing to launch time. */
final class Sidebar {
    private final AppCompatActivity activity;
    private final DrawerLayout drawer;
    private final Runnable refresh;
    private final OnBackPressedCallback close;
    private Insets safe = Insets.NONE;
    private NavigationView panel;

    Sidebar(AppCompatActivity activity, DrawerLayout drawer, Runnable refresh) {
        this.activity = activity;
        this.drawer = drawer;
        this.refresh = refresh;
        close = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { drawer.closeDrawer(GravityCompat.START); }
        };
        activity.getOnBackPressedDispatcher().addCallback(activity, close);
        drawer.setDrawerTitle(GravityCompat.START, activity.getString(R.string.menu));
        drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            @Override public void onDrawerOpened(@NonNull View view) { close.setEnabled(true); }
            @Override public void onDrawerClosed(@NonNull View view) { close.setEnabled(false); }
        });
    }

    void prepare() {
        if (panel != null) return;
        activity.getLayoutInflater().inflate(R.layout.sidebar, drawer, true);
        panel = drawer.findViewById(R.id.sidebar);
        panel.getHeaderView(0).findViewById(R.id.sidebar_profile).setOnClickListener(view -> open(AccountActivity.class));
        panel.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.sidebar_account) open(AccountActivity.class);
            else if (id == R.id.sidebar_manage) open(ManageAccountActivity.class);
            else if (id == R.id.sidebar_settings) open(SettingsActivity.class);
            else if (id == R.id.sidebar_appearance) open(AppearanceActivity.class);
            else if (id == R.id.sidebar_storage) open(StorageActivity.class);
            else {
                drawer.closeDrawer(GravityCompat.START);
                if (id == R.id.sidebar_refresh) refresh.run();
                else About.show(activity);
            }
            return true;
        });
        inset(safe);
        update();
    }

    void open() {
        prepare();
        drawer.openDrawer(GravityCompat.START);
    }

    /** Keeps the content clear of the system bars while the background still reaches the screen edges. */
    void inset(Insets safe) {
        this.safe = safe;
        if (panel != null) panel.setPaddingRelative(
                panel.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? safe.right : safe.left, safe.top, 0, safe.bottom);
    }

    void update() {
        if (panel != null) Profile.bind(panel.getHeaderView(0));
    }

    private void open(Class<? extends Activity> screen) {
        activity.startActivity(new Intent(activity, screen));
        drawer.closeDrawer(GravityCompat.START, false);
    }
}
