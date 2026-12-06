# Sky

Sky is a live wallpaper for Android. It shows a sky that changes through
the day: a vertical gradient that blends between ten fixed skies, four soft,
blurred swirls that take their colours from the sky, and a fine grain on
top.

The app does not connect to the internet. It has no INTERNET permission, no
account, no analytics, no advertising and no tracking, and it uses no Google
Play Services, Firebase or other closed-source library. It uses only the
clock and the time zone of the phone.

Licence: [GNU AGPL-3.0](LICENSE).

| 06:12 Blue Hour | 12:04 High Noon | 18:22 Sunset Fire | 23:30 Midnight |
| --- | --- | --- | --- |
| ![](app/src/test/screenshots/sky_0612_blue_hour.png) | ![](app/src/test/screenshots/sky_1204_high_noon.png) | ![](app/src/test/screenshots/sky_1822_sunset_fire.png) | ![](app/src/test/screenshots/sky_2330_midnight.png) |

## What the app does

- **Live wallpaper** (default). Select "Sky" in the system wallpaper
  settings, or tap "Set the live wallpaper" in the app.
- **Changing picture** (fallback). If you select this mode in the app, a
  WorkManager task renders the current sky every 15 minutes (swirls at a
  fixed phase, with grain) at the size of the screen, and sets it for the
  home screen and the lock screen. The task stops when you select "Live
  wallpaper" again.
