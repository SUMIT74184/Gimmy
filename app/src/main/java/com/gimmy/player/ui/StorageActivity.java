package com.gimmy.player.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.Formatter;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import com.gimmy.player.R;
import com.gimmy.player.data.Track;
import com.gimmy.player.storage.CompressionWorker;
import com.gimmy.player.storage.StoragePolicy;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class StorageActivity extends AppCompatActivity {
    private static final int[] RATES = {0, 128, 96, 64, 48, 32};
    private static final String[] LABELS = {"Original · keep unchanged", "Premium · 128 kbps",
            "High · 96 kbps", "Balanced · 64 kbps", "Storage Saver · 48 kbps", "Extreme Saver · 32 kbps"};
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final Set<String> selection = new LinkedHashSet<>();
    private List<Track> tracks = Collections.emptyList();
    private SharedPreferences settings;
    private WorkManager work;
    private boolean active;
    private boolean starting;

    static Intent forTrack(Context context, Track track) {
        return new Intent(context, StorageActivity.class).putExtra("track", track.uri);
    }

    @Override protected void onCreate(Bundle state) {
        int theme = Appearance.saved(this);
        getDelegate().setLocalNightMode(switch (theme) {
            case 1 -> AppCompatDelegate.MODE_NIGHT_NO;
            case 2, 3 -> AppCompatDelegate.MODE_NIGHT_YES;
            default -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        });
        if (theme == 3) setTheme(R.style.Theme_Gimmy_Black);
        super.onCreate(state);
        setContentView(R.layout.activity_storage);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        View root = findViewById(R.id.storage_root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        boolean night = (getResources().getConfiguration().uiMode & 48) == 32;
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(!night);
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightNavigationBars(!night);
        settings = getSharedPreferences(CompressionWorker.PREFS, MODE_PRIVATE);
        work = WorkManager.getInstance(this);
        if (state != null && state.getStringArrayList("selection") != null) {
            selection.addAll(state.getStringArrayList("selection"));
        } else if (getIntent().getStringExtra("track") != null) {
            selection.add(getIntent().getStringExtra("track"));
        }
        CompoundButton charging = findViewById(R.id.charging);
        charging.setChecked(settings.getBoolean("charging", false));
        charging.setOnCheckedChangeListener((view, value) -> settings.edit().putBoolean("charging", value).apply());
        findViewById(R.id.storage_back).setOnClickListener(view -> finish());
        findViewById(R.id.quota).setOnClickListener(view -> quotaPicker());
        findViewById(R.id.largest).setOnClickListener(view -> largest());
        findViewById(R.id.duplicates).setOnClickListener(view -> duplicates());
        findViewById(R.id.cleanup).setOnClickListener(view -> cleanup());
        findViewById(R.id.compression_choose).setOnClickListener(view -> choose());
        findViewById(R.id.compression_start).setOnClickListener(view -> profile());
        findViewById(R.id.compression_cancel).setOnClickListener(view -> work.cancelUniqueWork(CompressionWorker.WORK_NAME));
        findViewById(R.id.compression_retry).setOnClickListener(view -> {
            String job = settings.getString("job", null);
            if (!active && !starting && job != null) {
                enqueue(job, settings.getBoolean("lastOpus", true), settings.getInt("lastRate", 64));
            }
        });

        LibraryViewModel library = new ViewModelProvider(this).get(LibraryViewModel.class);
        library.visible.observe(this, result -> {
            tracks = result;
            selectionText();
            dashboard();
        });
        work.getWorkInfosForUniqueWorkLiveData(CompressionWorker.WORK_NAME).observe(this, values -> {
            String operationId = settings.getString("operation", "");
            WorkInfo current = null;
            for (WorkInfo value : values) {
                if (value.getId().toString().equals(operationId)) current = value;
            }
            renderWork(current);
        });
        selectionText();
        dashboard();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArrayList("selection", new ArrayList<>(selection));
    }

    private String bytes(long value) {
        return Formatter.formatShortFileSize(this, Math.max(0, value));
    }

    private void dashboard() {
        Context app = getApplicationContext();
        IO.execute(() -> {
            long used = CompressionWorker.used(app);
            long quota = CompressionWorker.quota(app);
            long free = app.getFilesDir().getUsableSpace();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                ((TextView) findViewById(R.id.storage_summary)).setText(bytes(used)
                        + " used by optimized copies\n"
                        + (quota == Long.MAX_VALUE ? "Unlimited quota" : bytes(quota) + " quota")
                        + " · " + bytes(free) + " free on device");
                LinearProgressIndicator bar = findViewById(R.id.quota_progress);
                bar.setVisibility(quota == Long.MAX_VALUE ? View.GONE : View.VISIBLE);
                bar.setProgress((int) Math.min(100, 100.0 * used / quota));
            });
        });
    }

    private void quotaPicker() {
        long[] choices = {1, 2, 5, 10};
        new MaterialAlertDialogBuilder(this).setTitle("Optimized copy quota")
                .setItems(new String[]{"1 GB", "2 GB", "5 GB", "10 GB", "Custom", "Unlimited"}, (dialog, choice) -> {
                    if (choice < 4) setQuota(choices[choice] * StoragePolicy.GB);
                    else if (choice == 5) setQuota(Long.MAX_VALUE);
                    else {
                        var custom = new MaterialAlertDialogBuilder(this).setTitle("Custom quota")
                                .setView(R.layout.dialog_input).setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton("Save", null).show();
                        EditText input = java.util.Objects.requireNonNull(custom.findViewById(R.id.input));
                        input.setHint("Limit in GB");
                        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
                        custom.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                            try {
                                long limit = new java.math.BigDecimal(input.getText().toString())
                                        .multiply(java.math.BigDecimal.valueOf(StoragePolicy.GB)).longValueExact();
                                if (limit <= 0) throw new NumberFormatException();
                                setQuota(limit);
                                custom.dismiss();
                            } catch (IllegalArgumentException | ArithmeticException invalid) {
                                input.setError("Enter a positive quota in GB");
                            }
                        });
                    }
                }).show();
    }

    private void setQuota(long quota) {
        settings.edit().putLong("quota", quota).apply();
        dashboard();
    }

    private List<Track> selected() {
        List<Track> result = new ArrayList<>();
        for (Track track : tracks) if (selection.contains(track.uri)
                && !CompressionWorker.managed(this, track.uri)) result.add(track);
        return result;
    }

    private void selectionText() {
        int count = selected().size();
        ((TextView) findViewById(R.id.compression_selection)).setText(
                getResources().getQuantityString(R.plurals.track_count, count, count) + " selected");
        findViewById(R.id.compression_start).setEnabled(count > 0 && !active && !starting);
    }

    private void choose() {
        List<Track> eligible = new ArrayList<>();
        for (Track track : tracks) if (!CompressionWorker.managed(this, track.uri)) eligible.add(track);
        if (eligible.isEmpty()) {
            details("Choose tracks", "Import or scan your library first.");
            return;
        }
        String[] names = eligible.stream().map(track -> track.title + " · " + bytes(track.size)).toArray(String[]::new);
        boolean[] checked = new boolean[names.length];
        Set<String> pending = new LinkedHashSet<>(selection);
        for (int i = 0; i < names.length; i++) checked[i] = pending.contains(eligible.get(i).uri);
        new MaterialAlertDialogBuilder(this).setTitle("Choose tracks")
                .setMultiChoiceItems(names, checked, (dialog, index, value) -> {
                    String uri = eligible.get(index).uri;
                    if (value) pending.add(uri);
                    else pending.remove(uri);
                }).setNegativeButton(android.R.string.cancel, null).setPositiveButton("Use selection", (d, w) -> {
                    selection.clear();
                    selection.addAll(pending);
                    selectionText();
                }).show();
    }

    private void profile() {
        new MaterialAlertDialogBuilder(this).setTitle("Compression quality").setItems(LABELS, (dialog, index) -> {
            if (index == 0) return;
            int rate = RATES[index];
            new MaterialAlertDialogBuilder(this).setTitle("Audio codec")
                    .setItems(new String[]{"Opus", "AAC"}, (picker, codec) -> preview(codec == 0, rate))
                    .show();
        }).show();
    }

    private void preview(boolean opus, int rate) {
        if (!CompressionWorker.supported(opus, rate)) {
            details("Encoder unavailable", opus
                    ? "Try AAC or a different quality. Opus needs Android 10 and a compatible encoder."
                    : "This device has no compatible AAC encoder for this quality.");
            return;
        }
        List<Track> items = selected();
        long total = 0;
        long savings = 0;
        long estimates = 0;
        int unknown = 0;
        for (Track item : items) {
            long estimate = StoragePolicy.estimatedBytes(item.duration, rate);
            if (estimate == 0 || item.size <= 0) {
                unknown++;
            } else if (estimate < item.size) {
                total += item.size;
                estimates += estimate;
                savings += item.size - estimate;
            }
        }
        String preview = "Estimated space for smaller copies: " + bytes(estimates)
                + "\nEstimated savings if you use the copies: " + bytes(savings)
                + " of " + bytes(total) + "\nOriginal files are kept.";
        if (unknown != 0) preview += "\n" + unknown + " tracks have incomplete size or duration information.";
        new MaterialAlertDialogBuilder(this).setTitle("Create " + (opus ? "Opus" : "AAC") + " copies")
                .setMessage(preview).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Start", (d, w) -> prepare(items, opus, rate)).show();
    }

    private void prepare(List<Track> items, boolean opus, int rate) {
        if (active || starting || items.isEmpty()) return;
        starting = true;
        selectionText();
        File directory = getFilesDir();
        String job = UUID.randomUUID().toString();
        IO.execute(() -> {
            try {
                JSONArray payload = new JSONArray();
                for (Track track : items) {
                    payload.put(new JSONObject().put("uri", track.uri).put("title", track.title)
                            .put("artist", track.artist).put("album", track.album).put("genre", track.genre)
                            .put("duration", track.duration).put("size", track.size));
                }
                Files.write(new File(directory, "compression-" + job + ".json").toPath(),
                        payload.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception error) {
                runOnUiThread(() -> {
                    starting = false;
                    selectionText();
                    if (!isDestroyed()) details("Could not queue compression", "Check available storage and try again.");
                });
                return;
            }
            runOnUiThread(() -> enqueue(job, opus, rate));
        });
    }

    private void enqueue(String job, boolean opus, int rate) {
        boolean charging = settings.getBoolean("charging", false);
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(CompressionWorker.class)
                .setConstraints(new Constraints.Builder().setRequiresCharging(charging).build())
                .setInputData(new Data.Builder().putString("job", job).putBoolean("opus", opus)
                        .putInt("kbps", rate).build()).build();
        settings.edit().putString("job", job).putString("operation", request.getId().toString())
                .putBoolean("lastOpus", opus).putInt("lastRate", rate).apply();
        starting = false;
        active = true;
        selectionText();
        work.enqueueUniqueWork(CompressionWorker.WORK_NAME, ExistingWorkPolicy.KEEP, request);
    }

    private void renderWork(WorkInfo info) {
        active = info != null && !info.getState().isFinished();
        findViewById(R.id.compression_cancel).setVisibility(active ? View.VISIBLE : View.GONE);
        findViewById(R.id.compression_retry).setVisibility(info != null
                && (info.getState() == WorkInfo.State.FAILED || info.getState() == WorkInfo.State.CANCELLED)
                ? View.VISIBLE : View.GONE);
        LinearProgressIndicator bar = findViewById(R.id.compression_progress);
        bar.setVisibility(active ? View.VISIBLE : View.GONE);
        selectionText();
        if (info == null) return;
        String label;
        if (info.getState() == WorkInfo.State.RUNNING) {
            Data step = info.getProgress();
            int count = step.getInt("count", 1);
            int index = step.getInt("index", 0);
            int percent = step.getInt("percent", 0);
            bar.setProgress((100 * index + percent) / Math.max(1, count));
            label = "Track " + (index + 1) + " of " + count + " · " + percent + "%";
        } else if (active) {
            label = "Queued for compression";
        } else if (info.getState() == WorkInfo.State.CANCELLED) {
            label = "Compression cancelled.";
        } else {
            Data output = info.getOutputData();
            String error = output.getString("error");
            label = output.getInt("done", 0) + " copies created · "
                    + output.getInt("skipped", 0) + " skipped · " + output.getInt("failed", 0) + " failed"
                    + (error == null || error.isEmpty() ? "" : "\n" + error);
        }
        ((TextView) findViewById(R.id.compression_status)).setText(label);
        if (!active) dashboard();
    }

    private void largest() {
        List<Track> sorted = new ArrayList<>(tracks);
        sorted.sort(Comparator.comparingLong((Track track) -> track.size).reversed());
        List<String> lines = new ArrayList<>();
        for (Track track : sorted) {
            if (track.size <= 0 || lines.size() == 30) break;
            lines.add(track.title + " · " + bytes(track.size));
        }
        details("Largest tracks", lines.isEmpty() ? "No track sizes are available." : String.join("\n\n", lines));
    }

    private void cleanup() {
        List<Track> copies = new ArrayList<>();
        for (Track track : tracks) if (CompressionWorker.managed(this, track.uri)) copies.add(track);
        if (copies.isEmpty()) {
            details("Optimized copies", "There are no optimized copies to remove.");
            return;
        }
        String[] names = copies.stream().map(track -> track.title + " · " + bytes(track.size)).toArray(String[]::new);
        new MaterialAlertDialogBuilder(this).setTitle("Optimized copies").setItems(names, (d, index) ->
                new MaterialAlertDialogBuilder(this).setTitle("Remove optimized copy?")
                        .setMessage(names[index]).setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Remove", (confirm, which) -> IO.execute(() -> {
                            try {
                                CompressionWorker.remove(getApplicationContext(), copies.get(index));
                                runOnUiThread(this::dashboard);
                            } catch (Exception failed) {
                                runOnUiThread(() -> details("Could not remove copy", "The file may be in use."));
                            }
                        })).show()).show();
    }

    private void duplicates() {
        View button = findViewById(R.id.duplicates);
        button.setEnabled(false);
        List<Track> candidates = new ArrayList<>(tracks);
        IO.execute(() -> {
            Map<Long, List<Track>> bySize = new HashMap<>();
            Map<String, List<String>> matches = new HashMap<>();
            int unreadable = 0;
            for (Track track : candidates) {
                if (track.size > 0) bySize.computeIfAbsent(track.size, ignored -> new ArrayList<>()).add(track);
            }
            byte[] buffer = new byte[64 * 1024];
            for (List<Track> group : bySize.values()) {
                if (group.size() < 2) continue;
                for (Track track : group) {
                    try (InputStream input = getContentResolver().openInputStream(Uri.parse(track.uri))) {
                        if (input == null) { unreadable++; continue; }
                        MessageDigest digest = MessageDigest.getInstance("SHA-256");
                        int size;
                        while ((size = input.read(buffer)) != -1) digest.update(buffer, 0, size);
                        String hash = android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP);
                        matches.computeIfAbsent(hash, ignored -> new ArrayList<>())
                                .add(track.title + (track.folder.isEmpty() ? "" : " · " + track.folder));
                    } catch (Exception ignored) {
                        unreadable++;
                    }
                }
            }
            List<String> groups = new ArrayList<>();
            for (List<String> names : matches.values()) if (names.size() > 1) groups.add(String.join("\n", names));
            String results = groups.isEmpty() ? "No identical files found among tracks with a known size."
                    : String.join("\n\n", groups);
            String message = results + (unreadable == 0 ? "" : "\n\nUnreadable files: " + unreadable);
            runOnUiThread(() -> {
                button.setEnabled(true);
                details("Identical files", message);
            });
        });
    }

    private void details(String title, String message) {
        if (!isDestroyed() && !isFinishing()) new MaterialAlertDialogBuilder(this).setTitle(title)
                .setMessage(message).setPositiveButton(android.R.string.ok, null).show();
    }
}
