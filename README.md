# Aura Music — PICO Spatial Music, Soundstage & Focus Companion

> **【PICO Space Program 参赛作品】**  
> Built natively with **Kotlin + Jetpack Compose + PICO Spatial SDK 6.3.4 + Media3 ExoPlayer** for PICO OS 6 Spatial Computing.  
> Licensed under the [MIT License](LICENSE).

Aura Music reimagines listening and focusing in **Shared Space** as a calm, tactile stereoscopic companion — combining dynamic full-bleed album cover art, real Z-axis depth, a detachable floating spatial lyrics window with live PCM audio filament, real-time stereo soundstage DSP, an offline procedural ambient focus synthesizer with music sidechain ducking, and one-tap Shared-Space Companion Mode.

---

## What's New in V1.2.1

1. **Native PICO Spatial Glass & Apple Music–Inspired Stereoscopic Overhaul (`AuraMotionArt.kt`, `NowPlayingComponents.kt`, `HomePage.kt`)**
   - Lowered backdrop tint to `0.36` on PICO OS 6's native frosted-glass window container (`materialbackground=1`), letting real room passthrough breathe behind the cover art while eliminating distracting background motion.
   - Single-focal-motion album stage (`+36dp` Z-depth) with live PCM beat-scale & ambient halo, 44dp borderless pure-icon circle controls with delayed spatial hover tooltips, and strict 4-radius / 6-type-scale concentric design tokens.
   - Optical depth-of-field spatial lyrics (`28sp` uniform size to eliminate relayout jumps, `1–3dp` progressive blur + opacity falloff + `+24dp` Z-protrusion on the active line) and proper `+60dp` Z-layering on all modals to prevent stereoscopic Z-fighting.

2. **Real-Time Stereo Soundstage DSP (`SpatialAudioProcessor.kt`, `SpatialAudioEngine.kt`)**
   - Custom zero-allocation `Media3` `BaseAudioProcessor` (zero extra Android permissions) tuned specifically for PICO open-ear spatial temple speakers:
     - **原声直出 (`ORIGINAL`)**: bit-transparent pass-through.
     - **空间宽声场 (`SPATIAL_WIDE`)**: 150Hz Side high-pass (keeps low bass mono-tight to prevent open-ear acoustic cancellation), clean >150Hz Mid-Side widening with `-2dB` headroom, and true attack/release envelope limiting.
     - **温暖音乐厅 (`CONCERT_HALL`)**: 2-stage Schroeder allpass diffuser feeding 4 decorrelated damped early-reflection lines.
     - **深夜人声 (`LATE_NIGHT`)**: warm mid presence + slow ~450ms dynamic leveling targeting `-3dBFS`.
   - Click-free 40ms wet crossfade on mode switching.
   - Cross-buffer 3-band + beat-pulse PCM telemetry delayed via a 7-slot (~224ms) ring buffer to align visual halo & waveform with actual `AudioSink` speaker output.

3. **Offline Procedural Ambient Focus Synthesizer (`AmbientSoundscapeEngine.kt`)**
   - Pure-DSP stereo `AudioTrack` synthesizer (48kHz native output, `THREAD_PRIORITY_AUDIO`, zero copyright, zero network, zero APK asset bloat): **窗外细雨 (Rain)**, **深夜壁炉 (Fireplace)**, **黑胶暖噪 (Vinyl)**, and **山谷夜风 (Night Wind)**.
   - Built with Paul Kellet 3-pole pink noise, smooth random-walk organic modulation, and **automatic music sidechain ducking** (`1 - 0.35 * energy`) so ambient soundscapes gently breathe around active music.

