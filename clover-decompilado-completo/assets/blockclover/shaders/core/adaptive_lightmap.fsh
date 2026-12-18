#version 330

// Plain-mode Adaptive Sight 16x16 Lightmap (Point 41, wave-2026-12-10b).
// Evaluates exact Minecraft 26.2 vanilla lightmap.fsh first, then applies the C1-smooth
// dark-end rational shadow toe from AdaptiveSightRules.LIGHTMAP before albedo multiply.
// Also sampled automatically by Distant Horizons LODs in Plain mode (zero seams).

layout(std140) uniform LightmapInfo {
    float SkyFactor;
    float BlockFactor;
    float NightVisionFactor;
    float DarknessScale;
    float BossOverlayWorldDarkeningFactor;
    float BrightnessFactor;
    vec3 BlockLightTint;
    vec3 SkyLightColor;
    vec3 AmbientColor;
    vec3 NightVisionColor;
} lightmapInfo;

layout(std140) uniform AdaptiveSightLightmapInfo {
    vec4 CurveParams; // x=amp, y=weight, z=knee, w=satBoost
    vec4 GuardParams; // x=satGuardLo, y=satGuardHi, z=maxGainPerUnit, w=toe
} adaptiveInfo;

in vec2 texCoord;

out vec4 fragColor;

float get_brightness(float level) {
    return level / (4.0 - 3.0 * level);
}

vec3 notGamma(vec3 color) {
    float maxComponent = max(max(color.x, color.y), color.z);
    if (maxComponent <= 1e-6) return color;
    float maxInverted = 1.0 - maxComponent;
    float maxScaled = 1.0 - maxInverted * maxInverted * maxInverted * maxInverted;
    return color * (maxScaled / maxComponent);
}

float parabolicMixFactor(float level) {
    return (2.0 * level - 1.0) * (2.0 * level - 1.0);
}

vec3 applyAdaptiveLightmap(vec3 rgb, float weight) {
    if (weight <= 1e-5) return rgb;
    vec3 lin = pow(max(rgb, vec3(0.0)), vec3(2.2));
    float Y = dot(lin, vec3(0.2126, 0.7152, 0.0722));
    if (Y <= 1e-7) return rgb;

    float s = pow(Y, 1.0 / 2.2);
    float knee = adaptiveInfo.CurveParams.z;
    float u = clamp(s / knee, 0.0, 1.0);
    if (u >= 1.0) return rgb;

    float maxSrgb = max(rgb.r, max(rgb.g, rgb.b));
    float satGuard = 1.0 - smoothstep(adaptiveInfo.GuardParams.x, adaptiveInfo.GuardParams.y, maxSrgb);
    if (satGuard <= 1e-5) return rgb;

    float amp = weight * adaptiveInfo.CurveParams.x * satGuard;
    float oneMinusU = 1.0 - u;
    float f = u + (amp * u * oneMinusU * oneMinusU) / (u + adaptiveInfo.GuardParams.w);
    float sOut = f * knee;
    if (sOut <= s + 1e-6) return rgb;

    float yOut = pow(sOut, 2.2);
    float gain = min(yOut / Y, 1.0 + weight * adaptiveInfo.GuardParams.z);

    vec3 linOut = lin * gain;
    float yScaled = Y * gain;
    float liftFrac = clamp((sOut - s) / max(sOut, 1e-4), 0.0, 1.0);
    float boost = 1.0 + adaptiveInfo.CurveParams.w * liftFrac;
    linOut = max(vec3(yScaled) + (linOut - vec3(yScaled)) * boost, vec3(0.0));

    return clamp(pow(linOut, vec3(1.0 / 2.2)), 0.0, 1.0);
}

void main() {
    float block_level = floor(texCoord.x * 16.0) / 15.0;
    float sky_level = floor(texCoord.y * 16.0) / 15.0;

    float block_brightness = get_brightness(block_level) * lightmapInfo.BlockFactor;
    float sky_brightness = get_brightness(sky_level) * lightmapInfo.SkyFactor;

    vec3 nightVisionColor = lightmapInfo.NightVisionColor * lightmapInfo.NightVisionFactor;
    vec3 color = max(lightmapInfo.AmbientColor, nightVisionColor);

    color += lightmapInfo.SkyLightColor * sky_brightness;

    vec3 BlockLightColor = mix(lightmapInfo.BlockLightTint, vec3(1.0), 0.9 * parabolicMixFactor(block_level));
    color += BlockLightColor * block_brightness;

    color = mix(color, color * vec3(0.7, 0.6, 0.6), lightmapInfo.BossOverlayWorldDarkeningFactor);
    color = color - vec3(lightmapInfo.DarknessScale);

    color = clamp(color, 0.0, 1.0);
    vec3 ng = notGamma(color);
    color = mix(color, ng, lightmapInfo.BrightnessFactor);

    color = applyAdaptiveLightmap(clamp(color, 0.0, 1.0), adaptiveInfo.CurveParams.y);
    fragColor = vec4(color, 1.0);
}
