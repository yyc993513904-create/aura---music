package com.taka.auravinyl.content

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.taka.auravinyl.data.MusicCatalogRepository
import com.taka.auravinyl.data.MusicVideoItem
import com.taka.auravinyl.data.ResolvedVideoStream
import com.taka.auravinyl.data.rememberRemoteBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// A selection belongs to the current recording. A late URL or decoder
// callback must never replace another selection, even on the same song.
internal class MotionCovers(val canSearch: Boolean) {
    var options by mutableStateOf<List<MusicVideoItem>>(emptyList())
    var stream by mutableStateOf<ResolvedVideoStream?>(null)
    var selected by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var request by mutableIntStateOf(0)
    var choice by mutableStateOf<MusicVideoItem?>(null)
    fun choose(item:MusicVideoItem?) {
        if (item!=null && options.none { it==item }) return
        choice=item
        if (item==null) options=emptyList()
        stream=null
        selected=null
        failed=false
        request++
    }
    fun unavailable(video:ResolvedVideoStream) {
        if (stream!==video) return
        stream=null
        selected=null
        failed=true
    }
}

@Composable
internal fun rememberMotionCovers(
    key:String, title:String, artist:String, enabled:Boolean, visible:Boolean,
    isCurrent:()->Boolean
): MotionCovers {
    val covers=remember(key,title,artist,enabled) {
        MotionCovers(enabled && key.isNotBlank() && title.isNotBlank() &&
            title!="等待播放曲目" && artist.isNotBlank())
    }
    val token=covers.request
    // Do not start the video decoder or a cover search inside the nebula.
    LaunchedEffect(covers, token, visible) {
        if (!visible || !covers.canSearch || covers.stream!=null || covers.failed) return@LaunchedEffect
        covers.loading=true
        fun valid()=covers.request==token && isCurrent()
        try {
            val requested=covers.choice
            if (requested==null && covers.options.isEmpty()) {
                val matches=MusicCatalogRepository.canvasChoices(title,artist)
                currentCoroutineContext().ensureActive()
                if (!valid()) return@LaunchedEffect
                covers.options=matches
            }
            // Manual choice is exact. Only automatic mode tries alternatives.
            val queue=if (requested!=null) listOf(requested) else
                covers.options.filter { it.provider=="bilibili" }.take(2) +
                    covers.options.filter { it.provider=="itunes" }.take(1)
            for (item in queue) {
                val resolved=MusicCatalogRepository.resolveCanvasChoice(item)
                currentCoroutineContext().ensureActive()
                if (!valid()) return@LaunchedEffect
                if (resolved!=null) {
                    covers.selected=item.id
                    covers.stream=resolved
                    return@LaunchedEffect
                }
            }
            covers.failed=true
        } catch (ex:CancellationException) {
            throw ex
        } catch (_:Exception) {
            if (valid()) covers.failed=true
        } finally {
            if (covers.request==token) covers.loading=false
        }
    }
    return covers
}

@Composable
internal fun MotionCoverPanel(covers:MotionCovers, accent:Color, sync:(()->Unit)?,
                              disable:()->Unit, close:()->Unit) {
    val tint=lerp(accent,Color.White,.68f)
    val detail=when {
        sync!=null -> "先同步封面与播控，才能识别正在播放的歌曲"
        !covers.canSearch -> "播放带有歌名和歌手信息的歌曲后，自动匹配"
        covers.loading -> "正在匹配动态封面…"
        covers.failed && covers.options.isEmpty() -> "暂无匹配或网络不可用，已保留专辑封面"
        covers.failed -> "视频暂不可用，已保留专辑封面。可以换一版"
        else -> "点选更换画面，音乐照常播放"
    }
    @Composable fun action(label:String, click:()->Unit) {
        Box(Modifier.height(44.dp).clip(CircleShape).auraHover().background(Color.White.copy(.1f))
            .clickable(role=Role.Button,onClick=click).padding(horizontal=14.dp),
            contentAlignment=Alignment.Center) { TypeLine(label,15,tint) }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        TypeLine("动态封面",20,Ivory,FontWeight.Medium,modifier=Modifier.weight(1f))
        action("关闭动态",disable)
        action("完成",close)
    }
    TypeLine(detail,15,Ivory.copy(.78f),modifier=Modifier.padding(vertical=14.dp),lines=2)
    if (sync!=null) action("同步封面与播控",sync)
    else if (covers.failed) action("重新匹配") { covers.choose(null) }
    Spacer(Modifier.height(6.dp))
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        items(covers.options,key={it.id}) { item ->
            val selected=item.id==covers.selected
            val thumb=rememberRemoteBitmap(item.thumbnailUrl,maxDim=180)
            val source=if(item.provider=="bilibili") "哔哩哔哩" else "Apple 预览"
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).auraHover()
                .background(if(selected)tint.copy(.16f) else Color.White.copy(.065f))
                .clickable(role=Role.Button,onClickLabel="换成这版封面") {
                    if(!selected) covers.choose(item)
                }.padding(10.dp), verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(.12f)),
                    contentAlignment=Alignment.Center) {
                    if (thumb==null) AuraIcon(AuraIconKind.Motion,tint=tint,size=22.dp)
                    else Image(thumb.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                }
                Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    TypeLine(item.title.substringBefore(" · Official Preview"),16,Ivory,FontWeight.Medium)
                    TypeLine(listOf(source,item.author,item.durationText).filter{it.isNotBlank()}.joinToString(" · "),14,Ivory.copy(.72f))
                }
                if(selected)TypeLine("当前",14,tint)
            }
        }
    }
}
