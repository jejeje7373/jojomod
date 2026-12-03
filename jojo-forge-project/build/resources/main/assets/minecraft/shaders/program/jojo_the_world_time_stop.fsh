#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform float Activation;
uniform float Hold;
uniform float Release;
uniform float GrayRadius;
uniform float GrayStrength;
uniform float ScreenOnly;
uniform float TimeSeconds;
uniform vec2 EffectCenter;

in vec2 texCoord;
out vec4 fragColor;

float eased(float value) {
    float t = clamp(value, 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

float bell(float value, float center, float width) {
    float x = (value - center) / max(width, 0.0001);
    return exp(-x * x);
}

void main() {
    vec2 uv = texCoord;
    float aspect = InSize.x / max(InSize.y, 1.0);
    vec2 effectCenter = EffectCenter;
    vec2 centered = (uv - effectCenter) * vec2(aspect, 1.0);
    float radiusFromBody = length(centered);
    vec2 radialDirection = centered / max(radiusFromBody, 0.0001);

    float activation = clamp(Activation, 0.0, 1.0);
    float release = clamp(Release, 0.0, 1.0);
    float live = 1.0 - release;
    float screenOnly = clamp(ScreenOnly, 0.0, 1.0);
    float fullSequence = 1.0 - screenOnly;

    /*
     * Stage 1 (0.015..0.600): one clean inversion circle grows from the body. It stays fully
     * open through the large exposure hit, then disappears before the gray convergence stage.
     */
    // The expansion now fills the screen sooner inside the shortened 30-tick activation.
    float firstGrowth = eased((activation - 0.010) / 0.285);
    float firstRadius = mix(0.010, 1.12, firstGrowth);
    float firstVisible = (1.0 - eased((activation - 0.600) / 0.035)) * fullSequence;
    float firstMask = 1.0 - smoothstep(firstRadius - 0.014, firstRadius + 0.014, radiusFromBody);
    float firstEdge = exp(-abs(radiusFromBody - firstRadius) * 78.0) * firstVisible;

    /*
     * Stage 5 (0.735..0.985): the second circle is born beyond the screen and contracts into the
     * body. Once it reaches the center it vanishes, leaving only the frozen gray world.
     */
    float secondVisible = eased((activation - 0.735) / 0.025)
        * (1.0 - eased((activation - 0.975) / 0.020))
        * fullSequence;
    float secondContraction = eased((activation - 0.735) / 0.240);
    float secondRadius = mix(1.35, 0.010, secondContraction);
    float secondMask = 1.0 - smoothstep(secondRadius - 0.014, secondRadius + 0.014, radiusFromBody);
    float secondEdge = exp(-abs(radiusFromBody - secondRadius) * 86.0) * secondVisible;

    float rimEnergy = (firstEdge + secondEdge) * live;
    float smoothPulse = 0.90 + sin(TimeSeconds * 18.0) * 0.10;
    vec2 warp = radialDirection * rimEnergy * 0.014 * smoothPulse;

    // Only the curved inversion rims split the channels; no rectangular overlay geometry is used.
    vec2 uvR = clamp(uv + warp * 1.32, vec2(0.0), vec2(1.0));
    vec2 uvG = clamp(uv + warp * 0.08, vec2(0.0), vec2(1.0));
    vec2 uvB = clamp(uv - warp * 1.08, vec2(0.0), vec2(1.0));
    vec3 sourceColor = vec3(
        texture(DiffuseSampler, uvR).r,
        texture(DiffuseSampler, uvG).g,
        texture(DiffuseSampler, uvB).b
    );

    // Hardcore ancient contrast: crushed shadows, hard highlights and subtle monochrome ink.
    float sourceLuma = dot(sourceColor, vec3(0.299, 0.587, 0.114));
    // Hardcore contrast leaves with the first circle instead of remaining in the gray gap.
    float contrastAmount = eased(activation / 0.055) * firstVisible * live;
    vec3 hardColor = (sourceColor - vec3(0.5)) * (1.0 + contrastAmount * 3.10) + vec3(0.5);
    float inkLuma = smoothstep(0.18, 0.82, sourceLuma);
    hardColor = mix(hardColor, vec3(inkLuma), contrastAmount * 0.58);
    vec3 color = clamp(hardColor, 0.0, 1.0);

    // The first inversion exists only before the deliberate no-circle gap.
    float firstInverse = firstMask * firstVisible * live;
    vec3 firstInverted = vec3(1.0) - color;
    firstInverted = (firstInverted - vec3(0.5)) * 3.25 + vec3(0.5);
    color = mix(color, clamp(firstInverted, 0.0, 1.0), firstInverse * 0.97);

    /*
     * Two light beats sell the actual stop: a sharp ignition at the body, followed by a much larger
     * white exposure exactly when the first circle fills the screen and the ground clock locks.
     */
    float ignitionFlash = bell(activation, 0.052, 0.030) * live * fullSequence;
    float ignitionCore = exp(-radiusFromBody * radiusFromBody * 42.0);
    float coverageFlash = bell(activation, 0.405, 0.063) * live * fullSequence;
    color += vec3(1.0) * ignitionFlash * (0.65 + ignitionCore * 2.40);
    color += vec3(1.0) * coverageFlash
        * firstMask
        * (1.45 + firstEdge * 0.65);

    /*
     * Stage 4: the gray world exists only inside a dedicated circle. It snaps outward when time
     * stops, stays beyond the screen edge, then contracts smoothly during the final stopped second.
     */
    float grayArrival = eased((activation - 0.625) / 0.030);
    float grayRadius = max(0.0, GrayRadius);
    float checkmateGrayCircle = 1.0 - smoothstep(
        max(0.0, grayRadius - 0.022),
        grayRadius + 0.022,
        radiusFromBody
    );
    // Normal time stop uses its original full-screen fade. The radial mask is Checkmate-only.
    float grayCircle = mix(1.0, checkmateGrayCircle, screenOnly);
    float grayPresence = smoothstep(0.001, 0.025, grayRadius);
    float grayEnvelope = max(max(grayArrival, Hold), grayPresence * screenOnly);
    // Road Roller can continuously bleed the stopped-world grayscale away without touching the
    // activation rings. At the 21s explosion GrayStrength reaches exactly zero.
    float grayStrength = clamp(GrayStrength, 0.0, 1.0);
    float grayAmount = clamp(grayEnvelope * grayCircle * 0.94 * live * grayStrength, 0.0, 0.96);
    float postFlashLuma = dot(clamp(color, 0.0, 1.0), vec3(0.299, 0.587, 0.114));
    vec3 normalFrozenGray = vec3(postFlashLuma) * vec3(0.95, 0.975, 1.02);
    float checkmateLuma = clamp(postFlashLuma * 1.18 + 0.13, 0.0, 1.0);
    vec3 checkmateFrozenGray = vec3(checkmateLuma) * vec3(1.00, 1.025, 1.07);
    vec3 frozenGray = mix(normalFrozenGray, checkmateFrozenGray, screenOnly);
    color = mix(color, frozenGray, grayAmount);

    // A brighter soft boundary makes Checkmate's expanding gray circle easier to read.
    float checkmateGrayRim = exp(-abs(radiusFromBody - grayRadius) * 54.0)
        * grayPresence
        * screenOnly
        * live
        * grayStrength;
    color += vec3(0.95, 0.98, 1.0) * checkmateGrayRim * 0.28;

    // The second inversion contracts over the now-gray world from the screen edge into the body.
    float secondInverse = secondMask * secondVisible * live;
    vec3 secondInverted = vec3(1.0) - color;
    secondInverted = (secondInverted - vec3(0.5)) * 3.55 + vec3(0.5);
    color = mix(color, clamp(secondInverted, 0.0, 1.0), secondInverse * 0.98);

    // The contracting circle keeps one clean, smooth band with no tornado or angular streak lines.
    float inwardBand = bell(radiusFromBody, secondRadius, 0.055) * secondVisible * live;
    color += vec3(1.0) * inwardBand * 0.62;

    color = mix(color, vec3(1.0), clamp(rimEnergy * 0.82, 0.0, 0.82));

    // A heavy but circular vignette keeps the final stopped frame ancient and severe.
    float frozenContrast = grayAmount * 0.62;
    color = (color - vec3(0.5)) * (1.0 + frozenContrast) + vec3(0.5);
    float vignette = smoothstep(0.20, 0.96, radiusFromBody) * (0.11 + grayAmount * 0.23);
    color *= 1.0 - vignette;

    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
