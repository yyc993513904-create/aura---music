package com.taka.auravinyl

import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.Brightness
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.Stage
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.platform.resize.CaptionBarType
import com.pico.spatial.ui.platform.resize.ContainerResizeRestriction
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import com.taka.auravinyl.content.FloatingLyricsWindow
import com.taka.auravinyl.content.HomePage
import com.taka.auravinyl.data.SpatialPlaybackStateBus

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        // 1. Primary Spatial Window (dynamically resizes between 1180x660 Full & 340x340 Vision Pro Mini Cover)
        DefaultWindowContainer {
            val windowScope = this
            PicoTheme {
                windowScope.HomePage()
            }
        }

        // 2. Shared Space Detached Floating Spatial Lyrics Window (independent draggable glass teleprompter bar)
        WindowContainer(
            id = SpatialPlaybackStateBus.FLOATING_LYRICS_WINDOW_ID,
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 760.dp, height = 186.dp),
            resizeType = ContainerResizeType.Automatic,
            defaultResizeRestriction = ContainerResizeRestriction.NonUniformResizable,
            enableMaterialBackground = true,
            defaultCaptionBarType = CaptionBarType.AutomaticHide,
            placement = {
                containers.firstOrNull()?.let { anchor ->
                    Placement.top(anchor, 28.dp)
                } ?: Placement.none()
            }
        ) {
            val lyricsWindowScope = this
            PicoTheme {
                lyricsWindowScope.FloatingLyricsWindow()
            }
        }

        // 3. Native PICO OS 6 Cinema Passthrough Dimming Stage (dims physical room lighting while preserving MR windows)
        Stage(
            id = SpatialPlaybackStateBus.CINEMA_DIM_STAGE_ID,
            brightness = Brightness.Dim,
        ) {
            // Transparent mixed-reality dimming stage — dims surroundings cleanly while Aura Music stays sharp in front
        }
    }
