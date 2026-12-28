#pragma once
// Entry colours come from the very same premultiplied linear samples and
// slot permutation used by TideBloom. Keep hue, not a frozen radiance level.
// No per-frame readback, artwork search, disk I/O, or album identifiers.
struct AlbumInk {
    struct Hue {float r,g,b;};
    Hue palette[N];
    bool latched=false;
    int serial=0;
    float strength=0,age=0;
    void reset(){latched=false;strength=age=0;}
    void advance(float dt,float ramp,const Film* movie,bool entering,int generation){
        if(!entering||ramp<.0001f||generation!=serial){reset();serial=generation;}
        if(!entering)return;
        if(movie && !latched && ramp<1.f){
            float sum[3]={};float weights=0;
            for(int i=0;i<N;i+=7){
                auto rgb=movie->path+i*12+4;
                float hi=std::max(rgb[0],std::max(rgb[1],rgb[2]));
                float lo=std::min(rgb[0],std::min(rgb[1],rgb[2]));
                float w=(hi-lo+.014f)*movie->path[i*12+2];
                weights+=hi*w;
                for(int j=0;j<3;j++)sum[j]+=rgb[j]*w;
            }
            if(weights<.05f)return;
            for(int j=0;j<3;j++)sum[j]/=weights;
            for(int i=0;i<N;i++){
                const auto rgb=movie->path+i*12+4;
                const float hi=std::max(rgb[0],std::max(rgb[1],rgb[2]));
                const float inv=1.f/(hi+.061f);
                auto channel=[&](int j){
                    return .045f+.955f*(rgb[j]+sum[j]*.061f)*inv;
                };
                palette[i]={channel(0),channel(1),channel(2)};
            }
            latched=true;age=0;
        }
        if(latched){
            if(ramp>=1.f)age+=dt;
            strength=.82f*easeBloom((ramp-.38f)/.38f)*(1-easeBloom((age-.46f)/4.65f));
            if(age>5.12f)strength=0;
        }
    }
    void blend(int i,float& r,float& g,float& b,float mix=1.f)const{
        float peak=std::max(r,std::max(g,b));
        if(peak<=0)return;
        auto h=palette[i];
        float s=strength*mix;
        r+=s*(peak*h.r-r);g+=s*(peak*h.g-g);b+=s*(peak*h.b-b);
    }
};
