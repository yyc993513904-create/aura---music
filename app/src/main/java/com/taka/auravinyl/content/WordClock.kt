package com.taka.auravinyl.content

import com.taka.auravinyl.data.TimedWord

// Original-text UTF-16 ranges are separate from time. Repeated words always
// get their own ordinal. Index zero is reserved for silence and punctuation.
internal fun DustCue.atWord(ms: Long): Int {
    if (ms < start || ms - start >= span) return 0
    val a=startedWords(ms)
    return if (a > 0 && ms < tokens[a - 1].endMs) a else 0
}

internal fun DustCue.startedWords(ms:Long):Int {
    var a = 0
    var b = tokens.size
    while (a < b) {
        val i = (a + b) ushr 1
        if (tokens[i].startMs <= ms) a = i + 1 else b = i
    }
    return a
}

// Use the playback position at hand sampling for attacks. The lit word
// follows presentation time independently, including while a mesh is queued.
internal fun wordClock(base:Long, anchor:Long, now:Long, playing:Boolean, rate:Float): Long {
    if (!playing || anchor <= 0L || now <= anchor) return base
    val ahead = ((now-anchor)/1_000_000L).coerceAtMost(125L)
    return base + (ahead * rate.coerceIn(.1f,4f)).toLong()
}

// Raster positions, not the number of letters, define ownership. We never
// assign ellipses, unprinted text, or gaps to an adjacent word.
internal fun markStrokes(tokens:List<TimedWord>, glyphAt:IntArray, points:FloatArray, tags:FloatArray) {
    tags.fill(0f)
    if (tokens.isEmpty() || glyphAt.isEmpty()) return
    // Precompute word boundaries from actual laid-out glyphs. Pack the
    // ordinal and its fractional ink position in the existing stencil.
    // The 0.01 margin ensures a rounded float cannot change word ownership.
    val owner=IntArray(glyphAt.size)
    val lo=FloatArray(tokens.size){Float.POSITIVE_INFINITY}
    val hi=FloatArray(tokens.size){Float.NEGATIVE_INFINITY}
    for(x in glyphAt.indices) {
        val j=glyphAt[x]
        if(j<0) continue
        var a=0
        var b=tokens.size
        while(a<b) {
            val mid=(a+b) ushr 1
            if(tokens[mid].until<=j) a=mid+1 else b=mid
        }
        if(a>=tokens.size || j<tokens[a].from) continue
        owner[x]=a+1
    }
    // The advance box includes side bearings and tracking. For a narrow
    // letter (I, l) that can leave only 15% of the sweep on actual ink.
    // Measure the particles themselves, once when this line is prepared.
    for(i in tags.indices) {
        val fx=points[2*i]
        val id=owner[(fx*glyphAt.size).toInt().coerceIn(0,owner.lastIndex)]
        if(id==0)continue
        tags[i]=id.toFloat()
        val a=id-1
        if(fx<lo[a])lo[a]=fx
        if(fx>hi[a])hi[a]=fx
    }
    for(i in tags.indices) {
        val a=tags[i].toInt()-1
        if(a<0)continue
        val width=hi[a]-lo[a]
        val along=if(width>0.000001f) (points[2*i]-lo[a])/width else .5f
        tags[i]+=.01f+.98f*along.coerceIn(0f,1f)
    }
}
