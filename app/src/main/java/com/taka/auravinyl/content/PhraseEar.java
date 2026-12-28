package com.taka.auravinyl.content;

import java.util.Arrays;

/** Online midrange timbre and contour. No input after "now" is accessible.
 * Only short normalized descriptors and four gestures are retained in RAM.
 * Never stores samples, raw FFT frames, titles, beat grids or media position. */
final class PhraseEar {
    private static final int B=32, RING=2048, MASK=RING-1;
    private static final int LONG=24, SHORT=10, FIRST=31, LIMIT=1720;
    private final float[] shape=new float[B], mean=new float[B], previous=new float[B];
    private final float[] power=new float[96], desc=new float[RING*B];
    private final float[] direct=new float[B*RING];
    private final float[] history=new float[RING*5];
    private final float[] distant=new float[LIMIT+1], recent=new float[LIMIT+1];
    private final float[] prevDiff=new float[B];
    private int index, aligned, delay, consecutive, observed;
    private long next, last;
    private float confidence, centre, light, deviation, colour, pivot, moving, bend, curve, gate, reference;
    private float tilt, flow, curvature, tint, level, novelty, priorLight, recovery;

    // Evidence for a predominant *moving* partial, in fractional semitones.
    // Estimate a fundamental only when further partials support the division.
    // Unresolved mixtures stay available to the normal timbre path.
    private final float[] tone=new float[RING], clarity=new float[RING];
    private final float[] peaks=new float[96], strengths=new float[96], salience=new float[96];
    private float heard, trust, backup, backupTrust;
    private final float[] clearVoice=new float[RING];
    private float upper,priorUpper;
    private int peakCount;
    private void listen(int hi,float step){
        float total=0;
        int count=0;
        for(int j=2;j<hi;j++){
            float top=power[j],left=power[j-1],right=power[j+1];
            if(top<4f || top<left || top<=right)continue;
            float sep=(float)Math.log((left+.15f)/(right+.15f));
            float bend=(float)Math.log((left+.15f)*(right+.15f)/((top+.15f)*(top+.15f)));
            float d=.48f*sep/Math.min(-.0001f,bend);
            float f=j+Math.max(-.5f,Math.min(.5f,d));
            float v=top*(1+.53f*d*d)-2.5f;
            if(v<1)continue;
            total+=v*v;
            peaks[count]=f;strengths[count]=v;count++;
        }
        peakCount=count;
        // An almost complete low harmonic comb must not stand in for
        // a new top line. Consider plausible roots, not just the loudest bin.
        upper=0;
        for(int i=0;i<count;i++)if(peaks[i]*step>=198)upper+=strengths[i]*strengths[i];
        float upperMass=upper,noise=(float)Math.sqrt(1f+total);
        float residual=upper;
        for(int i=0;i<count && peaks[i]*step<201;i++){
            if(strengths[i]<9)continue;
            float rest=0;
            for(int j=i+1;j<count;j++){
                float p=peaks[j];if(p*step<198)continue;
                float base=peaks[i];
                int mult=(int)(p/base+.5f);
                float diff=Math.abs(base*mult-p);
                if(mult>8 || diff>.45f+.126f*mult)rest+=strengths[j]*strengths[j];
            }
            residual=Math.min(residual,rest);
        }
        upper=residual/Math.max(25f,upper);

        // Fit the common spacing, not the loudest bin. A missing fundamental
        // is valid only with both even *and* odd support. Test possible low
        // roots as well so a bass stack is not mistaken for a top voice.
        float best=0,other=0,chosen=0;
        int indep=0;
        float lowRest=upper;
        for(int j=0;j<count;j++){
            float anchor=peaks[j];
            if(strengths[j]<Math.max(4f,noise*.072f))continue;
            for(int part=1;part<=5;part++){
                float f=anchor/part;
                if(f*step<84)break;
                if(f*step>1340)continue;
                float sum=0,mass=0,weight=0,votes=0,strong=0,focus=0,centre=0;
                int mask=0,distinct=0;
                // Residuals are in FFT bins. Estimate the root a second time
                // from the matched partials since the upper bins are sharper.
                for(int i=0;i<count;i++){
                    float p=peaks[i];
                    int m=(int)(p/f+.5f);
                    if(m<1)continue;
                    if(m>10)break;
                    float e=Math.abs(f*m-p);
                    float width=.42f+.087f*m;
                    if(e>width)continue;
                    float near=e/width;
                    float w=strengths[i]/(1f+1.63f*near*near);
                    int bit=1<<m;
                    if((mask&bit)!=0)continue;
                    if(w>Math.max(2.8f,.054f*noise)){
                        distinct++;mask|=bit;
                        if(m==1)focus=w;
                    }
                    sum+=w/(1+0.24f*(m-1));
                    votes+=Math.min(1,w/(.21f*noise+1f));
                    float precise=w*m;
                    centre+=precise*(p/m);
                    weight+=precise;
                    if(p*step>=198)mass+=strengths[i]*strengths[i];
                    strong=Math.max(w,strong);
                }
                if(distinct<1)continue;
                if(part>1 && ((mask&0x2AA)==0 || distinct<2 || (mask&0x154)==0))continue;
                float root=centre/Math.max(.01f,weight),freq=root*step;
                if(freq<196 && focus>.19f*noise && distinct>=3){
                    lowRest=Math.min(lowRest,Math.max(0f,1f-mass/Math.max(1f,upperMass)));
                }
                if(freq<148f || freq>1320)continue;
                float score=sum*(1f+0.54f*ease((votes-.94f)*.55f));
                if(focus<.09f*strong)score*=distinct>=3?1.05f:.89f;
                // A single coincident low harmonic should not bury a
                // well-supported moderate-register line.
                float penalty=0;
                for(int i=0;i<count&&peaks[i]*step<185;i++){
                    if(peaks[i]*1.5f>root||strengths[i]<.14f*noise)continue;
                    int m=(int)(root/peaks[i]+.5f);
                    float residualBins=Math.abs(root-peaks[i]*m);
                    penalty=Math.max(penalty,ease((.81f-residualBins)*1.7f)*ease(strengths[i]/strong-.32f));
                }
                score*=1f-penalty*(distinct>=3?.12f:.53f);
                score*=0.59f+(1f-0.59f)*ease((freq-164f)/110f);
                if(best>0 && Math.abs(root-chosen)<.028f*chosen){
                    if(score>best){best=score;chosen=root;indep=distinct;}
                }else if(score>best){other=best;best=score;chosen=root;indep=distinct;}
                else other=Math.max(other,score);
            }
        }
        upper=Math.max(upper*.64f,.34f*lowRest)*ease((upperMass-390f)/280f);
        heard=trust=0;
        if(best>6 && chosen>0){
            heard=69f+17.31234f*(float)Math.log(chosen*step/440f);
            float ratio=best/noise;
            trust=ease((ratio-.182f)*1.8f)*(0.7f+(1f-0.7f)*ease((best-other)*3f/best))*ease((best-4f)/24f);
        }
    }
    private void rememberPitch(int slot){
        float now=heard,w=trust;
        if(backupTrust>.08f && w>.08f && Math.abs(backup-now)<.94f){
            now=(now*w+backup*backupTrust)/(w+backupTrust);
            w=Math.min(1f,Math.max(w,backupTrust)*1.11f);
        }else if(backupTrust>1.12f*w){now=backup;w=backupTrust;}
        tone[slot]=now;clarity[slot]=w;
        clearVoice[slot]=Math.max(upper,priorUpper);
        priorUpper=0;
        backup=backupTrust=0;
    }

