package com.gimmy.benchmark;

import androidx.benchmark.macro.BaselineProfileMode;
import androidx.benchmark.macro.CompilationMode;
import androidx.benchmark.macro.FrameTimingMetric;
import androidx.benchmark.macro.junit4.MacrobenchmarkRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.Collections;
import kotlin.Unit;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** A frame is late when frameOverrunMs is above zero. */
@RunWith(AndroidJUnit4.class)
public class ScrollBenchmark {
    @Rule public MacrobenchmarkRule benchmark = new MacrobenchmarkRule();

    @Test public void tenThousandTracks() {
        benchmark.measureRepeated(App.PACKAGE, Collections.singletonList(new FrameTimingMetric()),
                new CompilationMode.Partial(BaselineProfileMode.Require), null, 5,
                scope -> {
                    scope.killProcess();
                    App.fillLibrary(scope, 10000);
                    scope.startActivityAndWait();
                    App.openLibrary(scope);
                    return Unit.INSTANCE;
                },
                scope -> { App.scrollTracks(scope); return Unit.INSTANCE; });
    }
}
