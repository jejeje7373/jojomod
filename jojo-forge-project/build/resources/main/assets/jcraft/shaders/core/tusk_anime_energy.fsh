#version 150

in vec2 vUv;
in vec4 vColor;

uniform vec4 ColorModulator;
uniform float Time;
uniform vec2 Effects;
uniform vec4 Extra;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

void main() {
    float mode = Extra.x;
    float p1 = Extra.y;
    float p2 = Extra.z;
    float p3 = Extra.w;
    float intensity = max(Effects.x, 0.001);
    float seed = Effects.y;

    if (mode < 0.5) {
        // 0: energy ribbon (around-nail streaks / spiral trails)
        float along = clamp(vUv.x, 0.0, 1.0);
        float across = abs(vUv.y * 2.0 - 1.0);
        float core = exp(-pow(across / max(0.06, p1), 2.2));
        float spiralWave = 0.62 + 0.38 * sin(along * p2 - Time * p3 + seed * 6.2831853);
        float tipFade = smoothstep(0.0, 0.08, along) * (1.0 - smoothstep(0.84, 1.0, along));
        float n = hash21(vec2(floor(along * 28.0), floor(Time * 22.0 + seed * 19.0)));
        float sparkle = smoothstep(0.76, 0.99, n) * (0.45 + 0.55 * core);

        float alpha = vColor.a * (core * spiralWave + sparkle * 0.45) * tipFade * intensity;
        if (alpha <= 0.01) {
            discard;
        }
        vec3 sbrCyan = vec3(0.15, 0.88, 1.0);
        vec3 sbrPink = vec3(1.0, 0.22, 0.72);
        vec3 sbrHue = mix(sbrCyan, sbrPink, 0.5 + 0.5 * sin(along * 8.0 - Time * 10.0 + seed * 6.2831853));
        vec3 rgb = mix(vColor.rgb * sbrHue, vec3(1.0, 0.96, 0.82), clamp(core * 0.62 + sparkle * 0.4, 0.0, 0.92));
        fragColor = vec4(rgb, clamp(alpha, 0.0, 1.0)) * ColorModulator;
        return;
    }

    if (mode < 1.5) {
        // 1: procedural textured quad
        vec2 centered = vUv * 2.0 - 1.0;
        float r = length(centered);
        if (r > 1.05) {
            discard;
        }
        float radial = exp(-r * r * max(0.8, p1));
        float angle = atan(centered.y, centered.x);
        float spin = 0.58 + 0.42 * sin(angle * max(1.0, p2) - Time * p3 + r * 8.0 + seed * 6.2831853);
        float rim = smoothstep(0.95, 0.25, r);
        float n = hash21(centered * 9.5 + vec2(Time * 1.9, seed * 7.1));
        float grain = 0.78 + 0.22 * n;

        float alpha = vColor.a * radial * spin * rim * grain * intensity;
        if (alpha <= 0.01) {
            discard;
        }
        vec3 rgb = mix(vColor.rgb, vec3(1.0), clamp((1.0 - r) * 0.48, 0.0, 0.78));
        fragColor = vec4(rgb, clamp(alpha, 0.0, 1.0)) * ColorModulator;
        return;
    }

    if (mode < 2.5) {
        // 2: billboard glow dot / sparkle
        vec2 centered = vUv * 2.0 - 1.0;
        float r = length(centered);
        if (r > 1.0) {
            discard;
        }
        float core = exp(-pow(r / max(0.08, p1), 2.25));
        float cross = max(exp(-abs(centered.x) * 9.5) * exp(-abs(centered.y) * 2.1),
                          exp(-abs(centered.y) * 9.5) * exp(-abs(centered.x) * 2.1));
        float pulse = 0.72 + 0.28 * sin(Time * p3 + seed * 6.2831853);
        float alpha = vColor.a * (core * 0.88 + cross * p2 * 0.52) * pulse * intensity;
        if (alpha <= 0.01) {
            discard;
        }
        vec3 rgb = mix(vColor.rgb, vec3(1.0), clamp(core * 0.62 + cross * 0.35, 0.0, 0.92));
        fragColor = vec4(rgb, clamp(alpha, 0.0, 1.0)) * ColorModulator;
        return;
    }

    // 3 or 4: Steel Ball Run Golden Rotation Spiral & Ring Vortex
    vec2 centered = vUv * 2.0 - 1.0;
    float r = length(centered);
    if (r > 1.08) {
        discard;
    }
    float theta = atan(centered.y, centered.x);
    float ringBand = exp(-pow((r - p1) / max(0.015, p2), 2.0));
    float logR = log(max(r, 0.045));
    float goldenSpiral = pow(max(0.0, cos(3.0 * (theta - Time * max(11.0, p3)) - 5.236 * logR + seed * 6.2831853)), 3.2);
    float innerCore = exp(-r * r * 14.0);
    float wave = 0.68 + 0.32 * sin(theta * 5.0 - Time * p3 + seed * 6.2831853);
    float combined = max(ringBand * wave, goldenSpiral * smoothstep(1.02, 0.10, r) * 0.85) + innerCore * 0.9;
    float alpha = vColor.a * combined * intensity;
    if (alpha <= 0.01) {
        discard;
    }
    vec3 colCyan = vec3(0.14, 0.86, 1.0);
    vec3 colPink = vec3(1.0, 0.22, 0.72);
    vec3 colGold = vec3(1.0, 0.92, 0.55);
    float hueMix = 0.5 + 0.5 * sin(theta * 2.0 + r * 6.0 - Time * 8.0);
    vec3 baseHue = mix(colCyan, colPink, hueMix);
    vec3 rgb = mix(vColor.rgb * baseHue, colGold, clamp(innerCore * 0.85 + ringBand * 0.45, 0.0, 0.95));
    fragColor = vec4(rgb, clamp(alpha, 0.0, 1.0)) * ColorModulator;
}
