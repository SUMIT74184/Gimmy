package com.gimmy.player.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import com.gimmy.player.R;
import com.gimmy.player.account.Account;
import com.gimmy.player.data.LibraryRepository;
import com.gimmy.player.sync.SyncWorker;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import java.util.Objects;

public final class ManageAccountActivity extends ScreenActivity {
    private final ActivityResultLauncher<PickVisualMediaRequest> photo = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), picture -> {
                if (picture != null) Profile.savePhoto(this, picture, saved -> {
                    if (isDestroyed()) return;
                    render();
                    if (!saved) message("That picture could not be read. Try another one.");
                });
            });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        show(R.layout.screen_manage_account);
        render();
        boolean signedIn = Account.signedIn(this);
        row(R.id.manage_history, R.drawable.ic_refresh, R.string.clear_history,
                "Resets recently played, most played and play counts.", () -> confirm("Clear listening history?",
                        "Recently played, most played and play counts start again from zero"
                                + (signedIn ? " on all your phones." : "."), "Clear", () -> {
                            LibraryRepository.get(this).clearHistory();
                            message("Listening history cleared.");
                        }));
        if (signedIn) accountRows();
        else row(R.id.manage_delete, R.drawable.ic_account, R.string.delete_account,
                "Removes your name, photo, favourites, playlists and history.", () -> confirm("Delete account data?",
                        "This removes your name, photo, favourites, playlists and listening history from this device. "
                                + "It can’t be undone.\n\nYour music, optimized copies and settings stay.", "Delete", () -> {
                            LibraryRepository.get(this).clearPersonalData();
                            Profile.rename(this, "");
                            Profile.removePhoto(this, this::renderIfOpen);
                            message("Account data deleted.");
                        }));
        ((TextView) findViewById(R.id.manage_delete).findViewById(R.id.row_title)).setTextColor(
                MaterialColors.getColor(findViewById(R.id.manage_delete), androidx.appcompat.R.attr.colorError));
    }

    private void accountRows() {
        ManageAccountViewModel model = new ViewModelProvider(this).get(ManageAccountViewModel.class);
        row(R.id.manage_sign_out, R.drawable.ic_sign_out, R.string.sign_out,
                "Your playlists come back when you sign in again.", () -> confirm("Sign out?",
                        "Your favourites, playlists and history are saved in your account and leave this phone. "
                                + "Your music stays here.", "Sign out", () -> model.signOut(false)));
        findViewById(R.id.manage_sign_out).setVisibility(View.VISIBLE);
        row(R.id.manage_delete, R.drawable.ic_account, R.string.delete_account_online,
                "Deletes your account and everything saved in it.", () -> confirm("Delete your account?",
                        "This deletes your account, name, photo, favourites, playlists and listening history, online and "
                                + "on this phone. It can’t be undone.\n\nYour music, optimized copies and settings stay "
                                + "on this phone.", "Delete", model::deleteAccount));
        model.state().observe(this, state -> {
            Loading.show(this, state.waiting());
            if (state.signedOut()) {
                startActivity(new Intent(this, SignInActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            } else if (state.problem() != null) {
                message(state.problem());
                model.shown();
            } else if (state.unsaved() != null) {
                confirm("Sign out without saving?", state.unsaved() + "\n\nChanges you made since the last sync will be lost.",
                        "Sign out", () -> model.signOut(true));
                model.shown();
            }
        });
    }

    private void render() {
        Profile.bind(findViewById(R.id.screen_root));
        row(R.id.manage_name, R.drawable.ic_edit, R.string.edit_name, Profile.displayName(this), this::editName);
        row(R.id.manage_photo, R.drawable.ic_account, R.string.change_photo, null,
                () -> photo.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        row(R.id.manage_remove_photo, R.drawable.ic_disc, R.string.remove_photo, null,
                () -> Profile.removePhoto(this, this::renderIfOpen));
        findViewById(R.id.manage_remove_photo).setVisibility(Profile.hasPhoto(this) ? View.VISIBLE : View.GONE);
    }

    private void renderIfOpen() {
        if (!isDestroyed()) render();
    }

    private void editName() {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.edit_name)
                .setView(R.layout.dialog_input).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Save", (saved, which) -> {
                    EditText name = Objects.requireNonNull(((AlertDialog) saved).findViewById(R.id.input));
                    Profile.rename(this, name.getText().toString().trim());
                    SyncWorker.changed(this);
                    render();
                }).show();
        EditText name = Objects.requireNonNull(dialog.findViewById(R.id.input));
        name.setHint("Your name");
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Profile.MAX_NAME)});
        name.setText(Profile.name(this));
        name.setSelection(name.length());
    }

    private void confirm(String title, String detail, String action, Runnable confirmed) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(action, (dialog, which) -> confirmed.run()).show();
    }

    private void message(String text) {
        Snackbar.make(findViewById(R.id.screen_root), text, Snackbar.LENGTH_LONG).show();
    }
}
