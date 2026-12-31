# Design

Gimmy's interface follows the [Spotify-inspired DESIGN.md from getdesign.md](https://getdesign.md/spotify/design-md), adapted from a web page to a native Android app. The interface stays achromatic so album art supplies the color. Gimmy keeps its own name and wave mark and uses no Spotify logo, artwork or font.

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
| Accent | `colorPrimary` | `#C9935F` | `#7A4A2A` |
| On accent | `colorOnPrimary` | `#000000` | `#FFFFFF` |
| Outline | `colorOutline` | `#7C7C7C` | `#7C7C7C` |
| Progress track | `colorOutlineVariant` | `#4D4D4D` | `#CBCBCB` |
| Error | `colorError` | `#F3727F` | `#B4233A` |

- Dark is the default appearance. The source design is dark only, so the light palette is Gimmy's own neutral counterpart. Its brown is darker because `#C9935F` is too faint on white.
- AMOLED black changes the background to `#000000` and keeps the other dark values.
- Use `colorPrimary` for playback, active states, primary actions and the Gimmy mark. Everything else is neutral. It is brown until the user picks another accent, so never use `@color/accent` directly in a layout.
- The now playing screen blends 30% of the artwork's center color into the background and fades it out down the screen.

### Accent choices

The Appearance screen offers Gimmy brown, grey, black and white, nine named colours, and a slider with 36 hues in a vivid and a softer strength. Each choice is a small style with its own light and dark `colorPrimary`, applied over the theme in `Appearance.apply`.

`scripts/generate-accents.py` writes these colours and stops if any of them has less than 4.5:1 contrast with the backgrounds it appears on or with the text on top of it. Saved choices refer to positions in that list, so add new accents at the end.

## Logo

The mark is a G whose bar becomes a sound wave.

| File | Use |
| --- | --- |
| `ic_wave` | The mark inside the app and on the Home tab. Tint it with `colorPrimary`. |
| `ic_gimmy` | The launcher icon: the cream mark on brown waves, with a one-colour version for themed icons |
| `sidebar_waves` | Faint waves in the accent colour behind the profile in the sidebar |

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
| `Gimmy.Button` | Accent pill for the main action. This is the default button style. |
| `Gimmy.PillButton` | Dark pill for secondary actions on the background |
| `Gimmy.OutlinedButton` | Outlined pill for secondary actions inside cards and beside a play button |
| `Gimmy.PlayButton` | Accent circle for playing or pausing |
| `Gimmy.IconButton` | Plain circle for other icon controls. Give each one a content description. |
| `Gimmy.IconButton.Toggle` | Shuffle and repeat. Set `activated` for the accent icon and filled circle. |
| `Gimmy.Input` | Pill text field |
| `Gimmy.Sidebar` | Navigation drawer, opened from the menu button |
| `Gimmy.Card` with `setting_row` | Grouped rows on the Account, Manage account and Settings screens |
| `loading.xml` with `Loading.show` | Full-screen wait that blocks everything else, such as signing in. Say what is happening. |
| `Gimmy.Section` | Heading above a card |

- Corners are 4dp on small artwork, 6dp on large artwork, and 8dp on cards and dialogs. Buttons and inputs are full pills or circles.
- Space elements in steps of 4dp or 8dp, with 16dp screen margins.
- Keep touch targets at 48dp or larger.
- The mini-player has 8dp elevation and dialogs have 24dp.

## Motion

Animations are short and explain a change. They live in `ui/Motion.java`, `res/anim` and `res/animator`.

| Change | Motion | Time |
| --- | --- | --- |
| Open a page or library filter | The old page fades out. The new one fades in and grows from 96% once its tracks are ready. | 90ms out, 220ms in |
| Mini-player or empty message appears | Fades in while rising 16dp | 220ms |
| Open or close the full-screen player | Slides up from the bottom and back down | 320ms, 220ms |
| Change track | Title, artist and artwork fade across. The background blends to the new artwork color. | 90ms out, 220ms in |
| Play or pause | The icon morphs | 200ms |
| Press an icon or play button | Shrinks to 92% and eases back | 80ms, 180ms |
| Open the keyboard | The mini-player and navigation bar move with it | System |

- Animate only opacity, scale and position. The Storage screen is the exception: its card resizes when Cancel or Retry appears.
- Change text and lists while they are hidden, so old and new content never mix.
- Android's “Remove animations” setting must make every change instant. Check `ValueAnimator.areAnimatorsEnabled()` for effects that do not follow it, such as Glide crossfades.
