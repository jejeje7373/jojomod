#version 330
layout(std140) uniform CeremonyPortrait {
    mat4 Clip; mat4 Local; mat4 Pose[16];
    vec4 Bend[4];
    vec4 Level; vec4 Source; vec4 Tint;
};
in vec3 Position;
in vec3 Normal;
in vec2 Uv;
in float Limb;
in float Band;
out vec2 texCoord;
out vec3 illumination;
flat out float opacity;
flat out int silhouette;
out vec4 ghostSurface;
flat out vec3 ghostFill;
vec3 rotateAround(vec3 v, vec3 axis, float c, float s) {
    return v*c + cross(axis,v)*s + axis*dot(axis,v)*(1.-c);
}

void articulate(int limb, inout vec3 point, inout vec3 normal) {
    if (limb == 0) {
        point=(Pose[2]*vec4(point,1.)).xyz;
        normal=mat3(Pose[2])*normal;
    } else if (limb == 1) {
        int lo=min(14,int(Band));
        float w=Band-float(lo);
        point=mix((Pose[lo]*vec4(point,1.)).xyz,(Pose[lo+1]*vec4(point,1.)).xyz,w);
        normal=mix(mat3(Pose[lo])*normal,mat3(Pose[lo+1])*normal,w);
    } else {
        int joint=3+2*(limb-2);
        if (Band == 0. || Band == 1.) {
            mat4 m=Pose[joint+int(Band)];
            point=(m*vec4(point,1.)).xyz;
            normal=mat3(m)*normal;
        } else if (Bend[0].w == -2.) {
            point=mix((Pose[joint]*vec4(point,1.)).xyz,(Pose[joint+1]*vec4(point,1.)).xyz,Band);
            normal=mix(mat3(Pose[joint])*normal,mat3(Pose[joint+1])*normal,Band);
        } else {
            vec3 pivot=vec3((limb%2 == 0 ? 1. : -1.)*(limb<4 ? 6. : 2.),limb<4 ? 18. : 6.,0.);
            vec4 arc=Bend[limb-2];
            float angle=arc.w*Band,c=cos(angle),s=sin(angle);
            vec3 anchor=mix((Pose[joint]*vec4(pivot,1.)).xyz,(Pose[joint+1]*vec4(pivot,1.)).xyz,Band);
            point=anchor+mat3(Pose[joint])*rotateAround(point-pivot,arc.xyz,c,s);
            normal=mat3(Pose[joint])*rotateAround(normal,arc.xyz,c,s);
        }
    }
}
void main() {
    vec4 p;
    vec3 n;
    if (Bend[0].w == -1.) {
        mat4 frame=Local*Pose[int(Limb)];
        p=frame*vec4(Position,1.);
        n=normalize(mat3(frame)*Normal);
    } else {
        // ModelPart supplies MC coordinates in blocks. The studio rig uses pixels with a feet origin.
        vec3 flip=vec3(-1.,-1.,1.);
        vec3 point=Position*16.*flip+vec3(0.,24.,0.);
        vec3 normal=Normal*flip;
        articulate(int(Limb),point,normal);
        p=Local*vec4(point/16.,1.);
        n=normalize(mat3(Local)*normal);
    }
    float shade=Level.w>.5 ? .66+.34*max(0.,n.y) : min(1.,.4+.6*max(0.,dot(n,normalize(vec3(.2,1.,-.7))))
        +.6*max(0.,dot(n,normalize(vec3(-.2,1.,.7)))));
    vec3 toBook=Source.xyz-p.xyz;
    float dist=max(.001,dot(toBook,toBook));
    float diffuse=smoothstep(-.16,.9,dot(toBook*inversesqrt(dist),n))/(1.+.27*dist);
    illumination=Level.rgb*shade*(1.+Tint.rgb*Source.w*diffuse);
    texCoord=Uv;
    opacity=1.-Tint.w;
    silhouette = Source.w < 0.0 ? 1 : 0;
    if (silhouette == 1) {
        illumination = Tint.rgb * mix(1.0, shade, Source.x);
        opacity = Tint.w;
    }
    // The mask pass stores the nearest cutout surface, including its tag and posed height above the feet.
    ghostSurface = vec4(Tint.x, mix(1.0, shade, Source.x), (p.y - Local[3].y) * Source.y, Tint.y);
    ghostFill = vec3(Source.z, Tint.z, Tint.w);   // low, levels, gamma
    gl_Position=Clip*p;
}
