layout(std140) uniform CloverOculus {
    mat4 Projection;
    mat4 ModelView;
    vec4 Frame;
    ivec4 TileRows[4];
    ivec4 SealMode; // template quarter-turn, halo enabled, reserved, reserved
    vec4 SourceAndScale;
    vec4 PodiumAndFade;
    vec4 CentreAndNear;
    vec4 ExtentAndLayers;
};

#define upperLeaf SourceAndScale.xy
#define bottomScale SourceAndScale.zw
#define podium PodiumAndFade.xy
#define fadeRange PodiumAndFade.zw

const vec2 OCULUS_CORNER[6] = vec2[6](
    vec2(-1.0, -1.0), vec2(1.0, -1.0), vec2(1.0, 1.0),
    vec2(-1.0, -1.0), vec2(1.0, 1.0), vec2(-1.0, 1.0)
);