- **Settings**: mode, "Moving swirls" (default off), sky ("Follow the time
  of day" or one fixed sky), grain (default on), a preview, and a button that
  opens the system screen to set the live wallpaper.

### The ten skies

The four colours are the stops of a vertical gradient at 0 %, 33 %, 67 % and
100 % from the top.

| Time  | Name              | Stop 0  | Stop 1  | Stop 2  | Stop 3  |
| ----- | ----------------- | ------- | ------- | ------- | ------- |
| 04:58 | Astronomical Dawn | #0B1026 | #1B2350 | #3A3F7A | #6E5A93 |
| 06:12 | Blue Hour         | #1E2A5A | #3E5A9A | #8FA6CF | #D7C3D3 |
| 06:47 | First Light       | #4B5E9C | #A58CB8 | #F2A7A0 | #FFD3A5 |
| 08:30 | Morning Haze      | #8FB8E0 | #BFD6EC | #E8EEF3 | #F7EFE2 |
| 12:04 | High Noon         | #2D7FD3 | #5FA4E8 | #A9CFF3 | #E9F4FD |
| 15:40 | Afternoon Gold    | #6FA3D8 | #B9C9D9 | #EBD7B1 | #F6C58A |
| 17:55 | Golden Hour       | #F2C14E | #F29A4A | #E8644C | #A63D55 |
| 18:22 | Sunset Fire       | #2B1B4A | #8A2F5E | #E8554A | #FFB45E |
| 18:48 | Dusk Violet       | #141B3D | #3D2C6B | #8C4F8E | #E58A86 |
| 23:30 | Midnight          | #04060F | #0A1024 | #14213F | #22355E |

Between two skies each stop blends linearly in sRGB. After 23:30 the sky
blends from Midnight to Astronomical Dawn at 04:58 on the next day. The
blend uses the local clock time of the phone, so on the days of a daylight
saving change the sky follows the clock, and a change of time, time zone or
daylight saving time gives the correct sky at once.

### Swirls, blur and grain

| Id | Kind   | Colours                     | Size   | Position                                  | Opacity | Motion |
| -- | ------ | --------------------------- | ------ | ----------------------------------------- | ------- | ------ |
| s1 | sweep  | c0, c2, c3, c1, c0; 40°     | 1.60 W | centre (0.50 W, 0.50 H)                   | 0.60    | one turn in 80 s, clockwise |
| s4 | sweep  | c3, c1, c0, c2, c3; 200°    | 0.90 W | centre (0.55 W, 0.70 H)                   | 0.50    | one turn in 120 s, counterclockwise |
| s2 | radial | c3 → transparent            | 0.55 W | left −0.12 W, top 0.25 H                  | 0.80    | drift 34 s and back |
| s3 | radial | c1 → transparent            | 0.50 W | right W + 0.12 W, top −0.25 H             | 0.75    | drift 46 s and back, reversed |

Draw order: gradient, s1, s4, s2, s3, grain. Each swirl is a circle,
blurred alone with a 64 dp blur. The grain is a 240 × 240 px tile of
monochrome fractal noise (as SVG feTurbulence, base frequency 0.9, 3
octaves, stitched so the tile repeats without seams, fixed seed), blended
with "overlay" at opacity 0.18. It does not move.

Implementation notes:

- The 64 dp blur is used as the standard deviation of a Gaussian, as CSS
  `blur(64px)` does. That is 168 px at 420 dpi, so the swirls have no fine
  detail. They are therefore drawn on a coarse grid (about one tenth of the
  blur radius per cell), blurred with three box blurs (a close approximation
  of a Gaussian) and scaled up with bilinear filtering. One frame of the
  swirl layer costs a few milliseconds of CPU. The same code
  (`SwirlLayer`) is used by the live wallpaper, the preview, the changing
  picture and the screenshot test.
- "Transparent at the edge" of a radial swirl is taken as the edge of its
  circle (radius = half the side).
- The drift uses the CSS `ease-in-out` curve, cubic-bezier(0.42, 0, 0.58, 1).

### Motion and battery

- The wallpaper draws only while it is visible.
- With "Moving swirls" off (default) the swirls stay at a fixed phase and
  the wallpaper draws one frame at the start of each minute.
- With "Moving swirls" on, it draws at most 30 frames per second.
- When battery saver or "Remove animations" is on, the swirls do not move.

## Battery values

Not measured yet. The measurement needs the phone; it could not be done in
the environment where the code was written.

| Setting                       | CPU time in one hour | Share of one core |
| ----------------------------- | -------------------- | ----------------- |
| Moving swirls off (default)   | *to be measured*     | *to be measured*  |
| Moving swirls on              | *to be measured*     | *to be measured*  |

How to measure: set Sky as the live wallpaper, choose the setting in the
app, go to the home screen with the screen on, and run

```sh
tools/measure-cpu.sh 3600
```

The script reads the CPU time (user + system) of the wallpaper process from
`/proc/<pid>/stat` at the start and the end of the hour.

## Build

Requirements: JDK 17 or later and the Android SDK with platform
`android-37.2` (Android 17 QPR2) and build tools 37. The minimum Android
version of the app is Android 17 (API 37).

```sh
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease        # unsigned release APK
```

The release build is not signed by the project. Sign it with your own key,
for example with `apksigner`, and never commit a key or a password. The
`.gitignore` excludes `*.jks`, `*.keystore` and `keystore.properties`.

## Install

```sh
adb install app/build/outputs/apk/debug/app-debug.apk
```

Then open "Sky" and tap "Set the live wallpaper", or select it in the
system wallpaper settings. If the system does not offer live wallpapers,
select "Changing picture" in the app.

## Testing

```sh
./gradlew :app:testDebugUnitTest            # unit and screenshot tests (JVM)
./gradlew :app:connectedDebugAndroidTest    # instrumented tests (phone or emulator)
```

- `SkyBlendTest`: the blend rule (12:04, 14:00, 02:00 over midnight, the
  daylight saving days in Europe/Zurich, 29 March and 25 October 2026). The
  expected colours are calculated in the test from the hex values.
- `SwirlGeometryTest`: size, position and colours of each swirl at time 0
  and after half of its period.
- `GrainAndMotionTest`: the grain tile repeats without seams, the overlay
  blend, the frame rate rules.
- `WallpaperScreenshotTest`: the wallpaper at 06:12, 12:04, 18:22 and 23:30 on
  a 1080 × 2400 screen (420 dpi), compared with the PNGs in
  `app/src/test/screenshots`. To record them again:
  `./gradlew :app:testDebugUnitTest -Dsky.recordScreenshots=true`.
  The pictures come from the pure-Kotlin renderer (`SkyImage`). On the phone,
  the live wallpaper draws the gradient and the grain with the GPU, so its
  pixels can differ by one or two levels from these references.
- `WallpaperServiceTest` (instrumented): the service is declared as a live
  wallpaper, the frame drawer draws on a surface, and the system wallpaper
  preview starts the service and it draws a frame.

## Permissions

| Permission | Why |
| --- | --- |
| `SET_WALLPAPER` | the "Changing picture" mode |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `ACCESS_NETWORK_STATE` | added by the AndroidX WorkManager library, which runs the 15-minute task. The app has no network constraint and no INTERNET permission. |
