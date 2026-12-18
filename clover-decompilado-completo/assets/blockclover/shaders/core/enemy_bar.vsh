#version 330

// Enemy health bars (client/combat/EnemyBars): quads already placed on the screen's pixels.

in vec2 Position;
in vec2 UV0;
in vec4 Tint;

out vec2 barAt;
out vec4 barTint;

void main() {
    gl_Position = vec4(Position, 0.5, 1.0);
    barAt = UV0;
    barTint = Tint;
}
