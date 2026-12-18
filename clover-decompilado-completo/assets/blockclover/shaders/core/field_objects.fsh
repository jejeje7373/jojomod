#version 330
uniform sampler2D FieldPaint;
in vec2 texCoord;
in vec3 shade;
out vec4 fragColor;
void main() {
    vec4 pixel=texture(FieldPaint,texCoord);
    if (pixel.a<.48) discard;
    fragColor=vec4(pixel.rgb*shade,1.);
}
