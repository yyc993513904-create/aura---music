#pragma once
// All five emitters exist in world space. Their radii, energy and colour
// serve both the distant clouds and the receiving, moving central volume.
struct FiveLight {
    struct Direction { float x,y,z; };
    struct Source {float az,el,roll,arc,width; Direction colour;};
    // Kick, bass, midrange, vocal, brilliance. Radiances are linear.
    static constexpr Source lamps[5]={
        {-.596f,-.424f, .105f,1.96f,.425f,{.047f,.258f,1.05f}},
        { .618f,-.419f,-.225f,1.85f,.421f,{.447f,.102f,.94f}},
        {-.682f, .236f,-.489f,1.69f,.406f,{.045f,.83f,.638f}},
        { .055f, .602f, .195f,1.93f,.362f,{1.00f,.448f,.128f}},
        { .708f, .257f, .535f,1.78f,.405f,{.415f,.714f,1.08f}}
    };
    struct Ray {float x,y,z;};
    static constexpr int columns=45,rows=17,layers=10,length=columns*rows*layers;
    float hit=0,blend=0,phase=0,weight=0,voice=0,mid=0,treble=0;
    float energy[5]{},glow[5]{},age[5]{},az[5]{},el[5]{},beat[5]{};
    Ray axis[5]{};
    int song=-1;
    static float sat(float a){return clamp(a,0.f,1.f);}
    static float follow(float v,float a,float dt,float up,float down){
        return v+(a-v)*(1.f-expf(-dt*(a>v?up:down)));
    }

