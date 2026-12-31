package com.gimmy.benchmark;

import androidx.benchmark.macro.BaselineProfileMode;
import androidx.benchmark.macro.CompilationMode;
import androidx.benchmark.macro.StartupMode;
import androidx.benchmark.macro.StartupTimingMetric;
import androidx.benchmark.macro.junit4.MacrobenchmarkRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.Collections;
import kotlin.Unit;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/** The first frame is timeToInitialDisplay. The library being usable is timeToFullDisplay. */
@RunWith(AndroidJUnit4.class)
public class StartupBenchmark {
    @Rule public MacrobenchmarkRule benchmark = new MacrobenchmarkRule();

    /** The usual state after installing a release: only the bundled baseline profile is compiled. */
    @Test public void coldWithBaselineProfile() {
        measure(new CompilationMode.Partial(BaselineProfileMode.Require), StartupMode.COLD);
    }

    /** Nothing compiled, which is the slowest a launch can be. */
    @Test public void coldWithoutCompilation() {
        measure(new CompilationMode.None(), StartupMode.COLD);
    }

    @Test public void warmWithBaselineProfile() {
        measure(new CompilationMode.Partial(BaselineProfileMode.Require), StartupMode.WARM);
    }

    private void measure(CompilationMode compilation, StartupMode mode) {
        benchmark.measureRepeated(App.PACKAGE, Collections.singletonList(new StartupTimingMetric()),
                compilation, mode, 10,
                scope -> { scope.pressHome(); return Unit.INSTANCE; },
                scope -> { scope.startActivityAndWait(); return Unit.INSTANCE; });
    }
}
