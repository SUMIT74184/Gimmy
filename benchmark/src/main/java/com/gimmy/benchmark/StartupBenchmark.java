package com.gimmy.benchmark;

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

@RunWith(AndroidJUnit4.class)
public class StartupBenchmark {
    @Rule public MacrobenchmarkRule benchmark = new MacrobenchmarkRule();

    @Test public void coldLibraryLaunch() {
        benchmark.measureRepeated("com.gimmy.player", Collections.singletonList(new StartupTimingMetric()),
                new CompilationMode.Full(), StartupMode.COLD, 10,
                scope -> { scope.pressHome(); return Unit.INSTANCE; },
                scope -> { scope.startActivityAndWait(); return Unit.INSTANCE; });
    }
}
