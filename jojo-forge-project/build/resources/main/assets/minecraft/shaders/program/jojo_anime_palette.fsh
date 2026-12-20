#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform float Mode;
uniform float Strength;
uniform float HueShift;
uniform float SatBoost;
uniform float Contrast;
uniform float LutMix;
uniform vec3 ColorDark;
uniform vec3 ColorMidLow;
uniform vec3 ColorMidHigh;
uniform vec3 ColorLight;
uniform float EdgeStrength;
uniform vec3 EdgeColor;
uniform float Vignette;
uniform float ChromaSplit;
uniform float TimeSeconds;

in vec2 texCoord;
out vec4 fragColor;

vec3 rgb2hsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}

vec3 hsv2rgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}

// 4-stop Gradient Map LUT remapping by luminance (0.0 -> 0.33 -> 0.68 -> 1.0)
vec3 sampleGradientMap(float t) {
    float x = clamp(t, 0.0, 1.0);
    vec3 ab = mix(ColorDark, ColorMidLow, smoothstep(0.00, 0.33, x));
    vec3 bc = mix(ab, ColorMidHigh, smoothstep(0.33, 0.68, x));
    return mix(bc, ColorLight, smoothstep(0.68, 1.00, x));
}

// 3x3 Sobel edge detector for optional anime cel-shading / manga ink outlines
float computeSobelEdge(vec2 uv, vec2 texel) {
    vec3 c00 = texture(DiffuseSampler, clamp(uv + vec2(-texel.x, -texel.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 c10 = texture(DiffuseSampler, clamp(uv + vec2(0.0,      -texel.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 c20 = texture(DiffuseSampler, clamp(uv + vec2( texel.x, -texel.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 c01 = texture(DiffuseSampler, clamp(uv + vec2(-texel.x,  0.0),     vec2(0.0), vec2(1.0))).rgb;
    vec3 c21 = texture(DiffuseSampler, clamp(uv + vec2( texel.x,  0.0),     vec2(0.0), vec2(1.0))).rgb;
    vec3 c02 = texture(DiffuseSampler, clamp(uv + vec2(-texel.x,  texel.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 c12 = texture(DiffuseSampler, clamp(uv + vec2(0.0,       texel.y), vec2(0.0), vec2(1.0))).rgb;
    vec3 c22 = texture(DiffuseSampler, clamp(uv + vec2( texel.x,  texel.y), vec2(0.0), vec2(1.0))).rgb;

    vec3 gx = -c00 - 2.0 * c01 - c02 + c20 + 2.0 * c21 + c22;
    vec3 gy = -c00 - 2.0 * c10 - c20 + c02 + 2.0 * c12 + c22;
    float edgeMag = sqrt(dot(gx, gx) + dot(gy, gy)) * 0.45;
    return smoothstep(0.18, 0.46, edgeMag);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec2 uv = texCoord;
    vec2 safeSize = max(InSize, vec2(1.0));
    float aspect = safeSize.x / safeSize.y;
    vec2 centered = (uv - vec2(0.5)) * vec2(aspect, 1.0);
    float dist = length(centered);
    vec2 radial = dist > 1.0e-4 ? centered / dist : vec2(0.0);

    // Chromatic edge split for JoJo cuts & impact hits
    vec2 splitOffset = radial * (clamp(ChromaSplit, 0.0, 1.0) * 0.011 * smoothstep(0.08, 0.85, dist));
    vec3 baseRgb = vec3(
        texture(DiffuseSampler, clamp(uv + splitOffset, vec2(0.0), vec2(1.0))).r,
        texture(DiffuseSampler, uv).g,
        texture(DiffuseSampler, clamp(uv - splitOffset, vec2(0.0), vec2(1.0))).b
    );

    float strength = clamp(Strength, 0.0, 1.0);
    float edgeAmt = clamp(EdgeStrength, 0.0, 1.0);
    float vigAmt = clamp(Vignette, 0.0, 0.85);
    float modeMix = clamp(Mode, 0.0, 1.0);

    // Mode 0: 35mm cinema film grade
    float srcLuma = dot(baseRgb, vec3(0.299, 0.587, 0.114));
    vec3 filmCol = baseRgb;
    if (modeMix < 0.999) {
        vec3 sCurve = clamp((baseRgb - vec3(0.5)) * max(Contrast, 1.0) + vec3(0.5), 0.0, 1.0);
        vec3 warmHigh = mix(sCurve, sCurve * ColorLight * 1.05, smoothstep(0.45, 0.95, srcLuma) * 0.34);
        vec3 coolShadow = mix(ColorDark, warmHigh, smoothstep(0.03, 0.42, srcLuma));
        filmCol = mix(warmHigh, coolShadow, 0.22);
        float grain = (hash12(uv * safeSize + fract(TimeSeconds * 23.0) * 97.0) - 0.5) * 0.022;
        filmCol += vec3(grain);
    }

    // Mode 1: JoJo palette replacement via 4-stop Luminance LUT + Aggressive HSV shift
    vec3 jojoCol = baseRgb;
    if (modeMix > 0.001) {
        float lumaContrast = clamp((srcLuma - 0.5) * max(Contrast, 0.5) + 0.5, 0.0, 1.0);
        vec3 lutColor = sampleGradientMap(lumaContrast);

        vec3 hsv = rgb2hsv(clamp(baseRgb, 0.0, 1.0));
        hsv.x = fract(hsv.x + HueShift);
        hsv.y = clamp(hsv.y * max(SatBoost, 0.0) + 0.16 * step(0.02, SatBoost), 0.0, 1.0);
        hsv.z = clamp((hsv.z - 0.5) * max(Contrast, 0.5) + 0.52, 0.0, 1.0);
        vec3 hsvColor = hsv2rgb(hsv);

        jojoCol = mix(hsvColor, lutColor, clamp(LutMix, 0.0, 1.0));
    }

    vec3 graded = mix(filmCol, jojoCol, modeMix);
    if (edgeAmt > 0.001) {
        float edge = computeSobelEdge(uv, 1.0 / safeSize);
        graded = mix(graded, EdgeColor, edge * edgeAmt);
    }

    // Master smooth lerp from normal world palette to graded/replaced palette
    vec3 outCol = mix(baseRgb, clamp(graded, 0.0, 1.0), strength);

    // Dramatic optical vignette
    float vigMask = smoothstep(0.34, 1.04, dist) * vigAmt * strength;
    outCol *= (1.0 - vigMask);

    fragColor = vec4(clamp(outCol, 0.0, 1.0), 1.0);
}
