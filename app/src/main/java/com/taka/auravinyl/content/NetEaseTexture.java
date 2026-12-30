package com.taka.auravinyl.content;

import java.util.Arrays;

/** NetEase 48 kHz, stereo s16 PCM only. One writer, no allocation in the audio loop.
 * 1024 sample Hann over both channels every 480 frames. Neither song ID, timecodes,
 * volume normalization nor predicted beats are inputs. The existing attack and
 * phrase detectors remain independent. No changes to the native frame contract. */
final class NetEaseTexture {
    private static final int N=1024, MASK=N-1, HOP=480;
    private static final int[] EDGE={32,44,58,75,96,120,150,185,230,285,355,445,555,695,865,1075,
        1335,1655,2055,2555,3155,3905,4805,5905,7205,8705,10405,12305,14405,16605,18805,20500,22000};
    private static final double[] WIN=new double[N], COS=new double[N/2], SIN=new double[N/2];
    private static final int[] REV=new int[N], START=new int[32], STOP=new int[32];
    static {
        for(int i=0;i<N;i++){
            WIN[i]=.5-.5*Math.cos(2*Math.PI*i/N);
            REV[i]=Integer.reverse(i)>>>22;
            if(i<N/2){ COS[i]=Math.cos(-2*Math.PI*i/N); SIN[i]=Math.sin(-2*Math.PI*i/N); }
        }
        for(int b=0;b<32;b++){
            START[b]=Math.max(1,(EDGE[b]*N+47999)/48000);
            STOP[b]=Math.min(N/2,Math.max(START[b]+1,(EDGE[b+1]*N+47999)/48000));
        }
    }
    private final double[] l=new double[N],r=new double[N],re=new double[N],im=new double[N],power=new double[N/2];
    private final float[] bands=new float[40],snapshot=new float[40];
    private int pos,hop;
    private double env,pan,width,peak;
    private float weight,spread,balance,tail;
    private long last=-1;
    private static double clamp(double v){return Math.max(0.,Math.min(1.,v));}
    private static float signed(double v){return (float)Math.max(-1.,Math.min(1.,v));}
    private static float mean(float[] a,int i,int end){float s=0;int n=end-i;while(i<end)s+=a[i++];return s/n;}
    void reset(){
        pos=hop=0;env=pan=width=peak=0;
        Arrays.fill(l,0);Arrays.fill(r,0);Arrays.fill(re,0);Arrays.fill(im,0);
        Arrays.fill(power,0);Arrays.fill(bands,0);
        synchronized(snapshot){last=-1;weight=spread=balance=tail=0;Arrays.fill(snapshot,0);}
    }
    void sample(short left,short right,long time){
        l[pos]=left/32768.;r[pos]=right/32768.;pos=(pos+1)&MASK;
        if(++hop==HOP){hop=0;analyse(time);}
    }
    private void analyse(long time){
        double a=0,b=0,c=0;
        for(int i=0;i<N;i++){
            int j=(pos+i)&MASK;
            double x=l[j]*WIN[i],y=r[j]*WIN[i];
            a+=x*x;b+=y*y;c+=x*y;
            re[REV[i]]=x;im[REV[i]]=y;
        }
        // One complex FFT packs L + iR. Pair conjugate bins before compression:
        // the stereo energy is invariant to channel order and phase cancellation.
        for(int h=1;h<N;h*=2){
            int stride=N/(2*h);
            for(int i=0;i<N;i+=2*h)for(int j=i,f=0;j<i+h;j++,f+=stride){
                int k=j+h;
                double x=COS[f]*re[k]-SIN[f]*im[k],y=COS[f]*im[k]+SIN[f]*re[k];
                re[k]=re[j]-x;im[k]=im[j]-y;re[j]+=x;im[j]+=y;
            }
        }
        double bass=0;
        for(int i=1;i<N/2;i++){
            int j=N-i;
            power[i]=(re[i]*re[i]+im[i]*im[i]+re[j]*re[j]+im[j]*im[j])/(.75*N*N);
            if(i<=4)bass+=power[i]*(i<=2?1.:.33);
        }
        double rms=Math.sqrt((a+b)/(.75*N));
        double gate=clamp((rms-.000032)/.00024);
        double sum=a+b+1.e-18;
        double p=(b-a)/sum;
        // Normalized determinant of the 2x2 covariance. Hard pan, mono and exact
        // phase inversion stay narrow. This is diffuseness, not source location.
        double w=clamp(2*Math.sqrt(Math.max(0,a*b-c*c))/sum);
        pan+=.081*(p*gate-pan);
        width+=.057*(w*gate-width);
        // Identical absolute transfer for every track. Slow fall in the body,
        // faster release for treble. No automatic gain that lifts decaying tails.
        // A soft knee leaves headroom before the frozen pressure curve clips.
        double root=Math.sqrt(rms);
        double amp=.90*gate*root/(root+.25);
        env+=(amp>env?.57:.108)*(amp-env);
        peak=Math.max(env,peak*.989);
        double falling=clamp((peak-env)*3.8);
        double total=0,centroid=0;
        for(int i=0;i<32;i++){
            double band=0,max=0;
            for(int j=START[i];j<STOP[i];j++){band+=power[j];max=Math.max(max,power[j]);}
            double value=(.54*Math.sqrt(max)+.46*Math.sqrt(band/(STOP[i]-START[i])))*(1+.12*i);
            double level=gate*value/(value+.020);
            double alpha=level>bands[i]?.62:(.096+i*.004);
            bands[i]+=(float)(alpha*(level-bands[i]));
            if(bands[i]<.00002f)bands[i]=0;
            total+=bands[i];centroid+=i*bands[i];
        }
        double low=Math.sqrt(bass);
        double target=gate*low/(low+.046);
        bands[32]+=(float)((target>bands[32]?.48:.101)*(target-bands[32]));
        bands[33]=mean(bands,9,21);bands[34]=mean(bands,22,32);
        bands[37]=(float)env;
        bands[38]=(float)(centroid/Math.max(.001,31*total));
        bands[39]=mean(bands,2,9);
        if(env<.0005 && gate==0){Arrays.fill(bands,0);env=peak=pan=width=0;}
        synchronized(snapshot){
            System.arraycopy(bands,0,snapshot,0,40);
            weight=(float)clamp(bands[33]*3.5);
            spread=(float)width; balance=(float)pan; tail=(float)falling;
            last=time;
        }
    }
    // Called under the legacy input-frame lock. No rendering state or camera access.
    boolean merge(float[] dst,long time){
        synchronized(snapshot){
            if(last<0 || time<last || time-last>=LiveInputFrame.STALE_MS)return false;
            System.arraycopy(snapshot,0,dst,0,35);
            System.arraycopy(snapshot,37,dst,37,3);
            if(dst.length>=48){
                // Use only a small part of the existing melodic focus and arch range.
                // Never turn stereo into an instrument, hit, recall or camera motion.
                dst[40]*=(float)clamp(.08+snapshot[37]*1.91);
                dst[41]=signed(dst[41]+.105*balance*weight);
                dst[43]=signed(dst[43]+(.12+.08*tail)*spread*weight);
            }
            return snapshot[37]>0;
        }
    }
}
