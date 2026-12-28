package com.taka.auravinyl.content

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val deckText=listOf("上一首","播放 / 暂停","下一首","歌词","返回播放器")
private val seaInk=Color(0xff9ae1dc)
private val glass=Color(0xff0c1425)
private val edge=Color(0x769adcf8)

@Composable private fun DeckIcon(slot:Int,modifier:Modifier,playing:Boolean){
    Canvas(modifier){
        val u=size.minDimension/120f
        fun p(x:Int,y:Int)=center+Offset(u*x,u*y)
        fun line(a:Int,b:Int,c:Int,d:Int) = drawLine(seaInk,p(a,b),p(c,d),u*9)
        when(slot){
            1,3 -> {
                val d=if(slot==1) 1 else -1
                val triangle=Path().apply{
                    moveTo(p(43*d,-44).x,p(43*d,-44).y)
                    lineTo(p(43*d,44).x,p(43*d,44).y)
                    lineTo(p(-24*d,0).x,center.y)
                    close()
                }
                drawPath(triangle,seaInk)
                line(-37*d,-43,-37*d,43)
            }
            2 -> {
                if(playing){line(-18,-40,-18,40);line(18,-40,18,40)}else drawPath(Path().apply{
                    moveTo(p(-25,-45).x,p(-49,-45).y)
                    lineTo(p(-25,45).x,p(-49,45).y)
                    lineTo(p(40,0).x,center.y)
                    close()
                },seaInk)

            }
            4 -> {
                line(-40,-34,40,-34);line(-40,0,40,0);line(-40,34,10,34)
            }
            5 -> {
                line(1,-42,-42,0);line(-42,0,1,42);line(-42,0,49,0)
            }
        }
    }
}

