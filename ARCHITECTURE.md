# Architecture

Gimmy has one application module and a separate startup benchmark module. The application uses Java, XML, Room, LiveData, Material Components, and Media3. The initial application ID is `com.gimmy.player`. The minimum Android version is API 26, with compile and target SDK 36 and JDK 17.

- The library repository queries MediaStore and indexes user-selected Storage Access Framework documents on a worker. Room stores imported document references, favourites and playlists. Indexed MediaStore tracks are rebuilt from the system rather than copied to the database. The library ViewModel combines these sources and filters the list before it reaches the RecyclerView.
- A MediaSessionService owns ExoPlayer independently of the activity. The activity uses a MediaController for transport and queue commands. Media3 provides media notifications, headset controls and audio focus integration. The service checkpoints the current content URI, title, artist and position on playback transitions and every 30 seconds during playback. Recovery restores the track paused.
- Library files stay with their original provider. The app stores document grants and metadata locally and uses the Internet only for sign-in and library sync. Providers can expose remotely stored documents, whose availability is controlled by the provider.

## Launch

Work is kept out of the way of the first frame.

- `GimmyApp` sets the saved light or dark mode before any screen exists. Setting it inside an activity makes AppCompat create that activity twice when the phone and the app disagree.
- `MainActivity` connects to the playback service, builds the sidebar and resumes unfinished compression after the first frame is drawn.
- WorkManager starts on demand through `GimmyApp` instead of with every launch.
- On Android 11 and later, returning to the app rescans device music only when MediaStore reports a change.
- `app/src/main/baselineProfiles` lists the code used at launch and on the main screens. Release builds ship it so Android can compile that code at install time.
- Debug builds log main thread disk access and leaked screens under the StrictMode tag.

## Screens and appearance

Every screen extends `ScreenActivity`, which applies the saved mode and accent and redraws a background screen when they change. The sidebar opens Account, Manage account, Settings, Appearance and Storage. The profile photo stays in app-private storage. The name is part of the account when someone is signed in.

## Accounts and sync

The `account` package handles sign-in and the `sync` package keeps the library in step. Both call a Supabase project over HTTPS with the platform's own HTTP client. The database is defined in `supabase/migrations`, and [supabase/README.md](supabase/README.md) explains the setup. A build without a project skips all of this.

- `MainActivity` opens `SignInActivity` when nobody is signed in. After that, the app opens and plays music without a connection.
- Google sign-in and emailed links use PKCE: the browser returns a one-time code to `com.gimmy.player://auth`, and only the phone that asked can exchange it. Google opens in the browser because it blocks sign-in from web views.
- The session is encrypted with a key in the Android Keystore. Access tokens are renewed when they expire. Being offline never signs anyone out. A refusal from the server does, and the library stays on the phone until someone signs in.
- Songs have different addresses on every phone, so sync names them by title, artist and length. Lengths within two seconds of each other count as the same song.
- `LibraryMerge` compares the phone, the account and what they agreed on last time (the `Synced` table). That shows whether an item was added on one side or removed on the other, so edits made offline on several phones are combined. It has no Android dependencies and is tested with simulated phones.
- Each device reports only its own play counts, so adding them up never counts a play twice.
- Changes are sent in one database call that applies completely or not at all, and repeating it has no further effect.
- `SyncWorker` runs 10 seconds after an edit, up to 15 minutes after a play, and when the app opens if the last sync is more than 15 minutes old.

## Toolchain references

- [Android Gradle Plugin 8.13 compatibility](https://developer.android.com/build/releases/agp-8-13-0-release-notes)
- [AndroidX stable releases](https://developer.android.com/jetpack/androidx/versions/stable-channel)
- [Media3 playback and sessions](https://developer.android.com/media/implement/playback-app)
- [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
- [Material Components releases](https://github.com/material-components/material-components-android/releases)
- [Glide setup](https://bumptech.github.io/glide/doc/download-setup.html)

## Risks

Storage providers can revoke access or return incomplete metadata. The system index can change after a scan, so playback must handle missing files. Format support varies by device and decoder. Opus encoding and muxing support must be verified across supported Android versions before V2. AAC also needs device validation, output verification and metadata round-trip tests.

The storage screen submits user-selected batches to WorkManager. The encoder uses Android media codecs and verifies the output before the worker indexes it. Provider identifiers stay opaque throughout import. Managed outputs use app-generated filenames. The benchmark module targets a separately built, debug-signed variant with release optimizations.

## Storage and compression

WorkManager runs one batch at a time and can wait for charging. The job manifest lives in the app's protected storage. MediaExtractor, MediaCodec and MediaMuxer stream input into temporary output, which is checked for codec and duration before the copy is moved into private storage and indexed. Copy identity is derived from source URI, size, duration, codec and profile so retries can skip finished outputs. Duplicate detection reads and hashes only candidates with the same known length. [Android MediaMuxer format support](https://developer.android.com/reference/android/media/MediaMuxer)
