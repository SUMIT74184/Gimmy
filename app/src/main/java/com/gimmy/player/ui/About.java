package com.gimmy.player.ui;

import android.app.Activity;
import android.content.pm.PackageManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

final class About {
    private About() {}

    static String version(Activity activity) {
        try {
            return "Version " + activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static void show(Activity activity) {
        new MaterialAlertDialogBuilder(activity).setTitle("Gimmy")
                .setMessage(version(activity) + "\n\nA player for music you own or have permission to use.\n\n"
                        + "Built with AndroidX Media3 and Room, Material Components, and Glide.")
                .setNeutralButton("Licences", (dialog, which) -> licences(activity))
                .setPositiveButton(android.R.string.ok, null).show();
    }

    static void licences(Activity activity) {
        String[] names = {"AndroidX, Material Components, Material Icons and Guava · Apache 2.0",
                "Glide and bundled components"};
        new MaterialAlertDialogBuilder(activity).setTitle("Open-source licences").setItems(names, (d, index) -> {
            String file = index == 0 ? "Apache-2.0.txt" : "Glide.txt";
            CompletableFuture.supplyAsync(() -> {
                try (BufferedReader source = new BufferedReader(new InputStreamReader(
                        activity.getAssets().open("notices/" + file), StandardCharsets.UTF_8))) {
                    return source.lines().collect(Collectors.joining("\n"));
                } catch (IOException unavailable) {
                    return "Licence text unavailable.";
                }
            }).thenAccept(text -> activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) new MaterialAlertDialogBuilder(activity)
                        .setTitle(names[index]).setMessage(text).setPositiveButton("Close", null).show();
            }));
        }).show();
    }
}