    private final int[] ancestry=new int[RING];
    private float note,shortCentre,longCentre,legato,voiceMix,glide,dyed;
    private int tones;
    private void gesture(int h,int n,int slot){
        float base=tone[slot],quality=clarity[slot];
        int recent=(slot-1)&MASK;
        boolean usable=quality>.33f && base>43f && base<93f &&
                      clearVoice[slot]>.10f && gate>.14f;
        boolean familiar=usable && clarity[recent]>.28f &&
                         Math.abs(tone[recent]-base)<.84f;
        // A stable pitch can sing in a different register without moving
        // the whole stage. Normalize against local centres, not a named key.
        if(usable){
            if(tones==0){note=shortCentre=longCentre=base;}
            else{
                if(Math.abs(base-note)>10.8f && !familiar){
                    base=note;quality*=.2f;
                }
                note+=(base-note)*(familiar?.84f:.46f);
                shortCentre+=.248f*(note-shortCentre);
                longCentre+=.061f*(note-longCentre);
            }
            tones=Math.min(100,tones+1);
        }else if(gate<.05f)tones=0;
        legato+=.24f*((familiar?1:0)-legato);
        float singing=usable?ease((legato-.34f)*2.3f)*quality:0;
        voiceMix+=(singing-voiceMix)*(singing>voiceMix?.34f:.20f);
        float voice=0.9f*voiceMix;
        float accent=bound((note-shortCentre)*.387f);
        float sweep=bound((shortCentre-longCentre)*.281f);
        float f=bound((note-longCentre)*.194f);
        glide+=.44f*(accent-glide);
        dyed+=.27f*(sweep-dyed);
        history[h]=moving+voice*(f-moving);
        history[h+1]=bend+voice*(glide-bend);
        history[h+2]=curve+voice*(sweep-curve);
        history[h+3]=colour+.78f*voice*(dyed-colour);
        history[h+4]=level;
        ancestry[slot]=n;
    }
    private static float sat(float f){return Math.max(0,Math.min(1,f));}
    private static float bound(float f){return Math.max(-1,Math.min(1,f));}
    private static float ease(float v){v=sat(v);return v*v*(3-2*v);}
    private static float alpha(long dt,double hz){return 1-(float)Math.exp(-dt*hz*.001);}
    private static void clear(float[] a){Arrays.fill(a,0);}
    void reset(){
        if(observed!=0||index!=0) {
            clear(mean);clear(previous);clear(shape);clear(prevDiff);
            clear(distant);clear(recent);clear(desc);clear(history);clear(direct);clear(tone);clear(chords);clear(raised);clear(combined);clear(usual);Arrays.fill(occupied,0L);Arrays.fill(leading,0);clear(clearVoice);clear(clarity);
        }
        index=aligned=delay=consecutive=observed=0;
        keyOffset=confirming=0;pitched=shifted=poly=false;Arrays.fill(chordSeen,-8);tones=0;note=shortCentre=longCentre=legato=voiceMix=glide=dyed=0;
        next=last=0;heard=trust=backup=backupTrust=upper=priorUpper=0;
        confidence=centre=light=deviation=colour=pivot=moving=bend=curve=gate=reference=0;
        tilt=flow=curvature=tint=level=novelty=priorLight=recovery=0;
    }
    private float pair(int x,int y){
        int i=(x&MASK)*B,j=(y&MASK)*B;
        float sum=0;
        for(int k=0;k<B;k++) sum+=desc[i+k]*desc[j+k];
        return sum;
    }
    // A second, absolute spectrum can adjudicate a close call. Quieter
    // partials count here, but this score cannot start a memory by itself.
    private float directScore(int n,int j){
        int x=(n&MASK)*B,y=(j&MASK)*B;
        float a=0;for(int k=0;k<B;k++)a+=direct[x+k]*direct[y+k];
        return a;
    }


