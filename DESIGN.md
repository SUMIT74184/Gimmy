# Design

Gimmy's interface follows the [Spotify-inspired DESIGN.md from getdesign.md](https://getdesign.md/spotify/design-md), adapted from a web page to a native Android app. The interface stays achromatic so album art supplies the color. Gimmy keeps its own name and disc mark and uses no Spotify logo, artwork or font.

## Color

Use the theme attribute in layouts and styles. The values live in `values/colors.xml` (light) and `values-night/colors.xml` (dark).

| Role | Theme attribute | Dark | Light |
| --- | --- | --- | --- |
| Background | `colorSurface` | `#121212` | `#FFFFFF` |
| Card | `colorSurfaceContainerLow` | `#181818` | `#F6F6F6` |
| Pill, input | `colorSurfaceContainer` | `#1F1F1F` | `#EEEEEE` |
| Dialog, mini-player | `colorSurfaceContainerHigh` | `#252525` | `#F6F6F6` |
| Active toggle, placeholder | `colorSurfaceContainerHighest` | `#272727` | `#E4E4E4` |
| Primary text | `colorOnSurface` | `#FFFFFF` | `#121212` |
| Secondary text | `colorOnSurfaceVariant` | `#B3B3B3` | `#5E5E5E` |
| Accent | `colorPrimary` | `#1ED760` | `#117A37` |
| On accent | `colorOnPrimary` | `#000000` | `#FFFFFF` |
| Outline | `colorOutline` | `#7C7C7C` | `#7C7C7C` |
| Progress track | `colorOutlineVariant` | `#4D4D4D` | `#CBCBCB` |
| Error | `colorError` | `#F3727F` | `#B4233A` |

- Dark is the default appearance. The source design is dark only, so the light palette is Gimmy's own neutral counterpart. Its green is darker because `#1ED760` is too faint on white.
- AMOLED black changes the background to `#000000` and keeps the other dark values.
- Use green for playback, active states, primary actions and the Gimmy mark. Everything else is neutral.
- The now playing screen blends 30% of the artwork's center color into the background and fades it out down the screen.

## Type

The source fonts are proprietary, so Gimmy uses the Android system sans-serif. Text is bold or regular, from 12sp to 24sp.

| Style | Size | Weight | Use |
| --- | --- | --- | --- |
| `TextAppearance.Gimmy.Title` | 24sp | Bold | Screen, dialog and track titles |
| `TextAppearance.Gimmy.Feature` | 18sp | Bold | Section headings, app name |
| `TextAppearance.Gimmy` | 16sp | Regular | Track rows, body |
| `TextAppearance.Gimmy.BodyBold` | 16sp | Bold | Mini-player title |
| `TextAppearance.Gimmy.Caption` | 14sp | Regular | Artist, duration, counts |
| `TextAppearance.Gimmy.Small` | 12sp | Regular | Playback time, inactive navigation |
| `TextAppearance.Gimmy.Button` | 14sp | Bold | Capitals with 0.1em tracking |

## Components

| Style | Use |
| --- | --- |
| `Gimmy.Button` | Green pill for the main action. This is the default button style. |
| `Gimmy.PillButton` | Dark pill for secondary actions on the background |
| `Gimmy.OutlinedButton` | Outlined pill for secondary actions inside cards and beside a play button |
| `Gimmy.PlayButton` | Green circle for playing or pausing |
| `Gimmy.IconButton` | Plain circle for other icon controls. Give each one a content description. |
| `Gimmy.IconButton.Toggle` | Shuffle and repeat. Set `activated` for the green icon and filled circle. |
| `Gimmy.Input` | Pill text field |

- Corners are 4dp on small artwork, 6dp on large artwork, and 8dp on cards and dialogs. Buttons and inputs are full pills or circles.
- Space elements in steps of 4dp or 8dp, with 16dp screen margins.
- Keep touch targets at 48dp or larger.
- The mini-player has 8dp elevation and dialogs have 24dp.
