// Small SDF path-ish renderer: soft key light, sky environment, reflections, AO, soft shadows.
#include <stdio.h>
#include <stdlib.h>
#include <math.h>
#include <string.h>
typedef struct{float x,y,z;}V;
static inline V v(float x,float y,float z){return (V){x,y,z};}
static inline V A(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);} static inline V S(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);}
static inline V M(V a,float s){return v(a.x*s,a.y*s,a.z*s);} static inline V H(V a,V b){return v(a.x*b.x,a.y*b.y,a.z*b.z);}
static inline float D(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;} static inline float L(V a){return sqrtf(D(a,a));} static inline V N(V a){return M(a,1/L(a));}
static inline V C(V a,V b){return v(a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x);}
static inline float cl(float x,float a,float b){return x<a?a:x>b?b:x;} static inline float mx(float a,float b){return a>b?a:b;} static inline float mn(float a,float b){return a<b?a:b;}
static inline V mixv(V a,V b,float t){return A(M(a,1-t),M(b,t));}
static inline float smin(float a,float b,float k){float h=mx(k-fabsf(a-b),0)/k;return mn(a,b)-h*h*k*.25f;}
static float fr(float x){return x-floorf(x);} static float hs(float a,float b){return fr(sinf(a*127.1f+b*311.7f)*43758.5453f);}
static int SC; static V P[5]; static float seed; static V hitc; static float gloss;
static V pal(float t){t=fr(t)*4;int i=(int)t;float f=t-i;f=f*f*(3-2*f);return mixv(P[i%4],P[(i+1)%4],f);}
static void rot(float*a,float*b,float t){float c=cosf(t),s=sinf(t),x=*a;*a=c*x-s**b;*b=s*x+c**b;}
static float rbox(V p,V b,float r){V q=v(fabsf(p.x)-b.x+r,fabsf(p.y)-b.y+r,fabsf(p.z)-b.z+r);V m=v(mx(q.x,0),mx(q.y,0),mx(q.z,0));return L(m)+mn(mx(q.x,mx(q.y,q.z)),0)-r;}
static float map(V p,int col){
 switch(SC){
 case 0:{ // soft blobs
  float d=1e9;V c=v(0,0,0);float w=0;for(int i=0;i<11;i++){float a=i*2.399f+seed;V o=v(1.25f*sinf(a*1.3f)*(0.5f+hs(i,seed)),(i-5)*.62f+.4f*sinf(a),.8f*cosf(a*1.7f));float r=.38f+.42f*hs(i,seed+3);float e=L(S(p,o))-r;d=smin(d,e,.55f);if(col){float k=expf(-6*mx(e,0));c=A(c,M(pal(i*.23f+seed),k));w+=k;}}if(col)hitc=M(c,1/w);return d;}
 case 1:{ // ribbons: stacked wavy sheets
  float d=1e9;for(int i=0;i<9;i++){float y=(i-4)*.62f;float h=.42f*sinf(p.x*1.1f+i*.55f+seed)+.26f*sinf(p.z*1.3f-i*.7f+seed*2)+.12f*sinf(p.x*2.7f+p.z*1.7f+i);float e=(fabsf(p.y-y-h)-.035f)*.62f;e=mx(e,p.z-1.6f+.25f*i*.3f);if(e<d){d=e;if(col)hitc=pal(i*.11f+seed);}}return d;}
 case 2:{ // torus knot
  V q=p;rot(&q.x,&q.z,.5f+seed);rot(&q.y,&q.z,.35f);float R=1.28f,r=.62f,a=atan2f(q.y,q.x),l=sqrtf(q.x*q.x+q.y*q.y)-R,d=1e9;int k=2+((int)(seed*10)%2);for(int i=0;i<k;i++){float an=a*(2*k-1)/k+6.28318f*i/k*(2*k-1)*1.0f;float x=l-r*.62f*cosf(an),z=q.z-r*sinf(an);float e=sqrtf(x*x+z*z)-.235f;d=mn(d,e);}if(col)hitc=pal(a/6.28318f*1.0f+.5f+seed);return d*.55f;}
 case 3:{ // field of rounded columns
  V q=p;rot(&q.x,&q.z,.785f);float s=.62f;float ix=floorf(q.x/s+.5f),iz=floorf(q.z/s+.5f),d=1e9;for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){float cx=ix+a,cz=iz+b;float h=.75f*sinf(cx*.55f+seed*3)+.75f*cosf(cz*.5f+seed*5)+.5f*hs(cx,cz);V l=v(q.x-cx*s,q.y+3.2f-h,q.z-cz*s);float e=rbox(l,v(.27f,2.4f,.27f),.07f);if(e<d){d=e;if(col)hitc=pal(.12f*h+.18f*hs(cx+3,cz)+seed);}}return d*.8f;}
 case 4:{ // spheres resting in space
  float d=1e9;for(int i=0;i<26;i++){float y=(i-13)*.36f,a=i*2.399f+seed*4,rr=.35f+1.15f*hs(i,seed);V o=v(rr*cosf(a),y,rr*sinf(a)*.9f);float r=.14f+.42f*hs(i,seed+9)*hs(i,seed+2)+.08f;float e=L(S(p,o))-r;if(e<d){d=e;if(col)hitc=pal(hs(i,seed+5));}}return d;}
 case 5:{ // mandelbulb
  V q=p;rot(&q.x,&q.z,.4f+seed);rot(&q.y,&q.z,.9f);q=M(q,1/1.45f);V z=q;float dr=1,r=0,tr=9;float n=6+2*(((int)(seed*10))%2);for(int i=0;i<9;i++){r=L(z);if(r>2)break;float th=acosf(cl(z.z/r,-1,1))*n,ph=atan2f(z.y,z.x)*n,zr=powf(r,n);dr=powf(r,n-1)*n*dr+1;z=A(M(v(sinf(th)*cosf(ph),sinf(ph)*sinf(th),cosf(th)),zr),q);tr=mn(tr,L(z));}if(col)hitc=pal(tr*.9f+seed);return .5f*logf(r)*r/dr*1.45f*.8f;}
 case 6:{ // dunes / silk landscape
  float h=.55f*sinf(p.x*.55f+seed*7+.5f*sinf(p.z*.4f))+.42f*sinf(p.z*.62f+p.x*.25f+seed)+.07f*sinf(p.x*3.1f+p.z*2.3f+2*sinf(p.z*.8f));if(col)hitc=pal(.35f+.16f*h+.02f*p.z+seed);return (p.y+1.3f-h)*.6f;}
 case 8:{ // flower
  V q=p;q.y-=.35f;rot(&q.y,&q.z,-.62f);float d=1e9;for(int i=0;i<34;i++){float t=(i+.5f)/34,a=i*2.39996f+seed*3;float open=.12f+1.25f*powf(t,.85f),len=.38f+.78f*powf(t,.7f);V l=q;float ca=cosf(a),sa=sinf(a);float X=ca*l.x+sa*l.z,Z=-sa*l.x+ca*l.z;l.x=X;l.z=Z;l.y+=.35f*t;float cb=cosf(open),sb=sinf(open);float u=sb*l.x+cb*l.y,w=cb*l.x-sb*l.y;float f=u/len;w+=.20f*len*f*f-.33f*l.z*l.z/(.25f+len);float wd=len*.46f*sqrtf(mx(f*(1.12f-f)*3.4f,0))+.02f;V e=v((u-len*.5f)/(len*.55f),w/.035f,l.z/wd);float r=L(e);float g=L(v(e.x/(len*.55f),e.y/.035f,e.z/wd));float k=g>1e-5f?r*(r-1)/g:-.01f;k=mx(k,L(v(u-len*.5f,w,l.z))-len*.8f);if(k<d){d=k;if(col)hitc=pal(.55f*t+.22f*f+seed);}}return d*.42f;}
 default:{ // nested rings
  float d=1e9;V q=p;for(int i=0;i<7;i++){rot(&q.x,&q.y,.42f+seed*.3f);rot(&q.y,&q.z,.37f);float R=.45f+i*.27f;float x=sqrtf(q.x*q.x+q.z*q.z)-R;V l=v(x,q.y,0);float e=rbox(l,v(.045f,.13f,1),.04f);if(e<d){d=e;if(col)hitc=pal(i*.13f+seed);}}float e=L(p)-.27f;if(e<d){d=e;if(col)hitc=pal(.75f+seed);}return d*.8f;}
 }}
