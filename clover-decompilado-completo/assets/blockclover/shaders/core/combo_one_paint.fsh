#version 330
uniform sampler2D PaintAtlas;
in vec4 ink;
in vec2 uv;
in vec3 brush;
in vec2 fringe;
flat in int kind;
in float eyeDepth;
out vec4 fragColor;
void main() {
    vec3 c = ink.rgb;
    float opacity = ink.a;
    if (kind == 0) {
        vec4 texel = texture(PaintAtlas,vec2(uv.x,1.0-uv.y));
        if (texel.a < .15) discard;
        c = texel.rgb;
        float red = smoothstep(.06,.36,c.r-c.b);
        vec3 steel = vec3(.25,.25,.265)*(.48+c.r*.65);
        float ember = smoothstep(.28,.92,brush.y)*(1.-.68*uv.x);
        c = mix(c,steel,red*(1.-ember))*brush.x;
        opacity = texel.a*(.18+.80*brush.z)*(.17+.83*(1.-smoothstep(.60,1.,uv.x)));
    } else if (kind == 2) {
#ifdef EMISSION
        discard;
#else
        float halo = 1.-smoothstep(.02,1.,length(fringe));
        opacity *= halo*halo;
#endif
    }
#ifdef EMISSION
    float redness = smoothstep(.015,.145,c.r-max(c.g,c.b));
    vec3 neutral = vec3(.93,.96,1.)*(.030+.13*dot(c,vec3(.25,.60,.15)));
    vec3 crimson = vec3(.15+.85*pow(c.r,.70),.015+.14*c.g,.028+.19*c.b);
    c = mix(neutral,crimson,redness);
#endif
    fragColor = vec4(c,opacity*smoothstep(.09,.44,eyeDepth));
}
