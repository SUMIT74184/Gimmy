# Roadmap

## V1 · Offline player

| Feature | Acceptance criteria |
| --- | --- |
| Discovery and import | Device songs appear after permission. File and nested folder imports remain available on relaunch when the provider retains access. Denying discovery permission still allows document imports. |
| Library and search | Users can find tracks by title, artist or album and browse artist, album, genre and folder groups when metadata is available. |
| Playlists and favourites | Users can create playlists, add and remove tracks, delete playlists and toggle favourites. Membership survives relaunch. |
| Playback | Tap a track to start its visible list. Use seek, pause, stop, skip, repeat, shuffle and edit the queue. Continue playback when the activity closes and verify notification, lock screen, audio focus and headphone behavior on devices. |
| Recovery | Restore the most recent track and checkpoint after service restart. Missing files produce an actionable error. Validate process recovery and long-running playback on devices. |
| Themes | Provide system, light, dark and AMOLED modes with readable controls and accessible labels. |
| GitHub | Build, lint and test on pull requests. Install the debug APK and validate device acceptance before a release. Configure owner-approved licensing and release signing before publishing. |

## V2 · Storage and compression

| Feature | Acceptance criteria |
| --- | --- |
| Storage dashboard | Show available space, optimized-copy size, the 5 GB default quota, configurable presets, custom and unlimited limits, and the largest tracks. Lowering the quota blocks over-limit copies and preserves files already stored. |
| Duplicate detection | Report byte-identical files among readable tracks with a known size. Two files of the same size with different bytes are separate results. |
| Compression | Estimate copy size before encoding, run eligible tracks in a cancellable batch, and offer a retry and optional charging constraint. Verify format and duration before indexing an output. |
| Copy lifecycle | Skip managed copies and equivalent completed jobs. Keep source files and require confirmation to remove optimized copies. Verify which combinations of codec, sample rate and bitrate work on each supported device. |

## Later milestones

- V3 adds listening tools, playlist portability and device profiling against the targets in the master plan.
- V4 adds optional self-hosted integrations. Accounts and library sync are built and wait for a Supabase project.
