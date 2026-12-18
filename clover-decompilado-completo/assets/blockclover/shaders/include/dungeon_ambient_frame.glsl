layout(std140) uniform DungeonFrame {
    mat4 Projection;
    mat4 ModelView;
    vec4 Frame;  // seconds, viewport width, viewport height, render-distance fog start
    vec4 DungeonEye; // source-space camera and render-distance fog end (zero outside the hall)
    vec4 DungeonFog;
};
