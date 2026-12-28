package com.taka.auravinyl.content;

import java.util.Arrays;

/** One instance per effect session. Only transient state and normalized spectral features survive callbacks. */
final class AuraSessionDsp {
    private static final int[] EDGES = {
        32,44,58,75,96,120,150,185,230,285,355,445,555,695,865,1075,
        1335,1655,2055,2555,3155,3905,4805,5905,7205,8705,10405,12305,14405,16605,18805,20500,22000
    };
    private final float[] mag = new float[512];
    private final long[] hits = new long[16];
    private final PhraseEar ear = new PhraseEar();
    private final BassOnset kick = new BassOnset();
    private final Attack snare = new Attack();
    private long last = -1, quiet = -1;
    private int count, bpm, rate;
    private double origin;
    private float confidence;

    void reset() {
        last = quiet = -1;
        rate = count = bpm = 0;
        confidence = 0;
        kick.reset();
        ear.reset();
        snare.reset();
        Arrays.fill(mag,0f);
    }

    private static float unit(float x) { return Math.max(0f,Math.min(1f,x)); }

    // Classify a low attack separately from the continuous colour/energy bands.
    // A rectangular FFT leaks sharp off-bin notes into neighbouring low bins.
    // Neighbour subtraction in complex space applies a periodic Hann taper,
    // with no extra frame, look-ahead or reconstructed waveform.
    private static final class BassOnset {
        private long lastHit;
        private float prior, floor, average, deviation;
        private float previousMass, previousShare, energyBed, previousPower;
        private final float[] cluster=new float[8];
        private float recentShare, penultimate, highWater;
        private int sameBin, oldestBin;
        private double lastAngle, oldAngle;
        private int tonalBin, run;
        private long spacing;
        private double angle, delta;
        void reset() {
            lastHit = -1000;
            prior = floor = average = deviation = 0;
            previousMass=previousShare=energyBed=previousPower=0;
            Arrays.fill(cluster,0);
            recentShare=penultimate=highWater=0;
            sameBin=oldestBin=0;lastAngle=oldAngle=0;
            tonalBin = run = 0;
            spacing = 0;
            angle = delta = 0;
        }

        float evaluate(byte[] fft, float step, float total, float taper, long now, long dt, boolean primed) {
            float direct=0, mass=0, peak=0, correlation=0, rotation=0, band=0;
            int bin=0;
            for(int k=1;k*step<155 && k<511;k++) {
                int j=2*k;
                // FFT byte 1 is Nyquist, never the imaginary part of DC.
                float x=fft[j]-.5f*((k==1?0:fft[j-2])+fft[j+2]);
                float y=fft[j+1]-.5f*((k==1?0:fft[j-1])+fft[j+3]);
                float w=unit((155-k*step)/45f);
                mass+=w*(x*x+y*y);
                if(k<=4){
                    float bx=cluster[j-2],by=cluster[j-1];
                    correlation+=w*(bx*x+by*y);
                    rotation+=w*(bx*y-by*x);
                    cluster[j-2]=x;cluster[j-1]=y;
                    band+=w*(x*x+y*y);
                }
                float power=fft[j]*fft[j]+fft[j+1]*fft[j+1];
                direct+=w*power; if(power>peak){peak=power;bin=k;}
            }
            float magnitude=(float)Math.sqrt(mass);
            float fraction=magnitude/(float)Math.sqrt(Math.max(1f,taper));
            float level = Math.min(150f,190f*fraction) * Math.min(1f,magnitude/95f);
            float rise=Math.max(0,level-Math.max(prior,.84f*floor));
            float gate=Math.max(22f,average*1.38f+deviation*1.12f);
            boolean edge=(prior==0f||rise>gate)&&fraction>.32f&&level>41f&&rise>prior*.22f;

            // Gain-normalised sessions can hide a new strike in a resonant tail.
            // A discontinuity of an isolated, phase-coherent tone is independent
            // evidence. Discard it for mixes, irregular callback cadence or noise.
            boolean restarted=false;
            // Normalization flattens strong bass peaks. Compare the shape
            // within the low band after removing common phase and gain.
            final float shift=unit(1f-(correlation*correlation+rotation*rotation)/Math.max(1f,previousPower*band));
            final boolean surge=primed && dt<=80 && magnitude>82f && fraction>.42f &&
                  magnitude>Math.max(energyBed*1.22f,previousMass*1.34f) &&
                  fraction>previousShare+.12f && shift>.32f && level>prior*1.1f;
            final boolean returnHit=primed && dt<=80 && fraction>.68f && previousShare>.68f
                     && magnitude>105f && magnitude>previousMass*1.15f && shift>.47f;
            // Low share survives the quantized rectangular and tapered paths.
            final boolean corroborated=direct>.17f*total || fraction>.72f;
            // An apparent attack can be the previous bass note becoming
            // exposed as stronger treble recedes. Use the pre-dip level
            // and phase continuity of the isolated low component as a veto.
            final double phi=Math.atan2(fft[2*bin+1],fft[2*bin]);
            final boolean steady=primed && sameBin==bin && oldestBin==bin && bin>0 &&
                    Math.cos(phi-2*lastAngle+oldAngle)>.948 && peak>.48f*total &&
                    recentShare>.49f && previousShare>.38f && magnitude<highWater*1.24f;
            final boolean exposed=primed && recentShare>fraction-.01f && previousShare<.84f &&
                    magnitude<penultimate*1.09f && fraction>previousShare+.075f &&
                    previousShare<recentShare-.085f && previousMass>penultimate*.51f;
            final boolean leakage=primed && fraction<.465f && recentShare>.32f &&
                    previousShare>.29f && magnitude<highWater*1.15f && direct<.64f*total;
            final boolean turn=primed && dt<80 && fraction>.69f && previousShare>.61f &&
                    magnitude>116f && magnitude>1.19f*previousMass && shift>.23f && now-lastHit>=195 && fraction>previousShare+.026f;
            oldestBin=sameBin;sameBin=bin;oldAngle=lastAngle;lastAngle=phi;
            penultimate=previousMass;recentShare=previousShare;
            highWater=Math.max(magnitude,highWater*(float)Math.exp(-dt/1560.0));
            previousMass=magnitude;previousShare=fraction;previousPower=band;
            energyBed+=(magnitude-energyBed)*(1f-(float)Math.exp(-dt/140.0));
            if(peak>.78f*total && magnitude>60 && primed && dt>=20 && dt<=75){
                double a=Math.atan2(fft[2*bin+1],fft[2*bin]);
                if(tonalBin==bin && spacing==dt) {
                    double stepAngle=a-angle;
                    double agreement=Math.cos(stepAngle-delta);
                    restarted=run>=2 && agreement<.05;
                    run=agreement>.58?Math.min(4,run+1):0;
                    delta=stepAngle;
                } else {run=0;delta=0;}
                tonalBin=bin;angle=a;spacing=dt;
            }else{tonalBin=run=0;}

            float alpha=1f-(float)Math.exp(-dt/650.0);
            float e=rise-average;
            average+=alpha*e;
            deviation+=alpha*(Math.abs(e)-deviation);
            floor+= (level-floor)*(1f-(float)Math.exp(-dt/145.0));
            prior=level;
            if(!primed || ((steady||exposed||leakage)&&!restarted) || !(edge||restarted||((surge||returnHit||turn)&&corroborated)) || now-lastHit<145)return 0;
            lastHit=now;
            return !edge?(restarted?.76f:surge?.67f:.55f):unit(.43f+.27f*(rise/gate-1f)+.20f*rise/Math.max(1f,level));
        }
    }

