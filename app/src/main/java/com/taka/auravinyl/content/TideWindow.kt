package com.taka.auravinyl.content

import android.util.Log
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import com.pico.spatial.ui.platform.LocalSpatialContainerStateManager
import com.pico.spatial.ui.platform.containers.SpatialNavigator

/** Only the player navigator owns the main window ID. A Stage navigator owns another ID. */
internal class TideWindow(
    val session: TideSession,
    private val player: View,
    private val navigator: SpatialNavigator
) {
    companion object {
        var current by mutableStateOf<TideWindow?>(null)
        fun touchView(s: TideSession): View? = current?.takeIf { it.session === s }?.stage
    }

    private var stage by mutableStateOf<View?>(null)
    private var needsRestore = false
    var refreshingCover by mutableStateOf(false)

    fun park(view: View) {
        if (session.closed || !session.target || !session.visible || session.ramp < 1f) return
        // Some shells render both containers in the same host. Never minimize our only input.
        if (view.rootView === player.rootView || !view.isAttachedToWindow || view.width == 0 || view.height == 0) {
            session.note("window_fixed")
            return
        }
        needsRestore = runCatching { navigator.minimizeWindowContainer() }
            .onFailure { Log.w("TideRide", "Player window cannot minimize", it) }.getOrDefault(false)
        if (needsRestore) stage = view
        session.note(if (needsRestore) "window_minimized" else "window_fixed")
    }

    fun restore() {
        stage = null
        if (!needsRestore) return
        // An interrupted Stage can finish before the system releases its focus.
        // Keep the restore pending so the post-close path can make another attempt.
        needsRestore = !runCatching { navigator.restoreWindowContainer() }
            .onFailure { Log.w("TideRide", "Player window cannot restore", it) }.getOrDefault(false)
        session.note(if (needsRestore) "window_restore_pending" else "window_restored")
    }
}

@Composable
internal fun TideStageInput() {
    val window = TideWindow.current ?: return
    val s = window.session
    val view = LocalView.current
    val container = LocalSpatialContainerStateManager.current
    // Preserve this effect across the target flip. Disposing it at the start of
    // the return would restore the player and stop the Stage's frame clock.
    val holdStage by remember(s, view) {
        derivedStateOf {
            s.visible && (if (s.target) s.ramp == 1f else s.ramp > 0f && TideWindow.touchView(s) === view)
        }
    }
    if (!holdStage) return

    // The cover needs the real window transform until registration finishes.
    // On loss of Stage focus, restore once and keep the window fallback for this visit.
    val onstage by container.isOnstage
    val focused by container.isFocused
    DisposableEffect(window, view) {
        if (s.target && onstage && focused) window.park(view)
        onDispose { window.restore() }
    }
    if (!onstage || !focused) {
        SideEffect { window.restore() }
    } else if (TideWindow.touchView(s) === view) {
        // Player pixels have no meaning on this separate fullscreen canvas.
        // Only the measured 3D mesh reunites here. The actual player resumes
        // the portrait at the very end of the return.
        if (s.target) TideReturn(s)
    }
}
