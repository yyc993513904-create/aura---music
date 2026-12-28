#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>

// Per-hand recognizer. World-space palm motion and palm-relative finger flexion
// are independent. Neither music, gaze nor the HMD can cause finger strikes.
struct PlayingHand {
    bool valid=false;
    float x=0,y=0,z=0,vx=0,vy=0,vz=0; // metres, metres/second
    float open=0,move=0,reach=0;
    unsigned strikes=0;                 // new only, bit 0 = thumb, bit 4 = little
    float tap[5]{};

private:
    struct V {
        float x,y,z;
        V operator-(V b) const {return {x-b.x,y-b.y,z-b.z};}
        V operator+(V b) const {return {x+b.x,y+b.y,z+b.z};}
        V operator*(float k) const {return {x*k,y*k,z*k};}
        float dot(V b) const {return x*b.x+y*b.y+z*b.z;}
        float len() const {return std::sqrt(dot(*this));}
        V cross(V b) const {return {y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x};}
    };
    static bool finiteNumber(float v) {
        // The native build enables fast-math. Test the representation before
        // doing arithmetic on a potentially incomplete sample.
        std::uint32_t u;
        std::memcpy(&u,&v,sizeof u);
        return (u&0x7f800000u)!=0x7f800000u;
    }
    static bool usable(V a) {
        return finiteNumber(a.x)&&finiteNumber(a.y)&&finiteNumber(a.z)&&
               (a.x!=0||a.y!=0||a.z!=0)&&a.dot(a)<4096.f;
    }
    static float sat(float x){return std::clamp(x,0.f,1.f);}
    static float follow(float t,float tc){return -std::expm1(-t/tc);}
    struct Key {
        bool known=false,down=false;
        float raw=0,depth=0,base=0,bottom=0,speed=0;
        float start=0,hit=-1.f,trend=0,pending=0,strikeSpeed=0,strikeBase=0,played=-1.f;
        bool repeated=false;
        int advancing=0;

        float press(float stamp) {
            hit=stamp;down=true;bottom=depth;
            return .71f+.29f*sat((speed-.07f)/.34f);
        }

        float push(float value,float stamp,float ds,float scale) {
            if(!known || std::abs(value-raw)>.009f+2.7f*ds) {
                *this=Key{};
                known=true;raw=depth=base=bottom=trend=value;start=stamp;
                return 0;
            }
            raw=value;
            const float delta=(raw-depth)*follow(ds,.011f);
            depth+=delta;
            // Separate baseline for neighboring fingers, never delays push.
            trend+=(depth-trend)*follow(ds,.072f);
            speed+=(delta/ds-speed)*follow(ds,.018f);
            if(down){
                bottom=std::max(bottom,depth);
                if(bottom-depth>=.0075f*scale){
                    down=false;advancing=0;base=depth;start=stamp;
                }
                return 0;
            }
            // Causal attack. Never retrigger on a held finger or its release.
            // Ignore slow changes in resting pose and isolated outlier samples.
            if(depth<=base || stamp-start>.24f ||
               (speed<.038f && depth-base<.0045f*scale)){
                base=depth;start=stamp;advancing=0;return 0;
            }
            if(delta>.00035f)++advancing;
            if(advancing>=2 && depth-base>=.0105f*scale && speed>.070f*scale &&
               stamp-hit>=.100f && raw>=depth-.001f){
                return press(stamp);
            }
            return 0;
        }
    } key[5]{};
    V centre{}, inside{}, priorNormal{};
    float thumbRest=0,lastStrike=-1,rotatedUntil=-1;
    float bend=0,restBend=1.f,priorBend=1.f,lastCurl=-1;
    bool fingersKnown=false;
    double lastFrame=-1,received=-1;
    float stamp=-1, closingUntil=-1;
    bool hasOpen=false;
    int handed=-1;

