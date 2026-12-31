package com.gimmy.player.ui;

import android.Manifest;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.gimmy.player.R;
import com.gimmy.player.data.LibraryDatabase.Playlist;
import com.gimmy.player.data.Track;
import com.gimmy.player.playback.PlaybackService;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;

@UnstableApi
public final class MainActivity extends AppCompatActivity {
    private LibraryViewModel library;
    private TracksAdapter tracks;
    private int page = R.id.nav_home;
    private long playlistId;
    private String playlistName = "";
    private String group = "";
    private String groupValue = "";
    private EditText search;
    private ListenableFuture<MediaController> connection;
    private MediaController player;
    private AlertDialog nowPlaying;
    private View playerPanel;
    private Uri displayedArt;
    private boolean scrubbing;
    private int queueRevision;
    private final java.util.concurrent.ExecutorService preparation =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    @Override protected void onDestroy() {
        preparation.shutdownNow();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", page);
        state.putLong("playlist", playlistId);
        state.putString("playlist_name", playlistName);
        state.putString("group", group);
        state.putString("group_value", groupValue);
    }
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable progress = new Runnable() {
        @Override public void run() {
            updateProgress();
            if (player != null && player.isPlaying() && playerPanel != null) handler.postDelayed(this, 500);
        }
    };
    private final Player.Listener playerListener = new Player.Listener() {
        @Override public void onEvents(Player player, Player.Events events) {
            renderPlayer();
        }

        @Override public void onPlayerError(PlaybackException error) {
            message("This track could not be played. Check file access or skip to the next track.");
        }
    };
    private final ActivityResultLauncher<String> musicAccess = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                library.repository.scan(granted);
                renderLibrary(tracks.getCurrentList());
            });
    private final ActivityResultLauncher<String[]> files = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(),
            result -> library.repository.importDocuments(result, false));
    private final ActivityResultLauncher<Uri> folder = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), result -> {
                if (result != null) library.repository.importDocuments(Collections.singletonList(result), true);
            });

    @Override protected void onCreate(Bundle savedInstanceState) {
        int theme = Appearance.saved(this);
        getDelegate().setLocalNightMode(switch (theme) {
            case 1 -> AppCompatDelegate.MODE_NIGHT_NO;
            case 2, 3 -> AppCompatDelegate.MODE_NIGHT_YES;
            default -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        });
        setTheme(theme == 3 ? R.style.Theme_Gimmy_Black : R.style.Theme_Gimmy);
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);
        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int bottom = Math.max(safe.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
            view.setPadding(safe.left, safe.top, safe.right, bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        boolean night = (getResources().getConfiguration().uiMode & 48) == 32;
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(!night);
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightNavigationBars(!night);

        library = new ViewModelProvider(this).get(LibraryViewModel.class);
        tracks = new TracksAdapter(this::playFrom, this::trackOptions);
        RecyclerView list = findViewById(R.id.tracks);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(tracks);
        search = findViewById(R.id.search);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { select(); }
            @Override public void afterTextChanged(android.text.Editable value) {}
        });
        findViewById(R.id.import_music).setOnClickListener(view -> importMusic());
        findViewById(R.id.options).setOnClickListener(view -> showOptions());
        findViewById(R.id.browse).setOnClickListener(view -> {
            if (page == R.id.nav_playlists) choosePlaylist();
            else browse();
        });
        findViewById(R.id.play_all).setOnClickListener(view -> playFrom(0));
        findViewById(R.id.mini_title).setOnClickListener(view -> showPlayer());
        findViewById(R.id.mini_art).setOnClickListener(view -> showPlayer());
        findViewById(R.id.mini_play).setOnClickListener(view -> toggle());
        findViewById(R.id.mini_next).setOnClickListener(view -> {
            if (player != null) player.seekToNextMediaItem();
        });
        BottomNavigationView navigation = findViewById(R.id.navigation);
        navigation.setOnItemSelectedListener(item -> {
            page = item.getItemId();
            group = "";
            groupValue = "";
            if (page != R.id.nav_search) {
                getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(), 0);
                search.clearFocus();
            }
            select();
            return true;
        });
        if (savedInstanceState != null) {
            navigation.setSelectedItemId(savedInstanceState.getInt("page", R.id.nav_library));
            playlistId = savedInstanceState.getLong("playlist");
            playlistName = savedInstanceState.getString("playlist_name", "");
            group = savedInstanceState.getString("group", "");
            groupValue = savedInstanceState.getString("group_value", "");
        }
        library.visible.observe(this, items -> {
            List<Track> displayed = page == R.id.nav_playlists && playlistId == 0
                    ? Collections.emptyList() : items;
            tracks.submitList(displayed);
            renderLibrary(displayed);
        });
        library.playlists.observe(this, items -> {
            if (playlistId != 0 && items.stream().noneMatch(item -> item.id == playlistId)) {
                playlistId = 0;
                playlistName = "";
                if (page == R.id.nav_playlists) select();
            }
        });
        library.repository.status.observe(this, status -> {
            if (status != null) message(status);
        });
        select();
    }

    @Override protected void onStart() {
        super.onStart();
        library.repository.scan(hasMusicAccess());
        SessionToken token = new SessionToken(this, new ComponentName(this, PlaybackService.class));
        ListenableFuture<MediaController> pending = new MediaController.Builder(this, token).buildAsync();
        connection = pending;
        pending.addListener(() -> {
            if (connection != pending) return;
            try {
                player = pending.get();
                player.addListener(playerListener);
                renderPlayer();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException failed) {
                message("Could not connect to playback.");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @Override protected void onStop() {
        queueRevision++;
        if (nowPlaying != null) nowPlaying.dismiss();
        handler.removeCallbacks(progress);
        if (player != null) player.removeListener(playerListener);
        if (connection != null) MediaController.releaseFuture(connection);
        connection = null;
        player = null;
        super.onStop();
    }

    private void select() {
        search.setVisibility(page == R.id.nav_search ? View.VISIBLE : View.GONE);
        library.select(page == R.id.nav_search ? search.getText().toString() : "", page == R.id.nav_home ? "Recently played" : group, groupValue,
                page == R.id.nav_playlists ? playlistId : 0, page == R.id.nav_favourites);
        renderLibrary(Collections.emptyList());
    }

    private void renderLibrary(List<Track> items) {
        String title = "Your library";
        String empty = hasMusicAccess() ? "No songs here yet." : "Find music on this device or import your own files.";
        TextView action = findViewById(R.id.empty_action);
        action.setVisibility(View.VISIBLE);
        action.setText(hasMusicAccess() ? "Import music" : "Find device music");
        action.setOnClickListener(view -> {
            if (hasMusicAccess()) importMusic();
            else musicAccess.launch(permission());
        });
        if (page == R.id.nav_home) {
            title = "Recently played";
            empty = "Listen to a track and you’ll find it here.";
            action.setText("Open library");
            action.setOnClickListener(v -> ((BottomNavigationView)findViewById(R.id.navigation))
                    .setSelectedItemId(R.id.nav_library));
        } else if (page == R.id.nav_search) {
            title = "Search";
            empty = search.getText().length() == 0 ? "Search your music collection." : "No tracks match your search.";
            action.setVisibility(View.GONE);
        } else if (page == R.id.nav_playlists) {
            title = playlistId == 0 ? "Playlists" : playlistName;
            empty = playlistId == 0 ? "Choose or create a playlist." : "Add songs from the track options in your library.";
            action.setText("Playlists");
            action.setOnClickListener(view -> choosePlaylist());
        } else if (page == R.id.nav_favourites) {
            title = "Favourites";
            empty = "Save favourites from the track options in your library.";
            action.setVisibility(View.GONE);
        }
        TextView heading = findViewById(R.id.heading);
        heading.setText(title);
        ViewCompat.setAccessibilityHeading(heading, true);
        ((TextView) findViewById(R.id.count)).setText((groupValue.isEmpty() ? "" : groupValue + " · ")
                + getResources().getQuantityString(R.plurals.track_count, items.size(), items.size()));
        TextView browse = findViewById(R.id.browse);
        browse.setText(page == R.id.nav_playlists ? "Choose" : "Browse");
        browse.setVisibility(page == R.id.nav_library || page == R.id.nav_playlists ? View.VISIBLE : View.GONE);
        findViewById(R.id.play_all).setEnabled(!items.isEmpty());
        findViewById(R.id.empty).setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.empty_text)).setText(empty);
    }

    private String permission() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean hasMusicAccess() {
        return ContextCompat.checkSelfPermission(this, permission()) == PackageManager.PERMISSION_GRANTED;
    }

    private void importMusic() {
        new MaterialAlertDialogBuilder(this).setTitle("Import music")
                .setItems(new String[]{"Choose audio files", "Choose a folder"}, (dialog, which) -> {
                    if (which == 0) files.launch(new String[]{"audio/*", "application/ogg", "application/octet-stream"});
                    else folder.launch(null);
                }).show();
    }

    private void browse() {
        String[] fields = {"All songs", "Artist", "Album", "Genre", "Folder", "Recently played", "Most played"};
        new MaterialAlertDialogBuilder(this).setTitle("Browse library").setItems(fields, (dialog, choice) -> {
            if (choice == 0) {
                group = "";
                groupValue = "";
                select();
                return;
            }
            String field = fields[choice];
            if (LibraryViewModel.usesHistory(field)) {
                group = field;
                groupValue = field;
                select();
                return;
            }
            List<Track> device = library.repository.scanned.getValue();
            List<Track> imports = library.importedTracks();
            preparation.execute(() -> {
                TreeSet<String> values = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                if (device != null) for (Track track : device) values.add(LibraryViewModel.field(track, field));
                for (Track track : imports) values.add(LibraryViewModel.field(track, field));
                values.remove("");
                String[] choices = values.toArray(new String[0]);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !getLifecycle().getCurrentState()
                            .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return;
                    if (choices.length == 0) { message("No entries for " + field); return; }
                    new MaterialAlertDialogBuilder(this).setTitle(field).setItems(choices, (picker, index) -> {
                        group = field;
                        groupValue = choices[index];
                        select();
                    }).show();
                });
            });
        }).show();
    }

    private void showOptions() {
        String[] options = {"Refresh device library", "Appearance", "Storage & compression", "About Gimmy"};
        new MaterialAlertDialogBuilder(this).setTitle("Options").setItems(options, (dialog, index) -> {
            if (index == 0) {
                if (hasMusicAccess()) library.repository.scan(true);
                else musicAccess.launch(permission());
            } else if (index == 1) {
                new MaterialAlertDialogBuilder(this).setTitle("Appearance")
                        .setSingleChoiceItems(new String[]{"System", "Light", "Dark", "AMOLED black"},
                                Appearance.saved(this), (picker, theme) -> {
                                    getSharedPreferences("appearance", MODE_PRIVATE).edit().putInt("theme", theme).apply();
                                    picker.dismiss();
                                    recreate();
                                }).show();

            } else if (index == 2) {
                startActivity(new android.content.Intent(this,StorageActivity.class));
            } else {
                new MaterialAlertDialogBuilder(this).setTitle("Gimmy")
                        .setMessage("An offline player for music you own or have permission to use.\n\n"
                                + "Built with AndroidX Media3 and Room, Material Components, and Glide.")
                        .setNeutralButton("Licences", (d, w) -> showLicences())
                        .setPositiveButton(android.R.string.ok, null).show();
            }
        }).show();
    }

    private List<Playlist> playlists() {
        List<Playlist> items = library.playlists.getValue();
        return items == null ? Collections.emptyList() : items;
    }

    private void showLicences() {
        String[] names = {"AndroidX, Material Components and Guava · Apache 2.0", "Glide and bundled components"};
        new MaterialAlertDialogBuilder(this).setTitle("Open-source licences").setItems(names, (d, index) -> {
            String file = index == 0 ? "Apache-2.0.txt" : "Glide.txt";
            java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try (java.io.BufferedReader source = new java.io.BufferedReader(new java.io.InputStreamReader(
                        getAssets().open("notices/" + file), java.nio.charset.StandardCharsets.UTF_8))) {
                    return source.lines().collect(java.util.stream.Collectors.joining("\n"));
                } catch (java.io.IOException unavailable) {
                    return "Licence text unavailable.";
                }
            }).thenAccept(text -> runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) new MaterialAlertDialogBuilder(this)
                        .setTitle(names[index]).setMessage(text).setPositiveButton("Close",null).show();
            }));
        }).show();
    }

    private void choosePlaylist() {
        List<Playlist> available = playlists();
        String[] names = available.stream().map(item -> item.name).toArray(String[]::new);
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this).setTitle("Playlists")
                .setPositiveButton("New playlist", (d, w) -> createPlaylist(null));
        if (playlistId != 0) {
            long id = playlistId;
            dialog.setNeutralButton("Delete current", (d, w) ->
                    new MaterialAlertDialogBuilder(this).setTitle("Delete playlist?")
                            .setMessage(playlistName).setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton("Delete", (confirm, ignored) -> library.repository.deletePlaylist(id))
                            .show());
        }
        if (names.length == 0) dialog.setMessage("You have no playlists yet.");
        else dialog.setItems(names, (d, w) -> {
            playlistId = available.get(w).id;
            playlistName = available.get(w).name;
            select();
        });
        dialog.show();
    }

    private void createPlaylist(String firstTrack) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(this).setTitle("New playlist")
                .setView(R.layout.dialog_input).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Create", null).show();
        EditText name = Objects.requireNonNull(dialog.findViewById(R.id.input));
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(100)});
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) {
                name.setError("Enter a name");
                return;
            }
            library.repository.createPlaylist(value, firstTrack);
            dialog.dismiss();
        });
    }

    private void trackOptions(Track track) {
        boolean saved = library.isFavourite(track.uri);
        List<String> options = new ArrayList<>(java.util.Arrays.asList(saved ? "Remove favourite" : "Add to favourites",
                "Add to queue", "Add to playlist", "Compress a copy"));
        long active = page == R.id.nav_playlists ? playlistId : 0;
        if (active != 0) options.add("Remove from this playlist");
        new MaterialAlertDialogBuilder(this).setTitle(track.title).setItems(
                options.toArray(new String[0]), (dialog, selection) -> {
                    switch (selection) {
                        case 0 -> library.repository.favourite(track.uri, !saved);
                        case 1 -> {
                            if (player != null) {
                                player.addMediaItem(track.mediaItem());
                                message("Added to queue");
                            }
                        }
                        case 2 -> addToPlaylist(track);
                        case 3 -> startActivity(StorageActivity.forTrack(this,track));
                        case 4 -> library.repository.removeFromPlaylist(active, track.uri);
                        default -> { }
                    }
                }).show();
    }

    private void addToPlaylist(Track track) {
        List<Playlist> available = playlists();
        String[] names = available.stream().map(item -> item.name).toArray(String[]::new);
        MaterialAlertDialogBuilder picker = new MaterialAlertDialogBuilder(this).setTitle("Add to playlist")
                .setPositiveButton("New playlist", (dialog, which) -> createPlaylist(track.uri));
        if (names.length == 0) picker.setMessage("Create a playlist for this track.");
        else picker.setItems(names, (dialog, which) ->
                library.repository.addToPlaylist(available.get(which).id, track.uri));
        picker.show();
    }

    private void playFrom(int index) {
        if (player == null) {
            message("Playback is connecting. Try again.");
            return;
        }
        List<Track> current = tracks.getCurrentList();
        if (index >= current.size()) return;
        int revision = ++queueRevision;
        preparation.execute(() -> {
            List<MediaItem> queue = new ArrayList<>(current.size());
            for (Track track : current) queue.add(track.mediaItem());
            runOnUiThread(() -> {
                if (player == null || revision != queueRevision) return;
                player.setMediaItems(queue, index, 0);
                player.prepare();
                player.play();
            });
        });
    }

    private void toggle() {
        if (player == null || player.getCurrentMediaItem() == null) return;
        if (player.getPlayWhenReady()) player.pause();
        else {
            if (player.getPlaybackState() == Player.STATE_IDLE) player.prepare();
            if (player.getPlaybackState() == Player.STATE_ENDED) player.seekToDefaultPosition();
            player.play();
        }
    }

    private void showPlayer() {
        if (player == null || player.getCurrentMediaItem() == null) return;
        playerPanel = getLayoutInflater().inflate(R.layout.now_playing, null);
        // The dialog limits this to its own height, so the panel fills the screen and still scrolls when it is taller.
        playerPanel.setMinimumHeight(getResources().getDisplayMetrics().heightPixels);
        displayedArt = null;
        TracksAdapter.art(playerPanel.findViewById(R.id.player_art), null);
        playerPanel.findViewById(R.id.play).setOnClickListener(view -> toggle());
        playerPanel.findViewById(R.id.previous).setOnClickListener(view -> player.seekToPrevious());
        playerPanel.findViewById(R.id.next).setOnClickListener(view -> player.seekToNextMediaItem());
        playerPanel.findViewById(R.id.stop).setOnClickListener(view -> {
            player.pause();
            player.seekTo(0);
            player.stop();
        });
        playerPanel.findViewById(R.id.shuffle).setOnClickListener(
                view -> player.setShuffleModeEnabled(!player.getShuffleModeEnabled()));
        playerPanel.findViewById(R.id.repeat).setOnClickListener(
                view -> player.setRepeatMode((player.getRepeatMode() + 1) % 3));
        playerPanel.findViewById(R.id.queue).setOnClickListener(view -> showQueue());
        SeekBar seek = playerPanel.findViewById(R.id.seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int position, boolean user) {}
            @Override public void onStartTrackingTouch(SeekBar bar) { scrubbing = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                scrubbing = false;
                if (player != null) player.seekTo(bar.getProgress() * 1000L);
            }
        });
        nowPlaying = new MaterialAlertDialogBuilder(this, R.style.ThemeOverlay_Gimmy_Player)
                .setView(playerPanel).show();
        playerPanel.findViewById(R.id.player_close).setOnClickListener(view -> nowPlaying.dismiss());
        nowPlaying.getWindow().setLayout(-1, -1);
        if (nowPlaying.getWindow() != null) {
            nowPlaying.getWindow().setTitle(getString(R.string.now_playing));
            nowPlaying.getWindow().setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT);
        }
        nowPlaying.setOnDismissListener(dialog -> {
            playerPanel = null;
            nowPlaying = null;
            scrubbing = false;
            handler.removeCallbacks(progress);
        });
        renderPlayer();
    }

    private void showQueue() {
        if (player == null) return;
        String[] names = new String[player.getMediaItemCount()];
        for (int i = 0; i < names.length; i++) {
            names[i] = Objects.toString(player.getMediaItemAt(i).mediaMetadata.title, "Untitled track");
        }
        new MaterialAlertDialogBuilder(this).setTitle("Playback queue").setItems(names, (dialog, index) -> {
            if (player == null || index >= player.getMediaItemCount()) return;
            MediaItem item = player.getMediaItemAt(index);
            new MaterialAlertDialogBuilder(this).setTitle(names[index])
                    .setItems(new String[]{"Play", "Move next", "Remove"}, (action, which) -> {
                        if (player == null || index >= player.getMediaItemCount()
                                || !item.equals(player.getMediaItemAt(index))) return;
                        if (which == 0) {
                            player.seekToDefaultPosition(index);
                            if (player.getPlaybackState() == Player.STATE_IDLE) player.prepare();
                            player.play();
                        } else if (which == 1) {
                            int current = player.getCurrentMediaItemIndex();
                            if (index != current) player.moveMediaItem(index,
                                    index < current ? current : Math.min(current + 1, names.length - 1));
                        } else player.removeMediaItem(index);
                    }).show();
        }).setPositiveButton("Close", null).show();
    }

    private void renderPlayer() {
        boolean hasTrack = player != null && player.getCurrentMediaItem() != null;
        findViewById(R.id.mini).setVisibility(hasTrack ? View.VISIBLE : View.GONE);
        if (!hasTrack) return;
        CharSequence title = player.getMediaMetadata().title;
        Uri art = player.getMediaMetadata().artworkUri;
        ((TextView) findViewById(R.id.mini_title)).setText(title);
        boolean playing = player.getPlayWhenReady();
        renderPlayButton(findViewById(R.id.mini_play), playing);
        if (!Objects.equals(art, displayedArt) || findViewById(R.id.mini_art).getTag(R.id.mini_art) == null) {
            TracksAdapter.art(findViewById(R.id.mini_art), art);
            findViewById(R.id.mini_art).setTag(R.id.mini_art, Boolean.TRUE);
            if (playerPanel != null) TracksAdapter.playerArt(playerPanel.findViewById(R.id.player_art),
                    playerPanel, art);
            displayedArt = art;
        }
        if (playerPanel == null) return;
        ((TextView) playerPanel.findViewById(R.id.player_title)).setText(title);
        ((TextView) playerPanel.findViewById(R.id.player_artist)).setText(player.getMediaMetadata().artist);
        renderPlayButton(playerPanel.findViewById(R.id.play), playing);
        View shuffle = playerPanel.findViewById(R.id.shuffle);
        shuffle.setActivated(player.getShuffleModeEnabled());
        shuffle.setContentDescription(player.getShuffleModeEnabled() ? "Shuffle on" : "Shuffle off");
        MaterialButton repeat = playerPanel.findViewById(R.id.repeat);
        int mode = player.getRepeatMode();
        repeat.setActivated(mode != Player.REPEAT_MODE_OFF);
        repeat.setIconResource(mode == Player.REPEAT_MODE_ONE ? R.drawable.ic_repeat_one : R.drawable.ic_repeat);
        repeat.setContentDescription(new String[]{"Repeat off", "Repeat one", "Repeat all"}[mode]);
        handler.removeCallbacks(progress);
        progress.run();
    }

    private static void renderPlayButton(MaterialButton button, boolean playing) {
        button.setIconResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        button.setContentDescription(playing ? "Pause" : "Play");
    }

    private void updateProgress() {
        if (playerPanel == null || player == null || scrubbing) return;
        SeekBar seek = playerPanel.findViewById(R.id.seek);
        long duration = player.getDuration();
        seek.setEnabled(duration != C.TIME_UNSET && player.isCurrentMediaItemSeekable());
        seek.setMax((int) Math.max(0, duration / 1000));
        seek.setProgress((int) Math.max(0, player.getCurrentPosition() / 1000));
        ((TextView) playerPanel.findViewById(R.id.time)).setText(
                TracksAdapter.time(player.getCurrentPosition()) + " / " + TracksAdapter.time(duration));
    }

    private void message(String text) {
        Snackbar.make(findViewById(R.id.root), text, Snackbar.LENGTH_LONG).show();
    }
}
