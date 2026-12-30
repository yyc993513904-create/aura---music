package com.taka.auravinyl.content;

import java.util.Arrays;
import java.util.function.Consumer;

/** Adapt the selected player's 48 kHz stereo playback stream to the existing
 * session DSP, with a 100 Hz low attack clock and 20 Hz phrase updates and optional 100 Hz stereo texture. No storage, global
 * mix or microphone. The optional sink borrows a frame for this call only.
 * Only the writer and reset serialize on this object. A null callback means a valid quiet observation. */
final class CloudDsp {
    private static final int RATE=48000, HOP=RATE/20, N=1024;
    private final NetEaseTexture texture;
    private final AuraSessionDsp detector=new AuraSessionDsp();
    private final PulseBass pulse=new PulseBass();
    private final LiveInputFrame latest=new LiveInputFrame();
    private final Consumer<float[]> sink;
    private final float[] work=new float[52];
    private final byte[] fft=new byte[N];
    private final double[] r=new double[N], g=new double[N];
    private volatile FiveBus voices;
    synchronized void attach(java.io.InputStream model) throws java.io.IOException {
        if(texture==null)throw new IllegalStateException("NetEase only");
        voices=new FiveBus(model);
    }
    private volatile long packet=-1;
    private long musicMs;
    private int frames;
    private boolean hasLeft;
    private short left;

    CloudDsp(){this(null);}
    CloudDsp(Consumer<float[]> listener){this(listener,null);}
    private CloudDsp(Consumer<float[]> listener,NetEaseTexture t){sink=listener;texture=t;}
    static CloudDsp netEase(){return new CloudDsp(null,new NetEaseTexture());}

    boolean receiving(long nowMs){
        long p=packet;
        return p>=0 && nowMs>=p && nowMs-p<650L;
    }
    boolean audible(long nowMs){
        synchronized(latest){return latest.fresh(nowMs) || pulse.ready(nowMs);}
    }
    boolean read(float[] dst,long nowMs){return read(dst,nowMs,null);}
    boolean read(float[] dst,long nowMs,float[] five){
        synchronized(latest){
            boolean live=latest.read(dst,nowMs);
            dst[35]=voices==null?pulse.pop(nowMs):voices.consume(five,nowMs);
            if(texture!=null)live=texture.merge(dst,nowMs) || live;
            return live || dst[35]>0 || (five!=null && (five[5]>0 || five[6]>0));
        }
    }

    synchronized void reset(){
        packet=-1;
        musicMs=0;
        frames=0;
        left=0;
        hasLeft=false;
        synchronized(latest){latest.clear(); pulse.reset(); if(texture!=null)texture.reset();}
        if(voices!=null)voices.reset();
        detector.reset();
        wipe();
    }

    private void wipe(){
        Arrays.fill(r,0.);
        Arrays.fill(g,0.);
        Arrays.fill(fft,(byte)0);
        Arrays.fill(work,0f);
    }

    synchronized void accept(short[] input,int count,long nowMs){
        if(input==null || count<0 || count>input.length || nowMs<0){reset();return;}
        if(count==0)return;
        if(packet>=0 && (nowMs<packet || nowMs-packet>=LiveInputFrame.STALE_MS))reset();
        packet=nowMs;
        int i=0;
        // A short read can split a stereo pair between successive buffers.
        if(hasLeft){
            short prev=left;
            hasLeft=false;left=0;
            pair(prev,input[i++],nowMs-(count-i)*500L/RATE);
        }
        while(i+1<count){
            short a=input[i++], b=input[i++];
            pair(a,b,nowMs-(count-i)*500L/RATE);
        }
        if(i<count){left=input[i];hasLeft=true;}
    }

    private void pair(short a,short b,long observed){
        pulse.sample(a,b,observed);
        if(voices!=null)voices.sample(a,b,observed,pulse);
        if(texture!=null)texture.sample(a,b,observed);
        int j=frames-(HOP-N);
        if(j>=0){
            r[j]=(a+b)/65536.;
            g[j]=(a-b)/65536.;
        }
        if(++frames!=HOP)return;
        frames=0;
        musicMs+=50;
        try {
            transform();
            // The detector follows sample time. Freshness uses the independently
            // observed arrival time, so a stalled capture cannot extend a note.
            detector.push(fft,RATE,musicMs,work);
            // Keep the optional 20 Hz compatibility sink unchanged; the live
            // renderer takes its one-shot low event directly from the PCM path.
            boolean live=work[37]>0f;
            synchronized(latest){
                if(live)latest.publish(work,Math.max(0L,observed));
                else latest.clear();
            }
            if(sink!=null)sink.accept(live?work:null);
        } finally {wipe();}
    }

    private static int compress(double x){
        int y=(int)Math.floor(x);
        while(y>127 || y< -128)y>>=1;
        return y;
    }

    private void transform(){
        double mid=0,side=0;
        for(int i=0;i<N;i++){mid+=r[i]*r[i];side+=g[i]*g[i];}
        // Preserve normal mono downmix. If the channels nearly cancel, use
        // their difference so a stereo-only sound does not look like silence.
        if(mid<.01*side){System.arraycopy(g,0,r,0,N);mid=side;}
        Arrays.fill(g,0.);
        // Prevent near-zero PCM noise from becoming a full-scale transient.
        // Above -64 dBFS this is the measured flat-gain projection.
        if(mid<N*4e-9)return;
        double gain=.33*Math.sqrt(N/Math.max(mid,N*4e-7));
        for(int i=0;i<N;i++)r[i]=Math.floor(127*r[i]*gain);
   for(int i=1,j=0;i<N;i++){
     int bit=N>>1;for(;(j&bit)!=0;bit>>=1)j^=bit;j^=bit;
     if(i<j){double t=r[i];r[i]=r[j];r[j]=t;}
   }
   for(int w=2;w<=N;w*=2){
     double c=Math.cos(-2*Math.PI/w),s=Math.sin(-2*Math.PI/w);int h=w/2;
     for(int i=0;i<N;i+=w){
       double a=1,b=0;
       for(int k=i;k<i+h;k++){
          int j=k+h;double x=a*r[j]-b*g[j],y=a*g[j]+b*r[j];
          r[j]=r[k]-x;g[j]=g[k]-y;r[k]+=x;g[k]+=y;
          double t=a*c-b*s;b=a*s+b*c;a=t;
       }
     }
   }
   for(int k=0;k<512;k++){
      fft[k*2]=(byte)compress(r[k]/128);
      fft[k*2+1]=(byte)compress(g[k]/128);
   }
   fft[1]=(byte)compress(r[512]/128);
 }

}
