package com.gimmy.player;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.os.StrictMode;
import androidx.annotation.NonNull;
import androidx.work.Configuration;
import com.gimmy.player.account.Account;
import com.gimmy.player.ui.Appearance;

/** Keeps launch work small. WorkManager starts only when something asks for it. */
public final class GimmyApp extends Application implements Configuration.Provider {
    @Override public void onCreate() {
        super.onCreate();
        // Loads in the background while the line below reads its own file. The first screen needs both.
        Account.preferences(this);
        // The first frame depends on this setting, so it is read before the first screen.
        Appearance.applyMode(this);
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) logSlowWork();
    }

    @NonNull @Override public Configuration getWorkManagerConfiguration() {
        return new Configuration.Builder().build();
    }

    /** Debug builds report main thread disk access and leaks in logcat under the StrictMode tag. */
    private static void logSlowWork() {
        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
                .detectNetwork().detectCustomSlowCalls().penaltyLog().build());
        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().detectActivityLeaks()
                .detectLeakedClosableObjects().detectLeakedRegistrationObjects().detectLeakedSqlLiteObjects()
                .penaltyLog().build());
    }
}
