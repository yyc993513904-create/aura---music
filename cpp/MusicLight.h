#pragma once
// Time sampled in seconds, not in display frames. A new sound can light
// the point of origin immediately, even on a frame with no physics step.
struct MusicLight {
    struct Light {float low,mid,edge;};
    static constexpr int count=128;
    Light past[count]{},now{};
    int head=0;
    float duty=0,age=0, floor=0,highFloor=0,midCarry=0,course=0,breath=0,settle=0;
    static inline Light mix(Light a,Light b,float v){
        return {a.low+(b.low-a.low)*v,a.mid+(b.mid-a.mid)*v,a.edge+(b.edge-a.edge)*v};
    }
    void push(const float* b,float dt,bool active){
        auto mean=[&](int lo,int hi){
            float sum=0; if(active)for(int k=lo;k<hi;k++)sum+=b[k];
            return clamp(sum/(hi-lo),0.f,1.f);
        };
        float bass=mean(0,8),note=mean(8,22),edge=mean(22,32);
        auto follow=[&](float& state,float goal,float up,float down){
            state+=(goal-state)*(1.f-expf(-dt*(goal>state?up:down)));
        };
        Light before=now;
        const float lowHit=clamp(max(active?b[35]:0.f,(bass-floor)*1.92f),0.f,1.f);
        const float hiHit=clamp(max(active?b[36]:0.f,(edge-highFloor)*2.f),0.f,1.f);
        follow(floor,bass,7.f,3.2f);follow(highFloor,edge,11.f,5.f);
        follow(midCarry,note,8.f,2.65f);
        // Keep the first strike intact. Previous events shorten the tail and
        // narrow the advancing pulse. No feedback into pulse detection.
        const float busy=clamp((duty-.051f)*1.84f,0.f,1.f);
        now.low=max(lowHit*(1.f-.17f*busy),now.low*expf(-dt*(10.6f+busy*20.f)));
        follow(duty,now.low,4.f,2.15f);
        now.edge=max(hiHit,now.edge*expf(-dt*12.5f));
        now.mid=clamp(.51f*note+.76f*midCarry,0.f,1.f);
        // Slowly varying geometry is decoupled from the attack. The last
        // moving crest can cross darkness after the input has fallen away.
        follow(breath,.62f*midCarry+.26f*floor+.26f*highFloor,2.35f,.98f);
        follow(settle,clamp(midCarry+.28f*floor,0.f,1.f),.51f,.30f);
        course+=dt*(.064f+.18f*breath+.31f*midCarry+.084f*highFloor);
        if(dt<=0)return;
        float span=dt*120.f;
        age+=span;
        while(age>=1.f){
            age-=1.f; head=(head+1)&(count-1);
            past[head]=mix(before,now,clamp(1.f-age/span,0.f,1.f));
        }
    }
    inline Light sample(float seconds)const{
        const float p=clamp(seconds*120.f,0.f,126.f)-age;
        if(p<=0.f)return mix(now,past[head],clamp(1.f+p/max(.00001f,age),0.f,1.f)*(seconds>0.f));
        const int q=int(p);
        return mix(past[(head-q)&127],past[(head-q-1)&127],p-q);
    }
};
