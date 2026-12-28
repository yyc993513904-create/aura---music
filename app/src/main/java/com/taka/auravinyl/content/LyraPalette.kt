package com.taka.auravinyl.content

import kotlin.math.*

// The source swatches remain real colours from the jacket. Work on the
// downsampled bitmap only, never on either of the frame threads.
internal object LyraPalette {
    private fun r(c:Int)=c shr 16 and 255
    private fun g(c:Int)=c shr 8 and 255
    private fun b(c:Int)=c and 255
    private fun hi(c:Int)=max(r(c),max(g(c),b(c)))
    private fun chroma(c:Int)=(hi(c)-min(r(c),min(g(c),b(c))))/255f
    private fun l(c:Int)=(r(c)*.26f+g(c)*.6f+b(c)*.14f)/255f
    private fun distance(a:Int,b:Int):Float {
        val hiA=max(26,hi(a)); val hiB=max(26,hi(b))
        fun f(x:Int,y:Int)=abs(x.toFloat()/hiA-y.toFloat()/hiB)
        return f(r(a),r(b))+f(g(a),g(b))+f(b(a),b(b))
    }
    fun extract(samples:IntArray):IntArray?{
        val n=IntArray(512);val red=IntArray(512);val green=IntArray(512);val blue=IntArray(512)
        var valid=0
        for(c in samples){
            if((c ushr 24)<112) continue
            val key=(r(c) shr 5)*64+(g(c) shr 5)*8+(b(c) shr 5)
            n[key]++;red[key]+=r(c);green[key]+=g(c);blue[key]+=b(c);valid++
        }
        if(valid<5)return null
        val colors=IntArray(512)
        for(i in n.indices)if(n[i]>0)colors[i]=((red[i]/n[i]) shl 16) or ((green[i]/n[i]) shl 8) or (blue[i]/n[i])
        // Downweight isolated pixels (small logos and JPEG fringe), while
        // retaining a sparse, coherent accent on a black or white cover.
        val support=max(1,valid/200)
        fun select(fn:(Int,Float)->Float):Int{
            var best=-1f;var win=0
            for(i in n.indices)if(n[i]>0){
                val c=colors[i]
                val pop=sqrt(n[i].toFloat()/valid)
                val credibility=min(1f,n[i].toFloat()/support)
                val score=fn(c,pop)*credibility*credibility*credibility
                if(score>best){best=score;win=c}
            }
            return win
        }
        val env=select{c,w->w*(1.16f-l(c))}
        val main=select{c,w->w*(.06f+1.3f*chroma(c)+.18f*l(c))}
        val accent=select{c,w->(.045f+chroma(c))*(.15f+hi(c)/255f)*(.3f+sqrt(w))}
        val mono=max(chroma(main),chroma(accent))<.048f
        val body=if(!mono && chroma(main)<.048f)accent else main
        val second=select{c,w->
            val d=distance(body,c)
            w*(.08f+.25f*l(c)+chroma(c))*(.22f+min(d,.65f))/(1f+max(0f,d-.65f)*1.6f)
        }
        val high=select{c,w->l(c)*(.85f+.23f*sqrt(w))/(1f+.24f*distance(body,c))}
        return intArrayOf(env,body,second,accent,high,if(mono)1 else 0)
    }

    // Native dye normalizes RGB by the brightest channel. Limit saturation
    // and hue excursions in that same space; dark padding cannot become an
    // unrelated saturated light. Keep full track-to-track fades in native.
    fun lighting(samples:IntArray):IntArray?{
        val v=extract(samples) ?: return null
        if(v[5]!=0)return v // native already renders these as silver
        val root=v[1]
        fun tint(c:Int,limit:Float,base:Float):Int {
            val peak=hi(c)
            val low=min(r(c),min(g(c),b(c)))
            val sat=(peak-low).toFloat()/max(1,peak)
            val keep=min(1f,limit/max(.001f,sat))*min(1f,peak/38f)
            val blend=if(peak<12)1f else base
            fun channel(x:Int,y:Int):Int{
                val own=1f-keep*(peak-x)/max(1,peak)
                val body=.38f+.62f*y/max(1,hi(root))
                return ((own+(body-own)*blend)*255f).roundToInt().coerceIn(0,255)
            }
            return (channel(r(c),r(root)) shl 16) or (channel(g(c),g(root)) shl 8) or channel(b(c),b(root))
        }
        fun weight(c:Int)=((distance(c,root)-.5f)/1.25f).coerceIn(0f,1f)
        v[0]=tint(v[0],.52f,.28f+.38f*weight(v[0]))
        v[1]=tint(root,.69f,0f)
        v[2]=tint(v[2],.62f,.15f+.49f*weight(v[2]))
        v[3]=tint(v[3],.73f,.09f+.55f*weight(v[3]))
        v[4]=tint(v[4],.38f,.18f+.48f*weight(v[4]))
        return v
    }
}
