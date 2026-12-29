#pragma once
// The two rows keep their original star IDs. Within one row, the ordinal
// describes the occurrence in the timed text, never the spelling or hand.
struct WordPulse {
    struct Hit {
        int row,word;
        float age,power,heat,soft,vibrato,release,held;
        void update(float dt,bool sustained){
            age+=dt;
            // Keep a soft core on an already plucked syllable, without
            // retriggering its motion or holding a missing end indefinitely.
            release=sustained && age<2.1f ? 0.f : release+dt;
            if(release>=.64f){row=0;return;}
            held=(1.f-expf(-age*10.f))*expf(-release*13.f)*(.36f+.035f*sinf(age*7.f));
            const float die=expf(-age*7.5f);
            heat=power*die;
            soft=power*(1.f-expf(-age*39.f))*expf(-age*6.5f);
            vibrato=heat*sinf(age*37.f+.5f);
        }
    } hits[3];
    int row,focus,plain,completed;
    float guide,phase;
    bool timed;
    void read(const float* m,int id,int mask,float dt){
        bool reset=m[4]>.5f;
        bool protocol=m[14]>.5f;
        if(reset) { for(auto& v:hits)v={};plain=0; }
        row=id;
        timed=protocol && m[7]>.5f;
        focus=timed?int(m[8]):0;
        completed=timed?int(m[15]):0;
        phase=clamp(m[11],0.f,1.f);
        guide=focus>0?clamp(m[12],0.f,1.f):0.f;
        for(auto& v:hits)if(v.row)v.update(dt,v.row==row && v.word==focus);
        if(!protocol&&mask)plain=id; // Old, untimed stencil.
        if(!mask||reset)return;
        const int target=protocol?int(m[10]):id;
        if(!target)return;
        const int word=timed || target!=id ? int(m[9]) : 0;
        if(!word){
            if(target==id&&!timed&&(!protocol||m[13]>.5f))plain=id;
            return;
        }
        Hit *h=hits;
        for(auto& v:hits){
            if(v.row==target && v.word==word){h=&v;break;}
            if(!v.row || (h->row && v.age>h->age))h=&v;
        }
        float boost=(h->row==target && h->word==word)?.32f*h->heat:0.f;
        *h={target,word,0.f,min(1.35f,(mask==3?1.18f:1.f)+boost),0,0,0,0,0};
        h->update(0,false);
    }
    const Hit* latest(int serial)const{
        const Hit* h=nullptr;
        for(const auto& v:hits)if(v.row==serial&&(!h||v.age<h->age))h=&v;
        return h;
    }
    const Hit* at(int serial,int word)const {
        if(word<=0)return nullptr;
        for(const auto& v:hits)if(v.row==serial && v.word==word)return &v;
        return nullptr;
    }
    bool lit(int serial)const {
        for(auto& v:hits)if(v.row==serial&&v.release<.42f)return true;
        return false;
    }
};
static_assert(16+grains<=stride);
