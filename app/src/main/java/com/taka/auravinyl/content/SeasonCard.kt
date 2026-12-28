package com.taka.auravinyl.content

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.taka.auravinyl.R

@Composable
internal fun SeasonCard(session: SeasonLaunch, tide: TideSession, source: String, spacious: Boolean) {
    val context = LocalContext.current
    val icon = remember(context) {
        android.graphics.BitmapFactory.decodeResource(context.resources,R.mipmap.ic_spatial_launcher).asImageBitmap()
    }
    val current = remember(source, session.last, session.pending) { session.choice(source) }
    val busy = session.pending
    val enabled = !tide.visible && !tide.target && !tide.motionPrompt && (!tide.requesting || busy)
    val action = if (busy) "取消" else if (session.hint.isNotEmpty()) "重试" else "开始体验"
    val text = session.hint.ifBlank {
        val by = current?.let { "  ·  "+LongSeason.label(it) }.orEmpty()
        "Fishmans  ·  1996  ·  35 min"+by
    }
    val teal = Color(0xFFC0F2EB)
    val shape = RoundedCornerShape(21.dp)
    Row(Modifier.fillMaxWidth().height(if(spacious || session.hint.isNotEmpty()) 82.dp else 68.dp)
        .clip(shape).background(Brush.horizontalGradient(listOf(Color(0xDF071924),
            Color(0xD2112836),Color(0xAD19313E))))
        .border(1.dp,teal.copy(alpha=.20f),shape).auraHover()
        .clickable(enabled=enabled,role=Role.Button,onClickLabel=action){
            if (busy) session.cancel() else session.start()
        }.semantics { contentDescription = if (busy) "取消自动进入星云" else "播放 Fishmans 的 LONG SEASON 并进入星云" }
        .padding(horizontal=14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Image(bitmap=icon,contentDescription=null,modifier=Modifier.size(if(spacious) 54.dp else 44.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            TypeLine(LongSeason.title,18,Color(0xFFFFF4DB),FontWeight.Medium,1.2f)
            TypeLine(text,14,if(session.hint.isNotEmpty()&&!busy)Color(0xFFFFD9B7) else teal.copy(.86f),lines=2)
        }
        Row(Modifier.height(40.dp).clip(CircleShape)
            .background(if(busy)Color.White.copy(.12f) else teal).padding(horizontal=14.dp),
            horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
            if(!busy) AuraIcon(AuraIconKind.Play,tint=Ink,size=13.dp)
            TypeLine(action,15,if(busy)Ivory else Ink,FontWeight.Medium)
        }
    }
}
