#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec4 clipPos;
in float vertexDistance;
in vec4 hazeData;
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

void main() {
    float intensity = hazeData.r;
    float seed = hazeData.g;
    float speed = 0.60 + hazeData.b * 0.65;
    float warmTint = hazeData.a;

    vec2 centered = texCoord0 * 2.0 - 1.0;
    float radial = 1.0 - smoothstep(0.15, 1.0, length(centered * vec2(1.05, 0.95)));
    float bottomSoft = smoothstep(0.0, 0.16, texCoord0.y);
    float topSoft = 1.0 - smoothstep(0.50, 1.0, texCoord0.y);
    float mask = radial * bottomSoft * topSoft;
    if (mask < 0.01) {
        discard;
    }

    float distFade = 1.0 - smoothstep(16.0, 30.0, vertexDistance);
    float nearFade = smoothstep(1.1, 2.5, vertexDistance);
    float fogFade = FogEnd > FogStart
        ? (1.0 - clamp((vertexDistance - FogStart) / (FogEnd - FogStart), 0.0, 1.0) * FogColor.a)
        : 1.0;
    float strength = mask * intensity * distFade * nearFade * fogFade;
    if (strength < 0.01) {
        discard;
    }

    float t = GameTime * 2200.0 * speed;
    vec2 waveCoord = vec2(texCoord0.x * 2.8 + seed * 17.0, texCoord0.y * 4.2 - t);
    float n1 = valueNoise(waveCoord);
    float n2 = valueNoise(waveCoord * 2.0 + vec2(3.7, -t * 0.6));

    float waveX = sin(texCoord0.y * 11.0 - t * 2.5 + seed * 25.0 + n1 * 3.2) * 0.72 + (n2 - 0.5) * 0.55;
    float waveY = cos(texCoord0.x * 7.0 + texCoord0.y * 6.5 - t * 1.9 + seed * 13.0) * 0.40 + (n1 - 0.5) * 0.35;

    float distScale = clamp(6.0 / max(vertexDistance, 3.0), 0.40, 1.15);
    vec2 distort = vec2(waveX, waveY * 0.55) * strength * distScale * 0.0068;

    vec2 screenUv = (clipPos.xy / clipPos.w) * 0.5 + 0.5;
    vec2 sampleUv = clamp(screenUv + distort, vec2(0.002), vec2(0.998));

    vec3 refracted = texture(Sampler0, sampleUv).rgb;
    vec3 heatGlow = vec3(1.0, 0.78, 0.45) * warmTint * strength * 0.045;
    vec3 finalRgb = refracted + heatGlow;

    float blendAlpha = smoothstep(0.015, 0.24, strength);
    fragColor = vec4(finalRgb, blendAlpha) * ColorModulator;
}