static V nor(V p){float e=.0009f;float d=map(p,0);return N(v(map(v(p.x+e,p.y,p.z),0)-d,map(v(p.x,p.y+e,p.z),0)-d,map(v(p.x,p.y,p.z+e),0)-d));}
static float march(V o,V d,float mxt,int n){float t=.01f;for(int i=0;i<n;i++){float h=map(A(o,M(d,t)),0);if(h<.0006f*(1+t*.4f))return t;t+=h;if(t>mxt)break;}return -1;}
static float shad(V o,V d){float r=1,t=.03f;for(int i=0;i<44;i++){float h=map(A(o,M(d,t)),0);r=mn(r,7*h/t);t+=cl(h,.02f,.35f);if(r<.005f||t>7)break;}r=cl(r,0,1);return r*r*(3-2*r);}
static V KEY;
static V env(V d){float t=cl(d.y*.5f+.5f,0,1);V c=mixv(M(P[4],.35f),M(P[4],1.25f),t);float k=mx(D(d,KEY),0);c=A(c,M(v(1,.95f,.86f),2.6f*powf(k,26)+.35f*powf(k,3)));float s=mx(D(d,N(v(-.8f,.25f,.55f))),0);return A(c,M(mixv(P[1],v(1,1,1),.5f),1.1f*powf(s,14)));}
static V back(float u,float w){float g=expf(-1.7f*(u*u*1.6f+(w-.25f)*(w-.25f)*.7f));V c=mixv(M(P[4],.28f),mixv(P[4],P[1],.28f),g);return M(c,.95f);}
static V shade(V p,V d,int dep){map(p,1);V a=hitc;a=v(a.x*a.x,a.y*a.y,a.z*a.z);V n=nor(p);if(D(n,d)>0)n=S(n,M(d,D(n,d)*1.02f));
 float ao=0,sc=1;for(int i=1;i<6;i++){float h=.07f*i;ao+=(h-map(A(p,M(n,h)),0))*sc;sc*=.75f;}ao=cl(1-1.5f*ao,.12f,1);
 V q=A(p,M(n,.006f));float df=mx(D(n,KEY),0);float sh=df>0?shad(q,KEY):0;
 V sky=mixv(M(P[4],.35f),v(.9f,.95f,1.05f),.5f+.5f*n.y);V c=A(M(H(a,v(1,.94f,.85f)),2.5f*df*sh),M(H(a,sky),.62f*ao));
 c=A(c,M(H(a,mixv(P[1],v(1,1,1),.4f)),.35f*mx(D(n,N(v(-.8f,-.1f,.5f))),0)*ao));
 float f=.04f+.96f*powf(1-mx(-D(n,d),0),5);f*=gloss;V r=S(d,M(n,2*D(n,d)));V rc=env(r);
 if(dep>0&&f>.012f){float t=march(q,r,7,70);if(t>0)rc=shade(A(q,M(r,t)),r,dep-1);}
 V h=N(S(KEY,d));float sp=powf(mx(D(n,h),0),180)*sh*3*gloss;return A(A(M(c,1-f),M(rc,f*mx(ao,.35f))),v(sp,sp,sp));}

