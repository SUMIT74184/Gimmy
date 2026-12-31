
# Personal Music Vault — Master Development Prompt

## Progress status · December 31, 2026

Statuses below reflect files and test evidence in this workspace. “Complete” means implemented and verified by the listed build or emulator checks. Device-dependent behavior and external GitHub release configuration stay partial until they are verified.

## 1. Role

Act as a senior Android engineer, software architect, UI/UX designer and performance optimization specialist.

Build a production-quality, lightweight, privacy-first native Android music player for personal use, friends and family, with the potential to become an open-source commercial software product.

The application must focus on low memory consumption, battery efficiency, fast startup, offline functionality and storage optimization.

## 2. Mandatory technology stack

- Language: Java
- User interface: XML layouts
- Build system: Gradle
- Audio engine: AndroidX Media3 ExoPlayer
- Background playback: MediaSessionService
- Local database: Room
- Architecture: MVVM + Repository Pattern
- Reactive UI: LiveData
- Networking: OkHttp and Retrofit, only where necessary
- Image loading: Glide
- Music discovery: Android MediaStore
- File imports: Storage Access Framework
- Audio compression: Opus and AAC using a suitable maintained encoding implementation
- Version control: Git and GitHub
- CI/CD: GitHub Actions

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

- Play, pause, resume and stop.
- Next and previous tracks.
- Shuffle and repeat.
- Playback queue management.
- Seek bar and playback progress.
- Background audio playback.
- Lock screen controls.
- Notification playback controls.
- Bluetooth and headphone controls.
- Audio focus management.
- Automatic pause when headphones are disconnected.
- Gapless playback where supported.
- Resume playback from the last saved position.

### Music library

- Automatically discover local audio files.
- Import individual songs and folders.
- Organize by artist, album, genre and folder.
- Search songs instantly.
- Recently played songs.
- Most played songs.
- Favourite songs.
- Custom playlists.
- Duplicate detection.
- Extract embedded audio metadata.
- Support MP3, AAC, M4A, WAV, FLAC, OGG and Opus where supported.

### Audio compression engine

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

Requirements:

- Display estimated storage savings before compression.
- Support batch compression.
- Provide compression progress.
- Allow cancellation and retry.
- Preserve supported metadata and album artwork.
- Verify compressed output before completing the operation.
- Never overwrite or delete original files without explicit user consent.
- Avoid repeatedly compressing already optimized files.
- Provide AAC as an alternative when compatibility requires it.
- Schedule resource-intensive compression when the device is charging, if enabled.
- Verify codec availability and compatibility on target Android versions.

### Smart storage management

Implement a configurable offline music storage quota.

Default quota: 5 GB.

Allow users to select:

- 1 GB
- 2 GB
- 5 GB
- 10 GB
- Custom storage limit
- Unlimited

At 64 kbps Opus, target approximately 2,500 four-minute songs within 5 GB, accounting for reasonable storage overhead.

Features:

- Real-time storage dashboard.
- Available and consumed storage.
- Per-song file size.
- Compression recommendations.
- Largest songs identification.
- Duplicate file identification.
- Storage quota enforcement for app-managed files.
- User-approved cleanup.
- Download and import size validation.

Never silently delete personal music files.

## 5. Advanced features

**Status: Not started.** Work is scoped through core V1 and V2 requirements only.

Implement these after the core application is stable:

- Equalizer
- Bass boost
- Sleep timer
- Playback speed control
- Authorized synchronized lyrics using LRC files
- Listening statistics
- Playlist import and export
- M3U playlist support
- Library backup and restore
- Local network music transfer
- Optional personal cloud synchronization
- Optional Navidrome or Subsonic-compatible server integration
- Android Auto support

Do not introduce AI features unless they provide measurable benefits.

## 6. UI/UX requirements

**Status: Partial.** Java and XML screens now cover the library, search, now playing, playlists, favourites, storage, compression, appearance settings and about information. Light, dark and AMOLED modes, edge-to-edge insets, bottom navigation, a mini-player, queue controls and accessible large touch targets are implemented. Dynamic artwork contrast and wide-screen responsiveness have implementation support. Import manager, equalizer and the rest of the advanced screens remain out of scope. TalkBack, large-font, rotation and accessibility validation remain pending. **Evidence:** debug APK built; Android 15 emulator suite passed.

Create a modern, minimal, premium music player interface inspired by the simplicity of Apple Music and the usability of Spotify, without copying their branding or proprietary assets.

Design requirements:

- Native XML layouts.
- Dark mode, light mode and AMOLED black mode.
- Material Design components compatible with XML.
- Responsive layouts.
- Smooth but minimal animations.
- Accessible typography.
- Large touch targets.
- Edge-to-edge layout.
- Bottom navigation.
- Persistent mini-player.
- Expandable full-screen player.
- Efficient RecyclerView lists.
- Dynamic album artwork colors with accessible contrast.

Application screens:

1. Home
2. Music library
3. Search
4. Now playing
5. Playlists
6. Favourites
7. Storage dashboard
8. Compression manager
9. Import manager
10. Equalizer
11. Settings
12. About and open-source licences

Avoid excessive gradients, glass effects, unnecessary cards and expensive animations.

## 7. Performance engineering

**Status: Partial.** The measured unsigned release APK is 3,070,643 bytes. The benchmark module and device profiling script are ready. The 10,000-track Room test passed on an Android 15 emulator. Cold-start, memory, scrolling and battery targets have not been measured on the stated Pixel 4a reference device.

Optimize the application for low-end and mid-range Android devices.

Initial engineering targets:

