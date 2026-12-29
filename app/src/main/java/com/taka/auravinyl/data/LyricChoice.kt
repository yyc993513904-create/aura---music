package com.taka.auravinyl.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Only compare complete sheets already matched to the recording. Never graft an
 * interval from another source onto a line with different text or a different clock. */
internal object LyricChoice {
    private data class Stats(val sheet: LyricsPayload, val characters: Int, val timed: Int,
                             val precision: Double, val activity: Int, val breaks: Int)
    private fun unitStarts(text:String):List<Int> {
        val result=ArrayList<Int>()
        var inWord=false
        var i=0
        while(i<text.length) {
            val code=text.codePointAt(i)
            val glyph=code in 0x3400..0x9FFF || code in 0xF900..0xFAFF ||
                code in 0x3040..0x30FF || code in 0xAC00..0xD7AF || code in 0x20000..0x323AF
            when {
                glyph -> { result.add(i);inWord=false }
                Character.isLetterOrDigit(code) -> { if(!inWord)result.add(i);inWord=true }
                code!=39 && code!=0x2019 && Character.getType(code)!=Character.NON_SPACING_MARK.toInt() -> inWord=false
            }
            i+=Character.charCount(code)
        }
        return result
    }
    // Each CJK glyph or space-separated word can earn at most one full cue.
    // Multiple tags for a single syllable cannot inflate the ranking.
    private fun measure(sheet:LyricsPayload):Stats {
        var chars=0; var timed=0; var precision=0.0; var breaks=0
        val buckets=HashSet<Long>()
        for((i,line) in sheet.lines.withIndex()) {
            val text=line.text.substringBefore('\n')
            val next=sheet.lines.getOrNull(i+1)?.timeMs ?: Long.MAX_VALUE
            val stop=min(next,line.endMs ?: next)
            if(text.isBlank() || line.timeMs<0 || stop<=line.timeMs) continue
            val glyphs=unitStarts(text)
            if(glyphs.isEmpty())continue
            chars+=glyphs.size
            var lastTime=line.timeMs
            var lastChar=0
            var j=0
            for(w in line.words) {
                if(w.startMs<lastTime || w.endMs<=w.startMs || w.startMs>=stop ||
                    w.from<lastChar || w.until>text.length || w.until<=w.from)continue
                while(j<glyphs.size && glyphs[j]<w.from) j++
                val first=j
                while(j<glyphs.size && glyphs[j]<w.until)j++
                lastTime=w.endMs;lastChar=w.until
                val n=j-first
                if(n==0)continue
                timed+=n
                val visible=(min(w.endMs,stop)-w.startMs).coerceAtLeast(1L)
                val clarity=(visible/45.0).coerceIn(.2,1.0)
                precision+=sqrt(n.toDouble())*clarity
                buckets.add(w.startMs/3000)
                breaks++
            }
        }
        return Stats(sheet,chars,timed,precision,buckets.size,breaks)
    }

    fun choose(candidates:List<LyricsPayload>):LyricsPayload? {
        val real=candidates.filter{it.isSynced && it.lines.isNotEmpty() && !it.isInstrumental}
        if(real.isEmpty())return candidates.firstOrNull{it.lines.isNotEmpty()} ?: candidates.firstOrNull()
        val scored=real.map(::measure)
        val maxChars=max(1,scored.maxOf{it.characters})
        val maxActive=max(1,scored.maxOf{it.activity})
        fun rank(x:Stats):Double{
            if(x.timed==0)return 0.0
            val completeness=x.timed.toDouble()/maxChars
            val covered=x.timed.toDouble()/max(1,x.characters)
            val granularity=x.precision/x.timed
            val spread=x.activity.toDouble()/maxActive
            return (.38*covered+.62*completeness)*(.25+.75*granularity)*(.7+.3*spread)
        }
        // Keep a substantially complete line clock over a tiny word-timed excerpt.
        val viable=scored.filter{it.timed>0 && it.characters>=.55*maxChars && it.timed>=.30*maxChars}
        return if(viable.isNotEmpty())viable.maxWithOrNull(compareBy<Stats>{rank(it)}.thenBy{it.breaks})!!.sheet
            else scored.maxByOrNull { it.characters }!!.sheet
    }
}
