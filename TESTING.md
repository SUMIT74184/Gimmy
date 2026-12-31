# Testing

The CI workflows run the Android build, lint, JUnit and an API 35 emulator. Automated coverage includes quota arithmetic, 10,000-track Room ingestion, playlist cleanup, history updates and AAC or Opus copy integrity where an encoder is available.

## Device checks before release

| Area | Procedure |
| --- | --- |
| Permissions | Deny audio discovery, import a file using the picker, then grant discovery. Revoke both grant types and confirm the app can still open and skip inaccessible tracks. |
| Playback | Play and seek in a mixed-format queue. Check next, previous, shuffle, repeat and stop. Turn the screen off and test notification, Bluetooth and lock screen controls. Unplug headphones and interrupt audio focus. |
| Recovery | Pause after seeking, stop the app process and return to the player. Confirm the saved track and position. Test rotation, loss of source access and malformed tracks. |
| Storage | Check a nested import and a 10,000-item library. Test duplicate detection against same-size files with different contents. Lower the quota below existing usage and confirm new copies are blocked and existing copies remain present. |
| Compression | Compare source and output duration and listen for truncation on physical devices. Test different sample rates, corrupted input, unsupported codecs, low disk space, cancellation, interruption, retry and charging constraints. |
| Accessibility | Check 200% font size, TalkBack, portrait and landscape layouts, three-button navigation, and each appearance mode. |

## Performance measurements

Reference device for the first pass is a Pixel 4a on Android 13. Record build version, device state, library size and audio format with each measurement. Use Android Studio Profiler and Perfetto for memory, frame timing and CPU. Record cold launches under the same conditions and inspect battery use during a screen-off playback session. Report APK size from the signed release artifact.

Targets are a release APK under 25 MB, cold launch under 1.5 seconds on the reference device, idle memory under 80 MB where feasible and smooth 60 FPS scrolling. These targets still require measurements.

Run `./gradlew :app:installBenchmark :benchmark:connectedBenchmarkAndroidTest` on the physical reference device to collect ten cold launches and Perfetto traces. The benchmark target uses release optimization and a debug signature. Run `bash scripts/profile-device.sh` on the same device for an adb cross-check and idle process memory.

## Process recovery

After installing the debug app and its test APK on a dedicated emulator, run `bash scripts/test-recovery.sh`. The script force-stops Gimmy between two test processes to check that the paused playback checkpoint survives.

## Verification

Six JVM tests passed. Android lint reported zero errors and 31 warnings. Nine tests passed on an Android 15 emulator, including background playback and Opus and AAC compression integrity. The ordinary emulator suite skips the checkpoint test because that test takes two instrumentation processes.

The unsigned release APK is 3,070,643 bytes. The distribution check confirmed that it contains the bundled dependency notices and excludes personal audio and signing files.
