#version 330
// Generated from World Lab js/dungeon-water.js by export-native-ambient.mjs.
#moj_import <blockclover:dungeon_ambient_frame.glsl>
#moj_import <blockclover:dungeon_horizon.glsl>
in vec3 cell; in vec3 surfaceNormal; in vec4 course; in vec3 sight; in vec3 eyeNormal;
#define seconds Frame.x
out vec4 fragColor;
  float hash(vec2 p){vec3 v=fract(p.xyx*vec3(.1031,.1030,.0973));v+=dot(v,v.yzx+33.33);return fract((v.x+v.y)*v.z);}
  float waterNoise(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1.,0.)),f.x),mix(hash(i+vec2(0.,1.)),hash(i+1.),f.x),f.y);}
  float filament(vec2 p,float speed){
    float along=p.y-seconds*speed;
    float body=waterNoise(vec2(p.x*2.2,along*.22));
    float bend=.21*waterNoise(vec2(p.x*.63,along*.41))+.08*sin(along*.67+p.x*1.9);
    float fine=waterNoise(vec2((p.x+bend)*7.,along*.58));
    return smoothstep(.38,.78,body*.55+fine*.45);
  }
  float wave(vec2 p,float speed){
    float longitudinal=p.y-seconds*speed;
    float drift=waterNoise(vec2(p.x*.9,longitudinal*.27));
    return .5+.5*sin(longitudinal*3.1+drift*4.3+sin(p.x*1.7+longitudinal*.9));
  }
  float masonry(vec2 uv){
    uv.y*=1.3;uv.x+=floor(uv.y)*.5;vec2 f=fract(uv);
    float seam=min(min(f.x,1.-f.x),min(f.y,1.-f.y));
    return smoothstep(.018,.08+fwidth(seam),seam);
  }
  void main(){

    vec2 uv=course.xy;float kind=course.z,alpha=1.;
    vec3 n=normalize(surfaceNormal);vec3 color;
    if(kind<.5){
      // The labyrinth channels are luminous milky water. A blue-grey bed,
      // long pearl streaks and shallow refracting ripples sit in separate layers.
      float lane=filament(uv,2.30),ripple=wave(uv,2.30);
      float soft=waterNoise(vec2(uv.x*.82,uv.y*.36));
      color=mix(vec3(.53,.69,.73),vec3(.82,.91,.90),.28+.42*soft);
      color=mix(color,vec3(.97,.985,.96),lane*.76+smoothstep(.70,.97,ripple)*.17);
      color+=.023*filament(uv*vec2(1.81,1.),3.4);
    }else if(kind<1.5){
      // The stationary stone is seen through the moving sheet. The gate end
      // receives more light across its breadth. Keep the ceiling and distant
      // stone in shadow with a gradual transition rather than tile-sized patches.
      float gate=smoothstep(216.,260.,cell.z);
      float base=waterNoise(cell.xz*.054+cell.y*.018);
      float motion=filament(uv,abs(n.y)>.7?.8:1.85);
      float gleam=smoothstep(.68,.97,wave(uv,1.5));
      if(n.y>.65){
        color=mix(vec3(.15,.25,.28),vec3(.48,.62,.62),.28+base*.33+gate*.34);
        color+=vec3(.09,.14,.15)*(motion+.52*gleam);
      }else {
        vec2 stone=abs(n.x)>.5?cell.zy:abs(n.y)>.5?cell.xz:cell.xy;
        float shade=.23+.55*base+.10*waterNoise(vec2(stone.x*.051,cell.y*.22));
        color=mix(vec3(.095,.155,.19),vec3(.22,.30,.33),shade);
        color=mix(color,vec3(.68,.76,.77),gate*.84);
        float joint=masonry(stone*.63+vec2(.07*sin(uv.y*1.3-seconds),.02*motion));
        color*=.94+.06*joint;
        color+=vec3(.021,.035,.040)*(motion+.24*gleam);
      }
    }else if(kind<2.5||kind>3.5){
      // Thick falling cores transmit the rear wall in the open spans. Long
      // overlapping streaks move downward at two speeds, with sparse aeration.
      float rush=filament(uv,7.2),veil=filament(uv*vec2(.59,.77),4.65);
      float luster=pow(wave(uv*vec2(1.3,.64),6.4),3.);
      float foot=1.-smoothstep(0.,2.8,cell.y+52.);
      float rim=kind>3.5?1.-abs(dot(normalize(eyeNormal),normalize(sight))):.18;
      color=mix(vec3(.30,.43,.48),vec3(.80,.88,.88),.14+.45*veil+.40*rush);
      color+=vec3(.14,.14,.135)*(luster*.65+rim*.28+foot*.55);
      if(kind>3.5)alpha=clamp(.30+.33*rush+.18*veil+.14*rim+.12*foot,.29,.89);
    }else{
      // The top of the original 14/16 pool is transparent. The original bed
      // remains visible, as do both sides of the wet stone causeway.
      float sheen=wave(uv,.64),ripple=filament(uv*vec2(.60,1.12),.92);
      float impact=course.w;
      float rings=impact*pow(.5+.5*cos((1.-impact)*27.-seconds*4.),5.);
      float fresnel=1.-abs(dot(normalize(eyeNormal),normalize(sight)));
      color=mix(vec3(.13,.31,.37),vec3(.48,.65,.67),.14+.34*ripple+fresnel*.35);
      color+=vec3(.13,.18,.18)*smoothstep(.79,.98,sheen)+vec3(.45,.48,.45)*rings;
      alpha=.32+.29*fresnel+.13*ripple+.19*rings;
    }
    float haze=dungeonHorizonFactor(cell);
    if(haze>=1.)discard;
    fragColor=vec4(mix(color,DungeonFog.rgb,haze*DungeonFog.a),alpha);
}
