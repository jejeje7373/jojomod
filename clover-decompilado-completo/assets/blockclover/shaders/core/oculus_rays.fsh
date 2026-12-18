#version 330
#moj_import <blockclover:oculus_frame.glsl>

#define OCULUS_SAMPLE texture
#moj_import <blockclover:oculus_scatter.glsl>

uniform sampler2D Aperture;
in vec3 local, eyePoint;
in float stepDepth, eyeToSliceY;
out vec4 fragColor;

void main() {
    vec4 light = oculusScatter(local, eyePoint, stepDepth, eyeToSliceY, Aperture);
    // Match the lab's display-space tint before accumulating the slices into the half-float air target.
    vec3 srgb = mix(12.92 * light.rgb, 1.055 * pow(light.rgb, vec3(1.0 / 2.4)) - 0.055,
                    greaterThan(light.rgb, vec3(0.0031308)));
    fragColor = vec4(srgb, light.a);
}
