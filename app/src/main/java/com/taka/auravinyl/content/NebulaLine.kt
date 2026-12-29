package com.taka.auravinyl.content

import com.taka.auravinyl.data.LyricLine
import com.taka.auravinyl.data.TimedWord
import com.taka.auravinyl.data.LyricsPayload

// Ordinary LRC still goes quiet after eight seconds. Trust a longer line
// only where a real, bounded sung interval exists for this recording.
private fun LyricLine.lineLimit(): Long {
    val end=endMs ?: return 8000L
    return if(words.isEmpty()) 8000L else (end-timeMs).coerceIn(8000L,60000L)
}

// Input is the time-sorted lyric sheet already owned by the player.
// Ignore estimated times for plain text. Empty gaps and an outro stay empty.
internal fun nebulaLine(payload: LyricsPayload?, trackKey: String?, positionMs: Long, durationMs: Long,
    timing: ((Long, Long) -> Unit)? = null): String {
    if (payload == null || !payload.isSynced || payload.isInstrumental ||
        trackKey.isNullOrBlank() || payload.trackKey != trackKey ||
        positionMs < 0L || (durationMs > 0L && positionMs >= durationMs)) return ""

    val lines = payload.lines
    var first = 0
    var end = lines.size
    while (first < end) {
        val mid = (first + end) ushr 1
        if (lines[mid].timeMs <= positionMs) first = mid + 1 else end = mid
    }
    val current = lines.getOrNull(first - 1) ?: return ""
    if (current.timeMs < 0L || positionMs - current.timeMs >= current.lineLimit()) return ""
    val start = current.timeMs
    val next = lines.getOrNull(first)?.timeMs ?: Long.MAX_VALUE
    val span = minOf(next, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE) - start
    timing?.invoke(positionMs - start, span.coerceIn(1L, current.lineLimit()))
    return current.text.trim()
}

internal data class DustCue(val key:String,val start:Long,val span:Long,val lead:Long,val text:String,
    val tokens:List<TimedWord> = emptyList())

// Select a target for physical travel. The actual line and player clock are independent.
internal fun nebulaTarget(payload: LyricsPayload?, trackKey: String?, positionMs: Long, durationMs: Long, allowLead:Boolean=true): DustCue? {
    if(payload==null || !payload.isSynced || payload.isInstrumental || trackKey.isNullOrBlank() ||
        payload.trackKey!=trackKey || positionMs<0 || (durationMs>0 && positionMs>=durationMs))return null
    val seq=payload.lines
    val endTime=durationMs.takeIf { it>0 } ?: Long.MAX_VALUE
    fun after(t:Long):Int {
        var l=0;var h=seq.size
        while(l<h){
            val mid=(l+h) ushr 1
            if(seq[mid].timeMs<=t) l=mid+1 else h=mid
        }
        return l
    }
    fun cue(i:Int):DustCue? {
        val at=seq.getOrNull(i)?.timeMs ?: return null
        if(at<0 || at>=endTime)return null
        val end=after(at)
        val words=seq[end-1].text.trim()
        if(words.isEmpty())return null
        val span=(minOf(seq.getOrNull(end)?.timeMs ?: endTime,endTime)-at).coerceIn(1L,seq[end-1].lineLimit())
        val prev=seq.getOrNull(after(at-1L)-1)
        val room=if(prev==null || prev.text.isBlank() || at-prev.timeMs>8000L) 1000L
            else ((at-prev.timeMs)*29/100).coerceAtMost(1000L)
        // Old strokes need to release before the next group can move. For quick
        // speech allow that exchange earlier, leaving the lyric clock untouched.
        val earlier=if(prev==null || prev.text.isBlank()) 8000L else at-prev.timeMs
        val turn=minOf(184L,minOf(earlier,span)*4/5)
        val lead=minOf(at,maxOf(turn,minOf(room,span*42/100)))
        return DustCue(trackKey,at,span,lead.coerceAtLeast(0),words,seq[end-1].words)
    }
    val i=after(positionMs)
    if(allowLead && i<seq.size && seq[i].timeMs-positionMs<=1000L){
        val next=cue(i)
        if(next!=null && positionMs>=next.start-next.lead)return next
    }
    return cue(i-1)?.takeIf { positionMs-it.start<it.span }
}

// The singing line stays first through its entire interval. Only an empty
// intro or rest may start gathering early. Never peek past a blank timestamp,
// the 8 s instrumental cut-off or the end of this particular recording.
internal data class DustWindow(val lines: List<DustCue>, val preload: String)
internal fun nebulaWindow(payload: LyricsPayload?, key: String?, position: Long, duration: Long): DustWindow? {
    val current = nebulaTarget(payload,key,position,duration,allowLead=false)
        ?: nebulaTarget(payload,key,position,duration)
        ?: return null
    val lines = ArrayList<DustCue>(2)
    var cue = current
    while(true) {
        lines.add(cue)
        val start = cue.start + cue.span
        val next = nebulaTarget(payload,key,start,duration,allowLead=false) ?: break
        if(next.start != start) break
        if(lines.size == 2) return DustWindow(lines,next.text)
        cue = next
    }
    return DustWindow(lines,"")
}
