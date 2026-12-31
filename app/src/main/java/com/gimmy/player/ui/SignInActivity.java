package com.gimmy.player.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.util.UnstableApi;
import com.gimmy.player.R;
import com.gimmy.player.account.Account;
import com.gimmy.player.ui.SignInViewModel.State;
import com.gimmy.player.ui.SignInViewModel.Step;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Sign in, create an account or choose a new password. Links from Google and from emails also open here. */
@OptIn(markerClass = UnstableApi.class)
public final class SignInActivity extends ScreenActivity {
    private static final int MIN_PASSWORD = 8;
    private SignInViewModel model;
    private EditText name, email, password;
    private boolean asking;
    private Step shown;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (!Account.needsSignIn(this)) {
            openLibrary();
            return;
        }
        setContentView(R.layout.activity_sign_in);
        View root = findViewById(R.id.sign_in_root);
        View scroll = findViewById(R.id.sign_in_scroll);
        Appearance.edgeToEdge(getWindow(), root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            scroll.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        model = new ViewModelProvider(this).get(SignInViewModel.class);
        name = findViewById(R.id.sign_in_name);
        email = findViewById(R.id.sign_in_email);
        password = findViewById(R.id.sign_in_password);
        ViewCompat.setAccessibilityHeading(findViewById(R.id.sign_in_title), true);
        findViewById(R.id.sign_in_google).setOnClickListener(view -> model.google());
        findViewById(R.id.sign_in_go).setOnClickListener(view -> go());
        findViewById(R.id.sign_in_forgot).setOnClickListener(view -> model.show(Step.FORGOT));
        findViewById(R.id.sign_in_switch).setOnClickListener(view ->
                model.show(step() == Step.SIGN_IN ? Step.SIGN_UP : Step.SIGN_IN));
        View reveal = findViewById(R.id.sign_in_show_password);
        reveal.setOnClickListener(view -> {
            boolean show = !view.isActivated();
            view.setActivated(show);
            view.setContentDescription(getString(show ? R.string.hide_password : R.string.show_password));
            int cursor = password.getSelectionEnd();
            password.setTransformationMethod(show ? HideReturnsTransformationMethod.getInstance()
                    : PasswordTransformationMethod.getInstance());
            password.setSelection(cursor);
        });
        TextView.OnEditorActionListener done = (view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            go();
            return true;
        };
        email.setOnEditorActionListener(done);
        password.setOnEditorActionListener(done);
        OnBackPressedCallback back = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { model.show(Step.SIGN_IN); }
        };
        getOnBackPressedDispatcher().addCallback(this, back);
        model.state().observe(this, state -> {
            back.setEnabled(state.step() != Step.SIGN_IN);
            render(state);
        });
        model.browser().observe(this, address -> {
            if (address == null) return;
            model.browserOpened();
            openBrowser(address);
        });
        // A link is handled once, not again after rotating or reopening from the recent apps list.
        if (saved == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) follow(getIntent());
    }

    @Override protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        if (model != null) follow(intent);
    }

    private void follow(Intent intent) {
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) model.returned(intent.getData());
    }

    private Step step() {
        return java.util.Objects.requireNonNull(model.state().getValue()).step();
    }

    /** Opens a browser tab inside the app where the browser supports it. Google blocks sign-in from web views. */
    private void openBrowser(String address) {
        Bundle tab = new Bundle();
        tab.putBinder("android.support.customtabs.extra.SESSION", null);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address)).putExtras(tab));
        } catch (ActivityNotFoundException none) {
            model.problem("Google sign-in needs a web browser. Install one, or use your email.");
        }
    }

    private void go() {
        Step step = step();
        if (step == Step.CHECK_EMAIL) {
            model.sendAgain();
            return;
        }
        String typedName = name.getText().toString().trim();
        String address = email.getText().toString().trim();
        String secret = password.getText().toString();
        boolean choosing = step == Step.SIGN_UP || step == Step.NEW_PASSWORD;
        if (step == Step.SIGN_UP && typedName.isEmpty()) reject(name, "Enter your name.");
        else if (step != Step.NEW_PASSWORD && !Patterns.EMAIL_ADDRESS.matcher(address).matches())
            reject(email, "Enter a full email address, like name@example.com.");
        else if (step != Step.FORGOT && secret.isEmpty()) reject(password, "Enter your password.");
        else if (choosing && secret.length() < MIN_PASSWORD)
            reject(password, "Use at least " + MIN_PASSWORD + " characters for your password.");
        else {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(password.getWindowToken(), 0);
            switch (step) {
                case SIGN_UP -> model.signUp(typedName, address, secret);
                case FORGOT -> model.sendReset(address);
                case NEW_PASSWORD -> model.changePassword(secret);
                default -> model.signIn(address, secret);
            }
        }
    }

    private void reject(EditText field, String reason) {
        model.problem(reason);
        field.requestFocus();
    }

    private void render(State state) {
        if (state.finished()) {
            openLibrary();
            return;
        }
        Step step = state.step();
        // A password typed for one purpose should not be waiting in the box for another.
        if (shown != null && shown != step) password.setText("");
        shown = step;
        TextView title = findViewById(R.id.sign_in_title);
        title.setText(switch (step) {
            case SIGN_IN -> "Welcome to Gimmy";
            case SIGN_UP -> "Create your account";
            case FORGOT -> "Forgot your password?";
            case CHECK_EMAIL -> "Check your email";
            case NEW_PASSWORD -> "Choose a new password";
        });
        ((TextView) findViewById(R.id.sign_in_detail)).setText(state.notice() != null ? state.notice() : switch (step) {
            case SIGN_IN -> "Sign in to keep your playlists and favourites on every phone you use.";
            case SIGN_UP -> "Your playlists and favourites are saved to your account. Your music stays on your phone.";
            case FORGOT -> "Enter your email and we’ll send you a link to choose a new one.";
            case CHECK_EMAIL -> "";
            case NEW_PASSWORD -> "Use at least " + MIN_PASSWORD + " characters.";
        });
        boolean start = step == Step.SIGN_IN || step == Step.SIGN_UP;
        show(R.id.sign_in_google_group, start);
        show(R.id.sign_in_name, step == Step.SIGN_UP);
        show(R.id.sign_in_email, start || step == Step.FORGOT);
        show(R.id.sign_in_password_group, start || step == Step.NEW_PASSWORD);
        show(R.id.sign_in_forgot, step == Step.SIGN_IN);
        email.setImeOptions(step == Step.FORGOT ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_NEXT);
        password.setAutofillHints(step == Step.SIGN_IN ? View.AUTOFILL_HINT_PASSWORD : "newPassword");
        ((TextView) findViewById(R.id.sign_in_go)).setText(switch (step) {
            case SIGN_IN -> "Sign in";
            case SIGN_UP -> "Create account";
            case FORGOT -> "Send link";
            case CHECK_EMAIL -> "Send again";
            case NEW_PASSWORD -> "Save password";
        });
        ((TextView) findViewById(R.id.sign_in_switch)).setText(step == Step.SIGN_IN ? "Create account" : "Back to sign in");
        TextView problem = findViewById(R.id.sign_in_problem);
        problem.setText(state.problem());
        problem.setVisibility(state.problem() == null ? View.GONE : View.VISIBLE);
        Loading.show(this, state.waiting());
        if (state.otherLibrary()) askAboutLibrary();
    }

    private void askAboutLibrary() {
        if (asking) return;
        asking = true;
        new MaterialAlertDialogBuilder(this).setTitle("Keep this phone’s playlists?")
                .setMessage("This phone has playlists, favourites and history from another account. "
                        + "You can add them to this account or remove them from this phone.")
                .setNegativeButton("Remove", (dialog, which) -> model.useLibrary(false))
                .setPositiveButton("Add", (dialog, which) -> model.useLibrary(true))
                .setOnCancelListener(dialog -> model.cancel())
                .setOnDismissListener(dialog -> asking = false).show();
    }

    private void show(int id, boolean visible) {
        findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void openLibrary() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }
}
