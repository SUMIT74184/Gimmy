package com.gimmy.player.ui;

import android.app.Application;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.gimmy.player.account.Account;
import com.gimmy.player.account.Auth;
import com.gimmy.player.account.CloudException;
import com.gimmy.player.account.Session;
import com.gimmy.player.data.LibraryRepository;
import com.gimmy.player.sync.LibrarySync;
import com.gimmy.player.sync.SyncWorker;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Runs sign-in work away from the screen, so rotating the phone does not interrupt it. */
public final class SignInViewModel extends AndroidViewModel {
    enum Step { SIGN_IN, SIGN_UP, FORGOT, CHECK_EMAIL, NEW_PASSWORD }

    /**
     * What the screen shows. Waiting is the loading text, or null. Problem is an error under the fields. Notice
     * replaces the step's usual explanation.
     */
    record State(Step step, String waiting, String problem, String notice, boolean otherLibrary, boolean finished) {
        static State at(Step step) { return new State(step, null, null, null, false, false); }
        State waiting(String text) { return new State(step, text, null, notice, false, false); }
        State problem(String text) { return new State(step, null, text, notice, false, false); }
        State notice(String text) { return new State(step, null, null, text, false, false); }
    }

    private interface Work { State run() throws CloudException; }

    /** The first sync continues in the background after this many seconds. */
    private static final int PATIENCE = 12;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final MutableLiveData<State> state = new MutableLiveData<>(State.at(Step.SIGN_IN));
    private final MutableLiveData<String> browser = new MutableLiveData<>();
    private Runnable sendAgain = () -> {};
    /** Accepted by the server but not yet in use on this phone. */
    private volatile Session session;

    public SignInViewModel(@NonNull Application app) {
        super(app);
    }

    LiveData<State> state() { return state; }

    /** An address to open in the browser once. */
    LiveData<String> browser() { return browser; }

    void browserOpened() { browser.setValue(null); }

    void show(Step step) {
        if (!busy()) state.setValue(State.at(step));
    }

    void problem(String text) {
        state.setValue(current().problem(text));
    }

    private State current() {
        return java.util.Objects.requireNonNull(state.getValue());
    }

    private boolean busy() {
        return current().waiting() != null;
    }

    private void run(String waiting, Work work) {
        if (busy()) return;
        State before = current();
        state.setValue(before.waiting(waiting));
        worker.execute(() -> {
            try {
                state.postValue(work.run());
            } catch (CloudException failed) {
                state.postValue(before.problem(failed.text()));
            }
        });
    }

    void signIn(String email, String password) {
        run("Signing you in…", () -> enter(Auth.signIn(email, password)));
    }

    void signUp(String name, String email, String password) {
        sendAgain = () -> signUp(name, email, password);
        run("Creating your account…", () -> {
            Session created = Auth.signUp(name, email, password, newVerifier(Auth.CONFIRM));
            // The same answer is given for an address that already has an account, so it cannot be used to look people up.
            return created != null ? enter(created) : State.at(Step.CHECK_EMAIL).notice("Open the link we sent to " + email
                    + " on this phone to finish.\n\nNo email? Check spam, or sign in if you already have an account.");
        });
    }

    void sendReset(String email) {
        sendAgain = () -> sendReset(email);
        run("Sending the link…", () -> {
            Auth.sendReset(email, newVerifier(Auth.RESET));
            return State.at(Step.CHECK_EMAIL).notice("If " + email + " has an account, a link to choose a new password "
                    + "is on its way. Open it on this phone.");
        });
    }

    void sendAgain() {
        sendAgain.run();
    }

    void google() {
        run("Opening Google…", () -> {
            if (!Auth.googleEnabled())
                return current().problem("Google sign-in isn’t switched on yet. Use your email instead.");
            browser.postValue(Auth.googleAddress(newVerifier(Auth.GOOGLE)));
            return State.at(Step.SIGN_IN);
        });
    }

    void changePassword(String password) {
        run("Saving your password…", () -> {
            if (session == null) return State.at(Step.FORGOT).problem("Ask for a new link to continue.");
            Auth.changePassword(session, password);
            return enter(session);
        });
    }

    /** Continues after a link from the browser or an email. */
    void returned(Uri link) {
        String address = link.buildUpon().clearQuery().fragment(null).build().toString();
        String code = link.getQueryParameter("code");
        String verifier = Account.preferences(getApplication()).getString(address, null);
        boolean confirming = address.equals(Auth.CONFIRM);
        if (code == null) {
            // People who cancel at Google come back without a code too. They can see that for themselves.
            boolean cancelled = "access_denied".equals(link.getQueryParameter("error")) && address.equals(Auth.GOOGLE);
            state.setValue(cancelled ? State.at(Step.SIGN_IN)
                    : State.at(address.equals(Auth.RESET) ? Step.FORGOT : Step.SIGN_IN)
                            .problem("That link has expired or was already used. Try again."));
            return;
        }
        State confirmed = State.at(Step.SIGN_IN).notice("Your email is confirmed. Sign in to continue.");
        if (verifier == null) {
            state.setValue(confirming ? confirmed : State.at(address.equals(Auth.RESET) ? Step.FORGOT : Step.SIGN_IN)
                    .problem("That link was started somewhere else or already used. Try again here."));
            return;
        }
        run("Signing you in…", () -> {
            try {
                Session opened = Auth.exchange(code, verifier);
                Account.preferences(getApplication()).edit().remove(address).apply();
                if (!address.equals(Auth.RESET)) return enter(opened);
                session = opened;
                return State.at(Step.NEW_PASSWORD);
            } catch (CloudException failed) {
                // Opening the link already confirmed the address, even when it cannot also sign in.
                if (confirming && !failed.temporary()) return confirmed;
                throw failed;
            }
        });
    }

    /** Remembered on disk, because Android can close the app while the browser is open. */
    private String newVerifier(String address) {
        String verifier = Auth.newVerifier();
        Account.preferences(getApplication()).edit().putString(address, verifier).commit();
        return verifier;
    }

    private State enter(Session opened) throws CloudException {
        if (Account.get(getApplication()).replaces(opened) && LibraryRepository.get(getApplication()).sync.hasLibrary()) {
            session = opened;
            State now = current();
            return new State(now.step(), null, null, now.notice(), true, false);
        }
        return open(opened);
    }

    /** Answers whether playlists left by another account on this phone move into the new one. */
    void useLibrary(boolean keep) {
        run("Setting up your library…", () -> {
            LibraryRepository repository = LibraryRepository.get(getApplication());
            if (keep) repository.sync.detach();
            else repository.forgetPersonalData();
            return open(session);
        });
    }

    void cancel() {
        session = null;
        show(Step.SIGN_IN);
    }

    private State open(Session opened) {
        Application app = getApplication();
        Account.get(app).open(opened);
        state.postValue(current().waiting("Getting your playlists…"));
        FutureTask<Void> first = new FutureTask<>(() -> {
            LibrarySync.run(app);
            return null;
        });
        new Thread(first, "first-sync").start();
        try {
            first.get(PATIENCE, TimeUnit.SECONDS);
        } catch (TimeoutException slow) {
            // The library opens now, and playlists appear when they arrive.
        } catch (ExecutionException failed) {
            SyncWorker.changed(app);
        } catch (InterruptedException closing) {
            Thread.currentThread().interrupt();
        }
        return new State(Step.SIGN_IN, null, null, null, false, true);
    }

    @Override protected void onCleared() {
        worker.shutdown();
    }
}
