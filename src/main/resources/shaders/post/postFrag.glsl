#version 430 core
out vec4 FragColor;
in vec2 TexCoord;

uniform sampler2D depthTexture;
uniform sampler2D screenTexture;
uniform sampler2D bloomTexture;
uniform sampler3D lutTexture;
uniform sampler2D lensDirtTexture;
uniform sampler2D gPosition;
uniform sampler2D volumetricTexture;
uniform float bloomStrength;

uniform float exposure;
uniform float saturation;
uniform float gamma;
uniform int useHDR;
uniform int applyACES;
uniform int gammaCorrect;
uniform int useColorGrading;
uniform int useBloom;
uniform int useVolumetrics;
uniform int useLensDirt;
uniform int AAMode;
uniform float lensDirtIntensity;
uniform float vignette;
uniform vec2 sunScreenPos;
uniform vec3 sunColor;


uniform float maxCocPixels = 4;
uniform float focusDist = 12;
uniform float focusRange = 3.0;
uniform float focusNearFalloff = 8.0;
uniform float focusFarFalloff = 40.0;
uniform int DoFEnabled;

const int SAMPLES = 48;
const float GOLDEN_ANGLE = 2.39996323;

float luminance(vec3 color) {return dot(color, vec3(0.299, 0.587, 0.114));}

vec3 FXAA(sampler2D tex, vec2 uv) {
    vec2 texel = 1.0 / vec2(textureSize(tex, 0));

    vec3 rgbNW = texture(tex, uv + vec2(-1.0, -1.0) * texel).rgb;
    vec3 rgbNE = texture(tex, uv + vec2(1.0, -1.0) * texel).rgb;
    vec3 rgbSW = texture(tex, uv + vec2(-1.0, 1.0) * texel).rgb;
    vec3 rgbSE = texture(tex, uv + vec2(1.0, 1.0) * texel).rgb;
    vec3 rgbM  = texture(tex, uv).rgb;

    float lumaNW = luminance(rgbNW);
    float lumaNE = luminance(rgbNE);
    float lumaSW = luminance(rgbSW);
    float lumaSE = luminance(rgbSE);
    float lumaM  = luminance(rgbM);

    float lumaMin = min(lumaM, min(min(lumaNW, lumaNE), min(lumaSW, lumaSE)));
    float lumaMax = max(lumaM, max(max(lumaNW, lumaNE), max(lumaSW, lumaSE)));

    if (lumaMax - lumaMin < max(0.0312, lumaMax * 0.125)) return rgbM;

    vec2 dir;
    dir.x = -((lumaNW + lumaNE) - (lumaSW + lumaSE));
    dir.y =  ((lumaNW + lumaSW) - (lumaNE + lumaSE));

    const float reduceMin = 1.0 / 128.0;
    const float reduceMul = 1.0 / 8.0;
    const float spanMax = 8.0;

    float dirReduce = max((lumaNW + lumaNE + lumaSW + lumaSE) * 0.25 * reduceMul, reduceMin);
    float rcpDirMin = 1.0 / (min(abs(dir.x), abs(dir.y)) + dirReduce);
    dir = clamp(dir * rcpDirMin, -spanMax, spanMax) * texel;

    vec3 rgbA = 0.5 * (
    texture(tex, uv + dir * (1.0 / 3.0 - 0.5)).rgb +
    texture(tex, uv + dir * (2.0 / 3.0 - 0.5)).rgb);
    vec3 rgbB = rgbA * 0.5 + 0.25 * (
    texture(tex, uv + dir * -0.5).rgb +
    texture(tex, uv + dir *  0.5).rgb);

    float lumaB = luminance(rgbB);
    return (lumaB < lumaMin || lumaB > lumaMax) ? rgbA : rgbB;
}

vec3 ACESFilm(vec3 x) {
    float a = 2.51f;
    float b = 0.03f;
    float c = 2.43f;
    float d = 0.59f;
    float e = 0.14f;
    return clamp((x*(a*x+b))/(x*(c*x+d)+e), 0.0, 1.0);
}

float dither(vec2 uv) {
    return fract(sin(dot(uv, vec2(12.9898, 78.233))) * 43758.5453);
}

float viewZ(ivec2 p) {
    return texelFetch(depthTexture, p, 0).r >= 1.0 ? 1e4 : -texelFetch(gPosition, p, 0).z;
}

