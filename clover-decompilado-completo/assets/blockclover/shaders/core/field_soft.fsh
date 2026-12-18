#version 330
// Fire, steam and glow over the kitchen props. Soft.x = 1 fades a quad from its middle to nothing at its edge.
layout(std140) uniform FieldObject { mat4 Clip; vec4 Light; vec4 Soft; };
uniform sampler2D FieldPaint;
in vec2 texCoord;
in vec3 shade;
out vec4 fragColor;
void main() {
    vec4 pixel=texture(FieldPaint,texCoord);
    float fade=1.;
    if (Soft.x>.5) {
        vec2 d=texCoord*2.-1.;
        float edge=1.-min(dot(d,d),1.);
        fade=edge*edge;
    }
    fragColor=vec4(pixel.rgb*shade,Light.a*fade);
}
