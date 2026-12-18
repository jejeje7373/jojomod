#version 330
in vec2 contact;
out vec4 fragColor;
void main() {
    float r=clamp((length(contact)-1./24.)/(1.-1./24.),0.,1.);
    vec4 middle=vec4(.1843,.1412,.1098,.43);
    fragColor=r<.43?mix(vec4(.1647,.1255,.1098,.68),middle,r/.43)
                   :mix(middle,vec4(.2235,.1804,.1490,0.),(r-.43)/.57);
    fragColor.a*=.6;
}