4. **True Shared-Space Companion Mode (`HomePage.kt`, `FloatingLyricsWindow.kt`)**
   - One tap on **伴侣** (or **雨夜专注伴侣** inside 声场与氛围) shrinks Aura Music into a `340×340dp` silent floating album cover and detaches the `760×186dp` floating spatial lyrics window **without entering Full Space**, so your Mac PICO Connect screen, browser, or reading windows remain right beside Aura Music.
   - Optional Full-Space **沉浸暗场** (`Stage(Brightness.Dim)`) is available inside the Sound & Ambience panel with clear visibility of its Full-Space behavior.

5. **Pluggable, Legally Clear Audio Source Layer (`SourcePolicy.kt`, `LocalMusicRepository.kt`, `MediaBridge.kt`)**
   - **Full-Path Spotify Spatial Companion**: connects via Spotify PKCE BYOK (`auramusic://callback`) and Android `MediaSession` (`playFromSearch` + silent background wake), routing personal playlists, search, and discovery tracks directly to Spotify without 2D window popups.
   - **Local Music Folder (`本地曲库`)**: uses Android SAF (`ACTION_OPEN_DOCUMENT_TREE`, zero storage permissions) to scan user-owned MP3/M4A/FLAC/WAV/OGG folders with embedded album art extraction and full real-time Spatial Soundstage DSP.
   - **Bundled CC0 1.0 Lo-Fi Demo Tracks (`assets/demo_music/`)**: ships 3 full-length 48kHz stereo public-domain Lo-Fi tracks (*First Snow*, *Blue Skies* by HoliznaCC0; *Low Under the Stars* by pickentcode — all CC0 1.0, full attribution in `assets/demo_music/LICENSES.md`) with custom minimalist cover art, playable offline right out of the box through all 4 Spatial Soundstage DSP modes.
   - **Universal External Player Control**: controls Spotify, Apple Music, 汽水音乐 (`com.luna.music`), and other Android music apps via standard `MediaSession` APIs.
   - **Public Metadata & Previews**: track discovery, 30-second previews, and synced lyrics come from public catalog APIs (iTunes / Deezer / LRCLIB). Experimental third-party sources are strictly compiled out (`ENABLE_EXPERIMENTAL_SOURCES = false`) by default and in all Release builds.

---

## Architecture Overview

```text
Media3 ExoPlayer (SpatialAudioEngine)
  └── SpatialAudioProcessor (PCM 16-bit Stereo DSP + 3-Band Beat Analyzer + 7-Slot Latency Ring)
        └── SpatialPlaybackStateBus (StateFlow<AudioEnergySnapshot> + Shared-Space Snapshot)
              ├── AuraMotionArt (Leaf Canvas Halo & GPU graphicsLayer Beat Scale)
              ├── FloatingLyricsWindow (Leaf 28-Bar Luminous Audio Filament + Z-Protruding Lyrics)
              ├── SpatialSoundSanctuaryOverlay (Leaf 6-Bar Live Meter + DSP/Ambient Controls)
              └── AmbientSoundscapeEngine (Pure-DSP Stereo AudioTrack + Music Sidechain Ducking)
```

### Key Source Files

| File | Responsibility |
| --- | --- |
| `data/SourcePolicy.kt` | Compile-time compliance gate (`ENABLE_EXPERIMENTAL_SOURCES = false` in Release) |
| `data/LocalMusicRepository.kt` | Bundled licensed demo manifest loader (`assets/demo_music/`) + zero-permission SAF local folder audio scanner |
| `media/MediaBridge.kt` | Universal Android `MediaSession` controller with priority Spotify background playback (`playFromSearch` + silent wake) and multi-player sync |
| `media/SpatialAudioProcessor.kt` | Zero-allocation Media3 `BaseAudioProcessor`: M/S widening, Schroeder hall diffusion, envelope limiter, latency-aligned PCM energy telemetry |
| `media/AmbientSoundscapeEngine.kt` | Procedural stereo ambient focus synthesizer (Rain / Fireplace / Vinyl / Night Wind) with sidechain ducking |
| `media/SpatialAudioEngine.kt` | Media3 `ExoPlayer` playback engine with automatic preview fallback and PICO OS 6 audio-focus handling |
| `data/SpatialPlaybackStateBus.kt` | Process-local state bus synchronizing Main Window, Detached Floating Lyrics Window, and live PCM energy |
| `content/NowPlayingComponents.kt` | Modular Now Playing glass pills, track metadata/seek bar, transport, and right panel controls |
| `content/SpatialSoundSanctuaryOverlay.kt` | Frosted glass modal for Soundstage DSP, Ambient Focus Mixer, Cinema Dimming, and Companion Preset |
| `content/FloatingLyricsWindow.kt` | Independent `760×186dp` Shared Space floating spatial lyrics window (`WindowContainer`) |
| `content/AuraMotionArt.kt` | Stereoscopic Z-depth album stage, liquid aurora backdrop, and PICO `spatialHoverEffect` modifiers |