    static constexpr int ringSize=96;
    float trail[ringSize][5]{}, stamps[ringSize]{}, clock=0;
    int head=0,valid=0;
    float echo(int j,float behind)const{
        if(behind<=.00001f)return energy[j];
        float t=clock-behind;
        for(int d=1;d<valid;d++){
            int n=(head-d+ringSize)%ringSize;
            if(stamps[n]<=t){
                int next=(n+1)%ringSize;
                float f=sat((t-stamps[n])/max(.0001f,stamps[next]-stamps[n]));
                return trail[n][j]+(trail[next][j]-trail[n][j])*f;
            }
        }
        return 0;
    }
    static float strike(float p){return p>.001f?.52f+.48f*p:0.f;}
    static float bassNow(float b){return sat(b*2.06f-.06f);}
    static float voiceNow(float v){return sat(v*1.31f-.05f);}
    // This operation owns only vertices of a finished upload slot. It neither
    // reads the asynchronous world nor touches its music history.
    template<class T> static int touch(T* sky,const float* next,const float* rendered){
        if(next[7]<.5f||rendered[5]<.98f)return 0;
        const float val[5]={strike(next[4]),bassNow(next[1]),.92f*strike(next[5]),
            sat(.90f*voiceNow(next[0])+.23f*strike(next[3])),.92f*strike(next[6])};
        float sum=0;for(float a:val)sum+=a;
        int mask=0;
        for(int j=0;j<5;j++){
            const float e=.89f*val[j]/(1.f+.30f*max(0.f,sum-val[j]-.18f));
            const float gap=e-rendered[j];
            if(gap<.045f)continue;
            mask|=1<<j;
            for(int layer=j;layer<layers;layer+=5)for(int c=1;c<=11;c++){
                const float on=1.f-easeBloom((float(c)-6.f)/6.f);
                float factor=1.f+on*gap/(.095f+rendered[j]);
                T* cell=sky+layer*columns*rows+c*rows;
                for(int r=1;r<rows-1;r++){
                    auto& v=cell[r];
                    v.r*=factor;v.g*=factor;v.b*=factor;
                }
            }
        }
        return mask;
    }
    bool step(const float* in,int key,float dt,const float* bins){
        const bool on=in&&in[7]>.5f;
        if(!on&&blend<=0.f)return false;
        if(key!=song){song=key;hit=0.f;valid=0;clock=0;weight=voice=mid=treble=0;
            for(int i=0;i<5;i++){beat[i]=energy[i]=glow[i]=0;age[i]=0;}} // no position or motion reset
        blend=sat(blend+(on?dt*3.3f:-dt*1.85f));
        hit=on?in[4]:0;
        const float sn=on?in[5]:0.f,hat=on?in[6]:0.f;
        float band=0,air=0;
        if(on&&bins){for(int j=8;j<22;j++)band+=bins[j]/14.f;for(int j=22;j<32;j++)air+=bins[j]/10.f;}
        const float v=on?sat(1.31f*in[0]-.05f):0.f,b=on?sat(in[1]*2.06f-.06f):0.f;
        weight=max(.94f*b,follow(weight,b,dt,36.f,6.f));
        voice=max(.95f*v,follow(voice,v,dt,40.f,7.6f));
        mid=follow(mid,sat(1.78f*(band-.115f))*(1.f-.66f*voice)*(1.f-.26f*weight),dt,6.6f,3.65f);
        treble=follow(treble,sat(air-.31f),dt,14.f,6.5f);
        const float pulse[5]={hit,0.f,sn,on?in[3]:0.f,hat};
        constexpr float fall[5]={6.6f,4.1f,9.1f,5.4f,13.4f};
        float sum=0;
        for(int i=0;i<5;i++){
            if(pulse[i]>.001f){beat[i]=max(beat[i],strike(pulse[i]));age[i]=0;}
            else{beat[i]*=expf(-dt*fall[i]);age[i]+=dt;}
        }
        float target[5]={beat[0],weight,sat(.65f*mid+.92f*beat[2]),sat(voice*.90f+.25f*beat[3]),sat(.92f*beat[4]+.17f*treble+.12f*beat[2])};
        for(int i=0;i<5;i++){glow[i]=follow(glow[i],target[i],dt,15.f,2.96f);sum+=target[i];}
        phase+=dt*(.153f+.091f*mid+.081f*voice+.065f*weight);
        for(int i=0;i<5;i++){
            energy[i]=(.93f*target[i]+.07f*glow[i])/(1.f+.26f*max(0.f,sum-target[i]-.23f));
            az[i]=lamps[i].az+.057f*sinf(.65f*phase+2.9f*i);
            el[i]=lamps[i].el+.041f*sinf(.8f*phase+1.7f*i+.6f);
            float xx=sinf(az[i])*cosf(el[i]),yy=sinf(el[i]),zz=-cosf(az[i])*cosf(el[i]);
            float d=1.f/sqrtf(xx*xx+yy*yy+.09f);
            axis[i]={d*xx,d*yy,d*.32f*zz};
        }
        clock+=clamp(dt,.0001f,.060f);
        head=(head+1)%ringSize;valid=min(valid+1,ringSize);stamps[head]=clock;
        for(int j=0;j<5;j++)trail[head][j]=energy[j];
        return blend>0.f;
    }
    // A soft, direction-dependent rim, with exponential extinction approximated
    // by a rational falloff. No displacement, projected beacons or fixed sectors.
    inline void receive(float x,float y,float z,float& r,float& g,float& b,float amount,bool mist)const{
        float lum=max(r,max(g,b));
        if(lum<.0001f||amount<=.0001f)return;
        float normalization=1.f/sqrtf(.192f+x*x+y*y+.17f*z*z);
        x*=normalization;y*=normalization;z*=normalization;
        float rr=0,gg=0,bb=0,e=0;
        for(int j=0;j<5;j++){
            const Ray &d=axis[j];
            float rim=sat(.342f+.787f*(x*d.x+y*d.y+.32f*z*d.z));
            float strength=(.028f+energy[j])*(.011f+rim*rim*(.45f+.55f*rim));
            const auto &t=lamps[j].colour;
            rr+=strength*t.x;gg+=strength*t.y;bb+=strength*t.z;e+=strength;
        }
        const float shade=amount*blend;
        float radiance=shade*lum*(mist?4.85f:2.79f)/(1.f+e*.76f+.25f*lum);
        const float ambient=shade*(.16f+.45f*sat(e));
        const float floor=lum*ambient;
        r=r*(1.f-ambient)+floor*.34f+rr*radiance;
        g=g*(1.f-ambient)+floor*.45f+gg*radiance;
        b=b*(1.f-ambient)+floor*.56f+bb*radiance;
    }