@Composable internal fun TideReturn(s:TideSession, anchored:Boolean=false){
    val settled=s.ramp==1f && s.target
    var leaving by remember(s,settled){mutableStateOf(false)}
    val open=s.deckOpen
    var hover by remember(s,settled){mutableIntStateOf(0)}
    var revision by remember(s,settled){mutableIntStateOf(0)}
    var accepted by remember(s,settled){mutableIntStateOf(0)}
    var message by remember(s,settled){mutableStateOf("")}
    var lastPress by remember(s){mutableLongStateOf(-10000L)}
    val input=s.target && s.visible && !leaving
    fun leave(){
        if(!s.target || !s.visible || leaving) return
        val request=s.request ?: return
        leaving=settled
        s.note("tap_return")
        request()
    }
    fun choose(n:Int){
        if(!open || !settled || !input || leaving || !s.target)return
        val now=SystemClock.elapsedRealtime()
        if(now-lastPress<440L)return
        lastPress=now; revision++; message=""
        when(n){
            4 -> {s.lyricsVisible=!s.lyricsVisible; accepted=4; if(s.lyricsVisible)message=s.lyricHint}
            5 -> leave()
            else -> if(s.sendTransport(n)) accepted=n else {
                accepted=-n
                message=if(s.ownedId==null) "请在播放器里开启「同步封面与播控」，并确认音乐应用正在运行" else "请稍候，正在准备播放"
            }
        }
    }
    // A pinch can be a note or a grasp. With hands enabled, never let
    // an invisible full-size surface open the controls or leave the stage.
    val hands=s.handsEnabled
    if(!anchored && s.anchored && s.deckView!=null){
        if(!hands || open)Box(Modifier.fillMaxSize().pointerInput(s,settled,input,hands,open){
            if(input)detectTapGestures(onLongPress={if(!hands)leave()},onTap={
                if(settled && (!hands || open))s.deckOpen=!open
            })
        })
        return
    }
    LaunchedEffect(open,revision,hover,s.transportPlaying){
        if(open && hover==0 && s.transportPlaying){
            delay(4600);s.deckOpen=false
        }
    }
    LaunchedEffect(revision){
        if(accepted!=0){delay(440);accepted=0}
        if(message.isNotEmpty()){delay(2450);message=""}
    }
    val surface=if(hands && !open)Modifier else Modifier.pointerInput(s,settled,input,hands,open){
        if(input)detectTapGestures(onLongPress={if(!hands)leave()}, onTap={
            if(settled && (!hands || open)){s.deckOpen=!open;revision++;hover=0}
        })
    }
    BoxWithConstraints(Modifier.fillMaxSize().then(surface)){
        if(!settled || !input)return@BoxWithConstraints
        val wide=if(anchored)maxWidth else minOf(maxWidth*.475f,maxHeight*1.04f)
        val cell=wide/5
        val bottom=if(anchored)0.dp else maxOf(12.dp,maxHeight*.16f-cell/2)
        val band=Modifier.align(Alignment.BottomCenter).padding(bottom=bottom).width(wide)
        if(!open){
            if(hands){
                // The only live target while playing sits below the horizon.
                // Keep both hit area and label in the same visible capsule.
                val source=remember { MutableInteractionSource() }
                val focused by source.collectIsHoveredAsState()
                val shape=RoundedCornerShape(cell*.28f)
                Box(band.height(cell).padding(end=cell*.10f),contentAlignment=Alignment.BottomEnd){
                    Box(Modifier.width(cell*1.12f).height(cell*.52f)
                        .clip(shape).background(glass.copy(alpha=if(focused).95f else .78f))
                        .border(1.dp,edge.copy(alpha=if(focused).8f else .34f),shape)
                        .hoverable(source).clickable(interactionSource=source,indication=null,
                            role=Role.Button,onClickLabel="打开播控"){
                            if(s.target && s.visible && s.ramp==1f && !s.deckOpen){
                                lastPress=SystemClock.elapsedRealtime()
                                hover=0;revision++;s.deckOpen=true
                            }
                        },contentAlignment=Alignment.Center){
                        TypeLine("播控",(cell.value*.18f).toInt().coerceIn(12,40),
                            seaInk.copy(alpha=if(focused)1f else .94f),FontWeight.Medium)
                    }
                }
                return@BoxWithConstraints
            }
            // Eye-only sessions still require an explicit tap.
            if(s.anyInteraction)return@BoxWithConstraints
            val sensor=remember { MutableInteractionSource() }
            val seeing by sensor.collectIsHoveredAsState()
            LaunchedEffect(seeing){ if(seeing){delay(300);s.deckOpen=true;revision++} }
            Box(band.height(cell).hoverable(sensor))
            return@BoxWithConstraints
        }
        val appeared=remember{SystemClock.elapsedRealtime()}
        val corner=RoundedCornerShape(cell*.18f)
        val hint=when {
            message.isNotEmpty() -> message
            !s.canResume && s.ownedId==null -> "在播放器开启「同步封面」后可切歌"
            !s.active && !s.transportPlaying -> "音乐已暂停或正在切换"
            !s.active -> "等待音乐信号"
            s.lyricsVisible && s.lyricHint.isNotEmpty() -> s.lyricHint
            else -> s.trackLabel
        }
        Box(band){
        Column(horizontalAlignment=Alignment.CenterHorizontally){
            if(!anchored && hint.isNotEmpty()){
                TypeLine(hint,(cell.value*.12f).toInt().coerceIn(12,30),Color.White,modifier=Modifier.clip(RoundedCornerShape(18.dp))
                    .background(glass).padding(horizontal=14.dp,vertical=6.dp))
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth().height(cell).clip(corner).background(glass).border(1.dp,edge,corner)){
                deckText.forEachIndexed { index,title ->
                    val slot=index+1
                    val caption=when(slot){2->if(s.transportPlaying)"暂停" else "播放";4->when {
                        !s.lyricsVisible -> "开启歌词"
                        s.lyricHint=="纯音乐" -> "纯音乐"
                        s.lyricHint=="暂无同步歌词" -> "暂无歌词"
                        s.lyricHint=="正在读取歌词" -> "读取中"
                        s.lyricHint.isNotBlank() -> "待同步"
                        else -> "关闭歌词"
                    };else->title}
                    val source=remember{MutableInteractionSource()}
                    val focused by source.collectIsHoveredAsState()
                    val progress=remember{Animatable(0f)}
                    val action by rememberUpdatedState(::choose)
                    var tapped by remember {mutableStateOf(false)}
                    // Fingers and gaze are playing the field. Dwelling on the deck
                    // is not a transport command while either input is enabled.
                    val manual = s.anyInteraction
                    LaunchedEffect(focused,tapped,manual){
                        progress.snapTo(0f)
                        if(!focused){if(hover==slot)hover=0;tapped=false;return@LaunchedEffect}
                        hover=slot
                        if(manual || tapped || SystemClock.elapsedRealtime()-appeared<220L)return@LaunchedEffect
                        progress.animateTo(1f,tween(if(slot<4)1240 else 1650,easing=LinearEasing))
                        if(focused && !s.anyInteraction && !tapped){tapped=true;action(slot)}
                    }
                    val fill=when{
                        accepted==slot -> Color(0x3934f6c0)
                        accepted == -slot -> Color(0x4dee6338)
                        focused -> Color(0x1834f6c0)
                        else -> Color.Transparent
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().background(fill)
                        .hoverable(source).clickable(interactionSource=source,indication=null,role=Role.Button){
                            tapped=true;choose(slot)
                        },contentAlignment=Alignment.Center){
                        if(slot>1)Box(Modifier.align(Alignment.CenterStart).fillMaxHeight(.54f)
                            .width(1.dp).background(Color(0x676c8caa)))
                        Column(Modifier.offset(y=if(anchored && hint.isNotEmpty())cell*.095f else 0.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            DeckIcon(slot,Modifier.size(cell*.31f),s.transportPlaying)
                            Spacer(Modifier.height(cell*.083f))
                            TypeLine(caption,(cell.value*.132f).toInt().coerceIn(12,34),Color(0xfff8fcff),FontWeight.Medium)
                        }
                        if(focused && !manual)Canvas(Modifier.fillMaxWidth(.86f).height(3.dp)
                            .align(Alignment.BottomCenter).offset(y=-(cell*.09f))){
                            drawLine(seaInk,Offset(0f,center.y),Offset(size.width*progress.value,center.y),size.height)
                        }
                    }
                }
            }
        }
        if(anchored && hint.isNotEmpty()){
            TypeLine(hint,(cell.value*.106f).toInt().coerceIn(12,30),seaInk,
                modifier=Modifier.align(Alignment.TopCenter).padding(top=cell*.04f).padding(horizontal=cell*.15f))
        }
        }
    }
}
