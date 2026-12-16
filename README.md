# Aura Music — PICO Spatial Music & MV Companion

> **【PICO Space Program 参赛作品】**  
> Built natively with **Kotlin + Jetpack Compose + PICO Spatial SDK 6.3.4** for PICO OS 6 Spatial Computing.

Aura Music reimagines music listening in Shared Space as a calm, tactile stereoscopic sanctuary — combining dynamic full-bleed album cover art, real Z-axis spatial depth, a detachable floating spatial lyrics teleprompter window, mixed-reality cinema passthrough dimming, and silent mini-cover ambient mode.

---

## Core Spatial Highlights

1. **True Stereoscopic Z-Depth Hierarchy & Spring Hover (`AuraMotionArt.kt`, `HomePage.kt`)**
   - Album cover art floats dynamically along the Z-axis (`+38dp`–`+44dp` when playing, settling smoothly on pause) with native PICO `spatialHoverEffect` + `spring` pop-out micro-interactions on cards and controls.
   - Synced bilingual lyrics protrude along the Z-axis (`+24dp` active singing line, `+8dp` adjacent lines, `0dp` distant lines) for effortless spatial legibility without visual clutter.

2. **Shared Space Detached Floating Spatial Lyrics (`FloatingLyricsWindow.kt`, `SpatialPlaybackStateBus.kt`)**
   - Tap **浮词** in Now Playing or Mini Cover mode to spawn an independent, draggable `760×186dp` translucent glass `WindowContainer` (`AuraFloatingLyricsWindow`) above your workspace.
   - Displays live Z-protruding bilingual lyrics (`+20dp`) with tap-to-reveal playback controls and translation toggle while you browse, code, or read in other Shared Space apps.

3. **Mixed-Reality Cinema Passthrough Dimming (`Main.kt`, `SpatialVideoPlayer.kt`)**
   - Tap **暗场** in Now Playing or the 1080p MV Cinema to invoke PICO's `Stage(brightness = Brightness.Dim)` with `StageStyle.Mixed`, gently dimming the physical room behind the floating glass canvas.

4. **Silent Mini Cover Mode (`340×340dp`)**
   - Inspired by spatial ambient widgets: collapse the full player into a pure floating album cover frame; controls appear only on hover/tap.

5. **Zero-Login Out-of-the-Box Experience + Optional Spotify BYOK & Bilibili MV**
   - Works immediately on fresh install with the built-in `SpatialAudioEngine` curated showcase tracks, synced bilingual lyrics, dynamic artwork, and multi-window spatial interactions — no account required.
   - Optional **Spotify Web API (PKCE + BYOK)** integration (users enter their own Spotify Client ID directly inside the app; zero hardcoded credentials in source/release builds) and **Bilibili QR login** for up to 1080p spatial MV cinema playback.

---

## Build Environment (PICO Vibe Lab Compatible)

- **Gradle Wrapper**: `8.13`
- **Android Gradle Plugin (AGP)**: `8.13.2`
- **Kotlin**: `2.1.20`
- **PICO Spatial SDK BOM**: `com.pico.spatial:bom:6.3.4`
- **SDK**: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 35`
- **JVM**: `11` (JDK 17 compatible)

### Build Locally

```bash
./gradlew assembleRelease
```

> Release builds compile cleanly without any `keystore/` or `local.properties` secrets (designed for PICO Vibe Lab cloud build & signing).
