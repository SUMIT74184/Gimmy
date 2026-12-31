package com.gimmy.player.ui;

import android.app.Application;
import android.content.Intent;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.media3.common.util.UnstableApi;
import com.gimmy.player.account.Account;
import com.gimmy.player.account.Cloud;
import com.gimmy.player.account.CloudException;
import com.gimmy.player.playback.PlaybackService;
import com.gimmy.player.sync.LibrarySync;
import com.gimmy.player.sync.SyncWorker;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** Signs out or deletes the account away from the screen, so leaving or rotating does not interrupt it. */
@OptIn(markerClass = UnstableApi.class)
public final class ManageAccountViewModel extends AndroidViewModel {
    /** Unsaved is the reason the last changes could not be saved before signing out. */
    record State(String waiting, String problem, String unsaved, boolean signedOut) {}

    static final State IDLE = new State(null, null, null, false);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final MutableLiveData<State> state = new MutableLiveData<>(IDLE);

    public ManageAccountViewModel(@NonNull Application app) {
        super(app);
    }

    LiveData<State> state() { return state; }

    void shown() { state.setValue(IDLE); }

    void signOut(boolean loseChanges) {
        state.setValue(new State(loseChanges ? "Signing out…" : "Saving your latest changes…", null, null, false));
        worker.execute(() -> {
            if (!loseChanges) {
                try {
                    LibrarySync.run(getApplication());
                } catch (CloudException failed) {
                    if (!failed.signedOut()) {
                        state.postValue(new State(null, null, failed.text(), false));
                        return;
                    }
                }
            }
            leave();
        });
    }

    void deleteAccount() {
        state.setValue(new State("Deleting your account…", null, null, false));
        worker.execute(() -> {
            try {
                Cloud.function("delete_account", Account.get(getApplication()).token(), new JSONObject());
                leave();
            } catch (CloudException failed) {
                state.postValue(new State(null, "Your account was not deleted. " + failed.text(), null, false));
            }
        });
    }

    /** Removes the account and its library from this phone. Music, optimized copies and settings stay. */
    private void leave() {
        Application app = getApplication();
        SyncWorker.cancel(app);
        app.stopService(new Intent(app, PlaybackService.class));
        LibrarySync.leave(app);
        Profile.rename(app, "");
        Profile.removePhoto(app, () -> {});
        state.postValue(new State(null, null, null, true));
    }

    @Override protected void onCleared() {
        worker.shutdown();
    }
}
