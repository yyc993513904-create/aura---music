package com.taka.auravinyl.content

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

@Composable internal fun TypeLine(text:String,pt:Int=18,c:Color=Ivory,weight:FontWeight=FontWeight.Normal,
    tracking:Float=0f,modifier:Modifier=Modifier,lines:Int=1){
    BasicText(text,modifier=modifier,maxLines=lines,overflow=TextOverflow.Ellipsis,
        style=TextStyle(fontSize=pt.sp,lineHeight=(pt*1.36f).sp,color=c,fontWeight=weight,letterSpacing=tracking.sp))
}

private val frost=Color(0xFFDAF3FF)
private val muted=Ivory.copy(alpha=.75f)

@Composable private fun Orbit(tint:Color, diameter:Dp) {
    Canvas(Modifier.size(diameter)){
        val u=size.width/28f
        val pen=Stroke(1.7f*u,cap=StrokeCap.Round)
        rotate(-32f) {
            drawOval(tint,Offset(1.5f*u,9f*u),Size(25*u,10*u),style=pen)
            drawCircle(tint,3.9f*u)
            drawCircle(tint,2.4f*u,Offset(22f*u,10.25f*u))
        }
        drawCircle(tint,1.45f*u,Offset(6*u,5*u))
    }
}

@Composable internal fun SkyEntry(s:TideSession,open:Boolean,accent:Color, toggle:()->Unit){
    val tint=lerp(frost,accent,.17f)
    val enabled=!s.visible&&!s.target&&!s.motionPrompt
    val selected by animateFloatAsState(if(open)1f else 0f,tween(230),label="entry")
    val pill=RoundedCornerShape(30.dp)
    Row(Modifier.height(44.dp).clip(pill).auraHover()
        .background(lerp(Color.White.copy(.125f),tint,selected))
        .border(1.dp,tint.copy(.24f),pill)
        .clickable(enabled=enabled,role=Role.Button,onClickLabel=if(open)"收起沉浸设置" else "沉浸设置"){
            toggle()
        }.padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),
        verticalAlignment=Alignment.CenterVertically) {
        val ink=lerp(Ivory,Ink,selected)
        if(s.active&&!open) Signal(s) else Orbit(ink,22.dp)
        TypeLine("星云",16,ink,FontWeight.Medium)
    }
    if(s.active&&!open){
        Box(Modifier.size(44.dp).clip(CircleShape).auraHover().background(tint)
            .clickable(enabled=enabled,role=Role.Button,onClickLabel="进入沉浸"){
                s.note("tap_entry");s.request?.invoke()
            }.semantics { contentDescription="进入沉浸" },contentAlignment=Alignment.Center){
            AuraIcon(AuraIconKind.ExpandWindow,tint=Ink,size=21.dp)
        }
    }
}