    // Read current and recent movement only. A single active digit can fire
    // immediately. Three fingers in a closing wave need not cross the same
    // threshold on the same sample. Speeds and distances are relative to
    // a reference hand, in metres/second and metres respectively.
    bool isGrasp(float ts,float scale)const{
        int starting=0,moving=0,fast=0,pressed=0;
        for(const auto& k:key){
            if(!k.known)continue;
            const bool recent=k.down && ts-k.hit<.085f;
            if(k.down && !recent)continue;  // held keys are independent
            const float v=k.speed/scale, d=(k.depth-k.trend)/scale;
            if(recent || (v>.024f && d>.0011f))++starting;
            if(recent || (v>.047f && d>.0025f))++moving;
            if(recent || (v>.106f && d>.0023f))++fast;
            if(recent || d>.006f)++pressed;
        }
        // A concurrent two-key chord needs stronger proof from a third digit
        // than the first, leading digit of a staggered closure.
        if(moving>=3 || ((moving>=2 || fast>=2) && starting>=3 && pressed==1))return true;
        const auto& thumb=key[0];
        if(!thumb.known || thumb.down || thumb.speed<=.024f*scale)return false;
        const float opposition=(thumb.depth-thumb.trend)/scale;
        // Gentle opposition is an early cue to cupping. A decisive thumb
        // stroke next to a single finger can still play a dyad.
        if(starting>=3)return opposition>.00125f;
        return opposition>.0021f && thumb.speed<.130f*scale;
    }

    // A simultaneous chord can initially look like a closing hand.
    // Check for three compact, parallel strokes only on a downward palm.
    // The thumb and spare finger must remain quiet through the attack.
    void chord(float ts,float scale,const float* flex){
        if(ts>=closingUntil || ts-lastStrike<.17f || inside.y>-.62f || ts<rotatedUntil)return;
        if(std::abs(key[0].depth-thumbRest)>.0018f*scale)return;
        unsigned fingers=0;
        float first=ts,last=-1,shallow=1,deep=0,low=1,high=0;
        float velocity=0,recoil=0,attack=0,fastest=0,slowest=10.f;
        for(int i=0;i<5;i++){
            const Key& k=key[i];
            if(!k.known || k.pending)return;
            if(!k.down){
                if(std::abs(k.depth-k.base)>.0045f*scale || std::abs(k.depth-k.trend)>.0035f*scale ||
                   std::abs(k.speed)>.09f*scale || (i && flex[i]>.12f))return;
                continue;
            }
            if(i==0 || k.played>=k.hit || ts-k.start>.185f)return;
            fingers|=1u<<i;
            first=std::min(first,k.hit);last=std::max(last,k.hit);
            const float d=(k.bottom-k.base)/scale;
            shallow=std::min(shallow,d);deep=std::max(deep,d);
            low=std::min(low,flex[i]);high=std::max(high,flex[i]);
            fastest=std::max(fastest,k.speed/scale);slowest=std::min(slowest,k.speed/scale);
            velocity+=k.speed/scale;recoil+=(k.bottom-k.raw)/scale;attack+=k.strikeSpeed;
        }
        if(__builtin_popcount(fingers)!=3 || last-first>.04f || ts-first>.105f || ts-last<.012f)return;
        if(shallow<.011f || deep>.042f || deep>shallow*1.6f || high>.575f)return;
        // Confirm together as the pads brake. Compare velocity to this
        // attack rather than waiting for the slowest tip to come to rest.
        // Uneven force is allowed only if the thumb stays quieter and the
        // three pad speeds agree more closely. Rolling into a cup is staggered.
        const bool even=high-low<.05f;
        const bool slowing=attack>=.65f && velocity<.85f*attack && fastest<.32f &&
            (even || high-low<.22f*high) && fastest-slowest<(even?.14f:.09f) &&
            std::abs(key[0].depth-thumbRest)<(even?.00125f:.0008f)*scale;
        const bool stopped=attack>=.46f && fastest<=.09f && velocity<=.135f &&
            recoil>=-.0025f && deep<=.037f && high<=.55f && high-low<=.07f;
        if(!slowing && !stopped)return;
        strikes=fingers;lastStrike=ts;
        for(int i=1;i<5;i++)if(fingers&(1u<<i))
            tap[i]=.71f+.29f*sat((key[i].strikeSpeed*scale-.07f)/.34f);
    }

