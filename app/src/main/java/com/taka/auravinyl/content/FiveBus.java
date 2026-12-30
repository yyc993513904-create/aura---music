package com.taka.auravinyl.content;

import java.io.*;
import java.util.Arrays;

/** Single writer on capture thread. Only copy the final numbers under lock.
 * Voice, bass, percussion bed, voice accent, kick, snare, hat, active. */
final class FiveBus {
    private final FiveEar ear;
    private final FiveDrums drums=new FiveDrums();
    private final short[] pair=new short[1024];
    private final float[] state=new float[8], out=new float[8];
    private final long[] at=new long[4];
    private long last=-1;
    private int n;

    FiveBus(InputStream in) throws IOException { ear=new FiveEar(in); }
    void sample(short l,short r,long time,PulseBass pulse){
        pair[n++]=l; pair[n++]=r;
        if(n!=pair.length)return;
        n=0;
        float kick=pulse.pop(time);
        ear.step(pair,state);
        drums.step(pair,state,kick);
        synchronized(out){
            last=time;
            System.arraycopy(state,0,out,0,3);
            for(int i=3;i<7;i++){
                if(time-at[i-3]>85 || state[i]>=out[i]){
                    out[i]=state[i]; at[i-3]=time;
                }
            }
        }
    }
    float consume(float[] dst,long now){
        synchronized(out){
            boolean live=last>=0 && now>=last && now-last<LiveInputFrame.STALE_MS;
            if(dst!=null) {
                if(live)System.arraycopy(out,0,dst,0,3);
                else Arrays.fill(dst,0,3,0f);
                dst[7]=live?1:0;
            }
            float hit=0;
            for(int i=3;i<7;i++){
                float v=live && now-at[i-3]<=85 ? out[i]:0;
                if(i==4)hit=v;
                if(dst!=null)dst[i]=v;
                out[i]=0;
            }
            return hit;
        }
    }
    void reset(){
        ear.reset(); drums.reset(); n=0;
        Arrays.fill(pair,(short)0);Arrays.fill(state,0);
        synchronized(out){last=-1;Arrays.fill(out,0);Arrays.fill(at,0);}
    }
}
