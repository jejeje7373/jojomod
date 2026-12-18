#version 330
uniform sampler2D Wardrobe;
in vec2 texCoord;
in vec3 illumination;
out vec4 fragColor;
void main() {
    vec4 ink=texture(Wardrobe,texCoord);
    if(ink.a<.1)discard;
    fragColor=vec4(ink.rgb*illumination,1.);
}