- Release APK size below 25 MB where feasible.
- Cold startup below 1.5 seconds on a defined reference device.
- Idle application memory below 80 MB where feasible.
- Smooth scrolling at 60 FPS on supported devices.
- Minimal battery drain during background playback.
- Efficient handling of libraries containing 10,000 or more songs.
- No blocking disk or network operations on the main thread.
- No unnecessary background services.
- No memory leaks.
- No aggressive polling.
- No unnecessary wake locks.

Use Android Profiler, Macrobenchmark and other appropriate profiling tools.

Treat these values as engineering targets, not guaranteed results. Measure actual performance and document the testing environment.

## 8. Application architecture

**Status: Partial.** Java, XML, Gradle, Room, LiveData, a repository, ViewModel, Media3 ExoPlayer and MediaSessionService are in place. Discovery uses MediaStore. User-selected files and folders use the Storage Access Framework. Automated coverage verifies 10,000-track ingestion, playlists, playback and codec copies. The app is still a single module, and there is no distinct domain/use-case module yet.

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

**Status: Partial.** The app has no Internet permission, account, analytics or tracking. It uses scoped read grants, a private optimized-copy directory, a non-exported FileProvider and source validation for playback. Data and performance reports document storage behavior. Security review and device testing for revoked grants remain pending.

- Follow Android scoped storage requirements.
- Request only essential permissions.
- Use Android Keystore for sensitive credentials if introduced.
- Validate imported files.
- Handle malformed audio files safely.
- Prevent path traversal vulnerabilities.
- Use HTTPS for optional network integrations.
- Do not hardcode credentials.
- Do not collect unnecessary personal information.
- Keep user music files outside the GitHub repository.
- Never upload music without explicit user authorization.

## 10. Copyright compliance

**Status: Implemented in product behavior and documentation.** The player handles user-selected or locally discovered audio. Compression keeps original files and creates private copies. The UI and repository guidance describe use with music the user owns or may use. No downloading, DRM bypass, scraping or public music distribution is implemented.

The application must operate as a personal music management tool rather than an unauthorized music distribution platform.

Do not implement:

- Unauthorized music downloading from streaming platforms.
- DRM bypass mechanisms.
- Copyrighted music scraping.
- A centralized unauthorized music catalogue.
- Unauthorized sharing of copyrighted recordings.

Support local files, authorized downloads, personal music servers and appropriately licensed music sources.

## 11. Testing requirements

**Status: Partial.** Six JVM tests passed, and nine Android 15 emulator tests passed. Coverage includes storage policy, Room playlists and history, background playback and AAC/Opus integrity. The separate cross-process playback recovery script could not run in this restricted environment. Permission edge cases, battery, accessibility, low-storage failure modes and physical-device codec coverage still need validation.

Implement:

- Unit tests using JUnit.
- Repository and database tests.
- Instrumentation tests.
- Playback lifecycle tests.
- Storage quota tests.
- Compression integrity tests.
- Permission handling tests.
- Background playback tests.
- Large music library tests.
- Process termination and recovery tests.
- Battery and memory profiling.

Handle edge cases including corrupted files, insufficient storage, interrupted compression, revoked permissions and missing metadata.

## 12. GitHub and distribution

**Status: Partial.** README, architecture, contribution, security, privacy, changelog, roadmap and testing documents are present. GitHub Actions cover debug/release builds, unit tests, emulator tests and release APK signing. Distribution checks found no personal audio or signing keys in the APK. The unsigned release APK was verified at 3,070,643 bytes. The workspace Git metadata is read-only, has no remote configured and cannot accept a commit or push. Release publication also needs an owner-selected licence and owner-controlled GitHub signing secrets.

Prepare the repository with:

- README.md
- ARCHITECTURE.md
- CONTRIBUTING.md
- SECURITY.md
- PRIVACY.md
- CHANGELOG.md
- ROADMAP.md
- Appropriate open-source licence after owner approval
- GitHub Actions build workflow
- Automated testing workflow
- Versioned APK releases
- Issue templates

Never commit signing keys, credentials, personal music files or sensitive configuration.

Support signed APK distribution through GitHub Releases for friends and family.

## 13. Development roadmap

**Progress: V1 implemented; V2 substantially implemented.** V1 playback and library features have build and emulator evidence. V2 quota, duplicate detection and compression are implemented, with AAC and Opus copies verified in emulator tests. The physical-device compatibility matrix and remaining error/interruption scenarios are pending. V3 and V4 have not started.

### V1 — Native offline music player

**Status: Substantially complete.** Core scanning, import, library, search, playlists, favourites, Media3 background playback, storage and appearance screens are implemented. Build and core emulator checks passed. Cross-process recovery and physical-device acceptance remain open.

- Project initialization.
- Music scanning and import.
- Music library.
- Media3 playback.
- Background playback.
- Search and playlists.
- Dark mode.

### V2 — Storage intelligence

**Status: Substantially complete.** Storage dashboard, quota presets and custom/unlimited limits, duplicate hashing, estimates, batch AAC/Opus encoding, progress, cancellation, retry, charge constraints and private-copy cleanup are implemented. Emulator codec tests passed. Broader source-format and hardware compatibility checks remain pending.

- Audio compression.
- Storage quotas.
- Duplicate detection.
- Batch processing.
- Storage dashboard.
- Compression quality controls.

### V3 — Premium listening experience

- Equalizer.
- Sleep timer.
- Lyrics.
- Listening statistics.
- Playlist backup and restore.
- Performance optimization.

### V4 — Personal music ecosystem

- Optional self-hosted music server.
- Personal cloud synchronization.
- Multi-device library synchronization.
- Optional authentication.
- Documented interoperability API.
- Preparation for a separate native iOS application.

## 14. Future monetization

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
