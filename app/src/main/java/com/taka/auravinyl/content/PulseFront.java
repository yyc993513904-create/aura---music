package com.taka.auravinyl.content;
import java.util.*;

final class PulseFront {
  private final int N;
  private final double[] x,y,cos,sin,win,px,py,pow,mag,buf;
  private final int[] rev,group;
  private final double[] energy=new double[18], old=new double[18];
  private final float[] result=new float[32];
  private final int hop;
  private int used,write;
  PulseFront(int n,int h){
    N=n;hop=h;x=new double[N];y=new double[N];px=x.clone();py=x.clone();
    pow=x.clone();mag=x.clone();buf=x.clone();
    cos=x.clone();sin=x.clone();win=x.clone();rev=new int[N];group=rev.clone();
    double[] edges={0,37,60,84,110,145,182,220,275,360,480,710,1030,1600,2600,4200,6700,11000,24000};
    for(int i=0;i<n;i++){
      cos[i]=Math.cos(2*Math.PI*i/n);sin[i]=-Math.sin(2*Math.PI*i/n);
      win[i]=.5-.5*cos[i];rev[i]=Integer.reverse(i) >>> (32-Integer.numberOfTrailingZeros(n));
      while(group[i]<17&&i*48000.0/n>=edges[group[i]+1])group[i]++;
    }
  }
  // PCM uses all stereo samples in overlapping trailing windows.
  float[] pcm(short[] v,int offset){
    double edge=0,diff=0,e1=0,e2=0;
    for(int j=0;j<hop;j++){
       double a=v[offset+2*j]/32768.,b=v[offset+2*j+1]/32768.;
       double z=(a+b)/2;
       edge+=z*z;diff+=(a-b)*(a-b);
       if(j<hop/2)e1+=z*z;else e2+=z*z;
       buf[write]=z;write=(write+1)&(N-1);
    }
    for(int i=0;i<N;i++){x[rev[i]]=buf[(write+i)&(N-1)]*win[i]; y[i]=0;}
    for(int w=2;w<=N;w*=2)for(int i=0;i<N;i+=w)
      for(int k=i;k<i+w/2;k++){
        int j=k+w/2,l=(k-i)*(N/w);
        double a=x[j]*cos[l]-y[j]*sin[l],b=x[j]*sin[l]+y[j]*cos[l];
        x[j]=x[k]-a;y[j]=y[k]-b;x[k]+=a;y[k]+=b;
      }
    return collect(edge, diff, e1, e2);
  }
  void reset(){
    for(double[] a:new double[][]{x,y,px,py,pow,mag,buf,energy,old})Arrays.fill(a,0.);
    Arrays.fill(result,0f);
    write=0;
  }
  float[] collect(double edge,double diff,double e1,double e2) {
    double all=0,bass=0,before=0,mid=0,high=0,cx=0,cy=0,align=0,flux=0,top=0,max=0,idx=0,bary=0;
    Arrays.fill(energy,0);
    for(int k=1;k<N/2;k++){
       double f=k*48000./N,p=x[k]*x[k]+y[k]*y[k],m=Math.sqrt(p);
       int g=group[k];energy[g]+=p;all+=p;
       if(g<6){
        bass+=p;before+=pow[k];bary+=p*f;
        if(p>max){max=p;idx=k;}
        double a=x[k]*px[k]+y[k]*py[k],b=y[k]*px[k]-x[k]*py[k];
        cx+=a;cy+=b; int l=(k*hop)&(N-1);
        align+=a*cos[l]-b*sin[l];flux+=Math.max(0,m-mag[k]);
       }else if(g<12)mid+=p;
       else{high+=p;top+=Math.max(0,m-mag[k]);}
       px[k]=x[k];py[k]=y[k];mag[k]=m;pow[k]=p;
    }
    double eps=1.e-6, norm=Math.sqrt((bass+eps)*(before+eps));
    for(int k=0;k<18;k++){
     result[k]=(float)(Math.log(1+energy[k])/10);
     old[k]=energy[k];
    }
    result[18]=(float)Math.sqrt(bass/(all+eps)); result[19]=(float)(bary/180/(bass+eps));
    result[20]=(float)(max/(bass+eps));result[21]=(float)(Math.sqrt(cx*cx+cy*cy)/norm);
    result[22]=(float)(align/norm);result[23]=(float)(Math.log((bass+1)/(before+1))*.25);
    result[24]=(float)(Math.log1p(flux)*.2);result[25]=(float)(Math.log1p(top)*.15);
    result[26]=(float)(Math.sqrt(high/(all+eps)));result[27]=(float)(Math.sqrt(mid/(all+eps)));
    result[28]=(float)(Math.log1p(all)/11);result[29]=(float)(Math.log1p(edge*40)*.2);
    result[30]=(float)Math.sqrt(diff/(4*edge+diff+eps));result[31]=(float)(Math.log((e2+.001)/(e1+.001))*.2);
    return result;
  }
}
