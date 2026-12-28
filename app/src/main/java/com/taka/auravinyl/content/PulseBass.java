package com.taka.auravinyl.content;

import java.util.Arrays;

/** 100 Hz streaming trigger, independent of the 20 Hz colour and phrase features.
 * Ports the frozen pulseLab onset gate and confirmation from recent timbre.
 * No tempo prediction, track-specific constants, storage, or per-hop allocation.
 */
final class PulseBass {
    private static final float[] W=PulseWeights.decoded();
    private static final int[] LAGS={0,1,2,3,5,8,13,21};
    private final PulseFront front=new PulseFront(2048,480);
    private final short[] block=new short[960];
    private final float[] ring=new float[32*22],input=new float[256],wide=new float[56],narrow=new float[24],score=new float[1];
    private final float[] edges=new float[12],stereo=new float[12],rises=new float[12];
    private final float[] signature=new float[10],known=new float[48*10];
    private final int[] stamps=new int[48];
    private static final int SLOTS=16;
    private final float[] lo=new float[240],hi=new float[240],coarse=new float[SLOTS*80],fine=new float[SLOTS*80];
    private final int[] learned=new int[SLOTS];
    private double peak,crest,crowd,lp,sub,poles,certainty;
    private int pos,n,head,last=-100,first=-100,accepted,trained;
    private long at;
    private float pending;

    void reset(){
        front.reset();Arrays.fill(block,(short)0);
        for(float[] a:new float[][]{ring,input,wide,narrow,score,edges,stereo,rises,signature,known,lo,hi,coarse,fine})Arrays.fill(a,0f);
        Arrays.fill(stamps,0);Arrays.fill(learned,0);
        n=pos=head=accepted=trained=0;
        peak=crest=crowd=lp=sub=poles=certainty=0;
        last=first=-100;
        synchronized(this){pending=0;at=-1000;}
    }
    private static int layer(float[] in,float[] out,int bias){
        int k=bias+out.length;
        for(int i=0;i<out.length;i++){
            double a=W[bias+i];
            for(float z:in)a+=z*W[k++];
            out[i]=(float)(out.length==1?a:a/(1+Math.exp(-a)));
        }
        return k;
    }
    private double predict(float[] x){
        for(int i=0;i<32;i++)ring[head*32+i]=Math.max(-4f,Math.min(4f,(x[i]-W[i])/W[i+32]));
        for(int i=0;i<LAGS.length;i++){
            int j=(head+22-Math.min(n,LAGS[i]))%22;
            System.arraycopy(ring,32*j,input,32*i,32);
        }
        head=(head+1)%22; n++;
        int j=layer(input,wide,64);
        j=layer(wide,narrow,j);
        layer(narrow,score,j);
        return 1/(1+Math.exp(-score[0]));
    }
    private static double clamp(double x){return Math.max(0,Math.min(1,x));}

