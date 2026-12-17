package com.taka.auravinyl.platform

import android.content.Context
import android.view.View
import com.taka.auravinyl.media.MediaBridge

/**
 * Release-build no-op stub. All debug capture / command providers live strictly under src/debug.
 */
object DebugBridge {
    var onSelectTab: ((Int) -> Unit)? = null
    var onSelectSubPanel: ((Int) -> Unit)? = null
    var onSearchQuery: ((String) -> Unit)? = null
    var onOpenMv: (() -> Unit)? = null
    var onToggleMotion: (() -> Unit)? = null
    var onToggleBilingual: (() -> Unit)? = null
    var onToggleMvFullscreen: (() -> Unit)? = null
    var onToggleMiniMode: (() -> Unit)? = null
    var onToggleMiniOverlay: (() -> Unit)? = null
    var onOpenBiliDialog: ((Boolean) -> Unit)? = null
    var onOpenLiked: (() -> Unit)? = null
    var onOpenPlaylist: ((Int) -> Unit)? = null
    var onOpenCurated: ((Int) -> Unit)? = null
    var onToggleFloatingLyrics: (() -> Unit)? = null
    var onToggleCinemaDim: (() -> Unit)? = null
    var onOpenByokDialog: ((Boolean) -> Unit)? = null
    var onOpenSanctuaryDialog: ((Boolean) -> Unit)? = null
    var onSetSoundstage: ((Int) -> Unit)? = null
    var onSetAmbientScene: ((Int) -> Unit)? = null
    var onEnterCompanion: ((Boolean) -> Unit)? = null
    var onPlayQuickIndex: ((Int) -> Unit)? = null
    var onDumpState: (() -> String)? = null

    fun attachView(view: View) = Unit
    fun attachLyricsView(view: View) = Unit
    fun attachMediaBridge(bridge: MediaBridge) = Unit
    fun register(appContext: Context) = Unit
}
