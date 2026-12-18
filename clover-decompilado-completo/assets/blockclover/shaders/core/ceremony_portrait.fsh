#version 330
uniform sampler2D Portrait;
in vec2 texCoord;
in vec3 illumination;
flat in float opacity;
flat in int silhouette;
out vec4 fragColor;
void main() {
    vec4 ink=texture(Portrait,texCoord);
    if(ink.a<.1) discard;
    fragColor=vec4((silhouette == 1 ? vec3(1.0) : ink.rgb)*illumination,opacity);
}
