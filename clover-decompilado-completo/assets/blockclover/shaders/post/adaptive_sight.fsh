#version 330

// Shaderpack-mode Adaptive Sight post-composite pass (Point 41, wave-2026-12-10b).
// Transcribed 1:1 from tools/labs/adaptive-sight/js/shaders.js (POST_FRAG).
// Runs after Iris FinalPassRenderer and CharacterOutline, before HUD/GUI.
// Never touches sky pixels (mcDepth + optional Distant Horizons dhDepth mask) or highlights.

uniform sampler2D InSampler;
uniform sampler2D MainDepthSampler;
uniform sampler2D DhDepthSampler;

layout(std140) uniform AdaptiveSightPostInfo {
    vec4 Params0;       // x=weight, y=hasDhDepth (1 or 0), z=inverse range
    vec4 CurveParams;   // x=amp, y=toe, z=knee, w=satBoost
    vec4 GuardParams;   // x=satGuardLo, y=satGuardHi, z=maxGainPerUnit, w=0
    vec4 Lens;          // inverse focal lengths, depth bias and numerator
    vec4 Fog;           // near floor, far floor, far peak, brightness pivot
} postInfo;

in vec2 texCoord;

out vec4 fragColor;

float ign(vec2 fragCoord) {
    return fract(52.9829189 * fract(dot(fragCoord, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec4 srcSample = texture(InSampler, texCoord);
    vec3 rgb = srcSample.rgb;
    float weight = postInfo.Params0.x;
    if (weight <= 1e-5) {
        fragColor = srcSample;
        return;
    }

    // MC 26.2 MainTarget depth is reverse-Z (sky = 0.0). DH depth in OpenGL is standard-Z (sky = 1.0)
    // and never equals 0.0 or 1.0 on real distant terrain, so checking both ends handles any polarity safely.
    float mcDepth = texture(MainDepthSampler, texCoord).r;
    float distanceMix = 1.0;
    if (mcDepth <= 0.0) {
        float dhDepth = postInfo.Params0.y > 0.5 ? texture(DhDepthSampler, texCoord).r : 1.0;
        if (dhDepth >= 0.99995 || dhDepth <= 1e-6) {
            fragColor = srcSample;
            return;
        }
    } else {
        // The current surface wins over distant terrain behind it. Radial distance is stable
        // as the camera pans. DH-only geometry already uses the same curve as the farthest chunks.
        float z = postInfo.Lens.w / (mcDepth + postInfo.Lens.z);
        float blocks = z * length(vec3((texCoord * 2.0 - 1.0) * postInfo.Lens.xy, 1.0));
        distanceMix = smoothstep(1.0 / 3.0, 1.0, blocks * postInfo.Params0.z);
    }

    vec3 lin = pow(max(rgb, vec3(0.0)), vec3(2.2));
    float Y = dot(lin, vec3(0.2126, 0.7152, 0.0722));
    if (Y <= 1e-7) {
        fragColor = srcSample;
        return;
    }

    float s = pow(Y, 1.0 / 2.2);
    float knee = postInfo.CurveParams.z;
    if (s >= knee) {
        fragColor = srcSample;
        return;
    } // Midtones & highlights untouched (exact 1.0x gain).

    float maxSrgb = max(rgb.r, max(rgb.g, rgb.b));
    float satGuard = 1.0 - smoothstep(postInfo.GuardParams.x, postInfo.GuardParams.y, maxSrgb);
    if (satGuard <= 1e-5) {
        fragColor = srcSample;
        return;
    }

    // Gain depends on this pixel alone. Even a clamped neighbour can project
    // a shifted copy of a silhouette onto a wall or a patch of sky.
    vec4 fog = postInfo.Fog;
    float detail = smoothstep(0.0, fog.w, s);
    weight *= mix(mix(fog.x, 1.0, detail), mix(fog.y, fog.z, detail), distanceMix);
    float u = s / knee;
    float amp = weight * postInfo.CurveParams.x * satGuard;
    float oneMinusU = 1.0 - u;
    float f = u + (amp * u * oneMinusU * oneMinusU) / (u + postInfo.CurveParams.y);
    float sOut = f * knee;
    if (sOut <= s + 1e-6) {
        fragColor = srcSample;
        return;
    }

    float yOut = pow(sOut, 2.2);
    float gain = min(yOut / Y, 1.0 + weight * postInfo.GuardParams.z);

    vec3 linOut = lin * gain;
    float yScaled = Y * gain;
    float liftFrac = clamp((sOut - s) / max(sOut, 1e-4), 0.0, 1.0);
    float boost = 1.0 + postInfo.CurveParams.w * liftFrac;
    linOut = max(vec3(yScaled) + (linOut - vec3(yScaled)) * boost, vec3(0.0));

    vec3 srgbOut = pow(linOut, vec3(1.0 / 2.2));
    float dither = (ign(gl_FragCoord.xy) + ign(gl_FragCoord.xy + vec2(17.0, 31.0)) - 1.0) * (0.5 / 255.0);
    fragColor = vec4(clamp(srgbOut + dither, 0.0, 1.0), srcSample.a);
}