    // Positive flux alone reacts to pitch changes. Require a net attack in the same range.
    private static final class Attack {
        private long lastHit;
        private float prior, average, deviation;
        void reset() { lastHit = -1000; prior = average = deviation = 0; }
        float evaluate(float level, float flux, float floor, long now, long dt, boolean allowed) {
            float rise = Math.max(0,level-prior);
            float attack = .60f*rise + .40f*flux;
            float gate = Math.max(floor,average*1.55f + deviation*1.12f);
            boolean hit = allowed && attack>gate && rise>Math.max(floor*.5f,prior*.115f)
                    && now-lastHit>=135;
            float alpha = 1f-(float)Math.exp(-dt/620.0);
            float delta = attack-average;
            average += alpha*delta;
            deviation += alpha*(Math.abs(delta)-deviation);
            prior = level;
            if(!hit)return 0;
            lastHit = now;
            return unit(.42f+.35f*(attack/gate-1f)+.23f*rise/Math.max(level,1f));
        }
    }

    // Same layout as AuraAudioVisualizerPlugin.pollSpectrumFrame. No waveform or FFT reconstruction.
    void push(byte[] fft, int sampleRateHz, long nowMs, float[] frame) {
        Arrays.fill(frame,0,frame.length,0f);
        if(fft==null || fft.length!=1024 || sampleRateHz<8000 || sampleRateHz>192000) {
            reset();
            return;
        }
        if(rate!=sampleRateHz || nowMs<last || nowMs-last>=200)reset();
        // A long valid rest ends the phrase but still supplies a known
        // quiet baseline for the next attack. Never reset the onset gate
        // just as the first bass note after a rest arrives.
        if(quiet>=0 && nowMs-quiet>=500)ear.reset();
        boolean primed = last>=0;
        long dt = primed ? Math.max(1,nowMs-last) : 50;
        rate=sampleRateHz;
        last=nowMs;
        float step=rate/1024f;
        float tapered=0, treble=0;
        float low=0, topFlux=0, total=0, peak=0;
        // Skip DC and Nyquist. At 48 kHz only four independent bins fall below 200 Hz.
        for(int k=1;k<mag.length;k++) {
            int x=fft[2*k], y=fft[2*k+1];
            float m=(float)Math.sqrt(x*x+y*y);
            float flux=Math.max(0,m-mag[k]), hz=k*step;
            mag[k]=m;
            float ux=x-.5f*((k==1?0:fft[2*k-2])+(k==511?0:fft[2*k+2]));
            float uy=y-.5f*((k==1?0:fft[2*k-1])+(k==511?0:fft[2*k+3]));
            float power=ux*ux+uy*uy;
            tapered+=power;
            if(hz>=800 && hz<=6400)treble+=power;
            total+=m*m;
            peak=Math.max(peak,m);
            if(hz<200) {
                float weight=hz<112?1f:.33f;
                low+=weight*m;
            } else if(hz>=800 && hz<=6400) {
                topFlux+=flux;
            }
        }
        if(peak<4) {
            if(quiet<0)quiet=nowMs;
            if(nowMs-quiet<500)ear.rest(nowMs);
            else if(nowMs-quiet>=900){reset();return;}
            kick.evaluate(fft,step,total,tapered,nowMs,dt,false);
            snare.evaluate(0,0,35,nowMs,dt,false);
            return;
        }
        quiet=-1;
        if(frame.length>=52)ear.update(fft,step,nowMs,tapered,frame);
        float weightSum=0, centroid=0;
        for(int b=0;b<32;b++) {
            int start=Math.max(1,(int)Math.ceil(EDGES[b]/step));
            int end=Math.min(mag.length,Math.max(start+1,(int)Math.ceil(EDGES[b+1]/step)));
            if(start>=end)continue;
            float max=0, sum=0;
            for(int k=start;k<end;k++) {
                max=Math.max(max,mag[k]);
                sum+=mag[k];
            }
            float value=(max*.54f+sum*.46f/(end-start))*(1f+.12f*b);
            frame[b]=value/(value+46f);
            centroid+=frame[b]*b;
            weightSum+=frame[b];
        }
        frame[32]=low/(low+86f);
        frame[33]=mean(frame,9,21);
        frame[34]=mean(frame,22,32);
        frame[35]=kick.evaluate(fft,step,total,tapered,nowMs,dt,primed);
        // A sustained, predominantly high tone may fluctuate in raw bin sum
        // because of quantisation. Bound that sum when the band is full.
        float bright=(float)Math.sqrt(treble/Math.max(1f,tapered));
        float high=Math.min(1f,bright*1.23f)*Math.min(1f,(float)Math.sqrt(treble)/90f);
        frame[36]=snare.evaluate(180f*high,Math.min(40f,topFlux),17f,nowMs,dt,primed && bright>.34f);
        frame[37]=unit((float)Math.sqrt(total)/415f);
        frame[38]=centroid/Math.max(1f,31f*weightSum);
        frame[39]=mean(frame,2,9);
        if(frame[35]>0)estimate(nowMs);
        if(bpm>0) {
            long age=nowMs-hits[count-1];
            if(age>1800){bpm=0; confidence=0; return;}
            double beats=(nowMs-origin)*bpm/60000.0;
            frame[40]=bpm/200f;
            frame[41]=confidence*unit((1800-age)/800f);
            frame[42]=(float)(beats-Math.floor(beats));
            frame[43]=(float)(beats*.25-Math.floor(beats*.25));
        }
    }