    // A hand closing around the field can look just like an arpeggio.
    // Keep the palm and all tip positions live. Only the discrete impulse
    // waits for disambiguation, and only in a likely cupping pose.
    void attacks(float ts,float scale,const float* onset,const float* flex,bool paired){
        const unsigned fresh=strikes;
        if(fresh && isGrasp(ts,scale))closingUntil=ts+.165f;
        strikes=0;
        const bool sideOn=paired && inside.y>-.48f;
        const bool turning=paired && ts<rotatedUntil;

        for(int i=0;i<5;i++){
            Key& k=key[i];
            const bool attack=fresh&(1u<<i);
            // Early re-attack is only for a run on this same finger.
            // A hit elsewhere on the hand cannot establish that run.
            const bool repeating=ts-k.played<=.90f;
            const bool inRun=repeating && k.repeated;
            const bool quick=!attack && inRun && !k.down && !turning && ts>=closingUntil &&
                k.advancing>=2 && ts-k.hit>=.10f && k.speed>.20f*scale &&
                k.depth-k.base>.0065f*scale && k.raw>=k.depth;
            if(!k.known||(!attack&&!k.pending&&!quick))continue;

            // Compare against the other long fingers on THIS hand. An
            // established cup must still allow one independent note.
            int count=0,settled=0,closing=0,opening=0;
            float high=0,lowBend=1,highBend=0,youngest=1;
            for(int j=1;j<5;j++)if(j!=i && key[j].known){
                const Key& p=key[j];
                const float velocity=p.speed/scale;
                const float movement=(p.depth-p.trend)/scale;
                ++count;
                lowBend=std::min(lowBend,flex[j]);
                highBend=std::max(highBend,flex[j]);
                youngest=std::min(youngest,ts-p.hit);
                high=std::max(high,velocity);
                if(p.down && ts-p.hit>.085f && velocity<.17f)++settled;
                if(velocity>.065f && movement>.0025f)++closing;
                if(velocity<-.055f && movement<-.001f)++opening;
            }

            const float speed=k.speed/scale;
            if(quick && count==(i?3:4) && high<.06f && (highBend<.30f||lowBend>.48f) &&
               (i==0 || (key[0].known && std::abs(key[0].speed)<.06f*scale))){
                strikes|=1u<<i;
                tap[i]=k.press(ts);
                continue;
            }
            if(attack){
                // A staggered closure can start or finish with a single
                // finger. Preserve comparable-speed dyads on a flat palm.
                const bool beginning=sideOn && !repeating &&
                    ((lowBend<.47f && settled<2 && speed<.52f) ||
                     (i==0 && lowBend>.47f && youngest<.26f));
                const bool staggered=paired && !repeating && high>.085f && closing>0 &&
                    (sideOn || (i>0 && high<.42f*speed && highBend<.18f));
                const bool uncertain=beginning || staggered || (turning && (!repeating||closing>0));

                // A newly active finger trailing three fast neighbours
                // is still part of the cup. An established voice can play
                // over that movement even before the neighbours settle.
                const bool freeFinger=lowBend>flex[i]+(repeating?.16f:.245f) && lowBend>.52f &&
                    highBend-lowBend<.156f && youngest>.037f && speed>.22f && (repeating || high<.275f);
                const bool leading=repeating && closing==3 && speed>high*1.55f && speed>.25f &&
                    flex[i]>highBend+.032f && highBend-lowBend<.095f;
                const bool independent=i>0 && count==3 && (sideOn || repeating) &&
                    (freeFinger || leading || (inRun && speed>.14f));
                if((ts>=closingUntil && !uncertain)||independent){
                    strikes|=1u<<i;
                    tap[i]=onset[i];
                    k.pending=0;
                    continue;
                }
                // On a sparse stream the very next sample can cross the
                // release threshold. Preserve the original attack depth.
                k.strikeSpeed=speed;k.strikeBase=k.base;
                const bool retry=i==0 ? sideOn && ts>=closingUntil && closing==0
                                      : sideOn || turning || repeating;
                k.pending=retry?onset[i]:0;
                // Subtle contact pressure at once. No propagated strike
                // or distant accent for an unconfirmed attack.
                if(k.pending)tap[i]=std::max(tap[i],.21f*k.pending);
            }

            if(!k.pending)continue;
            const float rise=(k.bottom-k.strikeBase)/scale;
            const float recoil=(k.bottom-k.depth)/scale;
            const float age=ts-k.hit;
            const float limit=highBend>.24f?.052f:.060f;
            if(age>.100f || (!k.down && (speed>=0 || recoil<.005f)) || opening>=2 || rise>=limit || count<2){
                k.pending=0;
                continue;
            }
            // Only a short, independent slowing or recoil can resolve the
            // contact. Expiry and releasing the hand never fire a note.
            const bool paused=speed<.19f && (high>.16f||closing==0||(settled>=2 && lowBend>flex[i]+.15f));
            const bool eased=high<.11f && highBend<.28f && speed<k.strikeSpeed*.91f;
            const bool opposed=i==0 && (recoil>.0009f || speed<.14f) && rise>.011f &&
                               high<.07f && closing==0 && speed<k.strikeSpeed*.93f;
            const bool alone=highBend<.245f && closing==0 && speed<.19f;
            const bool pressed=i>0 && rise>.018f && (flex[i]<.71f || alone) &&
                               (paused||eased||recoil>.0016f);
            // Slow, coordinated flexion also decelerates. A digit still
            // travelling with at least two neighbours is part of the cup.
            const bool together=i>0 && closing>=2 && flex[i]>=lowBend-.075f &&
                flex[i]<=highBend+.075f && speed>high*.42f && speed<high*1.32f;
            if(!together && age>.005f && (opposed||pressed)){
                strikes|=1u<<i;
                tap[i]=k.pending;
                k.pending=0;
            }else if(!k.down)k.pending=0;
        }
        if(!strikes){chord(ts,scale,flex);return;}
        if(strikes){
            lastStrike=ts;
            for(int i=0;i<5;i++)if(strikes&(1u<<i)){
                key[i].repeated=ts-key[i].played<=.9f;
                key[i].played=ts;
            }
        }
    }

