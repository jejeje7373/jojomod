#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D InvertSampler;

in vec2 texCoord;
in vec4 vPosition;

out vec4 fragColor;

void main() {
    vec4 source = texture(DiffuseSampler, texCoord);
    vec4 invert = texture(InvertSampler, texCoord);

    float luma = dot(source.rgb, vec3(0.299, 0.587, 0.114));
    float bw = smoothstep(0.26, 0.54, luma);
    if (invert.a > 0.0) {
        fragColor = vec4(vec3(1.0 - bw), 1.0);
        return;
    }
    fragColor = source;
}
