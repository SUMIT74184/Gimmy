# Changelog

## Unreleased · 0.1.0

- Java and XML player with a local library, document and folder import, playback controls, playlists, favourites and play history.
- Storage dashboard, duplicate checks, quotas and a device-dependent compression queue.
- Android CI, automated test sources and a signed draft release workflow.
- Dark, album-art-led interface based on the Spotify-inspired design from getdesign.md, documented in DESIGN.md. Dark is now the default appearance.
- Sidebar with Account, Manage account, Settings and Appearance. The profile stays on the device.
- Accent colours: twelve named choices and a custom colour slider, checked for readable contrast in light, dark and AMOLED modes.
- Faster launch: the main screen is no longer created twice, background services start after the first frame, and a baseline profile ships with release builds.
- Optional battery saver playback, startup and scrolling benchmarks, and tests for main thread disk access and leaked screens.
- Smooth transitions between pages, tracks and the full-screen player, with a play and pause morph. They follow the system “Remove animations” setting.
- New wave logo and app icon, waves in the sidebar, and brown in place of green as the default colour. Grey is a new accent choice.
- Accounts with email or Google sign-in. Favourites, playlists, play counts and your name sync between phones through Supabase, and music files stay on the device.
- A loading screen for sign-in and other waits, and a spinner when a library page takes longer than usual.