    void reset(){
        // Keep the most recent stamp so a duplicate stale pose cannot
        // reactivate the hand on the next render frame.
        const float old=stamp;
        *this=PlayingHand{};
        stamp=old;
    }

public:
    bool apertureKnown()const{return valid && hasOpen;}
    bool shapeKnown()const{return valid&&fingersKnown;}
    // A new curl only primes the approach. Reach keeps its own latch
    // once a cup has formed, including when both palms pause.
    bool recentCurl()const{return shapeKnown() && stamp-lastCurl<.34f;}
    bool cupping()const{return shapeKnown() && (bend>.555f || (bend>.29f && bend-restBend>.145f));}
    float curvature()const{return bend;}
    float faces(float ax,float ay,float az)const{
        return apertureKnown()?inside.dot({ax,ay,az}):0.f;
    }
    // data: tracked, local sensor seconds, 26 world XYZ triples (OpenXR).
    // Pass side=0 left / 1 right. Fallback inferred only at acquisition.
    // Without explicit partner information assume a possible two-hand pose.
    void step(double now,float dt,const float* data,int side=-1,bool paired=true,bool poseOnly=false){
        strikes=0;
        if(poseOnly)std::fill_n(tap,5,0.f);
        if(!data || !finiteNumber(data[0]) || data[0]<.5f ||
           !finiteNumber(data[1]) || data[1]<0.f || !finiteNumber(dt)){
            reset();return;
        }
        auto joint=[data](int index)->V{
            const float* p=data+2+3*index;
            return {p[0],p[1],p[2]};
        };
        const V palm=joint(0);
        if(!usable(palm)){reset();return;}
        const float ts=data[1];
        if(valid && (now<lastFrame || now-lastFrame>.128 || ts<stamp || ts-stamp>.115f))reset();
        lastFrame=now;
        const float elapsed=std::clamp(dt,0.f,.1f);
        const float fade=std::exp(-elapsed/.088f);
        for(float& a:tap)a=a<.001f?0:a*fade;
        if(ts==stamp){
            if(now-received>.095)reset();
            return;
        }
        const V prev={x,y,z};
        const V delta=palm-prev;
        const float ds=ts-stamp;
        if(valid && (ds<.001f || delta.len()>.046f+3.8f*ds)){
            reset();stamp=ts;return;
        }
        if(!valid){
            centre=palm;handed=(side>=0?side:int(palm.x>0));
        }else{
            // Keep absolute X/Y/Z unsmoothed so the local stardust outline
            // can use the latest pose. Smooth only velocities and intent.
            const float a=follow(ds,.025f);
            V speed=V{vx,vy,vz}*(1.f-a)+delta*(a/ds);
            const float mag=speed.len();
            speed=speed*(3.8f/std::max(3.8f,mag));
            vx=speed.x;vy=speed.y;vz=speed.z;
            const float target=sat((mag-.075f)/.51f);
            move+=(target-move)*follow(ds,target>move?.021f:.095f);
            centre=centre+(palm-centre)*follow(ds,.205f);
            const float spread=sat(((palm-centre).len()-.042f)/.112f);
            const float broad=spread*sat(move*1.6f);
            reach+=(broad-reach)*follow(ds,broad>reach?.057f:.21f);
        }
        valid=true;received=now;stamp=ts;x=palm.x;y=palm.y;z=palm.z;

        // Estimate a moving palm frame from rigid landmarks. Rotation and
        // translation cancel, even with both palms crossing in front of us.
        const V wrist=joint(1),index=joint(7),little=joint(22);
        const V middle=joint(12),ring=joint(17);
        auto dropDigits=[this]{
            hasOpen=false;open=0;closingUntil=rotatedUntil=lastStrike=-1;
            inside={};priorNormal={};fingersKnown=false;
            for(int i=0;i<5;i++){key[i]=Key{};tap[i]=0;}
        };
        if(!usable(wrist)||!usable(index)||!usable(little)||
           !usable(middle)||!usable(ring)){dropDigits();return;}
        const V forward=(index+middle+ring+little)*.25f-wrist;
        const V width=(little-index)+(ring-middle)*.35f;
        const V normal=forward.cross(width);
        const float length=normal.len(), span=forward.len();
        if(length<.00064f || span<.032f || span>.18f || width.len()>.185f){
            dropDigits();return;
        }
        const V inward=normal*((handed?1.f:-1.f)/length);
        // A roll toward the other hand can precede the first curling
        // finger. Compare with our own recent palm plane, never the gaze.
        if(!hasOpen)priorNormal=inward;
        else{
            const float roll=width.dot(priorNormal)/std::max(.017f,width.len());
            const float push=inward.dot({vx,vy,vz});
            if(roll>.265f && push>.065f && inward.y>-.64f && ts-lastStrike>.30f)
                rotatedUntil=ts+.112f;
            priorNormal=priorNormal+(inward-priorNormal)*follow(ds,.217f);
        }
        inside=inward;float largest=0,second=0,third=0;
        const float scale=std::clamp(span/.093f,.77f,1.27f);
        float onset[5]{},flex[5]{};float openness=0;int known=0;
        for(int i=0;i<5;i++){
            // OpenXR tips 5,10,15,20,25. Use the hinge rather than palm
            // translation; keep the distal joint's contribution for occlusion noise.
            const int j=5*i+5;
            const V root=joint(i==0?3:j-3),tip=joint(j),distal=joint(j-1);
            if(!usable(root)||!usable(tip)||!usable(distal)||
               (tip-palm).len()>.235f || (tip-distal).len()>.065f ||
               (root-palm).len()>.16f){
                key[i]=Key{};tap[i]=0;continue;
            }
            const V pad=tip*.78f+distal*.22f;
            if(!poseOnly){
                const float curled=(pad-wrist).len();
                const float depth=(pad-root).dot(inward)-.32f*curled;
                if(i==0)thumbRest=key[0].known?thumbRest+(depth-thumbRest)*follow(ds,.30f):depth;
                const float a=key[i].push(depth,ts,ds,scale*(i==0?.8f:1.f));
                if(a>0){strikes|=1u<<i;onset[i]=a;}
            }
            if(i>0){
                // A relative bend angle is independent of hand size or position.
                // Three non-thumb pads separate a cupped hand from a piano dyad.
                const V finger=pad-root;
                const float deep=finger.dot(inward);
                float d=deep/std::max(.023f,finger.len());
                flex[i]=d;
                if(d>largest){third=second;second=largest;largest=d;}
                else if(d>second){third=second;second=d;}
                else if(d>third)third=d;
                const float along=finger.dot(forward)/(span*span);
                openness+=sat((along-.13f)/.51f);known++;
            }
        }
        if(!poseOnly)attacks(ts,scale,onset,flex,paired);
        fingersKnown=known>=3;
        if(fingersKnown){
            bend=third;
            // The original slow baseline measures how far fingers curled.
            // A faster one distinguishes a new grasp from moving fingers
            // which had already curled while the hands were still apart.
            if(!hasOpen)priorBend=bend;
            if(bend>.29f && bend-priorBend>.145f)lastCurl=ts;
            priorBend+=(bend-priorBend)*follow(ds,.145f);
            restBend=std::min(bend,restBend+.052f*std::clamp(ds,0.f,.060f));
            const float value=openness/known;
            open=hasOpen?open+(value-open)*follow(ds,.035f):value;
            hasOpen=true;
        }
    }
};
