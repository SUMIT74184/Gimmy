package com.gimmy.player.account;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.UUID;

/**
 * Who is signed in on this phone. Methods that take a Context only read small settings and are safe on the main
 * thread once they have loaded. The others use the network or the keystore, so call them from a worker.
 */
public final class Account {
    /** Renews slightly early, so a token does not expire while a request is on its way. */
    private static final long MARGIN = 60_000;
    private static Account instance;
    private final SharedPreferences preferences;
    private final SessionStore store;

    public static synchronized Account get(Context context) {
        if (instance == null) instance = new Account(context);
        return instance;
    }

    private Account(Context context) {
        preferences = preferences(context);
        store = new SessionStore(preferences);
    }

    /** Also starts loading the file in the background, so the first screen does not wait for it. */
    public static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences("account", Context.MODE_PRIVATE);
    }

    public static boolean signedIn(Context context) {
        return Cloud.configured() && preferences(context).getBoolean("signed_in", false);
    }

    public static boolean needsSignIn(Context context) {
        return Cloud.configured() && !signedIn(context);
    }

    /** The signed-in email address, or null. */
    @Nullable public static String email(Context context) {
        return signedIn(context) ? preferences(context).getString("email", "") : null;
    }

    /** True when the library on this phone belongs to a different account than the one signing in. */
    public boolean replaces(@NonNull Session session) {
        String owner = preferences.getString("owner", null);
        return owner != null && !owner.equals(session.userId());
    }

    public synchronized void open(@NonNull Session session) {
        // A new device ID keeps the two accounts' play counts apart.
        if (replaces(session)) preferences.edit().clear().commit();
        store.save(session);
        preferences.edit().putBoolean("signed_in", true).putString("email", session.email())
                .putString("owner", session.userId()).commit();
    }

    /** An access token that is still valid, renewed when needed. */
    public synchronized String token() throws CloudException {
        Session session = store.load();
        if (session == null) throw ended();
        if (session.expiresAt() - MARGIN > System.currentTimeMillis()) return session.accessToken();
        try {
            Session next = Auth.refresh(session.refreshToken());
            if (next == null) throw CloudException.unexpected(null);
            store.save(next);
            return next.accessToken();
        } catch (CloudException failed) {
            // Only a clear refusal ends the session. Being offline or behind a faulty proxy does not.
            throw failed.status == 400 || failed.status == 401 || failed.status == 403 ? ended() : failed;
        }
    }

    /** The next launch asks for sign-in. The library stays, and is merged when the same person returns. */
    public synchronized CloudException ended() {
        preferences.edit().remove("session").putBoolean("signed_in", false).commit();
        return new CloudException(CloudException.SIGNED_OUT, 401, null);
    }

    /** Forgets the account on this phone. The caller removes its library. */
    public synchronized void close() {
        Session session = store.load();
        preferences.edit().clear().commit();
        if (session == null) return;
        try {
            Auth.signOut(session);
        } catch (CloudException unreachable) {
            // The token is already gone from this phone, and expires by itself on the server.
        }
    }

    /** Identifies this sign-in on this phone, so its plays are never mixed up with another phone's. */
    public synchronized String device() {
        String device = preferences.getString("device", null);
        if (device == null) {
            device = UUID.randomUUID().toString();
            preferences.edit().putString("device", device).commit();
        }
        return device;
    }
}
