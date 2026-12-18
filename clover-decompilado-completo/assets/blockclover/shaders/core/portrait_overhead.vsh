#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:light.glsl>
#moj_import <minecraft:sample_lightmap.glsl>

in vec3 Position;
in vec3 Normal;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

out vec2 texCoord0;
out vec4 vertexColor;
out vec4 overlayColor;
out vec4 lightMapColor;
out float sphericalVertexDistance;
out float cylindricalVertexDistance;

void main() {
    // Minecraft's two level lights have equal elevations and opposite horizontal components.
    // Their bisector is world up in the same coordinate frame as the posed normal.
    vec3 up = normalize(Light0_Direction + Light1_Direction);
    float exposure = 0.66 + 0.34 * clamp(dot(Normal, up), 0.0, 1.0);
    vertexColor = vec4(exposure * Color.rgb, Color.a);
    texCoord0 = UV0;
    overlayColor = texelFetch(Sampler1, UV1, 0);
    lightMapColor = sample_lightmap(Sampler2, UV2);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    sphericalVertexDistance = fog_spherical_distance(Position);
    gl_Position = ProjMat * (ModelViewMat * vec4(Position, 1.0));
}
