package com.gimmy.player.sync;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.gimmy.player.BuildConfig;
import com.gimmy.player.account.Account;
import com.gimmy.player.account.Cloud;
import com.gimmy.player.account.CloudException;
import com.gimmy.player.data.LibraryRepository;
import com.gimmy.player.ui.Profile;
import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

/** Brings this phone's favourites, playlists, history and name in line with the signed-in account. */
public final class LibrarySync {
    /** The latest attempt. A null problem with a time means everything is saved. */
    public record Status(boolean running, long finished, String problem) {}

    private static final Object ONE_AT_A_TIME = new Object();
    private static final MutableLiveData<Status> STATUS = new MutableLiveData<>();

    private LibrarySync() {}

    public static LiveData<Status> status() {
        return STATUS;
    }

    static long lastFinished(Context context) {
        return Account.preferences(context).getLong("synced_at", 0);
    }

    /** Shows the time of the last sync before one has run in this process. */
    public static void showLast(Context context) {
        if (STATUS.getValue() == null) STATUS.setValue(new Status(false, lastFinished(context), null));
    }

    /** Call from a worker. */
    public static void run(Context context) throws CloudException {
        synchronized (ONE_AT_A_TIME) {
            STATUS.postValue(new Status(true, lastFinished(context), null));
            String problem = null;
            try {
                sync(context, Account.preferences(context));
                Account.preferences(context).edit().putLong("synced_at", System.currentTimeMillis()).apply();
            } catch (JSONException unexpected) {
                CloudException failed = CloudException.unexpected(unexpected);
                problem = failed.text();
                throw failed;
            } catch (CloudException failed) {
                problem = failed.text();
                throw failed;
            } finally {
                STATUS.postValue(new Status(false, lastFinished(context), problem));
            }
        }
    }

    /** Removes the account and its library from this phone, after any sync that is still running. Call from a worker. */
    public static void leave(Context context) {
        synchronized (ONE_AT_A_TIME) {
            // The library goes first. If Android stops the app here, the account simply syncs it back.
            LibraryRepository.get(context).forgetPersonalData();
            Account.get(context).close();
            STATUS.postValue(new Status(false, 0, null));
        }
    }

    private static void sync(Context context, SharedPreferences saved) throws CloudException, JSONException {
        Account account = Account.get(context);
        LibraryRepository repository = LibraryRepository.get(context);
        String token = account.token();
        JSONObject device = new JSONObject().put("id", account.device()).put("name", Build.MODEL)
                .put("platform", "Android " + Build.VERSION.RELEASE).put("app_version", BuildConfig.VERSION_NAME);

        if (saved.getBoolean("clear_history", false)) {
            Object cleared = new JSONTokener(Cloud.function("apply_library_changes", token, new JSONObject().put("changes",
                    new JSONObject().put("device", device).put("clear_history", true)))).nextValue();
            saved.edit().remove("clear_history").putString("history_cleared", cleared.toString()).commit();
        }
        Object state = new JSONTokener(Cloud.function("library_state", token,
                new JSONObject().put("device", device.getString("id")))).nextValue();
        // The account was deleted from another phone.
        if (!(state instanceof JSONObject library)) throw account.ended();
        Remote remote = Remote.from(library);

        String cleared = saved.getString("history_cleared", null);
        if (cleared != null && !cleared.equals(remote.historyCleared)) repository.forgetHistory();
        saved.edit().putString("history_cleared", remote.historyCleared).commit();

        LibraryMerge merge = new LibraryMerge(repository.sync.snapshot(), remote, repository.tracks(),
                () -> UUID.randomUUID().toString());
        JSONObject changes = merge.changes.json().put("device", device);
        String name = Profile.name(context);
        String agreed = saved.getString("synced_name", null);
        boolean renamed = !name.isEmpty() && !name.equals(remote.name)
                && (agreed == null ? remote.name.isEmpty() : !name.equals(agreed));
        if (renamed) changes.put("name", name);
        else if (!name.equals(remote.name)) Profile.rename(context, remote.name);
        if (renamed || !merge.changes.isEmpty() || !saved.getBoolean("device_known", false)) {
            Cloud.function("apply_library_changes", token, new JSONObject().put("changes", changes));
        }
        repository.sync.apply(merge.update);
        saved.edit().putString("synced_name", renamed ? name : remote.name).putBoolean("device_known", true).apply();
    }
}
