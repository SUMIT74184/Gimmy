package com.gimmy.player.sync;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.gimmy.player.account.Account;
import com.gimmy.player.account.CloudException;
import java.util.concurrent.TimeUnit;

/** Syncs in the background, waiting for a connection. Every method does nothing when nobody is signed in. */
public final class SyncWorker extends Worker {
    private static final String NAME = "library-sync";
    private static final int ATTEMPTS = 5;

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    /** After an edit. Waits a moment so that several edits in a row travel together. */
    public static void changed(Context context) {
        schedule(context, ExistingWorkPolicy.REPLACE, 10);
    }

    /** After a play. Counts can wait, so the radio is not woken for every song. */
    public static void played(Context context) {
        schedule(context, ExistingWorkPolicy.KEEP, 15 * 60);
    }

    /** When the app opens, unless it synced recently. Call from a worker. */
    public static void opened(Context context) {
        if (System.currentTimeMillis() - LibrarySync.lastFinished(context) > TimeUnit.MINUTES.toMillis(15)) now(context);
    }

    public static void now(Context context) {
        schedule(context, ExistingWorkPolicy.REPLACE, 0);
    }

    public static void cancel(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(NAME);
    }

    private static void schedule(Context context, ExistingWorkPolicy policy, int seconds) {
        if (!Account.signedIn(context)) return;
        WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setInitialDelay(seconds, TimeUnit.SECONDS)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build());
    }

    @NonNull @Override public Result doWork() {
        if (!Account.signedIn(getApplicationContext())) return Result.success();
        try {
            LibrarySync.run(getApplicationContext());
            return Result.success();
        } catch (CloudException failed) {
            return failed.temporary() && getRunAttemptCount() < ATTEMPTS ? Result.retry() : Result.failure();
        }
    }
}
