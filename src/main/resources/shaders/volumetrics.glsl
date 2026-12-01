#version 430 core
#extension GL_ARB_bindless_texture : enable

in vec2 TexCoord;
out vec4 fragColor;

#define MAX_CASCADES 8
#define MAX_SHADOW_MAPS 64
#define MAX_VOL 12
#define LOCAL_STEPS 12

uniform int volCount;
uniform int volIndices[MAX_VOL];

layout(std140, binding = 0) uniform Camera {
    mat4 projection;
    mat4 view;
    mat4 invView;
    mat4 invProjection;
    vec3 cameraPos;
};

uniform sampler2D depthTex;
uniform sampler2DArrayShadow dlShadowMap;
uniform mat4 dlCascadeMatrices[MAX_CASCADES];
uniform float dlCascadeSplits[MAX_CASCADES];
uniform int dlCascadeCount;
uniform vec3 dlDirection;
uniform vec3 dlColor;
uniform float dlVolumetricScale;
uniform float airScatter, extinctionMul, airDensity, dlAnisotropy, plAnisotropy, slAnisotropy, maxDist, time;
uniform int steps;

struct Light {
    vec3 position;
    float range;
    vec3 color;
    float intensity;
    vec3 direction;
    float constant;
    float linear;
    float quadratic;
    float innerCutOff;
    float outerCutOff;
    float shadowNormalBias;
    int type;
    int hasCookie;
    int cookieSlot;
    int shadowSlot;
    float volumetricScale;
    mat4 lightSpaceMatrix;
};

uniform int lightCount;

layout(std430, binding = 2) readonly buffer LightBuffer {
    Light lights[];
};

uniform sampler2DShadow shadowTextures[MAX_SHADOW_MAPS];
uniform samplerCubeShadow shadowCubeTextures[MAX_SHADOW_MAPS];

float ign(vec2 p) {return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));}

float hg(float c, float g) {
    float g2 = g*g;
    return (1.0 - g2) / (12.5663706 * pow(1.0 + g2 - 2.0*g*c, 1.5));
}


float sampleCSM(vec3 wp, float viewDepth) {
    int c = dlCascadeCount - 1;
    for (int i = 0; i < dlCascadeCount; i++) {
        if (viewDepth < dlCascadeSplits[i]) { c = i; break; }
    }
    vec3 sc = (dlCascadeMatrices[c] * vec4(wp, 1.0)).xyz * 0.5 + 0.5;
    if (any(lessThan(sc.xy, vec2(0.0))) || any(greaterThan(sc.xy, vec2(1.0))) || sc.z > 1.0) return 1.0;
    return texture(dlShadowMap, vec4(sc.xy, float(c), sc.z));
}

float sampleSpotShadow(Light l, vec3 wp) {
    vec4 ls = l.lightSpaceMatrix * vec4(wp, 1.0);
    if (ls.w <= 0.0) return 0.0;
    vec3 sc = ls.xyz / ls.w * 0.5 + 0.5;
    if (any(lessThan(sc.xy, vec2(0.0))) || any(greaterThan(sc.xy, vec2(1.0))) || sc.z > 1.0) return 1.0;
    return texture(shadowTextures[l.shadowSlot], vec3(sc.xy, sc.z - 0.0005));
}

float samplePointShadow(Light l, vec3 wp) {
    vec3 fragToLight = wp - l.position;
    float n = 0.1;
    // bias in world units, since cube depth is nonlinear
    float z = max(max(abs(fragToLight.x), max(abs(fragToLight.y), abs(fragToLight.z))) - 0.15, n + 0.001);
    float ndc = (l.range + n) / (l.range - n) - (2.0 * l.range * n) / ((l.range - n) * z);
    return texture(shadowCubeTextures[l.shadowSlot], vec4(fragToLight, ndc * 0.5 + 0.5));
}

