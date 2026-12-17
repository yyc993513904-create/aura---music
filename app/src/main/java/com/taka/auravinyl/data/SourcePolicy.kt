package com.taka.auravinyl.data

import com.taka.auravinyl.BuildConfig

/**
 * Compile-time audio/video source compliance gate.
 *
 * - Release builds (`ENABLE_EXPERIMENTAL_SOURCES = false`):
 *   Strictly uses legally clear pluggable sources only:
 *   1. Bundled licensed demo tracks (`asset:///demo_music/`) -> full Spatial DSP
 *   2. User's own local SAF folder (`content://`) -> full Spatial DSP
 *   3. External music apps (Qishui Music / Spotify / Apple Music / etc.) via MediaSession control
 *   4. Official public metadata & 30s iTunes previews
 * - Debug builds (`ENABLE_EXPERIMENTAL_SOURCES = true`):
 *   Retains personal experimental sources for local testing.
 */
object SourcePolicy {
    val experimentalEnabled: Boolean = BuildConfig.ENABLE_EXPERIMENTAL_SOURCES
}
