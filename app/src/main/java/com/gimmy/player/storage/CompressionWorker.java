package com.gimmy.player.storage;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.work.Data;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.gimmy.player.data.LibraryRepository;
import com.gimmy.player.data.Track;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.UUID;

public final class CompressionWorker extends Worker {
    public static final String WORK_NAME = "gimmy-compression";
    public static final String PREFS = "storage";
    private static final Object FILE_LOCK = new Object();

    public CompressionWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    /** Starts WorkManager if a batch was ever queued, so one interrupted by a force stop can continue. */
    public static void resume(Context context) {
        if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains("operation")) {
            androidx.work.WorkManager.getInstance(context);
        }
    }

    public static File copies(Context context) {
        return new File(context.getFilesDir(), "optimized");
    }

    public static long quota(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong("quota", StoragePolicy.DEFAULT_QUOTA);
    }

    public static long used(Context context) {
        long total = 0;
        File[] files = copies(context).listFiles();
        if (files != null) for (File file : files) if (file.isFile()) total += file.length();
        return total;
    }

    public static boolean supported(boolean opus, int kbps) {
        try {
            return AudioEncoder.canEncode(opus, kbps * 1000);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static boolean managed(Context context, String uri) {
        Uri parsed = Uri.parse(uri);
        return "content".equals(parsed.getScheme())
                && (context.getPackageName() + ".audio").equals(parsed.getAuthority());
    }

    @NonNull @Override public Result doWork() {
        synchronized (FILE_LOCK) {
            int done = 0;
            int skipped = 0;
            int failed = 0;
            String lastError = "";
            Context context = getApplicationContext();
            try {
                UUID jobId = UUID.fromString(getInputData().getString("job"));
                File job = new File(context.getFilesDir(), "compression-" + jobId + ".json");
                JSONArray tracks = new JSONArray(new String(Files.readAllBytes(job.toPath()), StandardCharsets.UTF_8));
                boolean opus = getInputData().getBoolean("opus", true);
                int kbps = getInputData().getInt("kbps", 64);
                if (!supported(opus, kbps)) return Result.failure(output(0, 0, 1, "Requested encoder unavailable."));
                for (int i = 0; i < tracks.length() && !isStopped(); i++) {
                    JSONObject track = tracks.getJSONObject(i);
                    int index = i;
                    setProgressAsync(progress(index, tracks.length(), 0));
                    try {
                        boolean copied = compress(context, track, opus, kbps,
                                percentage -> setProgressAsync(progress(index, tracks.length(), percentage)));
                        if (copied) done++;
                        else skipped++;
                    } catch (Exception error) {
                        failed++;
                        lastError = error instanceof IOException && error.getMessage() != null
                                ? error.getMessage() : "A source could not be read or encoded.";
                    }
                }
                return failed == 0 ? Result.success(output(done, skipped, failed, lastError))
                        : Result.failure(output(done, skipped, failed, lastError));
            } catch (Exception failure) {
                return Result.failure(output(done, skipped, failed + 1, "Could not read the compression job."));
            }
        }
    }

    private static Data progress(int index, int count, int percent) {
        return new Data.Builder().putInt("index", index).putInt("count", count)
                .putInt("percent", percent).build();
    }

    private static Data output(int done, int skipped, int failed, String error) {
        return new Data.Builder().putInt("done", done).putInt("skipped", skipped)
                .putInt("failed", failed).putString("error", error).build();
    }

    private boolean compress(Context context, JSONObject fields, boolean opus, int kbps,
            java.util.function.IntConsumer progress) throws Exception {
        String source = fields.getString("uri");
        if (!"content".equals(Uri.parse(source).getScheme()) || managed(context, source)) return false;
        long duration = fields.optLong("duration");
        long size = fields.optLong("size");
        long estimate = StoragePolicy.estimatedBytes(duration, kbps);
        if (estimate > 0 && size > 0 && estimate >= size) return false;
        String id = UUID.nameUUIDFromBytes((source + "\n" + size + "\n" + duration
                + "\n" + opus + "\n" + kbps).getBytes(StandardCharsets.UTF_8)).toString();
        File directory = copies(context);
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Could not open managed storage.");
        File output = new File(directory, id + (opus ? ".opus" : ".m4a"));
        File artwork = new File(directory, id + ".art");
        File temporary = new File(context.getCacheDir(), id + ".part");
        if (output.isFile()) {
            index(context, fields, output, artwork);
            return false;
        }
        long used = used(context);
        if (!StoragePolicy.fits(quota(context), used, estimate) || estimate > directory.getUsableSpace()) {
            throw new IOException("Estimated copy exceeds available storage or the quota.");
        }
        Uri sourceUri = Uri.parse(source);
        try {
            Files.deleteIfExists(temporary.toPath());
            AudioEncoder.encode(context, sourceUri, temporary, opus, kbps, duration, this::isStopped, progress);
            if (isStopped()) return false;
            if (size > 0 && temporary.length() >= size) return false;
            if (!StoragePolicy.fits(quota(context), used, temporary.length())) {
                throw new IOException("The verified copy exceeds the storage quota.");
            }
            byte[] picture = artwork(context, sourceUri);
            try {
                if (picture != null && StoragePolicy.fits(quota(context), used + temporary.length(), picture.length)) {
                    Files.write(artwork.toPath(), picture);
                }
                if (!StoragePolicy.fits(quota(context), used, temporary.length() + artwork.length())) {
                    throw new IOException("The verified copy exceeds the storage quota.");
                }
                Files.move(temporary.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE);
                index(context, fields, output, artwork);
            } catch (Exception failed) {
                Files.deleteIfExists(output.toPath());
                Files.deleteIfExists(artwork.toPath());
                throw failed;
            }
            return true;
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
    }

    private static byte[] artwork(Context context, Uri source) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(context, source);
            byte[] picture = retriever.getEmbeddedPicture();
            return picture != null && picture.length <= 4_000_000 ? picture : null;
        } catch (RuntimeException ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
                // The provider can close the source during metadata extraction.
            }
        }
    }

    private static void index(Context context, JSONObject fields, File audio, File art) throws Exception {
        Track track = new Track();
        String authority = context.getPackageName() + ".audio";
        track.uri = FileProvider.getUriForFile(context, authority, audio).toString();
        track.title = fields.getString("title");
        track.artist = fields.optString("artist");
        track.album = fields.optString("album");
        track.genre = fields.optString("genre");
        track.folder = "Optimized copies";
        track.duration = fields.optLong("duration");
        track.size = audio.length();
        if (art.isFile()) track.artwork = FileProvider.getUriForFile(context, authority, art).toString();
        LibraryRepository.get(context).dao.saveImports(Collections.singletonList(track));
    }

    public static void remove(Context context, Track track) throws IOException {
        synchronized (FILE_LOCK) {
            if (!managed(context, track.uri)) throw new IOException("Only optimized copies can be removed here.");
            String name = Uri.parse(track.uri).getLastPathSegment();
            if (name == null || !name.matches("[0-9a-f-]{36}\\.(opus|m4a)")) {
                throw new IOException("Invalid managed file name.");
            }
            File directory = copies(context);
            Files.deleteIfExists(new File(directory, name).toPath());
            Files.deleteIfExists(new File(directory, name.substring(0, name.lastIndexOf('.')) + ".art").toPath());
            LibraryRepository.get(context).dao.removeImport(track.uri);
        }
    }
}
