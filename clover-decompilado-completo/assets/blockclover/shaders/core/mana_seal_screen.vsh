#version 330
// One triangle over the screen (three vertices, no buffer). at = normalized device x, y.
out vec2 at;
void main() {
    vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    at = uv * 2.0 - 1.0;
    gl_Position = vec4(at, 0.0, 1.0);
}