vec4 upsampledVolumetric(vec2 uv) {
    ivec2 volSize  = textureSize(volumetricTexture, 0);
    ivec2 fullSize = textureSize(depthTexture, 0);
    float zRef = viewZ(ivec2(uv * vec2(fullSize)));

    vec2 pos = uv * vec2(volSize) - 0.5;
    ivec2 base = ivec2(floor(pos));
    vec2 f = fract(pos);

    vec4 sum = vec4(0.0);
    float wSum = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 o = ivec2(i & 1, i >> 1);
        ivec2 h = clamp(base + o, ivec2(0), volSize - 1);
        vec2 b = mix(1.0 - f, f, vec2(o));                       // bilinear weight
        // same full-res texel the volumetric pass fetched depth from
        float zN = viewZ(ivec2((vec2(h) + 0.5) / vec2(volSize) * vec2(fullSize)));
        float w = b.x * b.y / (0.05 + abs(zN - zRef));           // depth weight
        sum += texelFetch(volumetricTexture, h, 0) * w;
        wSum += w;
    }
    return sum / wSum;
}

vec3 bloomMix(vec3 clr) {
    vec3 blm = texture(bloomTexture, TexCoord).rgb;
    vec3 drt = texture(lensDirtTexture, vec2(TexCoord.x, 1.0f - TexCoord.y)).rgb * lensDirtIntensity;
    vec3 result = mix(clr, blm + blm*drt, vec3(bloomStrength));
    return result;
}

float getCoc(vec2 uv) {
    if (texture(depthTexture, uv).r >= 1.0) return maxCocPixels;

    // the falloff is added on top of the focus distance and range so it can feel weird a little, might fix that
    float d = -texture(gPosition, uv).z - focusDist;
    float t;
    if (d < 0.0) t = -smoothstep(focusRange, focusRange + focusNearFalloff, -d);
    else t = smoothstep(focusRange, focusRange + focusFarFalloff, d);
    return t * maxCocPixels;
}

vec3 applyDof(vec2 uv, vec3 center, float centerCoc) {
    vec2 texel = 1.0 / vec2(textureSize(screenTexture, 0));
    float centerRadius = abs(centerCoc);

    vec3 result = center;
    float totalWeight = 1.0;

    for (int i = 0; i < SAMPLES; i++) {
        float r = sqrt((float(i) + 0.5) / float(SAMPLES));
        float rot = dither(uv) * 6.28318;
        float a = float(i) * GOLDEN_ANGLE + rot;
        vec2 sampleUv = uv + vec2(cos(a), sin(a)) * r * centerRadius * texel;

        float sampleCoc = getCoc(sampleUv);
        float weight = clamp(abs(sampleCoc) - r * centerRadius + 0.5, 0.0, 1.0);

        result += texture(screenTexture, sampleUv).rgb * weight;
        totalWeight += weight;
    }
    return result / totalWeight;
}

void main() {
    vec3 color;
    switch (AAMode) {
        case 0: color = texture(screenTexture, TexCoord).rgb; break;
        case 1: color = FXAA(screenTexture, TexCoord); break;
        default: color = texture(screenTexture, TexCoord).rgb; break;
    }

    if (DoFEnabled == 1) {
        float coc = getCoc(TexCoord);
        float blurT = smoothstep(0.5, 2.0, abs(coc));
        if (blurT > 0.0) {
            color = mix(color, applyDof(TexCoord, color, coc), blurT);
        }
    }

    if (useVolumetrics == 1) {
        vec4 vol = upsampledVolumetric(TexCoord);   // rgb = scatter, a = transmittance
        color = color * vol.a + vol.rgb;
    }


    if (useBloom == 1) {
        if (useLensDirt == 1) color = bloomMix(color);
        else color += texture(bloomTexture, TexCoord).rgb * bloomStrength;
    }

    if (useHDR == 1) {
        color = color * exposure;
        if (applyACES == 1) color = ACESFilm(color * 0.6);
        else { color = color / (1.0 + color); }
        color = mix(vec3(luminance(color)), color, saturation);
    } else {
        color = clamp(color, 0.0, 1.0);
    }


    if (gammaCorrect == 1) color = pow(color, vec3(1.0 / gamma));
    if (useColorGrading == 1) {
        float lutSize = float(textureSize(lutTexture, 0).x);
        vec3 lutCoord = color * (lutSize - 1.0) / lutSize + 0.5 / lutSize;
        color = texture(lutTexture, lutCoord).rgb;
    }


    float dist = distance(TexCoord, vec2(0.5, 0.5));
    float vignette = smoothstep(0.9, 0.9 * vignette, dist);

    FragColor = vec4(color * vignette, 1.0);
}

