# Architecture

Gimmy has one application module and a separate startup benchmark module. The application uses Java, XML, Room, LiveData, Material Components, and Media3. The initial application ID is `com.gimmy.player`. The minimum Android version is API 26, with compile and target SDK 36 and JDK 17.

- The library repository queries MediaStore and indexes user-selected Storage Access Framework documents on a worker. Room stores imported document references, favourites and playlists. Indexed MediaStore tracks are rebuilt from the system rather than copied to the database. The library ViewModel combines these sources and filters the list before it reaches the RecyclerView.
- A MediaSessionService owns ExoPlayer independently of the activity. The activity uses a MediaController for transport and queue commands. Media3 provides media notifications, headset controls and audio focus integration. The service checkpoints the current content URI, title, artist and position on playback transitions and every 30 seconds during playback. Recovery restores the track paused.
- Library files stay with their original provider. The app stores document grants and metadata locally and has no Internet permission. Providers can expose remotely stored documents, whose availability is controlled by the provider.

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
