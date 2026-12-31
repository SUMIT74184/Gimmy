# Testing

The CI workflows run the Android build, lint, JUnit and an API 35 emulator. Automated coverage includes quota arithmetic, 10,000-track Room ingestion, playlist cleanup, history updates and AAC or Opus copy integrity where an encoder is available. Screen tests check that a launch creates the main screen once, that the chosen mode and accent apply, that no screen reads disk on the main thread, and that closed screens leave memory.

`LibraryMergeTest` runs hundreds of random editing sessions on three simulated phones and checks that they always end up with the same library. `supabase/tests/access_test.sql` checks the database rules.

## Device checks before release

| Area | Procedure |
| --- | --- |
| Permissions | Deny audio discovery, import a file using the picker, then grant discovery. Revoke both grant types and confirm the app can still open and skip inaccessible tracks. |
| Playback | Play and seek in a mixed-format queue. Check next, previous, shuffle, repeat and stop. Turn the screen off and test notification, Bluetooth and lock screen controls. Unplug headphones and interrupt audio focus. |
| Recovery | Pause after seeking, stop the app process and return to the player. Confirm the saved track and position. Test rotation, loss of source access and malformed tracks. |
| Accounts | Sign up with an email address and open the link on the phone. Sign in with Google and cancel once. Reset a password. Sign in on a second phone and check playlists, favourites and play counts. Edit both phones offline, reconnect and compare them. Sign out, switch accounts and delete an account. |
| Storage | Check a nested import and a 10,000-item library. Test duplicate detection against same-size files with different contents. Lower the quota below existing usage and confirm new copies are blocked and existing copies remain present. |
| Compression | Compare source and output duration and listen for truncation on physical devices. Test different sample rates, corrupted input, unsupported codecs, low disk space, cancellation, interruption, retry and charging constraints. |
| Accessibility | Check 200% font size, TalkBack, portrait and landscape layouts, three-button navigation, and each appearance mode. |

## Performance measurements

Reference device for the first pass is a Pixel 4a on Android 13. Record build version, device state, library size and audio format with each measurement. Use Android Studio Profiler and Perfetto for memory, frame timing and CPU. Record cold launches under the same conditions and inspect battery use during a screen-off playback session. Report APK size from the signed release artifact.

Targets are a release APK under 25 MB, cold launch under 1.5 seconds on the reference device, idle memory under 80 MB where feasible and smooth 60 FPS scrolling. They have not been measured on the reference device yet. The emulator results below show relative change only.

Run `./gradlew :app:installBenchmark :benchmark:connectedBenchmarkAndroidTest` on the physical reference device. It collects ten launches each for cold with the baseline profile, cold without compilation and warm, then scrolls a library of 10,000 test tracks. The scrolling benchmark adds those tracks to the installed app, so use a test device or uninstall Gimmy afterwards. The benchmark target uses release optimization and a debug signature. Run `bash scripts/profile-device.sh` on the same device for an adb cross-check and idle process memory.

### Emulator results · December 31, 2026

Android 15 x86_64 emulator with 4 cores, 2 GB of memory and software graphics, using the release-optimized build. Software graphics add several hundred milliseconds to each launch and make the frame times in the scrolling benchmark unusable.

| Measurement | Before | After |
| --- | --- | --- |
| Main screen created per cold launch, phone in light mode | 2 times | Once |
| Main thread time from process start to the first draw, median of 10 | 121 ms | 80 ms |
| Cold launch to the first frame, median of 14 | 866 ms | 833 ms |
| Cold launch until the library is usable, median of 10 | Not measured | 937 ms |
| Main thread time per frame, scrolling 10,000 tracks | Not measured | 0.9 ms median, 7.8 ms at the 99th percentile |
| Idle memory (PSS) with 10,000 tracks | Not measured | 39 MB |

“Before” is commit `282ce28`. Both builds were compiled with their own baseline profile and measured in alternating rounds. The test tracks have no artwork, so memory and scrolling need checking with real album art.

### Battery

Charge the phone, unplug it and run `adb shell dumpsys batterystats --reset`. Play music with the screen off for an hour, then compare the Gimmy entry in `adb shell dumpsys batterystats com.gimmy.player` with battery saver playback on and off.

### Baseline profile

After changing launch code or a main screen, run `ANDROID_SERIAL=<emulator> bash scripts/update-baseline-profile.sh` on an Android 13 or later emulator and commit the files in `app/src/main/baselineProfiles`. The script reinstalls Gimmy on that device.

## Process recovery

After installing the debug app and its test APK on a dedicated emulator, run `bash scripts/test-recovery.sh`. The script force-stops Gimmy between two test processes to check that the paused playback checkpoint survives.

## Verification

Seven JVM tests passed. Android lint reported zero errors and 39 warnings. Sixteen tests passed on an Android 15 emulator, including background playback, Opus and AAC compression integrity and the screen tests. The ordinary emulator suite skips the checkpoint test because that test takes two instrumentation processes. It passed separately through `scripts/test-recovery.sh`.

The unsigned release APK is 3,291,626 bytes. The distribution check confirmed that it contains the bundled dependency notices and excludes personal audio and signing files.