// Shared picker: tapping a music service selects its session without requesting
// capture. Folder and demo lead to their own lists, never another app's audio.
@Composable internal fun SourceSelector(
    s:TideSession, localKind:String?, mediaPackage:String, accent:Color, onLocal:()->Unit,
    onDemo:()->Unit, onExternal:(String)->Unit
){
    val ctx=LocalContext.current
    val tint=lerp(frost,accent,.15f)
    val enabled=!s.target&&!s.visible&&!s.requesting&&!s.motionPrompt
    var missing by remember { mutableStateOf<String?>(null) }
    val current=when{
        localKind=="Bundled" -> "demo"
        localKind=="Local" -> "folder"
        s.unsupported || s.ownedId!=null -> ""
        s.cloud -> s.externalPackage
        mediaPackage==SPOTIFY || s.armed || s.canResume -> SPOTIFY
        else -> ""
    }
    val choices=remember { listOf(SPOTIFY to "Spotify", NETEASE to "网易云音乐", QISHUI to "汽水音乐", "folder" to "本地音乐", "demo" to "体验曲目") }
    Column(Modifier.fillMaxWidth()){
        Row(Modifier.fillMaxWidth().selectableGroup()
            .clip(CircleShape).background(Color.Black.copy(.16f))
            .border(1.dp,Ivory.copy(.10f),CircleShape).padding(4.dp),
            horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            choices.forEach { (key,title) ->
                val selected=key==current
                Box(Modifier.weight(1f).height(44.dp).clip(CircleShape).auraHover()
                    .background(if(selected)tint.copy(.91f) else Color.Transparent)
                    .selectable(selected,enabled=enabled,role=Role.RadioButton) {
                        missing=null
                        when(key){
                            "folder" -> onLocal()
                            "demo" -> onDemo()
                            else -> if(runCatching {ctx.packageManager.getApplicationInfo(key,0)}.isSuccess)
                                onExternal(key)
                            else missing="请先在头显安装 "+title
                        }
                    },contentAlignment=Alignment.Center){
                    TypeLine(title,16,if(selected)Ink else Ivory,if(selected)FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        missing?.let { TypeLine(it,14,Color(0xffffd4aa),modifier=Modifier.padding(start=10.dp,top=6.dp)) }
    }
}

@Composable private fun MotionChoice(
    modifier:Modifier, title:String, detail:String, selected:Boolean, tint:Color, enabled:Boolean,
    action:()->Unit
){
    val r=RoundedCornerShape(18.dp)
    Row(modifier.height(82.dp).clip(r).auraHover()
        .background(tint.copy(if(selected).12f else .04f))
        .border(1.dp,tint.copy(if(selected).30f else .11f),r)
        .semantics { stateDescription=if(selected)"已启用" else "已关闭" }
        .clickable(enabled=enabled,role=Role.Switch,onClickLabel=title,onClick=action)
        .padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
            TypeLine(title,16,Ivory,FontWeight.Medium)
            TypeLine(detail,13,muted)
        }
        Box(Modifier.size(32.dp,21.dp).clip(CircleShape)
            .background(if(selected)tint else Ivory.copy(.23f)).padding(3.dp),
            contentAlignment=if(selected)Alignment.CenterEnd else Alignment.CenterStart){
            Box(Modifier.size(15.dp).clip(CircleShape).background(if(selected)Ink else Ivory))
        }
    }
}

@Composable internal fun SkyPanel(
    s:TideSession, accent:Color, onSource:(String)->Unit, onLocal:()->Unit, onDemo:()->Unit,
    localKind:String?, mediaPackage:String, syncCover:(()->Unit)?=null, close:()->Unit
){
    val tint=lerp(frost,accent,.15f)
    val ctx=LocalContext.current
    val player=s.ownedId!=null
    val active=s.canEnter
    val enabled=!s.target&&!s.visible&&!s.requesting&&!s.motionPrompt
    val blocked=s.unsupported
    val external=s.externalPackage
    val sourceName=if(s.cloud) CloudCapture.label(external) else "Spotify"
    val settings=s.permissionDenied
    val granted=ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED
    val label=when{
        blocked -> "返回播放器"
        s.requesting || s.motionPrompt -> "等待系统授权"
        active -> "进入星云"
        settings && !granted -> "打开权限设置"
        !s.armed && s.cloud -> "授权${sourceName}播放共享"
        !s.armed -> if(granted)"连接音乐" else "允许音频访问"
        player -> "重新连接"
        else -> "打开 "+sourceName
    }
    val hint=when {
        blocked -> "请选择 Spotify、网易云音乐、汽水音乐或本地音乐"
        active && s.handsEnabled -> "合掌后拉开银河，双手轻拨光带"
        active -> "开启徒手互动，合掌拉开银河"
        settings && !granted -> "允许音频权限后再连接，音乐会继续播放"
        s.cloud && s.armed && s.transportPlaying -> "还没收到${sourceName}音频，请暂停再播放，或停止共享后重新授权"
        s.cloud -> s.status
        s.armed && !player && s.transportPlaying -> "还没收到频谱，请在 Spotify 暂停再继续播放"
        s.armed -> if(s.status.contains("请在本机 Spotify"))"请在 Spotify 播放音乐，已在播放可暂停再继续" else s.status
        else -> "只读取音乐频谱，不开启麦克风，不保存音频"
    }
    var missing by remember(external, player, blocked) { mutableStateOf<String?>(null) }
    var failedLaunch by remember(s.armed,settings,active,player,external){ mutableStateOf(false) }
    fun start(){
        failedLaunch=false
        missing=null
        when {
            blocked -> close()
            active -> {
                s.note("tap_entry")
                s.request?.invoke()
            }
            settings && !granted -> failedLaunch=runCatching {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isFailure
            !s.armed -> {
                if(!player && runCatching { ctx.packageManager.getApplicationInfo(external,0) }.isFailure){
                    missing="请先在头显安装 "+sourceName
                    return
                }
                if(!player) onSource(external)
                s.enable()
            }
            player -> {s.disarm();s.enable()}
            else -> failedLaunch=runCatching {
                ctx.startActivity(requireNotNull(ctx.packageManager.getLaunchIntentForPackage(external)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isFailure
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=6.dp,vertical=7.dp),
        verticalArrangement=Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Orbit(tint,32.dp)
            TypeLine("星云",23,Ivory,FontWeight.Medium,1f,Modifier.weight(1f))
            if(syncCover!=null) TypeLine("同步封面与播控",15,tint,modifier=Modifier.height(44.dp).clip(CircleShape)
                .auraHover().background(tint.copy(.09f))
                .clickable(enabled=enabled,role=Role.Button,onClickLabel="打开通知访问设置，同步封面和切歌控制",onClick=syncCover)
                .padding(12.dp))
            if(s.armed) TypeLine(if(s.cloud)"停止共享" else "断开",15,muted,modifier=Modifier.height(44.dp).clip(CircleShape)
                .auraHover().clickable(enabled=enabled,onClickLabel=if(s.cloud)"停止${sourceName}播放共享" else "断开频谱"){s.disarm()}.padding(12.dp))
            Box(Modifier.size(44.dp).clip(CircleShape).auraHover().background(Color.White.copy(.09f))
                .clickable(role=Role.Button,onClickLabel="收起沉浸设置",onClick=close)
                .semantics{contentDescription="收起沉浸设置"},contentAlignment=Alignment.Center){
                Canvas(Modifier.size(16.dp)){
                    val u=size.width
                    drawLine(Ivory,Offset.Zero,Offset(u,u),2.dp.toPx(),StrokeCap.Round)
                    drawLine(Ivory,Offset(u,0f),Offset(0f,u),2.dp.toPx(),StrokeCap.Round)
                }
            }
        }
        SourceSelector(s,localKind,mediaPackage,accent,onLocal,onDemo,onSource)
        Column(Modifier.fillMaxWidth().padding(horizontal=8.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)) {
            val source=if(player) when(localKind){
                "Bundled" -> "体验曲目"
                "Local" -> "本地音乐"
                else -> ctx.getString(com.taka.auravinyl.R.string.app_name)
            } else sourceName
            val state=when {
                blocked -> "请选择音乐来源"
                s.requesting || s.motionPrompt -> "等待系统授权"
                s.active -> "音乐信号已连接"
                s.armed -> "等待播放信号"
                else -> "尚未连接"
            }
            TypeLine(if(blocked)state else source+"  ·  "+state,18,Ivory,FontWeight.Medium)
            TypeLine(when {
                player -> "使用当前曲目，切歌时星云会继续生长"
                syncCover!=null -> "允许通知访问后，可在星云中看到曲名并切歌"
                !s.canResume -> "请在播放器中播放一首歌，再回到这里"
                s.handsEnabled -> "已同步播放器，点右下方「播控」切歌或返回"
                else -> "已同步播放器，轻触画面即可唤出播控"
            },15,muted,lines=2)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            MotionChoice(Modifier.weight(1f),"舒适动态","减轻冲击",s.comfort,tint,enabled){s.comfort = !s.comfort}
            MotionChoice(Modifier.weight(1f),"徒手互动","合掌拉开 · 轻拨银河",s.handsEnabled,tint,enabled){s.toggleHands()}
        }
        Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(14.dp)){
            Row(Modifier.fillMaxWidth().height(62.dp).clip(CircleShape).auraHover()
                .background(Brush.horizontalGradient(listOf(Ivory,tint)))
                .clickable(enabled=enabled,role=Role.Button,onClick=::start),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(13.dp,Alignment.CenterHorizontally)){
                AuraIcon(if(active)AuraIconKind.ExpandWindow else AuraIconKind.Sparkles,tint=Ink,size=22.dp)
                TypeLine(label,19,Ink,FontWeight.SemiBold,1f)
            }
            Row(Modifier.height(44.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)){
                if(active)Signal(s)
                TypeLine(missing ?: if(failedLaunch)if(settings)"请在系统设置中允许音频权限" else "请在头显上打开 "+sourceName else hint,15,muted,lines=2)
            }
        }
    }
}
