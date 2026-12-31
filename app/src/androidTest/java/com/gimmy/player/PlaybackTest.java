package com.gimmy.player;

import android.content.*;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.gimmy.player.playback.PlaybackService;
import com.google.common.util.concurrent.ListenableFuture;
import org.junit.Test;
import java.io.OutputStream;
import java.util.concurrent.*;
import static org.junit.Assert.*;

@androidx.media3.common.util.UnstableApi
public class PlaybackTest {
    private <T> T main(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        new Handler(Looper.getMainLooper()).post(task);
        return task.get(10,TimeUnit.SECONDS);
    }

    private MediaController connect(Context context) throws Exception {
        SessionToken token = new SessionToken(context,new ComponentName(context, PlaybackService.class));
        ListenableFuture<MediaController> future = main(() -> new MediaController.Builder(context,token).buildAsync());
        return future.get(10,TimeUnit.SECONDS);
    }

    // The host script launches this instrumentation in two separate app processes.
    @Test @SdkSuppress(minSdkVersion = 29)
    public void checkpointAcrossProcesses() throws Exception {
        String phase = InstrumentationRegistry.getArguments().getString("recoveryPhase");
        org.junit.Assume.assumeTrue(phase != null);
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        MediaController control = connect(context);
        android.content.SharedPreferences prefs = context.getSharedPreferences("playback",0);
        String fixture = "content://com.gimmy.test/recovery";
        try {
            if ("save".equals(phase)) {
                main(() -> {
                    control.setMediaItem(new MediaItem.Builder().setMediaId(fixture).setUri(fixture).build(),4321);
                    return null;
                });
                long deadline = android.os.SystemClock.elapsedRealtime() + 5000;
                while (android.os.SystemClock.elapsedRealtime() < deadline
                        && !(fixture.equals(prefs.getString("uri","")) && prefs.getLong("position",0) == 4321))
                    Thread.sleep(50);
                assertEquals(fixture,prefs.getString("uri",""));
                assertEquals(4321,prefs.getLong("position",0));
                assertTrue(prefs.edit().commit());
            } else {
                long deadline = android.os.SystemClock.elapsedRealtime() + 5000;
                while (android.os.SystemClock.elapsedRealtime() < deadline
                        && !main(() -> control.getCurrentMediaItem() != null)) Thread.sleep(50);
                assertEquals(fixture,main(() -> control.getCurrentMediaItem().mediaId));
                assertEquals(4321L,main(control::getCurrentPosition).longValue());
                assertFalse(main(control::getPlayWhenReady));
                main(() -> { control.clearMediaItems(); return null; });
            }
        } finally { main(() -> { control.release(); return null; }); }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    public void playingServiceSurvivesControllerDisconnect() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ContentResolver resolver = context.getContentResolver();
        ContentValues metadata = new ContentValues();
        metadata.put(MediaStore.Audio.Media.DISPLAY_NAME,"gimmy-test-silence.wav");
        metadata.put(MediaStore.Audio.Media.MIME_TYPE,"audio/wav");
        Uri uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,metadata);
        assertNotNull(uri);
        MediaController[] active = new MediaController[1];
        com.gimmy.player.account.Cloud.use("", "");
        android.app.Activity activity = InstrumentationRegistry.getInstrumentation().startActivitySync(
                new Intent(context,com.gimmy.player.ui.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            try (OutputStream out = resolver.openOutputStream(uri)) { out.write(AudioFixture.silence()); }
            active[0] = connect(context);
            CountDownLatch playing = new CountDownLatch(1);
            main(() -> {
                MediaController player = active[0];
                player.addListener(new Player.Listener() {
                    @Override public void onIsPlayingChanged(boolean value) { if (value) playing.countDown(); }
                });
                player.setMediaItem(new MediaItem.Builder().setMediaId(uri.toString()).setUri(uri).build());
                player.prepare();
                player.play();
                return null;
            });
            assertTrue("Audio should start",playing.await(8, TimeUnit.SECONDS));
            main(() -> { activity.finish(); active[0].release(); return null; });
            active[0] = null;
            active[0] = connect(context);
            assertEquals(uri.toString(),main(() -> active[0].getCurrentMediaItem().mediaId));
            assertTrue(main(() -> active[0].isPlaying()));
        } finally {
            if (active[0] != null) main(() -> {
                active[0].stop(); active[0].clearMediaItems(); active[0].release(); return null;
            });
            main(() -> { activity.finish(); return null; });
            resolver.delete(uri,null,null);
        }
    }
}
