#pragma once
#include <cmath>
#include <algorithm>
#include <array>
#include "Strike.h"
// World-space palm observations only. No playback itinerary, clock quantisation
// of gesture times or synthetic strokes. Music is never written by this class.
struct Hands{
    struct Palm {float x=0,y=0,z=0;bool tracked=false;HandStrike down;double anchor=-10;float ax=0,ay=0,az=0,move=0;};
    Palm palm[2]{};
    float touch[2]{},flare[2]{},share=0,lead=0,handPulse=0,pulse=0,blend=0,independent=0;
    int raw=0,side=0;
    bool playing=false,linked=false,gap=false;
    double now=-100, lastMusic=-100, lastHand=-100,lastFlash=-100,lastAccent=-100,lastAccept=-100, resumed=-100;
    double motif=0, known=-100, period=.5, recent[9]{},music[48]{},musicSpan=.53;
    int n=0,m=0;
    int sides[9]{};
    static double bound(double x,double a,double b){return std::max(a,std::min(x,b));}
    static float mix(float a,float b,double dt,double fall){return a+(b-a)*float(-std::expm1(-dt/fall));}
    static void push(double* a,int &num,int cap,double t){
        for(int j=std::min(cap-1,num);j>0;--j)a[j]=a[j-1];
        a[0]=t;num=std::min(num+1,cap);
    }
    bool phase(double candidate,double at)const{
        // Search for a repeated shared accent, allowing half- and double-time.
        // An ongoing rest can match the phase of earlier sounds, not create one.
        if(m<3||at-lastMusic>12)return false;
        int support=0,seen=0;double last=-1000;
        const double lim=bound(candidate*.18,.050,.100);
        for(int i=0;i<m&&lastMusic-music[i]<5.8;i++){
            double d=(music[i]-at+.021)/candidate;
            double k=std::round(d);
            if(std::abs(d-k)*candidate<lim&&k!=last){support++;last=k;}
            seen++;
        }
        // A straight pulse gives a much stronger constraint than coincidence.
        // Require both a simple interval relation AND a shared phase. A rich,
        // syncopated motif instead lends its longer cycle to the hand.
        if(seen>=4){
           int even=0; const double base=(music[0]-music[seen-1])/(seen-1);
           for(int i=1;i<seen;i++)if(std::abs((music[i-1]-music[i])-base)<bound(base*.12,.024,.07))even++;
           if(even>=.78*(seen-1)){
              bool harmonic=false;
              for(double f:{.5,1.,2.,3.,4.})if(std::abs(candidate-base*f)<base*f*.079)harmonic=true;
              return harmonic&&support>=std::min(3,(seen+1)/2);
           }
        }
        if(motif>0 && at-known<12){
            double r=motif/candidate;
            const int div=int(std::round(r));
            if(div<1||div>16||std::abs(r-div)>std::min(.255,.083*div))return false;
            int aligned=0;
            for(int i=0;i<seen;i++){
                double d=(at-music[i]-.02)/candidate;
                if(std::abs(d-std::round(d))<.15 || (div<=3&&std::abs(2*d-std::round(2*d))<.14))aligned++;
            }
            return aligned>=2;
        }
        if(support>=3&&support*3>=seen)return true;
        if(seen>=6&&support>=2){
           int agree=0;
           for(int i=1;i<seen;i++){double d=(music[0]-music[i])*4/candidate;if(std::abs(d-std::round(d))<.19)agree++;}
           if(agree*4>=3*(seen-1))return true;
        }
        // Ask whether the whole music pattern repeats at a stable subdivision.
        int ok=0;
        for(int i=1;i<seen;i++){
            const double d=(music[0]-music[i])/(candidate*.5);
            if(std::abs(d-std::round(d))<.13)ok++;
        }
        return ok>=3&&ok*3>=2*(seen-1)&&support>0;
    }
    bool cadence(double &q)const{
        if(n<5)return false;
        double a=recent[0]-recent[1],b=recent[1]-recent[2],c=recent[2]-recent[3];
        q=a+b+c-std::max({a,b,c})-std::min({a,b,c});
        if(q<.155||q>1.55)return false;
        double tolerance=bound(.175*q,.043,.107);
        if(std::abs(a-q)>tolerance||std::abs(b-q)>tolerance||std::abs(c-q)>tolerance)return false;
        // Test a line of pulse times, not just three plausible gaps. Reject
        // accumulating drift but permit early/late attacks either side of it.
        q=(recent[0]-recent[4])*.25;
        double rms=0;
        for(int k=1;k<4;k++)rms+=std::pow(recent[0]-recent[k]-k*q,2);
        if(rms>3*std::pow(bound(.115*q,.038,.058),2))return false;
        if(n>=6&&std::abs((recent[0]-recent[5])*.2-q)<.022)q=(recent[0]-recent[5])*.2;
        return true;
    }
    void step(double t,const float* e,const float* hands){
        if(!std::isfinite(t))return;
        if(t<now||t-now>.45){*this=Hands{};}
        const double dt=now<0?.011111:bound(t-now,.0001,.08);
        now=t;handPulse=0;raw=0;pulse=0;
        const float beat=std::max(e[0],e[9]);
        if(e[5]>0&&e[6]>.76f&&e[1]>0){motif=e[5];known=t;}
        const bool kick=beat>.12f, wasGap=gap;
        if(kick){
            if(wasGap){resumed=t;}
            if(t-lastMusic>12){m=0;if(t-known>10)motif=0;};
            push(music,m,48,t);
            double spans[8];int k=0;
            for(int i=1;i<m&&i<=8;i++)if(music[i-1]-music[i]<1.4)spans[k++]=music[i-1]-music[i];
            if(k){std::sort(spans,spans+k);musicSpan=spans[k*2/3];}
            lastMusic=t;
        }
        gap=m>=2&&t-lastMusic>bound(1.52*musicSpan,.44,1.28);
        bool any=false;
        float strength=0;
        for(int j=0;j<2;j++){
            auto &p=palm[j];const float* h=hands+4*j;
            float x=h[1],y=h[2],z=h[3];
            bool good=h[0]>.5f&&std::isfinite(x)&&std::isfinite(y)&&std::isfinite(z)&&
             std::abs(x)<1.7f&&y>.25f&&y<2.65f&&std::abs(z)<1.7f;
            any|=good;
            float dist=good&&p.tracked?std::sqrt((x-p.x)*(x-p.x)+(y-p.y)*(y-p.y)+(z-p.z)*(z-p.z)):0;
            bool discontinuity=dist>.06f+3.5f*dt;
            if(!good||!p.tracked||discontinuity){
                p.anchor=t;p.ax=x;p.ay=y;p.az=z;p.move=0;
            }else if(t-p.anchor>=.043){
                float u=x-p.ax,v=y-p.ay,w=z-p.az;
                p.move=float(bound((std::sqrt(u*u+v*v+w*w)-.007)/(t-p.anchor),0,1.25));
                p.anchor=t;p.ax=x;p.ay=y;p.az=z;
            }
            float motion=p.move;
            float target=float(bound((motion-.059)*1.1,0,1));
            touch[j]=mix(touch[j],target,dt,touch[j]<target?.046:.27);
            flare[j]*=std::exp(-float(dt)/.11f);
            // Only active strokes in reachable space take part in music. Other
            // motion can still stir local dust. Never interpolate across tracking loss.
            bool zone=good&&!discontinuity&&y>.75f&&y<2.22f&&z<-.125f;
            float s=p.down.step(t,zone,x,y,z);
            if(s>0){raw|=1<<j;if(s>strength){strength=s;side=j;}}
            if(good){p.x=x;p.y=y;p.z=z;}
            p.tracked=good;
        }
        if(t-lastAccept>bound(1.9*period,.56,1.65)){
            if(playing)n=0;
            playing=false;linked=false;
        }
        if(!any&&t-lastHand>.38){n=0;playing=false;linked=false;}
        if(raw&&t-lastHand>.117){
            if(t-lastHand>1.60)n=0;
            const double elapsed=t-lastAccept;
            lastHand=t;
            for(int k=8;k>0;k--)sides[k]=sides[k-1];sides[0]=side;
            push(recent,n,9,t);
            double q=0;
            bool regular=cadence(q),align=regular&&phase(q,t);
            bool maintained=playing&&std::abs(elapsed-period)<bound(period*.30,.069,.185);
            bool repeated=regular&&q<=1.12&&n>=6&&std::abs(recent[0]-recent[5]-5*q)<bound(.11*q,.05,.067);
            if(repeated)for(int k=1;k<5;k++)if(std::abs(recent[k-1]-recent[k]-q)>bound(.16*q,.045,.085))repeated=false;
            // Regular motion on one hand and alternating strokes are both easy
            // to establish. Inconsistent hand choices need more temporal evidence.
            if(!playing){
                int consistent=0;
                for(int i=2;i<std::min(n,6);i++)if(sides[i]==sides[i-2])++consistent;
                int need=(align?5:7)+(consistent<std::min(n,6)-2?2:0);
                if(n<need){align=false;repeated=false;}
                else {
                    double beat=(recent[0]-recent[need-1])/(need-1);
                    double worst=0;
                    for(int k=1;k<need-1;k++)worst=std::max(worst,std::abs(recent[0]-recent[k]-beat*k));
                    if(worst>bound(.155*beat,.057,.087)){align=false;repeated=false;}
                }
            }
            if(maintained||align||repeated){
                if(!playing)period=q;
                else period=regular?.74*period+.26*q:period+.16*(elapsed-period);
                if(align)linked=true;
                else if(regular&&motif>0&&t-known<12&&std::abs(motif/q-std::round(motif/q))>.32)linked=false;
                else if(!playing||(regular&&!gap&&n>=6&&t-resumed>1.5))linked=false;
                playing=true;lastAccept=t;
                handPulse=.60f+.39f*strength;
                flare[side]=std::max(flare[side],handPulse);
            }
        }
        // Let a fresh sound take the shared attack back without forcing the tail.
        share=mix(share,playing?1.f:0.f,dt,playing?.22:.41);
        lead=mix(lead,(playing&&gap&&linked)?1.f:0.f,dt,gap?.32:.65);
        independent=mix(independent,(playing&&!linked)?1.f:0.f,dt,.35);
        const double join=bound(period*.32,.112,.118);
        const bool own=handPulse>0&&linked&&gap;
        if(kick){
            if(t-lastAccent>join)pulse=beat;
            lastAccent=-100;
        }else if(own&&t-lastMusic>join&&t-lastFlash>join){
            pulse=handPulse*(.53f+.43f*lead);
            lastAccent=t;
        }
        if(pulse>0)lastFlash=t;
        blend=mix(blend,(handPulse>0?handPulse:0),dt,handPulse>0?.006:.16);
    }
};