    // Solid-angle coordinates. All five roots sit outside the lyric core,
    // behind the same free-moving cloud. Neither the camera nor the lyrics move.
    template<class T> void writeSky(T* out,float ramp)const{
        if(blend<=0.f||ramp<=.01f){memset(out,0,length*sizeof(T));return;}
        const float appear=blend*easeBloom((ramp-.36f)*1.65f);
        for(int layer=0;layer<layers;layer++){
            const int j=layer%5;
            const bool thin=layer>=5;
            const auto& lamp=lamps[j];
            const float origin=atan2f(axis[j].y,axis[j].x);
            const float q=phase*(thin?-.59f:.88f)+j*3.821f+(thin?1.32f:0.f);
            const float ua=thin?.036f:-.024f;
            for(int c=0;c<columns;c++){
                const float u=float(c)/(columns-1);
                const float arc=thin?(u*(1.08f+.38f*u)):(u*(1.065f+2.74f*u*u));
                const float outward=easeBloom((arc-.212f)*1.36f);
                const float curl=lamp.roll*.82f*easeBloom(arc*1.65f)
                    +.21f*sinf(arc*2.3f+q*.5f)*outward+.054f*sinf(q+u*9.f);
                const float a=origin+curl+(thin?-.14f:.012f);
                const float dx=cosf(a),dy=sinf(a);
                const float radius=arc+.033f+ua;
                const float A=sinf(radius),B=cosf(radius);
                const float ripple=.019f*sinf(8.5f*u+q)+(.012f+.08f*outward)*sinf(13.f*u+q*.64f);
                const float width=(.120f+.78f*min(1.f,arc))*(thin?.57f:1.f)*(.98f+.14f*cosf(9.f*u+.75f*q));
                const float first=ripple-width,inc=width*(2.f/(rows-1));
                float st=sinf(first),ct=cosf(first),ds=sinf(inc),dc=cosf(inc);
                const float rise=easeBloom(arc*(thin?7.1f:6.4f));
                const float offset=max(0.f,arc-.245f);
                const float core=1.f/(1.f+offset*offset*8.f);
                const float lag=min(.61f,offset*(.294f+.036f*j));
                const float far=echo(j,lag);
                const float flux=(.31f+.69f*core)*far+(.04f+.31f*outward)*glow[j];
                const float energyHere=.036f+.59f*flux+.016f*glow[j];
                const float edge=rise*easeBloom((1.f-u)*6.f);
                const float envelope=(thin?.54f:1.f)*appear*edge*energyHere;
                const float white=.041f+.072f*flux+(thin?.095f:0.f);
                const float red=envelope*(lamp.colour.x+white),green=envelope*(lamp.colour.y+white),blue=envelope*(lamp.colour.z+white);
                const int row=(j+(thin?1:0))%3;
                float slice=.095f+.836f*u+.015f*cosf(q*.64f+5.f*u);
                const float d=(thin?25.4f:30.7f)+1.32f*cosf(5.6f*u+q*.57f);
                const float skew=.024f*sinf(6.f*u+q*.61f);
                const float shift=.017f*sinf(9.f*u-q*.65f);
                for(int r=0;r<rows;r++){
                    const float v=float(r)/(rows-1),t=2.f*v-1;
                    const float h=1.f-t*t;
                    auto& o=out[layer*columns*rows+c*rows+r];
                    const float depth=d+t*.47f;
                    o.x=depth*(A*ct*dx-st*dy);o.y=1.65f+depth*(A*ct*dy+st*dx);o.z=-depth*B*ct;
                    const float feather=easeBloom((1.f-abs(t))*4.f);
                    const float lum=feather*easeBloom((.997f-B*ct)*66.f);
                    float z=slice+shift*t*4.f*u*(1.f-u);
                    o.u=((j%2==0)!=thin)?z:1.f-z;
                    const float w=v+skew*h;
                    o.v=(row+.004f+.992f*((j>2)!=thin?w:1.f-w))/3.f;
                    o.r=lum*red;o.g=lum*green;o.b=lum*blue;o.a=1.f;
                    float ns=st*dc+ct*ds;
                    ct=ct*dc-st*ds;st=ns;
                }
            }
        }
    }
};
