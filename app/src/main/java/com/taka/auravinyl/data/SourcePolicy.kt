package com.taka.auravinyl.data

import com.taka.auravinyl.BuildConfig

/**
 * Compile-time source selection for music. MV cinema has a separate switch.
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
    // A cover may request the permitted video-only representation. This
    // never enables Bilibili as a player, soundtrack or translation source.
    const val bilibiliCanvasEnabled: Boolean = true
    const val bilibiliMvEnabled: Boolean = false
    val experimentalEnabled: Boolean = BuildConfig.ENABLE_EXPERIMENTAL_SOURCES
}
