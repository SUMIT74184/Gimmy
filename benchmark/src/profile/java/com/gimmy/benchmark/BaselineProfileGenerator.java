package com.gimmy.benchmark;

import androidx.benchmark.macro.junit4.BaselineProfileRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import kotlin.Unit;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Records the code used at launch and on the main screens. scripts/update-baseline-profile.sh runs this. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 33)
public class BaselineProfileGenerator {
    @Rule public BaselineProfileRule profile = new BaselineProfileRule();

    @Test public void startup() {
        profile.collect(App.PACKAGE, 6, 2, "startup", true, scope -> {
            scope.pressHome();
            scope.startActivityAndWait();
            return Unit.INSTANCE;
        });
    }

    @Test public void mainScreens() {
        profile.collect(App.PACKAGE, 4, 2, "screens", false, scope -> {
            App.fillLibrary(scope, 500);
            scope.pressHome();
            scope.startActivityAndWait();
            App.openLibrary(scope);
            App.scrollTracks(scope);
            App.openSidebar(scope);
            scope.getDevice().findObject(androidx.test.uiautomator.By.text("Appearance")).click();
            App.tap(scope, "screen_back");
            App.openSidebar(scope);
            return Unit.INSTANCE;
        });
    }
}