    // Main trigger compares the last 40 ms against an 80 ms preceding bed.
    // Marginal decisions require two trusted neighbours. No bootstrap loop.
    private float primary(float[] x,double net){
        crest=Math.max(x[29],crest-.0004);peak=Math.max(x[28],peak*.997);
        edges[n%12]=x[29];stereo[n%12]=x[30];rises[n%12]=x[23];
        crowd*=.986;
        if(net<.8 || x[28]<.075 || x[18]<.295 || n-last<9)return 0;
        double bed=0,edge=0,flat=1,flux=0;
        for(int j=0;j<12;j++){
            int i=(n+12-j)%12;
            if(j<4){edge=Math.max(edge,edges[i]);flat=Math.min(flat,stereo[i]);flux=Math.max(flux,rises[i]);}
            else bed+=edges[i]/8.;
        }
        double gain=clamp((edge-bed)/.4),centre=clamp((.33-flat)/.19),bite=clamp((x[19]-.4)/.26);
        double low=clamp((x[24]-.65+.75*Math.max(0,1-peak))/.36),rise=clamp(flux/.4),complex=clamp((1-x[21])/.5);
        double strength=.22*low+.21*gain+.17*centre+.15*bite+.14*rise+.11*complex;
        double acoustic=.105*(x[18]-.68)+.17*(x[24]-.9)+.13*(Math.min(.77,flux)-.28)+.17*(x[19]-.58)+.04*(.57-x[21]);
        double click=clamp((x[25]-.45+.75*Math.max(0,1-peak))/.42);
        double body=clamp(((x[4]+x[5]+x[6])/3.-x[28]+.36)/.23);
        double impact=.62*strength+.16*clamp(1-(crest-edge)/.36)+.09*click+.13*body;
        double evidence=impact+1.6*(net-1)+.82*acoustic+.25*Math.max(0,.9-peak);
        if(evidence<.72)return 0;
        float[] z=signature;
        z[0]=x[18];z[1]=x[19];z[2]=x[24];z[3]=x[25];z[4]=(float)flat;z[5]=x[3]-x[28];
        z[6]=Math.max(x[4],Math.max(x[5],x[6]))-x[28];z[7]=x[7]-x[28];z[8]=x[10]-x[28];z[9]=(float)(edge-crest);
        double best=0,second=0;
        for(int k=0;k<Math.min(48,accepted);k++){
            if(n-stamps[k]>1800)continue;
            double d=0;
            for(int i=0;i<10;i++){double q=z[i]-known[k*10+i];d+=q*q;}
            double fit=clamp(1-d/.22);
            if(fit>best){second=best;best=fit;}else second=Math.max(second,fit);
        }
        if(evidence+.16*second<.88)return 0;
        if(evidence>.90){
            int k=accepted++%48;stamps[k]=n;
            System.arraycopy(z,0,known,k*10,10);
        }
        crowd+=1;
        return (float)((.45+.55*strength)*(1-.39*clamp((crowd-1.4)/3.25)));
    }
    // Short normalized low-band templates remain only in RAM. The branch
    // cannot create the first event, its results never enter the template bank.
    private float recall(float[] x){
        int offset=(n-1)%6*20;
        for(int j=0;j<20;j++){
            int sum=0;for(int k=j*48;k<(j+1)*48;k++)sum+=block[k];
            poles+=.49*(sum/1572864.-poles);lp+=.49*(poles-lp);sub+=.093*(lp-sub);
            int i=offset+j;
            lo[i]=lo[120+i]=(float)(lp-sub);hi[i]=hi[120+i]=(float)(poles-lp);
        }
        int end=120+n%6*20;
        if(n-first==1){
            double l=0,h=0;
            for(int i=end-80;i<end;i++){l+=lo[i]*lo[i];h+=hi[i]*hi[i];}
            if(l>=.002 && h>=.001 && l>=.25*h){
                int k=trained++%SLOTS;
                learned[k]=n;
                float u=(float)(1/Math.sqrt(l)),v=(float)(1/Math.sqrt(h));
                for(int i=0;i<80;i++){coarse[k*80+i]=lo[end-80+i]*u;fine[k*80+i]=hi[end-80+i]*v;}
            }
        }
        if(n-last<10||certainty<.38||x[18]<.38||x[28]<.10||trained==0)return 0;
        double best=0,second=0;
        for(int s=end-80;s>end-100;s--){
            double l=0,h=0;
            for(int j=s;j<s+80;j++){l+=lo[j]*lo[j];h+=hi[j]*hi[j];}
            if(l<.002||h<.001||l<.22*h)continue;
            double a=.61/Math.sqrt(l),b=.39/Math.sqrt(h);
            for(int k=0;k<Math.min(trained,SLOTS);k++){
                if(n-learned[k]>4200)continue;
                float u=0,v=0;
                for(int i=0;i<80;i++){u+=lo[s+i]*coarse[k*80+i];v+=hi[s+i]*fine[k*80+i];}
                double fit=u*a+v*b;
                if(fit>best){second=best;best=fit;}else if(fit>second)second=fit;
                if(best>.90)return (float)(.57*best);
            }
        }
        return best>.84 && second>.80 && certainty>.76?(float)(.57*best):0;
    }
    void sample(short a,short b,long observed){
        block[pos++]=a;block[pos++]=b;
        if(pos<960)return;
        pos=0;
        float[] x=front.pcm(block,0);
        double p=predict(x);
        certainty=Math.max(p,certainty*.90);
        float v=primary(x,p);
        if(v>0)first=last=n;
        float match=recall(x);
        if(match>0){last=n;v=match;}
        if(v>0)synchronized(this){pending=v;at=Math.max(0,observed);}
    }
    synchronized boolean ready(long now){return pending>0&&now>=at&&now-at<85;}
    synchronized float pop(long now) {
        if(!ready(now)){if(now-at>=85)pending=0;return 0;}
        float v=pending;pending=0;return v;
    }
}
