#version 150

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float GameTime;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 burnData;
in vec2 texCoord0;
in vec4 lightColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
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
    vec2 px = floor(texCoord0 * 16.0);
    vec2 pixelUv = (px + 0.5) / 16.0;
    vec4 oilTex = texture(Sampler0, pixelUv);
    if (oilTex.a < 0.05) {
        discard;
    }

    float progress = burnData.r;
    vec2 origin = vec2(burnData.g, burnData.b);
    float seed = burnData.a;

    float d0 = length(origin - vec2(0.0, 0.0));
    float d1 = length(origin - vec2(1.0, 0.0));
    float d2 = length(origin - vec2(0.0, 1.0));
    float d3 = length(origin - vec2(1.0, 1.0));
    float maxDist = max(max(d0, d1), max(d2, d3));

    float dist = length(pixelUv - origin) / max(maxDist, 0.001);

    float frame = floor(GameTime * 14400.0);
    float pxStatic = hash21(px + vec2(seed * 73.1, seed * 41.7));
    float pxFlicker = hash21(px + vec2(frame * 13.7, seed * 59.3));
    float clump = valueNoise(pixelUv * 3.5 + vec2(seed * 23.0, seed * 11.0));

    float field = dist * 0.65 + clump * 0.22 + pxStatic * 0.22;
    float front = progress * 1.42 - 0.16;
    float delta = field - front;

    float jittered = delta + (pxFlicker - 0.5) * 0.16;

    if (delta < -0.18 || (delta < -0.06 && pxStatic < 0.62)) {
        discard;
    }

    vec3 baseOil = oilTex.rgb * lightColor.rgb;
    float shade = 0.88 + pxStatic * 0.20;
    float alpha = oilTex.a;
    vec3 finalRgb = baseOil;

    if (delta < -0.02) {
        finalRgb = (pxFlicker > 0.55 ? vec3(0.84, 0.24, 0.06) : vec3(0.54, 0.10, 0.03)) * shade;
        alpha = 0.92;
    } else if (jittered < 0.07) {
        if (pxFlicker > 0.52) {
            finalRgb = vec3(1.0, 0.94, 0.58);
        } else if (pxFlicker > 0.20) {
            finalRgb = vec3(1.0, 0.72, 0.18);
        } else {
            finalRgb = vec3(0.95, 0.42, 0.06);
        }
        alpha = 1.0;
    } else if (jittered < 0.16) {
        if (pxFlicker > 0.72) {
            finalRgb = vec3(1.0, 0.76, 0.22);
        } else if (pxFlicker > 0.28) {
            finalRgb = vec3(0.92, 0.38, 0.06) * shade;
        } else {
            finalRgb = vec3(0.68, 0.14, 0.04) * shade;
        }
        alpha = 0.98;
    } else if (jittered < 0.24) {
        if (pxStatic > 0.48) {
            finalRgb = mix(baseOil, vec3(0.58, 0.14, 0.04) * shade, 0.78);
        } else {
            finalRgb = baseOil * 0.65;
        }
    }

    vec4 color = vec4(finalRgb, alpha) * ColorModulator;

    float fogFactor = FogEnd > FogStart
        ? clamp((vertexDistance - FogStart) / (FogEnd - FogStart), 0.0, 1.0)
        : 0.0;
    fragColor = vec4(mix(color.rgb, FogColor.rgb, fogFactor * FogColor.a), color.a);
}