vec3 lightInscatter(int idx, vec3 wp, vec3 dirW) {
    Light l = lights[idx];
    vec3 toL = l.position - wp;
    float dist = length(toL);
    if (dist > l.range) return vec3(0.0);
    vec3 Ldir = toL / dist;

    float cone = 1.0;
    float lit = 1.0;
    float g = plAnisotropy;

    if (l.type == 1) {
        g = slAnisotropy;
        float theta = dot(Ldir, normalize(-l.direction));
        cone = clamp((theta - l.outerCutOff) / (l.innerCutOff - l.outerCutOff), 0.0, 1.0);
        if (cone <= 0.0) return vec3(0.0);
        if (l.shadowSlot >= 0) lit = sampleSpotShadow(l, wp);
    } else if (l.shadowSlot >= 0) {
        lit = samplePointShadow(l, wp);
    }

    float d = max(dist, 0.5);
    float att = 1.0 / (l.constant + l.linear * d + l.quadratic * d * d);
    float rf = clamp(1.0 - pow(dist / l.range, 4.0), 0.0, 1.0);
    rf *= rf;

    return l.color * l.intensity * l.volumetricScale * att * rf * cone * lit * hg(dot(dirW, Ldir), g);
}

void main() {
    vec3 toLight = -normalize(dlDirection);

    float depth = texelFetch(depthTex, ivec2(TexCoord * vec2(textureSize(depthTex, 0))), 0).r;
    vec4 p = invProjection * vec4(TexCoord*2.0-1.0, depth*2.0-1.0, 1.0);
    vec3 P = p.xyz / p.w;

    vec3 d = normalize(P);
    vec3 dirW = mat3(invView) * d;
    vec3 origin = invView[3].xyz;

    float L = (depth >= 1.0) ? maxDist : min(length(P), maxDist);
    L = min(L, dlCascadeSplits[dlCascadeCount - 1]);
    float stepLen = L / float(steps);
    float t = ign(gl_FragCoord.xy + 5.588238 * floor(time * 60.0)) * stepLen;
    int cnt = 0;
    int vIdx[MAX_VOL];
    float vT0[MAX_VOL];
    float vT1[MAX_VOL];
    for (int k = 0; k < volCount; k++) {
        int idx = volIndices[k];
        vec3 oc = origin - lights[idx].position;
        float r = lights[idx].range;
        float b = dot(oc, dirW);
        float h = b * b - (dot(oc, oc) - r * r);
        if (h < 0.0) continue;
        h = sqrt(h);
        float t0 = max(-b - h, 0.0);
        float t1 = min(-b + h, L);
        if (t0 >= t1) continue;
        vIdx[cnt] = idx; vT0[cnt] = t0; vT1[cnt] = t1; cnt++;
    }

    float dlPhase = hg(dot(dirW, toLight), dlAnisotropy);
    float stepT = exp(-airDensity * stepLen);
    float stepTe = exp(-airDensity * extinctionMul * stepLen);

    vec3 scatter = vec3(0.0);
    float T = 1.0;
    float jitter = ign(gl_FragCoord.yx + 11.0);
    for (int i = 0; i < steps; i++, t += stepLen) {
        vec3 wp = origin + dirW * t;
        float lit = sampleCSM(wp, -d.z * t);
        vec3 inS = lit * dlColor * dlPhase * dlVolumetricScale;
        scatter += T * inS * airScatter * (1.0 - stepT);
        T *= stepTe;
    }

    for (int j = 0; j < cnt; j++) {
        float sl = (vT1[j] - vT0[j]) / float(LOCAL_STEPS);
        float tt = vT0[j] + jitter * sl;
        float seg = 1.0 - exp(-airDensity * sl);
        vec3 acc = vec3(0.0);
        for (int s = 0; s < LOCAL_STEPS; s++, tt += sl) {
            acc += exp(-airDensity * extinctionMul * tt)
            * lightInscatter(vIdx[j], origin + dirW * tt, dirW);
        }
        scatter += acc * seg * airScatter;
    }
    fragColor = vec4(scatter, T);
}