#version 150

uniform vec4 ColorModulator;
uniform float GameTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 blastData;
in vec2 texCoord0;

out vec4 fragColor;

float hash21(vec2 p) {
    uvec2 q = uvec2(ivec2(floor(p)));
    uint h = q.x * 374761393u + q.y * 668265263u;
    h = (h ^ (h >> 13u)) * 1274126177u;
    h = h ^ (h >> 16u);
    return float(h & 0x00FFFFFFu) / 16777216.0;
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    v += 0.62 * valueNoise(p);
    v += 0.38 * valueNoise(p * 2.05 + vec2(4.7, 2.3));
    return v;
}

void main() {
    float progress = blastData.r;
    float layer = blastData.g;
    float rimWeight = blastData.b;
    float seed = blastData.a;

    float fadeIn = smoothstep(0.0, 0.08, progress);
    float fadeOut = 1.0 - smoothstep(0.46, 1.0, progress);
    float lifeAlpha = fadeIn * fadeOut;
    if (lifeAlpha < 0.01) {
        discard;
    }

    vec3 colHot = vec3(1.00, 0.94, 0.72);
    vec3 colMid = vec3(1.00, 0.50, 0.12);
    vec3 colDeep = vec3(0.84, 0.18, 0.08);
    vec3 colPlasma = vec3(0.58, 0.24, 0.78);

    vec3 rgb = vec3(0.0);
    float alpha = 0.0;

    if (layer < 0.25) {
        vec2 px = floor(texCoord0 * 32.0);
        vec2 p = (px + 0.5) / 32.0;
        float r = length(p);
        if (r > 1.0 || r < 0.28) {
            discard;
        }

        float ang = atan(p.y, p.x);
        float n = fbm(vec2(ang * 3.8 + seed * 17.0, r * 5.0 - progress * 4.5));
        float pxHash = hash21(px + vec2(seed * 73.0, floor(progress * 12.0) * 19.0));

        float ringCenter = mix(0.66, 0.88, progress);
        float ringWidth = mix(0.28, 0.13, progress);
        float distortedR = r + (n - 0.5) * 0.14;
        float distFromBand = abs(distortedR - ringCenter) / ringWidth;

        float band = 1.0 - smoothstep(0.15, 1.05, distFromBand);
        float leadingEdge = 1.0 - smoothstep(0.0, 0.38, abs(distortedR - (ringCenter + ringWidth * 0.22)) / ringWidth);

        float dissolveCut = smoothstep(0.58, 1.0, progress);
        if (band < dissolveCut * (0.45 + pxHash * 0.55)) {
            discard;
        }

        vec3 baseCol = mix(colDeep, colMid, smoothstep(0.15, 0.72, band));
        baseCol = mix(baseCol, colHot, smoothstep(0.35, 0.92, leadingEdge) * (1.0 - progress * 0.45));
        float plasmaHint = smoothstep(0.68, 0.96, n) * (1.0 - leadingEdge) * 0.35;
        rgb = mix(baseCol, colPlasma, plasmaHint);
        alpha = band * lifeAlpha * 0.88;
    } else if (layer < 0.75) {
        vec2 px = floor(vec2(texCoord0.x * 48.0, texCoord0.y * 24.0));
        vec2 p = (px + 0.5) / vec2(48.0, 24.0);
        float n = fbm(vec2(p.x * 12.0 + seed * 13.0, p.y * 6.0 - progress * 5.0));
        float pxHash = hash21(px + vec2(seed * 41.0, floor(progress * 10.0) * 11.0));

        float groundBand = 1.0 - smoothstep(0.0, 0.34, p.y);
        float topFade = 1.0 - smoothstep(0.62, 1.0, p.y);
        float shellMask = clamp(rimWeight * 0.82 + groundBand * 0.55, 0.0, 1.0) * (0.35 + 0.65 * topFade);

        float wave = 0.55 + 0.45 * n;
        float dissolve = smoothstep(0.40, 0.96, progress) * (0.35 + p.y * 0.65);
        if (shellMask * wave < dissolve * (0.55 + pxHash * 0.45)) {
            discard;
        }

        float hotMask = clamp(groundBand * 0.7 + rimWeight * 0.5 + (n - 0.45) * 0.5, 0.0, 1.0);
        vec3 baseCol = mix(colDeep, colMid, smoothstep(0.18, 0.68, hotMask));
        baseCol = mix(baseCol, colHot, smoothstep(0.66, 0.96, hotMask) * (1.0 - progress * 0.5));
        float plasmaEdge = smoothstep(0.55, 0.92, n) * (1.0 - groundBand) * 0.32;
        rgb = mix(baseCol, colPlasma, plasmaEdge);
        alpha = shellMask * wave * lifeAlpha * 0.62;
    } else {
        vec2 px = floor(texCoord0 * 28.0);
        vec2 p = (px + 0.5) / 28.0;
        float r = length(p);
        if (r > 1.0 || r < 0.55) {
            discard;
        }

        float ang = atan(p.y, p.x);
        float n = valueNoise(vec2(ang * 5.0 + seed * 23.0, r * 4.0 - progress * 6.0));
        float band = 1.0 - smoothstep(0.02, 0.16, abs(r - (0.86 + (n - 0.5) * 0.06)));
        if (band < 0.05) {
            discard;
        }

        float haloFade = (1.0 - smoothstep(0.32, 0.88, progress)) * fadeIn;
        rgb = mix(colMid, colHot, smoothstep(0.25, 0.85, band));
        alpha = band * haloFade * 0.78;
    }

    if (alpha < 0.02) {
        discard;
    }

    vec4 color = vec4(rgb, alpha) * ColorModulator;
    float fogFactor = FogEnd > FogStart
        ? clamp((vertexDistance - FogStart) / (FogEnd - FogStart), 0.0, 1.0)
        : 0.0;
    fragColor = vec4(color.rgb * (1.0 - fogFactor * FogColor.a), color.a);
}
