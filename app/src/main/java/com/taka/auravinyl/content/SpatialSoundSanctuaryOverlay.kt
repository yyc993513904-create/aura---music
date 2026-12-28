package com.taka.auravinyl.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.SliderDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.layout.offset
import com.taka.auravinyl.data.LightfieldIntensity
import com.taka.auravinyl.media.AmbientScene
import com.taka.auravinyl.media.AmbientSoundscapeState
import com.taka.auravinyl.media.SpatialSoundstageMode

/**
 * Restrained visionOS-inspired smoked glass modal for Soundstage, Ambient Focus,
 * Full-Space Cinema Dimming, and Shared-Space Rainy Night Companion.
 * Floats cleanly at z=60dp (well above flattened background content).
 */
@Composable
fun SpatialSoundSanctuaryOverlay(
    soundstageMode: SpatialSoundstageMode,
    isDirectAudioActive: Boolean,
    isCinemaDimmed: Boolean,
    lightfieldIntensity: LightfieldIntensity = LightfieldIntensity.STANDARD,
    ambientState: AmbientSoundscapeState,
    accentColor: Color,
    onSelectSoundstage: (SpatialSoundstageMode) -> Unit,
    onSelectAmbientScene: (AmbientScene) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onToggleCinemaDim: () -> Unit,
    onSelectLightfieldIntensity: (LightfieldIntensity) -> Unit = {},
    onStartFocusCompanion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ambientOn = ambientState.scene != AmbientScene.OFF

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset(z = 60.dp)
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(680.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xF5141826),
                            Color(0xFA0B0E18)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = RoundedCornerShape(32.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AuraIcon(AuraIconKind.Soundstage, tint = Color.White, size = 19.dp)
                    }
                    Column {
                        Text(
                            text = "声场与氛围",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Normal
                        )
                        if (!isDirectAudioActive) {
                            Text(
                                text = "外部 App 播放时声场不生效 · 氛围音仍可叠加",
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "声场作用于内置与本地曲库 · 氛围音全局可叠加",
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                GlassCircleButton(
                    size = 36.dp,
                    containerColor = Color.White.copy(alpha = 0.10f),
                    onClick = onDismiss
                ) {
                    AuraIcon(AuraIconKind.Close, tint = Color.White.copy(alpha = 0.88f), size = 15.dp)
                }
            }

            // Section 1: Soundstage Modes (clean, zero engineering meters)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "声场",
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isDirectAudioActive) 1f else 0.44f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpatialSoundstageMode.entries.forEach { mode ->
                        val selected = mode == soundstageMode
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(76.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .then(if (isDirectAudioActive) Modifier.auraSpatialCardHover(1.02f) else Modifier)
                                .background(
                                    if (selected) Color.White.copy(alpha = 0.92f)
                                    else Color.White.copy(alpha = 0.08f)
                                )
                                .clickable(enabled = isDirectAudioActive) { onSelectSoundstage(mode) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = mode.title,
                                color = if (selected) Color(0xFF0A0D16) else Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1
                            )
                            Text(
                                text = mode.subtitle,
                                color = if (selected) Color(0xFF0A0D16).copy(alpha = 0.64f) else Color.White.copy(alpha = 0.56f),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Section 2: Ambient Soundscape (consistent solid-white selected state across all chips)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "氛围",
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal
                    )
                    if (ambientOn) {
                        Text(
                            text = "${ambientState.scene.shortLabel} · ${(ambientState.volume * 100).toInt()}%",
                            color = Color(0xFF6EE7B7),
                            fontSize = 13.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AmbientScene.entries.forEach { scene ->
                        val selected = scene == ambientState.scene
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .auraHover()
                                .background(
                                    if (selected) Color.White.copy(alpha = 0.92f)
                                    else Color.White.copy(alpha = 0.08f)
                                )
                                .clickable { onSelectAmbientScene(scene) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = scene.shortLabel,
                                color = if (selected) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Ambient Volume Mix Slider (clearly labeled & dimmed when ambient is OFF)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (ambientOn) 1f else 0.36f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "氛围音量",
                        color = Color.White.copy(alpha = 0.64f),
                        fontSize = 13.sp
                    )
                    Slider(
                        value = ambientState.volume,
                        onValueChange = onAmbientVolumeChange,
                        enabled = ambientOn,
                        sliderSpec = SliderDefaults.sliderSpec(
                            thumbAreaSize = 28.dp,
                            thumbSize = 12.dp,
                            thumbPressedSize = 16.dp,
                            thumbHoverSize = 14.dp,
                            trackHeight = 4.dp
                        ),
                        colors = SliderDefaults.sliderColors(
                            progressColor = Color.White.copy(alpha = 0.92f),
                            trackColor = Color.White.copy(alpha = 0.18f),
                            thumbColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${(ambientState.volume * 100).toInt()}%",
                        color = Color.White.copy(alpha = 0.64f),
                        fontSize = 13.sp,
                        modifier = Modifier.width(40.dp)
                    )
                }
            }

            // Section 3: Immersion Dimming (Full Space) + Shared Space Companion CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(0.46f)
                        .clip(RoundedCornerShape(16.dp))
                        .auraHover()
                        .background(
                            if (isCinemaDimmed) Color.White.copy(alpha = 0.92f)
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .clickable(onClick = onToggleCinemaDim)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AuraIcon(
                            AuraIconKind.MoonDim,
                            tint = if (isCinemaDimmed) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.82f),
                            size = 18.dp
                        )
                        Column {
                            Text(
                                text = "全房光影",
                                color = if (isCinemaDimmed) Color(0xFF0A0D16) else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1
                            )
                            Text(
                                text = "居中放大封面 · 48 段光丝 · 全房流动光场",
                                color = if (isCinemaDimmed) Color(0xFF0A0D16).copy(alpha = 0.64f) else Color.White.copy(alpha = 0.56f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = if (isCinemaDimmed) "关闭" else "开启",
                        color = if (isCinemaDimmed) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.88f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(0.54f)
                        .clip(RoundedCornerShape(16.dp))
                        .auraSpatialCardHover(1.02f)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onStartFocusCompanion)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AuraIcon(AuraIconKind.Sparkles, tint = Color.White, size = 18.dp)
                        Column {
                            Text(
                                text = "雨夜专注伴侣",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal
                            )
                            Text(
                                text = "细雨 + 小窗 + 悬浮词 · 保留多窗",
                                color = Color.White.copy(alpha = 0.60f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = "开启",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }

            // 3-level room lightfield intensity selector (微光 / 标准 / 浓郁)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "光影浓度",
                    color = Color.White.copy(alpha = 0.64f),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(end = 4.dp)
                )
                LightfieldIntensity.entries.forEach { level ->
                    val selected = level == lightfieldIntensity
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(
                                if (selected) Color.White.copy(alpha = 0.90f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .clickable { onSelectLightfieldIntensity(level) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = level.shortLabel,
                            color = if (selected) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}
