#version 150

uniform vec4 ColorModulator;
uniform float GameTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 scorchData;
in vec2 texCoord0;
in vec4 lightColor;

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
    v += 0.65 * valueNoise(p);
    v += 0.35 * valueNoise(p * 2.1 + vec2(5.2, 1.3));
    return v;
}

void main() {
    vec2 px = floor(texCoord0 * 16.0);
    vec2 p = (px + 0.5) / 16.0;

    float age = scorchData.r;
    float innerR = scorchData.g * 8.0;
    float outerR = scorchData.b * 8.0;
    float shapeNoise = fbm(p * 1.45 + vec2(4.2, -2.7));

    float charMask;
    float coreMask;

    if (outerR < 0.05) {
        int mask = int(floor(scorchData.a * 255.0 + 0.5));
        vec2 l = fract(p);

        bool hasNegU = (mask & 1) != 0;
        bool hasPosU = (mask & 2) != 0;
        bool hasNegV = (mask & 4) != 0;
        bool hasPosV = (mask & 8) != 0;

        float outsideDist = 1.0;
        if (!hasNegU) outsideDist = min(outsideDist, l.x);
        if (!hasPosU) outsideDist = min(outsideDist, 1.0 - l.x);
        if (!hasNegV) outsideDist = min(outsideDist, l.y);
        if (!hasPosV) outsideDist = min(outsideDist, 1.0 - l.y);

        if (!hasNegU && !hasNegV && l.x < 0.5 && l.y < 0.5) {
            outsideDist = min(outsideDist, max(0.0, 0.5 - length(vec2(0.5 - l.x, 0.5 - l.y))));
        }
        if (!hasPosU && !hasNegV && l.x > 0.5 && l.y < 0.5) {
            outsideDist = min(outsideDist, max(0.0, 0.5 - length(vec2(l.x - 0.5, 0.5 - l.y))));
        }
        if (!hasNegU && !hasPosV && l.x < 0.5 && l.y > 0.5) {
            outsideDist = min(outsideDist, max(0.0, 0.5 - length(vec2(0.5 - l.x, l.y - 0.5))));
        }
        if (!hasPosU && !hasPosV && l.x > 0.5 && l.y > 0.5) {
            outsideDist = min(outsideDist, max(0.0, 0.5 - length(vec2(l.x - 0.5, l.y - 0.5))));
        }

        if (hasNegU && hasNegV && (mask & 16) == 0) {
            outsideDist = min(outsideDist, length(l));
        }
        if (hasPosU && hasNegV && (mask & 32) == 0) {
            outsideDist = min(outsideDist, length(vec2(1.0 - l.x, l.y)));
        }
        if (hasNegU && hasPosV && (mask & 64) == 0) {
            outsideDist = min(outsideDist, length(vec2(l.x, 1.0 - l.y)));
        }
        if (hasPosU && hasPosV && (mask & 128) == 0) {
            outsideDist = min(outsideDist, length(vec2(1.0 - l.x, 1.0 - l.y)));
        }

        float edge = outsideDist + (shapeNoise - 0.5) * 0.28;
        charMask = smoothstep(0.06, 0.42, edge);
        coreMask = smoothstep(0.16, 0.54, edge);
    } else {
        float perp = scorchData.a * 8.0;
        float normDist;
        if (innerR > 0.05) {
            float horizDist = length(p);
            float midR = (innerR + outerR) * 0.5;
            float halfW = max((outerR - innerR) * 0.5, 0.35);
            normDist = (abs(horizDist - midR) + perp * 0.45) / halfW + (shapeNoise - 0.5) * 0.52;
        } else {
            float dist3d = sqrt(dot(p, p) + perp * perp);
            normDist = dist3d / outerR + (shapeNoise - 0.5) * 0.48;
        }
        charMask = 1.0 - smoothstep(0.30, 0.96, normDist);
        coreMask = 1.0 - smoothstep(0.0, 0.78, normDist);
    }

    float fade = 1.0 - smoothstep(0.42, 1.0, age);
    float alpha = charMask * fade * 0.84;
    if (alpha < 0.02) {
        discard;
    }

    float pxHash = hash21(px + vec2(19.3, 47.1));
    float pxShade = 0.85 + pxHash * 0.30;

    vec3 sootDark = vec3(0.05, 0.04, 0.04) * pxShade;
    vec3 sootEdge = vec3(0.14, 0.11, 0.10) * pxShade;
    vec3 sootColor = mix(sootEdge, sootDark, coreMask) * lightColor.rgb;

    float coolDown = clamp(1.0 - age * 2.1, 0.0, 1.0);
    float pulse = 0.78 + 0.22 * sin(GameTime * 3200.0 + pxHash * 6.2831);
    float heat = coolDown * coreMask * pulse;

    vec3 finalRgb = sootColor;
    float finalAlpha = alpha;

    if (heat > 0.12 && pxHash > 0.88) {
        float speckHeat = clamp((pxHash - 0.88) / 0.12 * heat, 0.0, 1.0);
        vec3 coalRed = vec3(0.50, 0.10, 0.03);
        vec3 coalOrange = vec3(0.92, 0.38, 0.06);
        vec3 emberCol = mix(coalRed, coalOrange, smoothstep(0.2, 0.85, speckHeat));
        finalRgb = mix(sootColor, emberCol, smoothstep(0.08, 0.45, speckHeat));
        finalAlpha = clamp(alpha + speckHeat * 0.25 * fade, 0.0, 0.94);
    }

    vec4 color = vec4(finalRgb, finalAlpha) * ColorModulator;
    float fogFactor = FogEnd > FogStart
        ? clamp((vertexDistance - FogStart) / (FogEnd - FogStart), 0.0, 1.0)
        : 0.0;
    fragColor = vec4(mix(color.rgb, FogColor.rgb, fogFactor * FogColor.a), color.a);
}
