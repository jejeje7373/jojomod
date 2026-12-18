#version 330
#moj_import <blockclover:oculus_frame.glsl>

out vec3 local, eyePoint;
out float stepDepth, eyeToSliceY;

void main() {
    vec3 centre = CentreAndNear.xyz;
    vec3 halfSize = ExtentAndLayers.xyz;
    float layers = ExtentAndLayers.w;
    float slice = (float(gl_VertexID / 6) + 0.5) / layers;
    mat3 basis = mat3(ModelView);
    vec3 extent = abs(basis[0]) * halfSize.x + abs(basis[1]) * halfSize.y + abs(basis[2]) * halfSize.z;
    vec3 eyeCentre = (ModelView * vec4(centre, 1.0)).xyz;
    float farZ = eyeCentre.z - extent.z;
    float nearZ = min(eyeCentre.z + extent.z, -CentreAndNear.w);
    vec3 offset = vec3(OCULUS_CORNER[gl_VertexID % 6] * extent.xy, mix(farZ, nearZ, slice) - eyeCentre.z);
    local = centre + offset * basis;
    eyePoint = eyeCentre + offset;
    eyeToSliceY = dot(eyePoint, basis[1]);
    stepDepth = max(nearZ - farZ, 0.0) / layers;
    gl_Position = Projection * vec4(eyePoint, 1.0);
}
