package com.taka.auravinyl.content

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.*

internal val Ivory=Color(0xFFF7FBFF)
internal val Ink=Color(0xFF122033)

@Composable internal fun ModeGlyph(mode:ListeningMode,color:Color,size:Dp=26.dp){
    Canvas(Modifier.size(size)){
        val u=this.size.width/26f
        val line=Stroke(1.85f*u,cap=StrokeCap.Round,join=StrokeJoin.Round)
        when(mode){
            ListeningMode.Nebula-> {
                drawCircle(color,2.25f*u)
                rotate(-31f){
                    drawOval(color,Offset(1.2f*u,7.8f*u),Size(23.6f*u,10.4f*u),style=line)
                    drawCircle(color,1.75f*u,Offset(18.9f*u,5.1f*u))
                    drawCircle(color,1.29f*u,Offset(6.2f*u,20.9f*u))
                }
            }
        }
    }
}

@Composable internal fun Signal(s:TideSession){
    // A short, real input meter. The canvas alone redraws; no FFT frame logs.
    val bars=remember { FloatArray(5) }
    var pulse by remember {mutableIntStateOf(0)}
    LaunchedEffect(s){
        while(true){
            if(s.active&&!s.visible){
                for(i in 0..4){
                    var peak=0f
                    for(j in 0..4)peak=max(peak,s.bins[i*5+j])
                    bars[i]+=(peak-bars[i])*.62f
                }
                pulse++
            }
            kotlinx.coroutines.delay(50)
        }
    }
    Canvas(Modifier.size(23.dp,21.dp)){
        @Suppress("UNUSED_VARIABLE") val tick=pulse
        for(i in 0..4) {
            val h=.5f*size.height*(.17f+bars[i]*.88f).coerceIn(0f,.94f)
            val x=size.width*(i+.5f)/5f
            drawLine(Color(0xffa4e1be),Offset(x,center.y-h),Offset(x,center.y+h),2.45.dp.toPx(),StrokeCap.Round)
        }
    }
}
