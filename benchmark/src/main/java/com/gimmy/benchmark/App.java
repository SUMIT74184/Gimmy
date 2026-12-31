package com.gimmy.benchmark;

import android.os.SystemClock;
import androidx.benchmark.macro.MacrobenchmarkScope;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.Direction;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;
import java.io.IOException;

/** Steps shared by the benchmarks and the baseline profile. */
final class App {
    static final String PACKAGE = "com.gimmy.player";

    private App() {}

    static void fillLibrary(MacrobenchmarkScope scope, int tracks) {
        try {
            String result = scope.getDevice().executeShellCommand("am broadcast --include-stopped-packages -n "
                    + PACKAGE + "/.BenchmarkLibrary --ei count " + tracks);
            if (!result.contains("result=" + tracks)) throw new IllegalStateException(result);
        } catch (IOException failed) {
            throw new IllegalStateException(failed);
        }
    }

    static void openLibrary(MacrobenchmarkScope scope) {
        tap(scope, "nav_library");
        if (!scope.getDevice().wait(Until.hasObject(By.res(PACKAGE, "track_options")), 20000))
            throw new IllegalStateException("The library did not show any tracks");
        SystemClock.sleep(500);
    }

    static void scrollTracks(MacrobenchmarkScope scope) {
        UiObject2 list = scope.getDevice().findObject(By.res(PACKAGE, "tracks"));
        // Flinging from the very edge would trigger the system's back or home gesture.
        list.setGestureMargin(scope.getDevice().getDisplayWidth() / 5);
        list.fling(Direction.DOWN);
        list.fling(Direction.DOWN);
        list.fling(Direction.UP);
        scope.getDevice().waitForIdle();
    }

    static void openSidebar(MacrobenchmarkScope scope) {
        tap(scope, "menu");
        scope.getDevice().wait(Until.hasObject(By.text("Appearance")), 10000);
    }

    static void tap(MacrobenchmarkScope scope, String id) {
        UiObject2 target = scope.getDevice().wait(Until.findObject(By.res(PACKAGE, id)), 20000);
        if (target == null) throw new IllegalStateException("Could not find " + id);
        target.click();
    }
}
