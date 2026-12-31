package com.gimmy.player.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.FutureTarget;
import com.gimmy.player.R;
import com.gimmy.player.account.Account;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** The name and photo shown in the sidebar. Both stay in app-private storage. */
public final class Profile {
    static final int MAX_NAME = 40;
    private static final int PHOTO_SIZE = 512;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private Profile() {}

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences("profile", Context.MODE_PRIVATE);
    }

    /** Reads the profile from disk so that later calls on the main thread do not wait for it. */
    static void load(Context context) {
        name(context);
    }

    public static String name(Context context) {
        return preferences(context).getString("name", "");
    }

    static String displayName(Context context) {
        String name = name(context);
        return name.isEmpty() ? "Add your name" : name;
    }

    public static void rename(Context context, String name) {
        preferences(context).edit().putString("name", name).apply();
    }

    static boolean hasPhoto(Context context) {
        return preferences(context).contains("photo");
    }

    /** Copies a smaller version of the picture, so it stays available when the original is deleted. */
    static void savePhoto(Context context, Uri source, Consumer<Boolean> finished) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            // A new name for each photo keeps image caches from showing the previous one.
            File file = new File(app.getFilesDir(), "profile-" + System.currentTimeMillis() + ".jpg");
            FutureTarget<Bitmap> request = Glide.with(app).asBitmap().load(source).centerCrop()
                    .disallowHardwareConfig().diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                    .submit(PHOTO_SIZE, PHOTO_SIZE);
            boolean saved = false;
            try (OutputStream output = new FileOutputStream(file)) {
                saved = request.get().compress(Bitmap.CompressFormat.JPEG, 90, output);
            } catch (IOException | ExecutionException unreadable) {
                // The picker can return a picture whose provider is unavailable.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                Glide.with(app).clear(request);
            }
            if (saved) replacePhoto(app, file.getName());
            else deleteFile(file);
            boolean result = saved;
            new Handler(Looper.getMainLooper()).post(() -> finished.accept(result));
        });
    }

    static void removePhoto(Context context, Runnable finished) {
        Context app = context.getApplicationContext();
        IO.execute(() -> {
            replacePhoto(app, null);
            new Handler(Looper.getMainLooper()).post(finished);
        });
    }

    private static void replacePhoto(Context app, String name) {
        String previous = preferences(app).getString("photo", null);
        preferences(app).edit().putString("photo", name).apply();
        if (previous != null) deleteFile(new File(app.getFilesDir(), previous));
    }

    private static void deleteFile(File file) {
        if (!file.delete() && file.exists()) file.deleteOnExit();
    }

    /** Fills any view that contains the avatar layout, and the name label if it has one. */
    static void bind(View container) {
        Context context = container.getContext();
        TextView label = container.findViewById(R.id.profile_name);
        if (label != null) label.setText(displayName(context));
        TextView state = container.findViewById(R.id.account_state);
        String email = Account.email(context);
        if (state != null) state.setText(email == null ? context.getString(R.string.account_local) : email);
        TextView initial = container.findViewById(R.id.avatar_initial);
        String name = name(context);
        initial.setText(name.isEmpty() ? "G"
                : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.getDefault()));
        ImageView photo = container.findViewById(R.id.avatar_photo);
        String file = preferences(context).getString("photo", null);
        photo.setVisibility(file == null ? View.GONE : View.VISIBLE);
        if (file == null) Glide.with(photo).clear(photo);
        else Glide.with(photo).load(new File(context.getFilesDir(), file)).circleCrop().into(photo);
    }
}