    private static float mean(float[] a,int from,int to) {
        float sum=0;
        for(int i=from;i<to;i++)sum+=a[i];
        return sum/(to-from);
    }

    // Circular concentration of recent observed onsets, with direct interval support
    // to reject double-time aliases. This grid never generates drum events.
    private void estimate(long now) {
        int skip=count==hits.length?1:0;
        while(skip<count && now-hits[skip]>8000)skip++;
        if(skip>0){count-=skip;System.arraycopy(hits,skip,hits,0,count);}
        hits[count++]=now;
        int oldBpm=bpm;
        double oldOrigin=origin;
        bpm=0;
        confidence=0;
        if(count<6 || now-hits[0]<2000)return;
        double best=.68;
        for(int candidate=70;candidate<=170;candidate++) {
            double period=60000.0/candidate;
            double x=0,y=0;
            int direct=0;
            for(int i=0;i<count;i++) {
                double angle=(hits[i]-now)*2*Math.PI/period;
                x+=Math.cos(angle);
                y+=Math.sin(angle);
                if(i>0 && Math.abs(hits[i]-hits[i-1]-period)<period*.20)direct++;
            }
            if(direct*2<count-1)continue;
            double concentration=Math.sqrt(x*x+y*y)/count;
            if(concentration<=best)continue;
            best=concentration;
            bpm=candidate;
            confidence=(float)(best*Math.min(1,count/8.0));
            // Relative four-beat cycle only. No absolute measure/downbeat claim.
            double anchor=now+Math.atan2(y,x)*period/(2*Math.PI);
            if(oldBpm>0 && Math.abs(candidate-oldBpm)<=4) {
                anchor-=(Math.round((anchor-oldOrigin)*oldBpm/60000.0) % 4)*period;
            }
            origin=anchor;
        }
    }
}