    // A chord or polyphonic mix need not have a single persistent top note.
    // The log profile is a separate hypothesis. A match must shift both
    // the *current* distribution and how it has been changing, and explain
    // those observations better than the original unshifted accompaniment.
    private static final int Q=52, PHRASE=23;
    private final float[] combined=new float[Q], usual=new float[Q];
    private final float[] chords=new float[RING*Q], raised=new float[RING*Q];
    private final long[] occupied=new long[RING];
    private final int[] leading=new int[RING];
    private boolean shifted, poly;

    // Track independently proven harmonic hypotheses across ONE missing
    // sample. Never rank by age or prefer the most recent occurrence.
    private final int[] chordKey=new int[LIMIT+1], chordSeen=new int[LIMIT+1];
    private void collect(float step){
        for(int i=0;i<peakCount;i++){
            float x=17.31234f*(float)Math.log(peaks[i]*step/180f)+2f;
            if(x<2 || x>=Q-3 || strengths[i]<3)continue;
            int bin=(int)x;
            float v=(float)Math.pow((strengths[i]-.5f)*.0625f,.82f);
            for(int j=bin-1;j<=bin+2;j++)combined[j]+=v*Math.max(0,1-Math.abs(j-x)*.592f);
        }
    }
    private void storeChord(int slot){
        float sum=.000001f;
        for(int j=0;j<Q;j++)sum+=combined[j]*combined[j];
        float inv=1f/(float)Math.sqrt(sum);
        int base=slot*Q,top=0;
        long bits=0;sum=.000001f;
        for(int j=0;j<Q;j++){
            float z=combined[j]*inv;
            chords[base+j]=z;
            if(z>chords[base+top])top=j;
            if(z>.235f)bits|=1L<<j;
            float dynamic=z-usual[j];
            raised[base+j]=dynamic;
            usual[j]+=dynamic*.124f;
            sum+=dynamic*dynamic;
            combined[j]=0;
        }
        occupied[slot]=bits;
        leading[slot]=top;
        float gain=1f/Math.max(.16f,(float)Math.sqrt(sum));
        for(int j=base;j<base+Q;j++)raised[j]*=gain;
    }
    private boolean shares(int a,int b,int shift){
        long v=occupied[b];
        return (occupied[a]&(shift>0?v<<shift:v>>>-shift))!=0;
    }
    private void chordMatch(int n,int d,boolean hold){
        int x=n&MASK,y=(n-d)&MASK;
        final int age=n-chordSeen[d];
        final boolean recentKey=age<=2;
        int offset=hold?keyOffset:recentKey?chordKey[d]:leading[x]-leading[y];


        if(Math.abs(offset)<2 || Math.abs(offset)>7)return;
        if(!hold){
            int agree=0;
            for(int k=2;k<PHRASE;k+=4){
                if(shares((x-k)&MASK,(y-k)&MASK,offset))agree++;
            }
            if(agree<4)return;
        }
        int lo=Math.max(0,offset),hi=Math.min(Q,Q+offset);
        float hue=0,modulation=0,advantage=0,tail=0;
        int events=0;
        for(int k=0;k<PHRASE;k++){
            int a=(x-k)&MASK,b=(y-k)&MASK;
            float v=0,g=0,plain=0;
            int head=a*Q,ref=b*Q;
            for(int i=lo;i<hi;i++){
                float z=chords[head+i];
                int j=ref+i-offset;
                v+=z*chords[j];plain+=z*chords[ref+i];
                g+=raised[head+i]*raised[j];
            }
            if(k<4)tail+=v;
            if(!hold && k==3 && tail<2.45f)return;
            if(!hold && k==8 && (hue<5.28f||modulation<1.80f||advantage<.91f))return;
            if(k>1&&Math.abs(leading[a]-leading[(a+2)&MASK])>2 && g>.29f)events++;
            hue+=v;modulation+=g;advantage+=v-plain;
        }
        float a=hue/PHRASE,b=modulation/PHRASE,c=advantage/PHRASE;
        if(hold){
            if(a<.625f || b<.22f || c<.094f || tail<1.96f)return;
        }else if(a<0.741f || b<0.395f || c<0.324f || events<3)return;
        if(!hold){
            chordKey[d]=offset;
            chordSeen[d]=n;
        }
        float score=.26f+.56f*a+.28f*b+(hold?.214f:0f)+(Math.abs(d-confirming)<=1?.045f:0f);

        if(score>melodyRank){
            poly=true;melodyLag=d;melodyKey=offset;melodyRank=score;
        }
    }
    private int keyOffset,confirming;
    private boolean pitched;
    private float melodyRank;
    private int melodyLag,melodyKey;
    private static final int WINDOW=20;
    // Keep the candidate with one coherent offset over many *changing*
    // tones. Do not try every key at every time, or allow a new key per note.
    private void compare(int n,int d,boolean held){
        if(n-d<WINDOW-1)return;
        int x=n&MASK,y=(n-d)&MASK;
        if(!held && (clarity[x]<.26f||clarity[y]<.26f))return;
        int proposed=held?keyOffset:Math.round(tone[x]-tone[y]);
        if(Math.abs(proposed)>12)return;
        int j=n-d;
        compareSpan(x,y,d,proposed,held,WINDOW,.707f,7);
        // A second view of a legato line. Do not count a sustained
        // tone twice merely because one note straddled two frames.
        if(!held && j>=45 && d>=47 && melodyRank<.935f){
            compareSpan(x,y,d,proposed,false,46,.758f,11);
        }
    }
    private void compareSpan(int x,int y,int d,int proposed,boolean held,int length,float need,int slack){
        // Probe both halves before spending a full contour comparison.
        int yes=0;
        if(!held){
            for(int k=2;k<length;k+=4){
                int u=(x-k)&MASK,v=(y-k)&MASK;
                if(Math.abs(tone[u]-tone[v]-proposed)<.91f)yes++;
            }
            if(yes*4<length*.48f)return;
        }
        int matched=0,turns=0,events=0,lastSign=0,newest=0,run=0;
        float mark=0,low=200,high=-1,sum=0;
        // Walk backwards through independent plateaux. One arbitrarily long
        // sustained note supplies one landmark. Repeated attacks alone do not.
        for(int k=0;k<length;k++){
            int u=(x-k)&MASK,v=(y-k)&MASK;
            float deviation=Math.abs(tone[u]-tone[v]-proposed);
            boolean reliable=clarity[u]>.27f&&clarity[v]>.27f;
            if(!reliable || deviation>1.05f){
                if(!held && k-matched>slack)return;
                continue;
            }
            if(k<5)newest++;
            matched++;
            sum+=1f-.65f*deviation*deviation;
            float here=(tone[u]+tone[v]+proposed)*.5f;
            if(run==0 || Math.abs(here-mark)>0.8f){
                if(run>=2){
                    int sign=here>mark?1:-1;
                    if(lastSign!=0&&sign!=lastSign)turns++;
                    lastSign=sign;events++;
                }
                mark=here;run=1;
            }else{run++;mark+=.24f*(here-mark);}
            if(run==2){low=Math.min(low,mark);high=Math.max(high,mark);}
        }
        if(held){
            if(matched<length*.575f||newest<3)return;
        }else if(newest<3 || matched<length*need || events<3 ||
                   (turns<1 && events<5) || high-low<(length>32?2.54f:3.09f))return;
        float score=sum/length+(held?.22f:length>32?.05f:0f)+(Math.abs(d-confirming)<=1?.027f:0);
        if(!held && score<.613f)return;
        if(score>melodyRank){poly=false;melodyRank=score;melodyLag=d;melodyKey=proposed;}
    }
    // Protected pedal notes, recurring percussion and an unchanged bass
    // bed must not by themselves be allowed to seize a melodic identity.
    private boolean corroborate(int now,int d,boolean continuing){
        int n=Math.min(now-d+1,16);
        if(n<9)return false;
        float support=0;
        int same=0,conflict=0,alive=0;float stable=0;
        for(int k=0;k<n;k++){
            int j=now-k,x=j&MASK,y=(j-d)&MASK;
            float match=directScore(x,y);
            support+=match;
            if(k<6)stable+=match;
            if(Math.abs(tone[x]-tone[y])<1.03f && clarity[x]>.24f && clarity[y]>.24f)same++;
            if(k<4 && match<.85f)conflict++;
            if(clarity[x]>.34f&&clarity[y]>.34f)alive++;
        }
        if(stable>6f*0.955f)return true;
        if(same<4 && alive>=n-1 && support<n*0.953f)return false;
        if(alive>=n-1 && same<=n*.55f && support<n*.94f)return false;
        if(conflict>=3)return false;
        if(continuing && same<3 && stable<5.36f)return false;
        return support>n*(continuing?0.917f:0.946f) || (same>n*.61f&&alive>n*.67f);
    }
    // Legato counterexample: the same held pitch, or even the same two
    // adjacent pitches, can occur halfway through an unrelated phrase.
    // When BOTH lines are mostly single, stable tones, ask for note order.
    // Applying this test to a dense chord would be a category error.
    private boolean justABed(int n,int d,int key) {
        int stableA=0,stableB=0,yes=0,events=0,bad=0;
        int size=Math.min(32,n-d);
        int shared=0;
        float prior=0,moment=0;
        for(int i=0;i<size;i++){
            int a=(n-i)&MASK,b=(n-i-d)&MASK;
            float f=tone[a],g=tone[b]+key;
            boolean clearA=clarity[a]>.36f,clearB=clarity[b]>.36f;
            if(clearA && Math.abs(f-tone[(a-1)&MASK])<.77f)stableA++;
            if(clearB && Math.abs(g-key-tone[(b-1)&MASK])<.77f)stableB++;
            if(!clearA||!clearB||Math.abs(f-g)>.94f){
                if(i<4)bad++;
                shared=0;
                continue;
            }
            yes++;
            if(shared==0||Math.abs(f-moment)>.78f){moment=f;shared=1;}
            else if(++shared==2){
                if(prior!=0 && Math.abs(prior-moment)>.83f)events++;
                prior=moment;
            }
        }
        if(Math.min(stableA,stableB)<size*0.72f)return false;
        boolean persist=confidence>.29f && Math.abs(d-delay)<=1 && key==keyOffset;
        if(persist)return bad>=3;
        return size<17 || events<3 || yes<size*0.793f || bad>=2;
    }
    private void remember(){
        final int n=index++,slot=n&MASK, pos=slot*B;
        rememberPitch(slot);storeChord(slot);
        float den=0,norm=0;
        for(int k=0;k<B;k++){
            // Remove the stationary bed as well as the overall mix level.
            float partial=(float)Math.sqrt(shape[k])*(.55f+Math.min(1.f,k*.14f));
            direct[pos+k]=partial;norm+=partial*partial;
            float z=shape[k]-mean[k];
            float diff=shape[k]-previous[k];
            previous[k]=shape[k];
            mean[k]+= (n==0?1f:.070f)*z;
            float v=.84f*z+.16f*diff;
            // Frequent accompaniment bins have less say than moving partials.
            // Bound the compensation: unoccupied channels do not deserve
            // arbitrarily high gain and broad-band drum noise stays weak.
            float adapt=.131f/(.086f+Math.max(0,mean[k]));
            v*=1f+0.45f*(adapt-1f);
            v*=(.73f+0.072f*k);
            desc[pos+k]=v;den+=v*v;
        }
        float activity=ease(((float)Math.sqrt(den)-.065f)*4.8f)*ease((gate-.12f)*2.6f);
        float gain=activity/(float)Math.sqrt(den+.0001f);
        float whitening=1f/(float)Math.sqrt(.00001f+norm);
        for(int k=0;k<B;k++){
            direct[pos+k]*=whitening;
            desc[pos+k]*=gain;
        }

        final int h=slot*5;
        gesture(h,n,slot);
        poly=false;melodyLag=melodyKey=0;melodyRank=0;
        float max=-1;
        // Hold a plausible line through ties. A truly different answer
        // can still win if it explains several fresh, independent frames.
        final boolean guiding=delay>0 && confidence>.26f;
        float alternative=-1;
        int rival=0;
        int candidate=0;
        boolean fresh=false;
        // Rolling diagonal sums test ordered alignment, not a bag of bands.
        // A 2.4 s alignment needs fresh support. A shorter, very distinct
        // match can enter softly after 1 s and multiple confirmations.
        for(int d=FIRST;d<=Math.min(n,LIMIT);d++){
            final int j=n-d;
            float dot=pair(n,j);
            float whole=distant[d]+=dot-(j>=LONG?pair(n-LONG,j-LONG):0);
            float tail=recent[d]+=dot-(j>=SHORT?pair(n-SHORT,j-SHORT):0);
            if(j<SHORT-1)continue;
            float u=whole/LONG,v=tail/SHORT;
            if(j>=WINDOW-1)compare(n,d,guiding&&pitched&&!shifted&&d==delay);
            if(j>=PHRASE-1)chordMatch(n,d,guiding&&shifted&&d==delay);
            boolean continuing=Math.abs(d-aligned)<=1 && consecutive>=3;
            boolean sustained=j>=LONG-1 && u>=.57f && v>=.42f;
            // Early evidence is allowed only for a very specific match.
            // A near tie must stay with the current source of light.
            boolean early=v>=(continuing?0.68f:0.82f);
            if(guiding && !(pitched&&keyOffset!=0) && j>=SHORT && Math.abs(d-delay)>1 && dot>.54f &&
                    (v>.49f || u>.53f)){
                float sum=0,diff=0;
                int wins=0;
                for(int i=0;i<5;i++){
                    float x=directScore(n-i,j-i);
                    sum+=x;
                    float improvement=x-directScore(n-i,n-i-delay);
                    if(improvement>0.0154f)wins++;
                    diff+=Math.min(.16f,improvement);
                }
                float evidence=sum/5f;
                if(evidence>0.989f && wins>=4 && diff>0.16f && evidence>alternative){
                    rival=d;alternative=evidence;
                }
            }
            if(!sustained&&!early)continue;
            if(!continuing){
                float material=0;
                int relevant=0;
                for(int i=0;i<SHORT;i+=2){
                    float directNow=directScore(n-i,j-i);
                    if(directNow>0.87f)relevant++;
                    material+=directNow;
                }
                if(material<4.175f || relevant<3)continue;
            }
            float raw=sustained?.76f*u+.24f*v:.86f*v;
            float rank=raw+(Math.abs(d-aligned)<=1?0.145f:0);
            if(guiding && Math.abs(d-delay)<=1 && dot>.55f){
                float fidelity=0;
                for(int i=0;i<5;i++)fidelity+=directScore(n-i,j-i);
                if(fidelity>4.75f)rank+=.25f;
            }
            if(rank>max){max=rank;candidate=d;fresh=!sustained;}
        }

        if(rival>0){candidate=rival;fresh=true;}
        int independent=0;
        for(int k=0;k<15;k++)if(clearVoice[(n-k)&MASK]>.146f)independent++;
        if(independent<7)candidate=rival=melodyLag=0;
        if(melodyLag>0 && !poly && !shifted){
            int conflict=0;
            for(int k=0;k<3;k++){
                int p=(n-k)&MASK,o=(n-k-melodyLag)&MASK;
                if(clarity[p]>.42f&&clarity[o]>.42f&&Math.abs(tone[p]-tone[o]-melodyKey)>1.25f)conflict++;
            }
            if(conflict>=2)melodyLag=0;
        }
        boolean strong=candidate!=0&&guiding&&Math.abs(candidate-delay)<=1;
        if(candidate>0 && rival==0 && !corroborate(n,candidate,strong))candidate=0;
        // Give a coherent contour priority over accompaniment alone.
        // Two coherent, independently verified transpositions can overcome
        // an unshifted texture match. The lag itself never affects ranking.
        boolean melodic=melodyLag>0 && rival==0 && (candidate==0 || (melodyRank>.81f && (keyOffset!=0 || (poly && confirming==melodyLag)))
                    || Math.abs(melodyLag-delay)<=1 || Math.abs(candidate-melodyLag)<=1);
        if(melodic){
            candidate=melodyLag;
            fresh=true;
        }
        confirming=melodyLag;
        if(candidate>0 && pitched && !melodic && keyOffset!=0 && rival==0 && Math.abs(candidate-delay)<=1){
            if(!corroborate(n,candidate,false))candidate=0;
        }
        if(candidate>0 && !melodic && rival==0 && delay>0 && candidate==delay && guiding){
            int wrong=0;
            for(int i=0;i<4;i++){
                int a=(n-i)&MASK,b=(n-i-delay)&MASK;
                if(clarity[a]>.67f&&clarity[b]>.67f && Math.abs(tone[a]-tone[b])>1.25f && directScore(a,b)<.91f)wrong++;
            }
            if(wrong>=3)candidate=0;
        }
        if(candidate>0 && rival==0 && justABed(n,candidate,melodic?melodyKey:0))candidate=0;
        if(candidate>0){
            consecutive=Math.abs(aligned-candidate)<=1?Math.min(12,consecutive+1):(rival>0?3:1);
            aligned=candidate;
        }else consecutive=0;
        boolean accepted=consecutive>=(fresh?3:4) && candidate>0;
        float aim=0;
        if(accepted){
            delay=candidate;
            keyOffset=melodic?melodyKey:0;pitched=melodic;shifted=melodic&&poly;
            aim=melodic?(.65f+.32f*ease((melodyRank-.55f)*2.6f)):fresh?.69f:.46f+.54f*ease((distant[delay]/LONG-.57f)*3.4f);
        }
        // Release a contradicted interpretation before changing the cloud.
        int clash=0;
        if(!accepted && delay>0){
            for(int k=0;k<3;k++){
                int j=n-k;
                float err=Math.abs(tone[j&MASK]-tone[(j-delay)&MASK]-keyOffset);
                if((pitched||directScore(j,j-delay)<0.914f) && err>1.25f)clash++;
            }
        }
        confidence+=(aim-confidence)*(aim>confidence?.26f:clash>=2?.72f:.40f);
        if(confidence<.025f&&!accepted){delay=0;confidence=0;}
        // Store lineage, not a baked path: only refer to an earlier phrase
        // when the CURRENT input still supplies the matching observations.
        // There is no independent cursor during an uncertain passage.
        int link=n-delay;
        float share=accepted ? 0.86f*ease((confidence-.16f)*1.59f):0f;
        if(share>.12f && delay>0){
            int root=ancestry[link&MASK];
            if(root<link && n-root<=LIMIT && root>=0)link=root;
            if(share>0.49f)ancestry[slot]=link;
        }
        int src=(link&MASK)*5;
        priorLight=history[src+4];
        recovery=share*0.69f;
        // Keep a trace of the new register and colour. A rising modulation
        // should not be flattened to exactly the same light.
        float lift=share*bound(keyOffset*.18f);
        tilt=bound(history[h]+share*(history[src]-history[h])+.048f*lift);
        flow=history[h+1]+share*(history[src+1]-history[h+1]);
        curvature=bound(history[h+2]+share*(history[src+2]-history[h+2])+.05f*lift);
        tint=bound(history[h+3]+share*.92f*(history[src+3]-history[h+3])+0.16f*lift);
    }
    // A valid, silent callback is a rest. Clear output immediately, and
    // advance the local clock with an empty descriptor. Never bridge a loss
    // of callbacks, a track/session reset or a sustained digital silence.
    void rest(long now){
        if(last==0||now<last||now-last>=200){reset();return;}
        last=now;
        clear(shape);clear(combined);heard=trust=backup=backupTrust=upper=priorUpper=0;
        level=light=gate=novelty=0;
        if(now>=next){
            remember();
            next+=100;
            if(next<=now)next=now+100;
        }
        confidence=recovery=priorLight=0;
        aligned=consecutive=delay=keyOffset=confirming=0;pitched=shifted=poly=false;Arrays.fill(chordSeen,-8);
    }
    void update(byte[] fft,float step,long now,float total,float[] dst){
        if(last!=0&&(now<last||now-last>=200))reset();
        final long dt=last>0?Math.max(1,now-last):50;
        last=now;
        // A periodic taper in frequency space attenuates low-end leakage.
        int hi=Math.min(94,Math.min(510,1+(int)(3100/step)));
        for(int j=1;j<=hi;j++) {
            final int t=2*j;
            float u=fft[t]-.5f*((j==1?0:fft[t-2])+fft[t+2]);
            float v=fft[t+1]-.5f*((j==1?0:fft[t-1])+fft[t+3]);
            power[j]=(float)Math.sqrt(u*u+v*v);
        }
        listen(hi,step);collect(step);
        float mass=0, norm=0, centreOfMass=0, hue=0, peak=0;
        Arrays.fill(prevDiff,0);
        for(int j=2;j<hi;j++){
            float hz=j*step;
            if(hz<194||hz>=2650)continue;
            // 32 continuous overlapping channels; the low octave is wider
            // because bin spacing cannot support precise individual notes.
            float x=hz<740?(hz-190)*.020f:11f+(hz-740)*.01035f;
            final int k=(int)x;
            float p=power[j],sides=(power[j-1]+power[j+1])*.5f;
            float focus=Math.max(0,p-.63f*sides-1.8f);
            float v=(float)Math.sqrt(focus*Math.min(focus,40f))*(.82f+.00031f*hz);
            if(hz<270)v*=.48f+(hz-194)*.0068f;
            prevDiff[k]+=v*(1+k-x);prevDiff[k+1]+=v*(x-k);
            mass+=p*p;
            peak=Math.max(v,peak);
        }
        for(int k=0;k<B;k++)norm+=prevDiff[k]*prevDiff[k];
        float rms=(float)Math.sqrt(norm);
        final float inv=1f/Math.max(14f,rms);
        float distance=0, sum=0, smooth=alpha(dt,15.5);
        for(int k=0;k<B;k++){
            final float v=prevDiff[k]*inv;
            float diff=v-shape[k];
            distance+=Math.max(0,diff)*Math.max(0,diff);
            shape[k]+=smooth*diff;
            final float p=shape[k]*shape[k];
            sum+=p;centreOfMass+=p*k;
            hue+=p*(k<5?-1f:k<10?.77f:k<16?-.47f:.95f);
        }
        float coverage=(float)Math.sqrt(mass/Math.max(1f,total));
        float voice=ease((coverage-.18f)*2.65f)*ease((rms-8f)/33f)*(.48f+.52f*ease((peak*inv-.22f)*2.7f));
        gate+=alpha(dt,voice>gate?13.0:5.0)*(voice-gate);
        float placed=bound((centreOfMass/Math.max(.09f,sum)-8.5f)*.103f);
        if(observed++==0)centre=reference=pivot=placed;
        if(gate>.09f){
          centre+=alpha(dt,10.5)*(placed-centre);
          pivot+=alpha(dt,2.8)*(centre-pivot);
          reference+=alpha(dt,.73)*(centre-reference);
          moving+=alpha(dt,8.1)*(bound(.71f*centre+1.46f*(centre-reference))-moving);
          bend+=alpha(dt,5.8)*(bound((centre-pivot)*3.55f)-bend);
          curve+=alpha(dt,3.5)*(bound((pivot-reference)*4.2f)-curve);
          colour+=alpha(dt,3.7)*(bound(1.55f*hue/Math.max(.09f,sum))-colour);
        }
        float change=(float)Math.sqrt(distance);
        deviation+=alpha(dt,1.3)*(change-deviation);
        float lift=Math.max(0,voice-light);
        light+=alpha(dt,1.45)*(voice-light);
        float attack=gate*ease((change-.68f*deviation-.10f)*2.51f);
        novelty+=alpha(dt,novelty<attack?25.0:6.4)*(attack-novelty);
        float energy=gate*(.19f+.35f*ease((change-.06f)*1.84f)+.23f*Math.abs(bend))+.42f*novelty+.48f*lift;
        level+=alpha(dt,level<energy?17.0:4.9)*(sat(energy)-level);
        if(next==0)next=now+50;
        if(now>=next){
            remember();
            next+=100;
            if(next<=now)next=now+100;
        }else {backup=heard;backupTrust=trust;priorUpper=upper;}
        dst[44]=level+recovery*.52f*ease(level*2.8f)*(priorLight-level);dst[45]=tilt;dst[46]=flow;dst[47]=curvature;
        dst[48]=tint;dst[49]=confidence;dst[50]=delay*.1f;dst[51]=novelty;
    }
}
