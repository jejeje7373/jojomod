#version 330
#moj_import <blockclover:dungeon_ambient_frame.glsl>
in vec3 Position;
in vec3 Axis;
in vec4 Course;
out vec3 cell; out vec3 surfaceNormal; out vec4 course; out vec3 sight; out vec3 eyeNormal;
void main() {
    cell=Position; surfaceNormal=Axis; course=Course;
    vec4 view=ModelView*vec4(Position,1.0);
    sight=-view.xyz; eyeNormal=mat3(ModelView)*Axis;
    // The native wet masonry remains beneath its animated surface. Its
    // tiny normal separation preserves real walls and builder edits.
    if(Course.z<2.5)view.xyz+=eyeNormal*.002;
    gl_Position=Projection*view;
}
