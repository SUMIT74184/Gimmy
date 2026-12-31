
# Personal Music Vault — Master Development Prompt

## Progress status · December 31, 2026

Checked against the code, test results and GitHub. A ticked box means completed. Open items say what is left where it is not obvious.

- **Completed:** built, with no known gap.
- **Almost completed:** built, with a small gap or a check on a real phone remaining.
- **Partial:** some of it works, and a real piece is missing.
- **Not started:** nothing built or measured yet.

| Section | Status | Completed | Almost completed | Partial | Not started |
| --- | --- | ---: | ---: | ---: | ---: |
| 2. Technology stack | Completed | 14 | 0 | 0 | 0 |
| 4. Music player | Almost completed | 6 | 7 | 0 | 0 |
| 4. Music library | Almost completed | 6 | 5 | 0 | 0 |
| 4. Audio compression | Almost completed | 6 | 4 | 1 | 0 |
| 4. Storage management | Almost completed | 13 | 0 | 1 | 1 |
| 5. Advanced features | Partial | 0 | 1 | 0 | 12 |
| 6. UI/UX | Almost completed | 20 | 2 | 2 | 1 |
| 7. Performance | Almost completed | 6 | 4 | 1 | 0 |
| 9. Security and privacy | Almost completed | 10 | 1 | 0 | 0 |
| 11. Testing | Partial | 8 | 0 | 3 | 0 |
| 12. GitHub and distribution | Partial | 10 | 0 | 1 | 1 |
| **Total** | | **99** | **24** | **9** | **15** |

1 more item, a separate networking library, is not needed yet. Section 8 (architecture) is partial, section 10 (copyright) is completed, and section 13 groups the same work by version. Sections 1, 3 and 15 are guidance, so they have no ticks.

### What to do next

1. Create the Supabase project and Google sign-in with [supabase/README.md](supabase/README.md), then check accounts and sync on a real phone.
2. Check V1 on a real phone: permissions, notification and lock screen controls, headphones and restart.
3. Show album art for imported files.
4. Choose a licence, then set up signing for the first release.
5. Run the startup, scrolling, memory and battery measurements on a real phone.
6. Start V3 with the equalizer and sleep timer.

## 1. Role

Act as a senior Android engineer, software architect, UI/UX designer and performance optimization specialist.

Build a production-quality, lightweight, privacy-first native Android music player for personal use, friends and family, with the potential to become an open-source commercial software product.

The application must focus on low memory consumption, battery efficiency, fast startup, offline functionality and storage optimization.

## 2. Mandatory technology stack

