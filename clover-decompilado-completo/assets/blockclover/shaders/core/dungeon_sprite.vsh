#version 330
#moj_import <blockclover:dungeon_ambient_frame.glsl>
#moj_import <blockclover:dungeon_horizon.glsl>
in vec3 Position;
in vec3 Axis;
in vec4 Course;
out vec2 uv;
out vec3 offset;
flat out float intensity;
void main(){
    int vertex=gl_VertexID & 3;
    uv=vec2(vertex==0||vertex==3?-1.:1.,vertex<2?-1.:1.);
    vec3 p=Position;
    offset=vec3(0.);intensity=1.;
#ifdef MOTE
    p+=Axis*sin(Course.xyz+Frame.x*Course.w*vec3(.91,.72,1.07));
    intensity=1.-dungeonHorizonFactor(p);
#endif
    vec4 eye=ModelView*vec4(p,1.);
#ifdef SPILL
    vec3 radius=vec3(1.78,.84,1.78);
    mat3 toWorld=transpose(mat3(ModelView));
    vec3 r=vec3(length(toWorld[0]*radius),length(toWorld[1]*radius),length(toWorld[2]*radius));
    vec3 delta=vec3(uv,float((gl_VertexID/4)%3-1)*.53)*r;
    eye.xyz+=delta;offset=(toWorld*delta)/radius;intensity=Course.x;
#endif
    gl_Position=Projection*eye;
#ifdef MOTE
    float pixels=min(10.,.42*Frame.z*.5/max(.01,-eye.z));
    gl_Position.xy+=uv*gl_Position.w*pixels/Frame.yz;
#endif
#ifdef GLINT
    float period=mix(4.5,8.5,Course.y);
    float phase=abs(fract(Frame.x/period+Course.x)-.5)*period;
    intensity=1.-smoothstep(.04,.52,phase);
    float pixels=clamp(.72*Frame.z*abs(Projection[1][1])/max(.1,-eye.z),9.,32.)*mix(.3,1.,intensity);
    gl_Position.xy+=uv*gl_Position.w*pixels/Frame.yz;
#endif
}
