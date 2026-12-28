#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>

// One owner, the geometry worker. The short envelope ring never leaves RAM.
// Stored identities describe *changes*, not sampled amplitudes or motion paths.
struct Reprise {
    struct Shape { float sx,sy,xx,xy,yy,twist,gap,bright; float profile[8]{}; };
    bool playing=false,justRecalled=false,dirty=false;
    Shape recalled{};
    float weight=0;
private:
    static constexpr int channels=8, span=29, slots=20, stride=51;
    // A new cue only needs disjoint context, not a long cooldown until
    // its *first* replay. Subsequent automatic recalls use a longer guard.
    static constexpr double separation=span*.1+.21;
    static constexpr float version=17032;
    static_assert(2+slots*stride<=1024);
    struct Signature {
        uint16_t reliable[2][channels]{},up[2][channels]{};
    };
    struct Identity {
        Signature key{};
        Shape shape{};
        unsigned song=0;
        float belief=0;
        double touched=-100;
    };
    Identity library[slots]{},unknown[2]{},shadow{};
    unsigned current=0;
    double now=0,until=0,started=-100;
    float recent[span][channels]{},acc[channels]{};
    float partial=0,quiet=0,prior=0;
    int head=0,filled=0;
    Signature live{};
    bool ready=false;

    static int bits(unsigned x){return __builtin_popcount(x);}
    static bool finiteValue(float v){
        // Also correct for Android release builds compiled with fast math.
        uint32_t u;
        std::memcpy(&u,&v,sizeof(v));
        return (u&0x7f800000u)!=0x7f800000u;
    }
    static bool sameImpression(const Shape& a,const Shape& b){
        // The caller holds the shape from that specific interaction. A new
        // object at the same position cannot claim the previous phrase.
        constexpr float eps=.0001f;
        for(int i=0;i<8;i++)if(std::abs(a.profile[i]-b.profile[i])>eps)return false;
        return std::abs(a.sx-b.sx)<=eps && std::abs(a.sy-b.sy)<=eps &&
            std::abs(a.xx-b.xx)<=eps && std::abs(a.xy-b.xy)<=eps &&
            std::abs(a.yy-b.yy)<=eps && std::abs(a.twist-b.twist)<=eps &&
            std::abs(a.gap-b.gap)<=eps && std::abs(a.bright-b.bright)<=eps;
    }
    static bool clean(const Shape& s){
        for(float v:s.profile)if(!finiteValue(v)||std::abs(v)>1.f)return false;
        for(float v:{s.sx,s.sy,s.xx,s.xy,s.yy,s.twist,s.gap,s.bright})
            if(!finiteValue(v))return false;
        return std::abs(s.sx)<=4 && std::abs(s.sy)<=4 && s.xx>0 && s.xx<2 &&
               s.yy>0 && s.yy<2 && std::abs(s.xy)<=1.01f &&
               std::abs(s.twist)<=1.01f && std::abs(s.gap)<=1.01f &&
               s.bright>=0 && s.bright<=1.01f;
    }
    void clearPhrase(){
        ready=false;filled=head=0;partial=quiet=prior=0;
        std::fill_n(acc,channels,0.f);
        // Discard the pooled recent envelope when a session ends.
        std::memset(recent,0,sizeof(recent));
        live=Signature{};
    }
    void identify(){
        // Overlapping 2.6s windows 300ms apart. The trailing window must
        // corroborate the earlier motion. Dead bands suppress tiny variations.
        static constexpr int newer[16]={0,1,2,3,4,5,6,7,8,9,10,11,12,14,16,19};
        static constexpr int older[16]={3,9,6,16,10,19,11,17,15,22,13,21,18,25,20,24};
        static constexpr float band[channels]={.042f,.032f,.028f,.035f,.037f,.039f,.064f,.06f};
        int evidence=0,changing=0,distinct=0;
        for(int d=0;d<2;d++)for(int c=0;c<channels;c++){
            unsigned mask=0,up=0;
            for(int i=0;i<16;i++){
                const float diff=recent[(head+span-1-newer[i]-d*3)%span][c]-
                                 recent[(head+span-1-older[i]-d*3)%span][c];
                if(std::abs(diff)>band[c]){
                    mask|=1u<<i;
                    if(diff>0)up|=1u<<i;
                }
            }
            live.reliable[d][c]=uint16_t(mask);live.up[d][c]=uint16_t(up);
            evidence+=bits(mask);
            if(bits(up)>=2 && bits(mask^up)>=2){
                ++changing;if(c>=3)++distinct;
            }
        }
        // Silence, an unmodulated chord, a fade or a pure repeating kick
        // cannot by themselves establish a melodic identity.
        ready=evidence>=35 && changing>=3 && distinct>=1;
    }
    static float similarity(const Signature& a,const Signature& b){
        float scores[2]{};
        int shape=0,miss=0;
        for(int d=0;d<2;d++){
            int overlap=0,conflicts=0,all=0;
            for(int c=0;c<channels;c++){
                unsigned a0=a.reliable[d][c],b0=b.reliable[d][c],common=a0&b0;
                const int n=bits(common),bad=bits(common&(a.up[d][c]^b.up[d][c]));
                overlap+=n;conflicts+=bad;all+=bits(a0|b0);
                if(c>=3){shape+=n;miss+=bad;}
            }
            if(overlap<10 || overlap*10<all*4)return 0;
            scores[d]=1.f-float(conflicts)/overlap-.15f*(1.f-float(overlap)/all);
        }
        if(shape<8 || miss*5>shape)return 0;
        return .66f*std::min(scores[0],scores[1])+.34f*std::max(scores[0],scores[1]);
    }
    static Shape morph(const Shape& a,const Shape& b,float t){
        auto f=[t](float u,float v){return u+(v-u)*t;};
        Shape result{f(a.sx,b.sx),f(a.sy,b.sy),f(a.xx,b.xx),f(a.xy,b.xy),
                f(a.yy,b.yy),f(a.twist,b.twist),f(a.gap,b.gap),f(a.bright,b.bright)};
        for(int i=0;i<8;i++)result.profile[i]=f(a.profile[i],b.profile[i]);
        return result;
    }
    void seek(){
        if(!ready || now<until || playing)return;
        const Identity* best=nullptr;float first=0,next=0;
        auto consider=[&](const Identity& x){
            if(x.belief<=0 || x.song!=current || now-x.touched<separation)return;
            if(&x==&shadow && (now-x.touched>100 || x.belief<.32f))return;
            float quality=similarity(live,x.key);
            // PhraseEar's repeat confidence is a small tie aid, never an event.
            if(quality<.88f-.024f*prior+(&x==&shadow?.028f:0))return;
            float score=quality+.024f*x.belief;
            if(score>first){next=first;first=score;best=&x;}
            else next=std::max(next,score);
        };
        if(current){for(const auto& x:library)consider(x);}
        else {for(const auto& x:unknown)consider(x);}
        consider(shadow);
        if(!best || first-next<.025f)return;
        // A replay cannot vote for itself or make an identity permanent.
        recalled=best->shape;playing=justRecalled=true;started=now;
        weight=.02f;until=now+5.4;
    }
    static float ease(float t){
        t=std::clamp(t,0.f,1.f);return t*t*(3-2*t);
    }
public:
    // Called at a session/track boundary even if metadata was unavailable.
    // Keep anonymous songs separate and never serialize their identities.
    void forgetUnknown(){
        clearPhrase();unknown[0]=unknown[1]=shadow=Identity{};
        playing=justRecalled=false;weight=0;until=0;started=-100;
    }
    void step(float dt,unsigned track,bool active,const float* bins,const float* notes){
        justRecalled=false;
        if(!finiteValue(dt)||dt<=0.f)return;
        now+=dt;
        if(track!=current){
            forgetUnknown();current=track;
        }
        if(playing){
            float age=float(now-started);
            weight=(.02f+.98f*ease(age/.48f))*(1-ease((age-1.12f)/1.74f));
            if(age>=2.86f){playing=false;weight=0;}
        }
        if(!active||!bins||dt>.18f){
            if(filled||partial>0)clearPhrase();
            return;
        }
        // Integrate against actual elapsed time. A stale or blank interval
        // cannot be joined to a later phrase across a pause.
        float low=0,lower=0,body=0,upper=0,air=0,texture=0;
        for(int i=0;i<32;i++){
            float sample=bins[i];
            if(i<8)low+=sample;
            else if(i<12)lower+=sample;
            else if(i<17)body+=sample;
            else if(i<22)upper+=sample;
            else air+=sample;
            if(i>=8&&i<22)texture+=(i&2)?sample:-sample;
        }
        low*=.125f;lower*=.25f;body*=.2f;upper*=.2f;air*=.1f;
        if(low+lower+body+upper+air+bins[37]<.045f){
            quiet+=dt;
            if(quiet>.21f){clearPhrase();return;}
        }else quiet=0;
        const float values[channels]={
            .62f*low+.38f*bins[32],.46f*body+.54f*bins[33],.72f*air+.28f*bins[34],
            lower-body,body-upper,texture*.18f,
            notes?notes[1]:lower-upper,notes?.62f*notes[2]+.38f*notes[0]:body-air
        };
        prior=notes?std::clamp(notes[5],0.f,1.f):0.f;
        while(dt>.0000001f){
            const float piece=std::min(dt,.1f-partial);
            for(int j=0;j<channels;j++)acc[j]+=piece*values[j];
            partial+=piece;dt-=piece;
            if(partial<.0999999f)break;
            for(int j=0;j<channels;j++){recent[head][j]=acc[j]*10.f;acc[j]=0;}
            partial=0;head=(head+1)%span;filled=std::min(span,filled+1);
            if(filled==span){identify();if(quiet==0)seek();}
        }
    }
    bool offer(const Shape& shape,float interest){
        if(quiet>0||!clean(shape)||!finiteValue(interest)||
           interest<.18f||playing||now-started<3.75)return false;
        interest=std::min(1.f,interest);
        const bool pending=shadow.belief>0 && shadow.song==current;
        // A second look at the exact impression confirms the earlier music,
        // even if the phrase has moved on while the listener admired it.
        const bool nearby=pending && now-shadow.touched<3.75 &&
            std::abs(shadow.shape.sx-shape.sx)<.02f &&
            std::abs(shadow.shape.sy-shape.sy)<.02f;
        const bool delayed=pending && interest>=.60f && now-shadow.touched>=3.75 &&
            now-shadow.touched<35 && sameImpression(shadow.shape,shape);
        const bool confirming=nearby||delayed;
        if(!ready && (!confirming || !filled))return false;
        const Signature& key=confirming?shadow.key:live;
        float strength=interest;
        const bool related=pending && now-shadow.touched<100 &&
            (confirming || similarity(shadow.key,key)>.81f);
        if(related){
            // Two quick weak votes count once. A strong observation stands
            // on its own; do not inflate its weight by the preceding weak one.
            if(now-shadow.touched<3.75){
                if(interest<.60f)return false;
            }else if(!delayed)strength=std::min(1.f,interest+.65f*shadow.belief);
        }
        // Per-song alternatives compete only after an independent choice.
        int count=0;Identity *same=nullptr,*global=nullptr,*weak=nullptr;
        float best=.79f;
        Identity* pool=current?library:unknown;
        for(int n=0;n<(current?slots:2);n++){
            auto& x=pool[n];
            if(!global || x.belief<global->belief)global=&x;
            if(x.belief<=0 || x.song!=current)continue;
            ++count;
            if(!weak || x.belief<weak->belief)weak=&x;
            float q=similarity(x.key,key);
            if(q>best){best=q;same=&x;}
        }
        if(same && now-same->touched<3.75)return false;
        if(strength<.60f){
            if(same || (shadow.belief && now-shadow.touched<=5 && strength<=shadow.belief))
                return false;
            shadow={key,shape,current,strength,now};
            return true;
        }
        // Slow evolution: retain the recognizable proportions, not a replay
        // of the previous hand movement. No writes for merely hearing a match.
        if(same){
            same->shape=morph(same->shape,shape,.12f+.18f*interest);
            same->key=key;same->belief=std::min(1.f,same->belief+.17f*strength);
            same->touched=now;
        }else{
            Identity* dest=count>=2?weak:global;
            if(!dest || (dest->belief>strength+.16f))return false;
            *dest={key,shape,current,strength,now};
        }
        if(related)shadow=Identity{};
        if(current){
            for(auto& x:library)if(x.song&&x.touched!=now)
                x.belief=std::max(.04f,x.belief*.982f);
            dirty=true;
        }
        // Each stored shape has its own age gate. A new observation cannot
        // suppress recognition of a different, older phrase.
        return true;
    }
    int save(float* dest,int capacity){
        int count=0;for(const auto& x:library)if(x.song)++count;
        if(!dest||capacity<2+stride*count)return 0;
        int i=0;
        dest[i++]=version;dest[i++]=float(count);
        for(const auto& x:library)if(x.song){
            dest[i++]=float(x.song>>16);dest[i++]=float(x.song&65535);
            dest[i++]=x.belief;
            const auto& s=x.shape;
            for(float value:{s.sx,s.sy,s.xx,s.xy,s.yy,s.twist,s.gap,s.bright})dest[i++]=value;
            for(float value:s.profile)dest[i++]=value;
            for(int d=0;d<2;d++)for(int c=0;c<channels;c++){
                dest[i++]=float(x.key.reliable[d][c]);dest[i++]=float(x.key.up[d][c]);
            }
        }
        dirty=false;return i;
    }
    void load(const float* data,int count){
        if(!data||count<2||count>2+slots*stride)return;
        for(int i=0;i<count;i++)if(!finiteValue(data[i]))return;
        if(data[0]!=version||data[1]<0||data[1]>slots ||
           data[1]!=int(data[1]) || count!=2+int(data[1])*stride)return;
        Identity decoded[slots]{};
        int i=2;
        auto word=[](float v){return v>=0 && v<=65535 && v==int(v);};
        for(int n=0;n<int(data[1]);n++){
            auto& x=decoded[n];
            if(!word(data[i])||!word(data[i+1]))return;
            x.song=(unsigned(data[i])<<16)|unsigned(data[i+1]);i+=2;
            x.belief=data[i++];
            if(!x.song || x.belief<=0 || x.belief>1)return;
            int copies=0;
            for(int j=0;j<n;j++)copies+=int(decoded[j].song==x.song);
            if(copies>=2)return;
            x.shape={data[i],data[i+1],data[i+2],data[i+3],data[i+4],data[i+5],data[i+6],data[i+7]};i+=8;
            for(float& v:x.shape.profile)v=data[i++];
            if(!clean(x.shape))return;
            for(int d=0;d<2;d++)for(int c=0;c<channels;c++){
                if(!word(data[i])||!word(data[i+1]))return;
                x.key.reliable[d][c]=uint16_t(data[i++]);x.key.up[d][c]=uint16_t(data[i++]);
                if(x.key.up[d][c]&~x.key.reliable[d][c])return;
            }
        }
        *this=Reprise{};
        std::copy_n(decoded,slots,library);
    }
};
