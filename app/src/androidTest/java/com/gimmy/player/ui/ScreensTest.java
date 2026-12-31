package com.gimmy.player.ui;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.StrictMode;
import android.os.SystemClock;
import android.os.strictmode.Violation;
import android.view.View;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.test.core.app.ActivityScenario;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gimmy.player.R;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.navigation.NavigationView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

@androidx.media3.common.util.UnstableApi
public class ScreensTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();

    /** These tests are about the library, so a build with a Supabase project skips sign-in here. */
    @Before public void withoutAccounts() {
        com.gimmy.player.account.Cloud.use("", "");
    }

    @Before @After public void defaults() {
        instrumentation.runOnMainSync(() -> {
            Appearance.saveMode(context, Appearance.DARK);
            Appearance.saveAccent(context, 0);
            Profile.rename(context, "");
        });
    }

    private void waitFor(String what, BooleanSupplier done) {
        long deadline = SystemClock.elapsedRealtime() + 15000;
        while (!done.getAsBoolean()) {
            assertTrue("Timed out waiting for " + what, SystemClock.elapsedRealtime() < deadline);
            SystemClock.sleep(50);
        }
    }

    private boolean onActivity(ActivityScenario<MainActivity> scenario, java.util.function.Predicate<MainActivity> check) {
        AtomicReference<Boolean> result = new AtomicReference<>(false);
        scenario.onActivity(activity -> result.set(check.test(activity)));
        return result.get();
    }

    @Test public void launchCreatesTheScreenOnce() {
        AtomicInteger created = new AtomicInteger();
        Application app = (Application) context.getApplicationContext();
        Application.ActivityLifecycleCallbacks counter = new Lifecycle() {
            @Override public void onActivityCreated(Activity activity, Bundle state) {
                if (activity instanceof MainActivity) created.incrementAndGet();
            }
        };
        app.registerActivityLifecycleCallbacks(counter);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitFor("the sidebar", () -> onActivity(scenario, activity -> activity.findViewById(R.id.sidebar) != null));
            assertEquals(1, created.get());
        } finally {
            app.unregisterActivityLifecycleCallbacks(counter);
        }
    }

    @Test public void sidebarOpensAndShowsTheProfile() {
        instrumentation.runOnMainSync(() -> Profile.rename(context, "Test listener"));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> activity.findViewById(R.id.menu).performClick());
            waitFor("the open sidebar", () -> onActivity(scenario, activity ->
                    ((DrawerLayout) activity.findViewById(R.id.drawer)).isDrawerOpen(GravityCompat.START)));
            scenario.onActivity(activity -> {
                NavigationView sidebar = activity.findViewById(R.id.sidebar);
                assertEquals("Test listener", ((android.widget.TextView) sidebar.getHeaderView(0)
                        .findViewById(R.id.profile_name)).getText().toString());
                for (int item : new int[]{R.id.sidebar_account, R.id.sidebar_manage, R.id.sidebar_settings,
                        R.id.sidebar_appearance}) assertNotNull(sidebar.getMenu().findItem(item));
                activity.getOnBackPressedDispatcher().onBackPressed();
                assertFalse(activity.isFinishing());
            });
            waitFor("the closed sidebar", () -> onActivity(scenario, activity ->
                    !((DrawerLayout) activity.findViewById(R.id.drawer)).isDrawerVisible(GravityCompat.START)));
        }
    }

    @Test public void chosenColourAndModeReachTheScreen() {
        int teal = Appearance.accent(18, false);
        for (int mode : new int[]{1, Appearance.DARK, Appearance.BLACK}) {
            instrumentation.runOnMainSync(() -> {
                Appearance.saveMode(context, mode);
                Appearance.saveAccent(context, teal);
            });
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                scenario.onActivity(activity -> {
                    View root = activity.findViewById(R.id.root);
                    assertEquals(Appearance.color(activity, teal),
                            MaterialColors.getColor(root, androidx.appcompat.R.attr.colorPrimary));
                    int surface = MaterialColors.getColor(root, com.google.android.material.R.attr.colorSurface);
                    assertEquals(mode == 1 ? 0xFFFFFFFF : mode == Appearance.BLACK ? 0xFF000000 : 0xFF121212, surface);
                });
            }
        }
    }

    @Test @SdkSuppress(minSdkVersion = 28)
    public void screensDoNotReadDiskOnTheMainThread() {
        List<Violation> found = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<StrictMode.ThreadPolicy> previous = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            previous.set(StrictMode.getThreadPolicy());
            StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
                    .detectNetwork().penaltyListener(Runnable::run, found::add).build());
        });
        try {
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                waitFor("the sidebar", () -> onActivity(scenario, activity -> activity.findViewById(R.id.sidebar) != null));
                SystemClock.sleep(500);
            }
            for (Class<? extends Activity> screen : List.of(AccountActivity.class, ManageAccountActivity.class,
                    SettingsActivity.class, AppearanceActivity.class, StorageActivity.class)) {
                try (ActivityScenario<? extends Activity> scenario = ActivityScenario.launch(new Intent(context, screen))) {
                    SystemClock.sleep(300);
                }
            }
        } finally {
            instrumentation.runOnMainSync(() -> StrictMode.setThreadPolicy(previous.get()));
        }
        StringBuilder report = new StringBuilder();
        for (Violation violation : found) {
            for (StackTraceElement frame : violation.getStackTrace()) {
                if (!frame.getClassName().startsWith("com.gimmy.player")
                        || frame.getClassName().contains("ScreensTest")) continue;
                report.append(violation.getClass().getSimpleName()).append(" at ").append(frame).append('\n');
                break;
            }
        }
        assertEquals("", report.toString());
    }

    @Test public void closedScreensAreReleased() {
        List<WeakReference<Activity>> closed = new ArrayList<>();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            for (int i = 0; i < 3; i++) {
                scenario.onActivity(activity -> activity.findViewById(R.id.menu).performClick());
                SystemClock.sleep(400);
                scenario.onActivity(activity -> closed.add(new WeakReference<>(activity)));
                scenario.recreate();
            }
        }
        for (Class<? extends Activity> screen : List.of(AccountActivity.class, ManageAccountActivity.class,
                SettingsActivity.class, AppearanceActivity.class, StorageActivity.class)) {
            try (ActivityScenario<? extends Activity> scenario = ActivityScenario.launch(new Intent(context, screen))) {
                scenario.onActivity(activity -> closed.add(new WeakReference<>(activity)));
            }
        }
        waitFor("closed screens to leave memory", () -> {
            Runtime.getRuntime().gc();
            System.runFinalization();
            return closed.stream().allMatch(screen -> screen.get() == null);
        });
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void profilePhotoIsCopiedReplacedAndRemoved() throws Exception {
        android.content.ContentResolver resolver = context.getContentResolver();
        android.content.ContentValues details = new android.content.ContentValues();
        details.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "gimmy-test-photo.png");
        details.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
        android.net.Uri picture = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, details);
        assertNotNull(picture);
        try {
            try (java.io.OutputStream output = resolver.openOutputStream(picture)) {
                android.graphics.Bitmap.createBitmap(1200, 800, android.graphics.Bitmap.Config.ARGB_8888)
                        .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output);
            }
            assertTrue(savePhoto(picture));
            String[] first = photos();
            assertEquals(1, first.length);
            assertTrue(savePhoto(picture));
            assertEquals("The previous copy is deleted", 1, photos().length);
            assertNotEquals(first[0], photos()[0]);
            assertFalse(savePhoto(android.net.Uri.parse("content://com.gimmy.test/missing")));
            assertEquals("A failed change keeps the current photo", 1, photos().length);
            assertTrue(Profile.hasPhoto(context));
        } finally {
            resolver.delete(picture, null, null);
            java.util.concurrent.CountDownLatch removed = new java.util.concurrent.CountDownLatch(1);
            Profile.removePhoto(context, removed::countDown);
            assertTrue(removed.await(10, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertFalse(Profile.hasPhoto(context));
        assertEquals(0, photos().length);
    }

    private boolean savePhoto(android.net.Uri picture) throws Exception {
        java.util.concurrent.CompletableFuture<Boolean> saved = new java.util.concurrent.CompletableFuture<>();
        Profile.savePhoto(context, picture, saved::complete);
        return saved.get(20, java.util.concurrent.TimeUnit.SECONDS);
    }

    private String[] photos() {
        return context.getFilesDir().list((folder, name) -> name.startsWith("profile-"));
    }

    private abstract static class Lifecycle implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityStarted(Activity activity) {}
        @Override public void onActivityResumed(Activity activity) {}
        @Override public void onActivityPaused(Activity activity) {}
        @Override public void onActivityStopped(Activity activity) {}
        @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
        @Override public void onActivityDestroyed(Activity activity) {}
    }
}
