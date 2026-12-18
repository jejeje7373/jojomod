#version 330
layout(std140) uniform KikkaCaptain {
    mat4 Clip;
    mat4 Joints[16];
    vec4 Anchor;
    vec4 Lighting;
};
in vec2 Uv;
in float Joint;
in ivec4 FirstPose;
in ivec4 NextPose;
out vec2 texCoord;
out vec3 illumination;

vec3 normalFromOct(int packedNormal) {
    vec2 oct = vec2(packedNormal & 255, (packedNormal >> 8) & 255) / 127.5 - 1.;
    vec3 n = vec3(oct, 1. - abs(oct.x) - abs(oct.y));
    n.xy += mix(vec2(1.), vec2(-1.), greaterThanEqual(n.xy,vec2(0.))) * max(-n.z,0.);
    return normalize(n);
}
void main(){
    mat4 bone=Joints[int(Joint)];
    vec3 p=mix(vec3(FirstPose.xyz),vec3(NextPose.xyz),Anchor.w)/4096.;
    vec3 n=normalize(mat3(bone)*mix(normalFromOct(FirstPose.w),normalFromOct(NextPose.w),Anchor.w));
    float shade=Lighting.w>.5 ? .66+.34*max(0.,n.y) : min(1.,.4+.6*max(0.,dot(n,normalize(vec3(.2,1.,-.7))))
        +.6*max(0.,dot(n,normalize(vec3(-.2,1.,.7)))));
    illumination=Lighting.rgb*shade;
    texCoord=Uv;
    gl_Position=Clip*vec4((bone*vec4(p,1.)).xyz+Anchor.xyz,1.);
}