// --- flat designs: drawn per pixel, no ray marching ---
static float sm(float a,float b,float x){x=cl((x-a)/(b-a),0,1);return x*x*(3-2*x);}
static float vn(float x,float y){float i=floorf(x),j=floorf(y),f=x-i,g=y-j;f=f*f*f*(f*(f*6-15)+10);g=g*g*g*(g*(g*6-15)+10);float a=hs(i,j),b=hs(i+1,j),c=hs(i,j+1),d=hs(i+1,j+1);return a+(b-a)*f+(c-a)*g+(a-b-c+d)*f*g;}
static float fbm(float x,float y){float r=0,a=.5f;for(int i=0;i<4;i++){r+=a*vn(x,y);float t=.8f*x-.6f*y;y=.6f*x+.8f*y;x=t*2.02f+3.1f;y=y*2.03f+1.7f;a*=.5f;}return r;}
static V lin(V c){return v(c.x*c.x,c.y*c.y,c.z*c.z);}
static V flat(float x,float y){ // x: -1..1, y: about -2.17..2.17, up
 V bg=M(P[4],.22f);
 if(SC==10){ // eclipse arcs: overlapping dark discs with glowing rims
  V c=bg;for(int i=0;i<4;i++){float r=1.75f-.28f*i,cx=(i%2?-1:1)*(.55f+.25f*hs(i,seed)),cy=2.35f-1.22f*i+.4f*hs(i,seed+4);float dx=x-cx,dy=y-cy,d=sqrtf(dx*dx+dy*dy)-r;V k=lin(pal(i*.25f+seed));
   float an=.5f+.5f*(dx*.55f+dy*.83f)/r;an=an*an*an;float in=sm(.004f,-.004f,d);
   V body=A(M(P[4],.10f+.10f*an),M(k,.85f*an*expf(d*5.5f)));c=mixv(c,body,in);
   c=A(c,M(k,(1-in)*.55f*an*expf(-d*4.2f)));float rim=expf(-fabsf(d)*170);c=A(c,M(mixv(k,v(1,1,1),.55f),1.6f*rim*an));}
  return c;}
 if(SC==11){ // frosted glass discs
  V c=M(P[4],.12f);for(int i=0;i<7;i++){float a=i*2.1f+seed*9,ca=cosf(a),sa=sinf(a),cx=.62f*sinf(i*2.4f+seed*5),cy=1.75f-.60f*i+.2f*hs(i,seed);float R=.42f+.42f*hs(i,seed+1),sq=.30f+.62f*hs(i,seed+2);
   float dx=x-cx,dy=y-cy,u=ca*dx+sa*dy,w=(-sa*dx+ca*dy)/sq;float d=(sqrtf(u*u+w*w)-R)*mx(sq,.45f);float th=.10f+.08f*hs(i,seed+7);float w2=(-sa*dx+ca*dy-th)/sq;float d2=(sqrtf(u*u+w2*w2)-R)*mx(sq,.45f);
   V k=lin(pal(i*.21f+seed));float lt=cl(.5f+.55f*(dx*-.5f+dy*.8f)/R,0,1);int clear=i%3==1;
   float side=sm(.004f,-.004f,mn(d,d2));V sc=M(k,.25f+1.1f*powf(cl(.5f+.5f*u/R,0,1),3));if(!clear)c=mixv(c,sc,side*.93f);
   float in=sm(.004f,-.004f,d);V face=mixv(M(k,.10f),M(k,1.0f),lt*lt);float edge=expf(d*13)*in;face=A(face,M(k,.7f*edge));c=mixv(c,face,in*(clear?.34f:.88f));
   float rim=expf(-fabsf(d)*230)*(.25f+.75f*lt);c=A(c,M(mixv(k,v(1,1,1),.7f),.9f*rim));}
  return c;}
 if(SC==12){ // light ribbons: many thin glowing threads that follow one bend
  V c=M(P[4],.10f);float gl=0;for(int i=0;i<34;i++){float t=i/33.f;float o=(t-.5f)*(.35f+1.5f*powf(fabsf(y*.36f-.15f*sinf(seed*9)),1.4f));float cx=.58f*sinf(y*.95f+seed*6)+.22f*sinf(y*1.9f+t*1.3f+seed*3)+o;float d=fabsf(x-cx)*.8f;float s=.0022f+.016f*powf(hs(i,seed),3);
   float e=s/(d+.0032f);e=powf(e,1.35f)*(.35f+.65f*hs(i,seed+3));V k=lin(pal(t*.75f+seed+.06f*y));c=A(c,M(k,.62f*e));gl+=expf(-d*d*7)/34;}
  return A(c,M(lin(pal(seed+.3f+.1f*y)),.55f*gl));}
 if(SC==13){ // folded silk with fine ribs
  float qx=x*.62f+.25f*y,qy=y*.42f;float a=fbm(qx*1.1f+seed*9,qy*1.1f),b=fbm(qx*1.2f+4.2f*a+2,qy*1.1f+seed*4);float ph=2.6f*qx+3.4f*b+1.2f*a-.8f*qy;
  #define FH(X,Y) ({float _x=(X)*.62f+.25f*(Y),_y=(Y)*.42f;float _a=fbm(_x*1.1f+seed*9,_y*1.1f),_b=fbm(_x*1.2f+4.2f*_a+2,_y*1.1f+seed*4);float _p=2.6f*_x+3.4f*_b+1.2f*_a-.8f*_y;.5f+.5f*sinf(_p*3.1f);})
  float e=.004f,h=.5f+.5f*sinf(ph*3.1f),hx=(FH(x+e,y)-h)/e,hy=(FH(x,y+e)-h)/e;V n=N(v(-hx*.55f,-hy*.55f,1));V l=N(v(-.5f,.62f,.6f));float df=mx(D(n,l),0);V k=lin(pal(b*1.15f+seed));V k2=lin(pal(b*1.15f+seed+.22f));k=mixv(k,k2,h);
  float rib=.5f+.5f*sinf(ph*150);float am=.16f*sm(.05f,.5f,h);V hv=N(A(l,v(0,0,1)));float sp=powf(mx(D(n,hv),0),38);
  V c=M(k,(.10f+1.15f*df)*(1-am+am*rib*1.6f));return A(c,M(mixv(k,v(1,1,1),.6f),.75f*sp));}
 { // marble: colors poured into each other
  float qx=x*.36f,qy=y*.30f;float a=fbm(qx*1.3f+seed*7,qy*1.3f+1),b=fbm(qx*1.3f+5,qy*1.3f+seed*3),c1=fbm(qx*1.2f+3.6f*a,qy*1.2f+3.6f*b),d=fbm(qx+3.2f*c1+1.5f,qy+3.2f*a+8);
  V k=lin(pal(d*1.9f+seed));V k2=lin(pal(c1*1.7f+seed+.4f));V c=mixv(k,k2,sm(.35f,.65f,a));float cr=fabsf(fr(d*4.2f+c1)-.5f);c=A(c,M(v(1,1,1),.22f*expf(-cr*cr*900)));float sh=sm(.2f,.75f,c1);return M(c,.35f+.95f*sh);}
}
int main(int c,char**g){SC=atoi(g[1]);seed=atof(g[2]);gloss=atof(g[3]);int W=atoi(g[4]),Hh=atoi(g[5]),y0=atoi(g[6]),y1=atoi(g[7]);
 for(int i=0;i<5;i++){int x;sscanf(g[8+i],"%x",&x);P[i]=v((x>>16&255)/255.f,(x>>8&255)/255.f,(x&255)/255.f);}
 {V b=P[4];P[4]=v(b.x*b.x,b.y*b.y,b.z*b.z);}
 KEY=N(v(.55f,.85f,.6f));V ro=SC==3?v(0,4.6f,7.4f):SC==6?v(0,1.1f,6):v(0,.2f,SC==5?4.6f:6.6f),ta=SC==3?v(0,-.6f,0):SC==6?v(0,.35f,0):v(0,0,0);
 float fov=SC==8?3.1f:SC==1?1.15f:SC==5?1.5f:SC==2||SC==7?1.62f:1.35f; if(SC==1){ro=v(2.2f,2.2f,6);}
 V f=N(S(ta,ro)),r=N(C(f,v(0,1,0))),u=C(r,f);unsigned char*o=malloc(W*3);
 for(int y=y0;y<y1;y++){for(int x=0;x<W;x++){V s=v(0,0,0);for(int k=0;k<4;k++){float dx=(k&1)*.5f+.25f+(k&2?.12f:-.12f),dy=(k>>1)*.5f+.25f+(k&1?-.12f:.12f);
  float a=(2*(x+dx)-W)/W,b=(Hh-2*(y+dy))/W;if(SC>=10){s=A(s,flat(a,b));continue;}V d=N(A(M(f,fov*1.9f),A(M(r,a),M(u,b))));float far=SC==6?26:16;float t=march(ro,d,far,220);V bg=back(a,b*.55f),cc;
  if(t>0){cc=shade(A(ro,M(d,t)),d,2);float fg=SC==6?1-expf(-powf(t/15,3)):SC==3?1-expf(-powf(t/14,5)):0;cc=mixv(cc,bg,cl(fg,0,1));}else cc=bg;
  cc=v(cc.x*(2.51f*cc.x+.03f)/(cc.x*(2.43f*cc.x+.59f)+.14f),cc.y*(2.51f*cc.y+.03f)/(cc.y*(2.43f*cc.y+.59f)+.14f),cc.z*(2.51f*cc.z+.03f)/(cc.z*(2.43f*cc.z+.59f)+.14f));s=A(s,cc);}
  s=M(s,.25f);if(SC>=10)s=v(1-expf(-1.5f*s.x),1-expf(-1.5f*s.y),1-expf(-1.5f*s.z));float n=(hs(x*.37f,y*.71f)-.5f)*1.6f;float z[3]={s.x,s.y,s.z};for(int i=0;i<3;i++)o[x*3+i]=(unsigned char)cl(powf(cl(z[i],0,1),1/2.2f)*255+n+.5f,0,255);}
  fwrite(o,3,W,stdout);}return 0;}
