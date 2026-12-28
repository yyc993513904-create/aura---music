package com.taka.auravinyl.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Pure PICO OS 6 Mixed-Reality Dimmed Stage.
 *
 * Intentionally renders zero 3D props, zero fake lights, and zero skyboxes —
 * letting PICO OS 6 native Brightness.Dim gently dim the user's real physical room
 * behind the clean centered album cover, zero-latency 48-bar melody spectrum, and optional lyrics.
 */
@Composable
fun AuraRoomLightfieldStage() {
    Box(modifier = Modifier.fillMaxSize())
}