---

## Extending Aura Music (For Developers)

### Add a Custom Soundstage DSP Mode
1. Add a new enum entry to `SpatialSoundstageMode` in `media/SpatialAudioProcessor.kt`.
2. Add a branch in `SpatialAudioProcessor.queueInput()` (`when (activeModeInternal)`). Keep per-sample processing allocation-free; output is automatically protected by the 40ms wet crossfade and envelope limiter.
3. The new mode automatically appears in `SpatialSoundSanctuaryOverlay.kt`.

### Add a Custom Procedural Ambient Scene
1. Add a new enum entry to `AmbientScene` in `media/AmbientSoundscapeEngine.kt`.
2. Implement the per-sample stereo synthesis branch in `AmbientSoundscapeEngine.runSynthLoop()` using the pre-computed Paul Kellet pink noise (`pinkL`/`pinkR`), brown noise (`brownL`/`brownR`), and organic random-walk modulators (`walkL`/`walkR`).
3. Sidechain ducking, click-free fade-out, scene crossfade, and UI selector pills work automatically.

---

## Build Environment (PICO Vibe Lab Compatible)

- **Gradle Wrapper**: `8.13`
- **Android Gradle Plugin (AGP)**: `8.13.2`
- **Kotlin**: `2.1.20`
- **PICO Spatial SDK BOM**: `com.pico.spatial:bom:6.3.4`
- **Media3 ExoPlayer**: `1.5.1`
- **SDK**: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 35`
- **JVM**: `11` (JDK 17 compatible)

### Build Locally

```bash
./gradlew assembleRelease
```

> Release builds compile cleanly without any `keystore/` or `local.properties` secrets (designed for PICO Vibe Lab cloud build & signing).

---

## Data Sources & Compliance

- **Pluggable Audio Architecture**:
  - **Bundled Demo (`assets/demo_music/`)**: Plays explicitly licensed local demo tracks (`LICENSES.md`) through our custom Spatial Soundstage DSP.
  - **Local Folder (`本地曲库`)**: Users can import their own local music folders via Android SAF (`ACTION_OPEN_DOCUMENT_TREE`, no `READ_MEDIA_AUDIO` permission required) and enjoy full Spatial DSP.
  - **External App Control**: Acts as a native PICO OS 6 spatial companion front-end for **Spotify** (with PKCE BYOK Connect + background `MediaSession` routing), Apple Music, 汽水音乐, and other installed Android music players via standard `MediaSession` APIs (audio stays in the external app).
- **Built-in Ambience**: 100% procedurally synthesized in real time via Kotlin DSP (`AmbientSoundscapeEngine.kt`); zero third-party audio samples are bundled.
- **Metadata & Previews**: Track discovery metadata, 30-second audio/MV previews, and synced lyrics are fetched from public catalog endpoints (iTunes Search API / Deezer API / LRCLIB). Experimental third-party sources are compiled out (`ENABLE_EXPERIMENTAL_SOURCES = false`) in all Release builds. All media copyrights belong to their respective owners.
