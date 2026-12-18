#version 330

layout(std140) uniform YardMarker {
    vec4 Rect;
    vec4 Face;
};

uniform sampler2D YardAtlas;
uniform sampler2D SceneDepth;
in vec2 spriteTexel;
out vec4 fragColor;

void main() {
    // Work in the rasterizer's actual pixel coordinates on both OpenGL and Vulkan.
    vec2 pixelPerTexel = 1.0 / vec2(dFdx(spriteTexel.x), dFdy(spriteTexel.y));
    ivec2 tip = ivec2(gl_FragCoord.xy + (vec2(7.5, 12.5) - spriteTexel) * pixelPerTexel);
    tip = clamp(tip, ivec2(0), textureSize(SceneDepth, 0) - 1);
    float foreground = max(texelFetch(SceneDepth, tip, 0).r, texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r);
    if (foreground > gl_FragCoord.z) discard; // reverse Z: the actual visible surface is nearer
    fragColor = texelFetch(YardAtlas, ivec2(int(Face.y), 0) + ivec2(spriteTexel), 0);
}
