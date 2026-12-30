package com.taka.auravinyl.content;

import java.util.Arrays;

/** One-shot percussion events from consecutive 512-frame stereo blocks at 48 kHz.
 * Input is a mix, so the two upper lanes are estimates. The low trigger already
 * consumed by the caller passes through unchanged. All workspaces are reused. */
final class FiveDrums {
    private static final int N=1024, HOP=N/2;
    private final float[] left=new float[N], right=new float[N];
    private final float[] x=new float[N], y=new float[N], window=new float[N];
    private final float[] cos=new float[HOP], sin=new float[HOP];
    private final int[] reverse=new int[N];
    private final double[] base=new double[HOP], peak=new double[3];
    private final double[] rms=new double[3], rise=new double[3], sum=new double[3];
    private int snareWait, hatWait, pending;
    private double snap, thump, metal;
    private float accent;

    FiveDrums(){
        for(int i=0;i<N;i++){
            double angle=2*Math.PI*i/N;
            reverse[i]=Integer.reverse(i)>>>22;
            window[i]=(float)(.5-.5*Math.cos(angle));
            if(i<HOP){
                cos[i]=(float)Math.cos(angle);
                sin[i]=(float)-Math.sin(angle);
            }
        }
    }

    void reset(){
        Arrays.fill(left,0);
        Arrays.fill(right,0);
        Arrays.fill(base,0);
        Arrays.fill(peak,0);
        snareWait=hatWait=pending=0;
        snap=thump=metal=accent=0;
    }

    private void spectrum(short[] block){
        System.arraycopy(left,HOP,left,0,HOP);
        System.arraycopy(right,HOP,right,0,HOP);
        for(int i=0;i<HOP;i++){
            left[HOP+i]=block[2*i]/32768f;
            right[HOP+i]=block[2*i+1]/32768f;
        }
        // Pack L+iR. Adding powers at mirror bins cancels the cross terms,
        // retaining wide or opposite-phase cymbals without a second transform.
        for(int i=0;i<N;i++){
            x[reverse[i]]=left[i]*window[i];
            y[reverse[i]]=right[i]*window[i];
        }
        for(int width=2;width<=N;width*=2){
            for(int i=0;i<N;i+=width){
                for(int j=i;j<i+width/2;j++){
                    int k=j+width/2, t=(j-i)*(N/width);
                    float a=x[k]*cos[t]-y[k]*sin[t], b=x[k]*sin[t]+y[k]*cos[t];
                    x[k]=x[j]-a; y[k]=y[j]-b;
                    x[j]+=a; y[j]+=b;
                }
            }
        }
        Arrays.fill(rms,0);
        Arrays.fill(rise,0);
        Arrays.fill(sum,0);
        // Low body through 140 Hz, snare noise 610–4780 Hz, metal 5.6–16 kHz.
        // Exclude the crowded pitched low mids from the snare evidence.
        for(int i=1;i<=341;i++){
            if((i>3&&i<13)||(i>102&&i<120))continue;
            int lane=i<4?0:i<120?1:2;
            int j=N-i;
            double p=(x[i]*x[i]+y[i]*y[i]+x[j]*x[j]+y[j]*y[j])/(.75*N*N);
            double v=Math.sqrt(p), change=Math.max(0,v-base[i]*1.35);
            rms[lane]+=p;
            rise[lane]+=change*change;
            sum[lane]+=change;
            base[i]+=.30*(v-base[i]);
        }
        for(int i=0;i<3;i++){
            rms[i]=Math.sqrt(rms[i]);
            rise[i]=Math.sqrt(rise[i]);
            peak[i]=Math.max(rise[i],peak[i]*.993);
        }
    }

    private static float strength(double value,double reference){
        return (float)Math.min(1,.18+.82*value/reference);
    }

    void step(short[] block,float[] state,float kick){
        state[4]=kick;
        state[5]=state[6]=0;
        spectrum(block);
        if(snareWait>0)snareWait--;
        if(hatWait>0)hatWait--;
        double low=rise[0], mid=rise[1], high=rise[2];
        // L1/L2 effective bin count on the positive spectral change rejects
        // pitched attacks and ringing harmonics, even when the note is loud.
        double midWidth=sum[1]*sum[1]/(mid*mid+1e-12);
        double highWidth=sum[2]*sum[2]/(high*high+1e-12);
        double caution=1+.9*state[0]+.7*state[3]-.5*state[2];
        // A consonant can excite both upper bands. Trust those onsets under
        // active vocals only with drum evidence or a clear spectral signature.
        boolean consonant=state[0]>.37f && state[2]<1.1*state[0]+.2*state[3];

        if(pending>0){
            thump=Math.max(thump,low);
            metal=Math.max(metal,high);
            snap=Math.max(snap,mid);
            boolean body=rms[1]>.45*snap && rms[1]<snap && metal<.2*snap && state[3]<.55;
            if(--pending==0 && (!consonant || body) && thump<1.8*snap && metal<.9*snap
                    && metal>.015*snap && rms[1]<1.25*snap
                    && (rms[1]>.19*snap || thump<.15*snap)){
                state[5]=accent;
                snareWait=11;
            }
        }
        // Only this lane waits two more received blocks (~21 ms) to check
        // whether the click was followed by a large low-frequency attack.
        if(snareWait==0 && pending==0 && mid>Math.max(.004*caution,.22*peak[1])
                && mid>.54*rms[1] && midWidth>27 && mid>high){
            pending=2;
            snap=mid;
            thump=low;
            metal=high;
            accent=strength(mid,peak[1]);
        }
        if(hatWait==0 && high>Math.max(.0018*caution,.17*peak[2])
                && high>.54*rms[2] && highWidth>(consonant?90:54) && high>.67*mid && high>.075*low){
            state[6]=strength(high,peak[2]);
            hatWait=7;
        }
    }
}