- [x] Language: Java
- [x] User interface: XML layouts
- [x] Build system: Gradle
- [x] Audio engine: AndroidX Media3 ExoPlayer
- [x] Background playback: MediaSessionService
- [x] Local database: Room
- [x] Architecture: MVVM + Repository Pattern
- [x] Reactive UI: LiveData
- [ ] Networking: OkHttp and Retrofit, only where necessary **Not needed yet:** sign-in and sync use Android's built-in HTTP client.
- [x] Image loading: Glide
- [x] Music discovery: Android MediaStore
- [x] File imports: Storage Access Framework
- [x] Audio compression: Opus and AAC using a suitable maintained encoding implementation (Android's own encoders)
- [x] Version control: Git and GitHub
- [x] CI/CD: GitHub Actions

Do not use Kotlin application source code, Jetpack Compose, Flutter, React Native, WebView-based UI or unnecessary third-party frameworks.

## 3. Core product vision

Create a personal music vault that allows users to import, organize, compress, manage and listen to their legally acquired music collection.

The application should not host or distribute unauthorized copyrighted music.

Product principles:

- Offline-first
- Privacy-first
- No advertisements
- No mandatory registration
- No tracking or analytics by default
- Minimal resource consumption
- User-owned music library
- No mandatory cloud dependency

## 4. Core features

### Music player

**Status: Almost completed.** All controls are built. The remaining items need a check on a real phone.

- [x] Play, pause, resume and stop.
- [x] Next and previous tracks.
- [x] Shuffle and repeat.
- [x] Playback queue management.
- [x] Seek bar and playback progress.
- [x] Background audio playback.
- [ ] Lock screen controls. **Almost completed:** provided through Media3. Needs a check on a real phone.
- [ ] Notification playback controls. **Almost completed:** provided through Media3. Needs a check on a real phone.
- [ ] Bluetooth and headphone controls. **Almost completed:** provided through Media3. Needs a check with real headphones.
- [ ] Audio focus management. **Almost completed:** turned on. Needs a check with a call or another audio app.
- [ ] Automatic pause when headphones are disconnected. **Almost completed:** turned on. Needs a check with real headphones.
- [ ] Gapless playback where supported. **Almost completed:** left to ExoPlayer. Needs a listening check.
- [ ] Resume playback from the last saved position. **Almost completed:** the last track and position are restored, but not the rest of the queue. The app restart test has not been run.

### Music library

**Status: Almost completed.** Album art for imported files is the main gap.

- [ ] Automatically discover local audio files. **Almost completed:** needs a check with real music on a phone.
- [ ] Import individual songs and folders. **Almost completed:** needs a check with real files and nested folders.
- [ ] Organize by artist, album, genre and folder. **Almost completed:** device songs have no genre on Android 10 and older, and no folder on Android 9 and older.
- [x] Search songs instantly.
- [x] Recently played songs.
- [x] Most played songs.
- [x] Favourite songs.
- [x] Custom playlists.
- [x] Duplicate detection.
- [ ] Extract embedded audio metadata. **Almost completed:** title, artist, album, genre and duration are read. Imported files do not show their embedded album art yet.
- [ ] Support MP3, AAC, M4A, WAV, FLAC, OGG and Opus where supported. **Almost completed:** playback depends on the phone's decoders. Automated tests only use WAV sources.

### Audio compression engine

**Status: Almost completed.** AAC and Opus copies passed the Android 15 emulator tests.

Implement an optional audio compression system that reduces music storage requirements.

Provide the following compression profiles:

| Profile | Codec | Target bitrate |
|---|---|---|
| Original | Source | Unchanged |
| Premium | Opus | 128 kbps |
| High | Opus | 96 kbps |
| Balanced | Opus | 64 kbps |
| Storage Saver | Opus | 48 kbps |
| Extreme Saver | Opus | 32 kbps |

All six profiles are available: **Completed.**

Requirements:

- [x] Display estimated storage savings before compression.
- [ ] Support batch compression. **Almost completed:** needs a check with a long batch, because Android limits how long background work can run at once.
- [x] Provide compression progress.
- [ ] Allow cancellation and retry. **Almost completed:** both are in the app. Neither has been tested during a real job.
- [ ] Preserve supported metadata and album artwork. **Almost completed:** kept in Gimmy's library, but not written inside the compressed file.
- [x] Verify compressed output before completing the operation.
- [x] Never overwrite or delete original files without explicit user consent.
- [x] Avoid repeatedly compressing already optimized files.
- [x] Provide AAC as an alternative when compatibility requires it.
- [ ] Schedule resource-intensive compression when the device is charging, if enabled. **Almost completed:** the switch is in the app. Needs a check on a real phone.
- [ ] Verify codec availability and compatibility on target Android versions. **Partial:** the app checks for an encoder before starting. Only Android 15 has been tested.

### Smart storage management

**Status: Almost completed.** Compression recommendations are missing.

Implement a configurable offline music storage quota.

Default quota: 5 GB.

Allow users to select:

- [x] 1 GB
- [x] 2 GB
- [x] 5 GB
- [x] 10 GB
- [x] Custom storage limit
- [x] Unlimited

At 64 kbps Opus, target approximately 2,500 four-minute songs within 5 GB, accounting for reasonable storage overhead.

Features:

- [x] Real-time storage dashboard.
- [x] Available and consumed storage.
- [x] Per-song file size.
- [ ] Compression recommendations. **Not started:** the app shows large songs and estimated savings, but does not suggest what to compress.
- [x] Largest songs identification.
- [x] Duplicate file identification.
- [x] Storage quota enforcement for app-managed files.
- [x] User-approved cleanup.
- [ ] Download and import size validation. **Partial:** compressed copies are checked against free space and the quota. Imports are linked rather than copied, and their size is not checked. There are no downloads.

Never silently delete personal music files.

## 5. Advanced features

**Status: Partial.** Cloud synchronization is almost completed. The rest wait until the core app is stable.

Implement these after the core application is stable:

- [ ] Equalizer **Not started.**
- [ ] Bass boost **Not started.**
- [ ] Sleep timer **Not started.**
- [ ] Playback speed control **Not started.**
- [ ] Authorized synchronized lyrics using LRC files **Not started.**
- [ ] Listening statistics **Not started:** play counts are already saved and can be used for this.
- [ ] Playlist import and export **Not started.**
- [ ] M3U playlist support **Not started.**
- [ ] Library backup and restore **Not started.**
- [ ] Local network music transfer **Not started.**
- [ ] Optional personal cloud synchronization **Almost completed:** accounts and sync of favourites, playlists and history are built and tested against a local Supabase server. They need your Supabase project and a check on a real phone.
- [ ] Optional Navidrome or Subsonic-compatible server integration **Not started.**
- [ ] Android Auto support **Not started.**

Do not introduce AI features unless they provide measurable benefits.

## 6. UI/UX requirements

**Status: Almost completed.** The Spotify-inspired design in [DESIGN.md](DESIGN.md) now covers every existing screen in dark, light and AMOLED modes, and dark is the default. The main screens were rendered off-device in all three modes, with AMOLED at 200% text size. TalkBack, rotation, tablets and a real phone still need checking. The emulator tests pass with the redesign.

Create a modern, minimal, premium music player interface inspired by the simplicity of Apple Music and the usability of Spotify, without copying their branding or proprietary assets.

Design requirements:

- [x] Native XML layouts.
- [x] Dark mode, light mode and AMOLED black mode.
- [x] Material Design components compatible with XML.
- [ ] Responsive layouts. **Partial:** phone layouts adapt and scroll. There are no landscape or tablet layouts.
- [ ] Smooth but minimal animations. **Almost completed:** page, player, track change and button animations are built and documented in DESIGN.md. Smoothness has not been measured on a real phone.
- [ ] Accessible typography. **Almost completed:** main screens hold up at 200% text size. Needs a TalkBack check.
- [x] Large touch targets.
- [x] Edge-to-edge layout.
- [x] Bottom navigation.
- [x] Persistent mini-player.
- [x] Expandable full-screen player.
- [x] Efficient RecyclerView lists.
- [x] Dynamic album artwork colors with accessible contrast.

Application screens:

1. [x] Home
2. [x] Music library
3. [x] Search
4. [x] Now playing
5. [x] Playlists
6. [x] Favourites
7. [x] Storage dashboard
8. [x] Compression manager (part of the Storage screen)
9. [ ] Import manager **Partial:** files and folders can be imported from a dialog. There is no screen for managing past imports.
10. [ ] Equalizer **Not started.**
11. [x] Settings (in the sidebar with Account, Manage account and Appearance, which has mode and accent colour choices)
12. [x] About and open-source licences

Avoid excessive gradients, glass effects, unnecessary cards and expensive animations.

## 7. Performance engineering

**Status: Almost completed.** The code work is done and measured on an Android 15 emulator, with results in [TESTING.md](TESTING.md). The startup, memory, scrolling and battery targets still need a real phone.

Optimize the application for low-end and mid-range Android devices.

Initial engineering targets:

- [x] Release APK size below 25 MB where feasible. (3.29 MB unsigned)
- [ ] Cold startup below 1.5 seconds on a defined reference device. **Almost completed:** the library is usable after 0.94 seconds on the emulator. Needs a run on the reference phone.
- [ ] Idle application memory below 80 MB where feasible. **Almost completed:** 39 MB on the emulator with 10,000 tracks and no artwork. Needs a real phone and album art.
- [ ] Smooth scrolling at 60 FPS on supported devices. **Almost completed:** Gimmy’s main thread used about 8 ms per frame at most on the emulator, within the 16 ms budget. Needs a real phone, because the emulator draws in software.
- [ ] Minimal battery drain during background playback. **Partial:** an optional battery saver mode is built. Battery use has not been measured.
- [ ] Efficient handling of libraries containing 10,000 or more songs. **Almost completed:** saving, listing and scrolling 10,000 tracks work on the emulator. Needs a check with real music.
- [x] No blocking disk or network operations on the main thread. (a StrictMode test covers opening every screen)
- [x] No unnecessary background services.
- [x] No memory leaks. (a test confirms that closed screens leave memory)
- [x] No aggressive polling.
- [x] No unnecessary wake locks.

Use Android Profiler, Macrobenchmark and other appropriate profiling tools.

Treat these values as engineering targets, not guaranteed results. Measure actual performance and document the testing environment.

## 8. Application architecture

**Status: Partial.** The app uses a repository, ViewModel, Room, LiveData and a separate playback service, in `data`, `playback`, `storage` and `ui` packages under `com.gimmy.player`. It does not follow the full folder plan below, and has no `core` or `domain` layer. Add those only if they make the app easier to maintain.

Follow a modular, maintainable architecture.

```text
app/
└── src/main/
    ├── java/com/musicvault/
    │   ├── core/
    │   │   ├── constants/
    │   │   ├── permissions/
    │   │   ├── security/
    │   │   └── utils/
    │   ├── data/
    │   │   ├── database/
    │   │   ├── dao/
    │   │   ├── entity/
    │   │   ├── repository/
    │   │   └── datasource/
    │   ├── domain/
    │   │   ├── model/
    │   │   └── usecase/
    │   ├── playback/
    │   │   ├── player/
    │   │   ├── service/
    │   │   ├── queue/
    │   │   └── session/
    │   ├── compression/
    │   ├── storage/
    │   ├── scanner/
    │   ├── worker/
    │   └── ui/
    │       ├── home/
    │       ├── library/
    │       ├── player/
    │       ├── playlist/
    │       ├── search/
    │       ├── storage/
    │       ├── settings/
    │       └── components/
    ├── res/
    │   ├── layout/
    │   ├── drawable/
    │   ├── navigation/
    │   ├── menu/
    │   ├── values/
    │   └── values-night/
    └── AndroidManifest.xml
```

Avoid overengineering. Introduce abstractions only when they improve maintainability, testing or extensibility.

## 9. Security and privacy

**Status: Almost completed.** The app has no analytics or tracking. It goes online only for sign-in and library sync, and each account can reach only its own data. Music files and the profile photo stay on the device. Corrupt files, revoked access and a full security review remain.

- [x] Follow Android scoped storage requirements.
- [x] Request only essential permissions.
- [x] Use Android Keystore for sensitive credentials if introduced.
- [x] Validate imported files.
- [ ] Handle malformed audio files safely. **Almost completed:** errors are handled in import, playback and compression. Not tested with corrupt files.
- [x] Prevent path traversal vulnerabilities.
- [x] Use HTTPS for optional network integrations.
- [x] Do not hardcode credentials.
- [x] Do not collect unnecessary personal information.
- [x] Keep user music files outside the GitHub repository.
- [x] Never upload music without explicit user authorization.

## 10. Copyright compliance

**Status: Completed.** Gimmy plays only music from the device or files the user selects. None of the features listed under “Do not implement” exist in the app.

The application must operate as a personal music management tool rather than an unauthorized music distribution platform.

Do not implement:

- Unauthorized music downloading from streaming platforms.
- DRM bypass mechanisms.
- Copyrighted music scraping.
- A centralized unauthorized music catalogue.
- Unauthorized sharing of copyrighted recordings.

Support local files, authorized downloads, personal music servers and appropriately licensed music sources.

## 11. Testing requirements

**Status: Partial.** All seven unit tests pass. On an Android 15 emulator, 16 tests passed, and the restart test passed through its own script. Of the edge cases below, only revoked file access has an automated test.

Implement:

- [x] Unit tests using JUnit.
- [x] Repository and database tests.
- [x] Instrumentation tests.
- [ ] Playback lifecycle tests. **Partial:** one test covers closing the app during playback. Interruptions and headphone removal are not covered.
- [x] Storage quota tests.
- [x] Compression integrity tests.
- [ ] Permission handling tests. **Partial:** a missing file grant is tested. Denying or revoking the music permission is not.
- [x] Background playback tests.
- [x] Large music library tests.
- [x] Process termination and recovery tests.
- [ ] Battery and memory profiling. **Partial:** memory is measured on the emulator. Battery is not.

Handle edge cases including corrupted files, insufficient storage, interrupted compression, revoked permissions and missing metadata.

## 12. GitHub and distribution

**Status: Partial.** The code is on GitHub in a public repository. The build and emulator test jobs pass. A release still needs a licence and signing secrets.

Prepare the repository with:

- [x] README.md
- [x] ARCHITECTURE.md
- [x] CONTRIBUTING.md
- [x] SECURITY.md
- [x] PRIVACY.md
- [x] CHANGELOG.md
- [x] ROADMAP.md
- [ ] Appropriate open-source licence after owner approval **Not started:** waiting for the owner to choose one.
- [x] GitHub Actions build workflow
- [x] Automated testing workflow
- [ ] Versioned APK releases **Partial:** the release workflow is written. There is no version tag, signing key setup or release yet.
- [x] Issue templates

Never commit signing keys, credentials, personal music files or sensitive configuration.

Support signed APK distribution through GitHub Releases for friends and family.

## 13. Development roadmap

**Progress:** V1 and V2 are almost completed. V3 has only its performance work done, and V4 has accounts and sync almost completed.

### V1 — Native offline music player

**Status: Almost completed.** The remaining work is checking it on a real phone, running the restart test and filling the small library gaps in section 4.

- [x] Project initialization.
- [ ] Music scanning and import. **Almost completed:** needs a check with real music.
- [ ] Music library. **Almost completed:** see the gaps in section 4.
- [x] Media3 playback.
- [x] Background playback.
- [x] Search and playlists.
- [x] Dark mode.

### V2 — Storage intelligence

**Status: Almost completed.** The remaining work is testing more audio formats, long batches and other Android versions.

- [ ] Audio compression. **Almost completed:** tested only with WAV sources on Android 15.
- [x] Storage quotas.
- [x] Duplicate detection.
- [ ] Batch processing. **Almost completed:** needs a check with a long batch.
- [x] Storage dashboard.
- [x] Compression quality controls.

### V3 — Premium listening experience

**Status: Partial.** Performance work is almost completed. The listening features have not started.

- [ ] Equalizer. **Not started.**
- [ ] Sleep timer. **Not started.**
- [ ] Lyrics. **Not started.**
- [ ] Listening statistics. **Not started.**
- [ ] Playlist backup and restore. **Not started.**
- [ ] Performance optimization. **Almost completed:** see section 7.

### V4 — Personal music ecosystem

**Status: Partial.** Accounts and sync are almost completed. The other items have not started.

- [ ] Optional self-hosted music server. **Not started.**
- [ ] Personal cloud synchronization. **Almost completed:** see section 5.
- [ ] Multi-device library synchronization. **Almost completed:** covers favourites, playlists and history. Music files are not copied between phones.
- [ ] Optional authentication. **Not started.**
- [ ] Documented interoperability API. **Not started.**
- [ ] Preparation for a separate native iOS application. **Not started.**

## 14. Future monetization

**Status: Not started, by design.** Payments are outside the first version.

Keep the architecture compatible with potential future monetization through software features rather than copyrighted music distribution.

Possible premium features:

- Advanced audio compression.
- Personal cloud synchronization.
- Advanced equalizer.
- Detailed listening analytics.
- Automated library organization.
- Cross-device backup.
- Self-hosted server management.

Do not implement payments in the initial version.

## 15. Development execution rules

Before writing implementation code:

1. Inspect the existing repository and development environment.
2. Identify compatible Android SDK and dependency versions.
3. Verify dependencies against official documentation.
4. Create the architecture document.
5. Create the implementation roadmap.
6. Identify technical risks and codec limitations.
7. Define acceptance criteria for each feature.

During implementation:

- Work feature by feature.
- Produce complete, compilable Java and XML code.
- Do not leave placeholder implementations in completed features.
- Build and test after each major feature.
- Resolve compilation errors before proceeding.
- Explain important architectural decisions.
- Avoid unnecessary dependencies.
- Do not modify unrelated files.
- Never fabricate test or benchmark results.
- Ask for approval before destructive operations or major architectural changes.

Begin with V1 only. Establish a stable, functional native Android music player before implementing compression, cloud integration or premium features.

The final product should be lightweight, fast, secure, maintainable and capable of functioning entirely offline.
