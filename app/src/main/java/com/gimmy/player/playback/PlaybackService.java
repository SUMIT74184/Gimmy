package com.gimmy.player.playback;

import android.content.SharedPreferences;
import com.gimmy.player.data.LibraryRepository;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@androidx.media3.common.util.UnstableApi
public final class PlaybackService extends MediaSessionService {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService disk = Executors.newSingleThreadExecutor();
    private MediaSession session;
    private ExoPlayer player;
    private boolean countedCurrent;
    private final SharedPreferences.OnSharedPreferenceChangeListener settingChanged = (settings, key) -> {
        if (PlaybackSettings.OFFLOAD.equals(key) && session != null) offload(PlaybackSettings.offload(this));
    };
    private final Runnable checkpoint = new Runnable() {
        @Override public void run() {
            savePosition();
            if (player.isPlaying()) handler.postDelayed(this, 30000);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        player = new ExoPlayer.Builder(this).setAudioAttributes(AudioAttributes.DEFAULT, true)
                .setHandleAudioBecomingNoisy(true).build();
        session = new MediaSession.Builder(this, player).setCallback(new MediaSession.Callback() {
            @Override public MediaSession.ConnectionResult onConnect(MediaSession session,
                    MediaSession.ControllerInfo controller) {
                MediaSession.ConnectionResult result = MediaSession.Callback.super.onConnect(session, controller);
                if (controller.getUid() == android.os.Process.myUid()) return result;
                // System transport controls can operate the queue selected by the user.
                return new MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailablePlayerCommands(result.availablePlayerCommands.buildUpon()
                                .remove(Player.COMMAND_SET_MEDIA_ITEM).remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                                .build()).build();
            }

            @Override public ListenableFuture<List<MediaItem>> onAddMediaItems(MediaSession session,
                    MediaSession.ControllerInfo controller, List<MediaItem> requested) {
                List<MediaItem> local = new ArrayList<>(requested.size());
                for (MediaItem item : requested) {
                    Uri uri = Uri.parse(item.mediaId);
                    if (!"content".equals(uri.getScheme()) || uri.getAuthority() == null)
                        return Futures.immediateFailedFuture(new IllegalArgumentException("Select a local document"));
                    local.add(item.buildUpon().setUri(uri).build());
                }
                return Futures.immediateFuture(local);
            }
        }).build();
        player.addListener(new Player.Listener() {
            @Override public void onEvents(Player source, Player.Events events) {
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) countedCurrent = false;
                MediaItem track = player.getCurrentMediaItem();
                if (!countedCurrent && player.isPlaying() && track != null) {
                    countedCurrent = true;
                    LibraryRepository.get(PlaybackService.this).recordPlay(track.mediaId);
                }
                if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_POSITION_DISCONTINUITY)) {
                    handler.removeCallbacks(checkpoint);
                    checkpoint.run();
                }
            }
        });
        disk.execute(() -> {
            PlaybackSettings.preferences(this).registerOnSharedPreferenceChangeListener(settingChanged);
            if (PlaybackSettings.offload(this)) handler.post(() -> {
                if (session != null) offload(true);
            });
            SharedPreferences prefs = getSharedPreferences("playback", MODE_PRIVATE);
            String id = prefs.getString("uri", "");
            if (!id.startsWith("content://")) return;
            MediaItem item = new MediaItem.Builder().setUri(id).setMediaId(id)
                    .setMediaMetadata(new MediaMetadata.Builder().setTitle(prefs.getString("title", ""))
                            .setArtist(prefs.getString("artist","")).build()).build();
            long position = prefs.getLong("position", 0);
            handler.post(() -> {
                if (session != null && player.getMediaItemCount() == 0)
                    player.setMediaItem(item, position);
            });
        });
    }

    /** Hands decoding to the phone's audio chip where the format allows it, so the CPU can sleep. */
    private void offload(boolean enabled) {
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setAudioOffloadPreferences(new AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(enabled ? AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                                : AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                        .setIsGaplessSupportRequired(true).build()).build());
    }

    private void savePosition() {
        MediaItem item = player.getCurrentMediaItem();
        long position = player.getCurrentPosition();
        disk.execute(() -> {
            SharedPreferences.Editor edit = getSharedPreferences("playback", MODE_PRIVATE).edit();
            if (item == null) edit.clear();
            else edit.putString("uri", item.mediaId).putLong("position", position)
                    .putString("title", Objects.toString(item.mediaMetadata.title, ""))
                    .putString("artist", Objects.toString(item.mediaMetadata.artist, ""));
            edit.apply();
        });
    }

    @Override public MediaSession onGetSession(MediaSession.ControllerInfo controller) {
        return controller.getUid() == android.os.Process.myUid() || controller.isTrusted() ? session : null;
    }

    @Override public void onDestroy() {
        savePosition();
        PlaybackSettings.preferences(this).unregisterOnSharedPreferenceChangeListener(settingChanged);
        handler.removeCallbacks(checkpoint);
        session.release();
        session = null;
        player.release();
        disk.shutdown();
        super.onDestroy();
    }
}
