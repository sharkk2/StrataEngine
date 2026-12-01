#version 430 core

uniform sampler2D sceneColor;
uniform sampler2D gPosition;
uniform sampler2D normalTex;
uniform sampler2D materialTex;
uniform sampler2D albedoTex;

layout(std140, binding = 0) uniform Camera {
    mat4 projection;
    mat4 view;
    mat4 inverseView;
    mat4 inverseProj;
    vec3 cameraPos;
};

uniform float maxDistance = 30.0;  // max ray length, view-space units
uniform float stride = 2.0;   // pixels between samples (1 = every pixel, most accurate)
uniform int maxSteps = 64;    // hard cap on march iterations
uniform int binarySteps = 6;     // refinement iterations after a hit
uniform float thickness = 0.25;  // how thick a surface is assumed to be, view-space units (NOT relative to depth anymore)
uniform float maxRoughness = 0.6;
uniform float maxMip = 6.0;

in vec2 TexCoord;
out vec4 fragColor;

const float BLUR_SCALE = 1.0;
const float REFLECTION_CLAMP = 4.0;     // clamps fireflies from very bright pixels
const float RAY_NEAR_Z = -0.1;    // rays are cut here so they never reach w = 0
const float ROUGH_STRIDE_BOOST = 1.0;     // roughest pixels use (1 + this) * stride, blur hides the coarser trace
const float NO_SURFACE_Z = -1.0e10; // "infinitely far", used for empty/sky pixels
const float EDGE_FADE = 0.05;    // fade width near the screen border (in uv)

/* how it works:
  for each pixel on the screen: read the gPosition, normal and material,
  if there is nothing at that pixel, skip it, if its very rough (more than maxRoughness) skip it as well.

  the positions are all in view space, where the camera is at the center so the direction from the camera to it is just the normalized position.
  since my bumass has the gNormals in world-space for some reason, we convert it back to viewSpace and reflect the direction along it

  if the resulted reflection (R) is pointed almost straight back at us, we skip that pixel (the ones close to that get faded later).
  our ray length will be max distance *we clip it so it stays infront of the cam. that's (L)
  we have our starting position (the viewspace pos of the pixel, pushed a tiny lil bit off the surface along its normal so we dont hit ourselves, similar to the shadow bias thingie)
  and we deduce our end position by adding (R) multiplied by (L) to the start position.

  now we have a 3D start pos and end pos, convert them back to screen space and now we have a 2D start point (S) and end point (E) for our ray!
  we cut that line where it leaves the screen, theres no point marching offscreen.

  the line can be verical, horizontal, diagonal whatever, so we pick the longer axis and walk along it by (stride) pixels per step,
  the other axis just follows the slope. this is a DDA, it touches every pixel the line crosses exactly once, no gaps and no pixel sampled twice
  we have to do this otherwise we have a problem, for example; take a line that moves 200 pixels in x and 50 in y.
  stepping 1 in x moves y by 0.25, so no pixel is skipped, stepping along y instead would move x by 4 pixels per step and skip three pixels each time
  because we step the longer axis, the other axis moves at most 1 pixel per step

  the amount of steps is the line's length in pixels over the stride, capped by maxSteps. if the line is too long for maxSteps
  we stretch the stride a bit instead of chopping the ray short

  the ray's depth can't be interpolated linearly on screen coz of the perspective, but 1/w and (pos/w) CAN be, so we step those (k and Q.z) and divide them (Q.z / k) to get
  the correct view depth of the ray (Z*) at any step for free.

  now let's start marching! for each step:
    get the current depth of our ray (rZ0), and its depth at the end of this step (rZ1), thats our stretch that we are gonna work in [rZ0, rZ1]
    then we find the depth of the point in the middle of this stretch (surfaceZ) which is our surface depth that we are gonna test on
    if surfaceZ has nothing, the sceneZ() method returns a stupidly large number that will fail the later overlapping test.
    we treat surfaces as slabs, we dont know how far they extend so we make an educated guess using (sT) "which is the thickness but according to our current depth"
    (sT) is calculated with the depth (distance from cam) and how big a pixel is in the world at distance = 1 and the number of pixels per step. (gFootK below)
    now the surface is probably in this range [surfaceZ - sT, surfaceZ]
    then we check if our stretch [rZ0, rZ1] covers this range, if it does we have a "very likely" hit!

    but we still have a wide range, we need an exact point where the ray crossed the surface and surfaceZ was just the middle of our ray stretch and not where the ray actually hit.
    so we perform a binary search:
    we will keep cutting that range (binarySteps) times and each time our possible range gets tighter and tighter.
    the gap between the ray and the surface at the end must be between 0 and T, if not we kinda wasted all alot of performance on a stupid fake hit and we keep going.

  now after the raymarching, if we get a very likely hit after all of this,
  we compute how confident we are about it based on several factors, then we check that we use that confidence along with applying fresnel and roughness blurring
  then output the result
*/

vec2 gTexSize;
bool gPermute; // true when the line is more vertical than horizontal (x and y swapped while marching)
vec2 gP0, gdP; // screen position at s = 0 and its change per step
float gQz0, gdQz; // (view z / w) at s = 0 and its change per step
float gk0, gdk; // (1 / w) at s = 0 and its change per step
float gFootK; // view-space size of one stride at depth 1

// s is measured in strides from the ray start
float rayZ(float s) {
    return (gQz0 + gdQz * s) / (gk0 + gdk * s);
}

ivec2 rayPixel(float s) {
    vec2 p = gP0 + gdP * s;
    return clamp(ivec2(gPermute ? p.yx : p), ivec2(0), ivec2(gTexSize) - 1);
}

float sceneZ(ivec2 pix) {
    float z = texelFetch(gPosition, pix, 0).z;
    return z < 0.0 ? z : NO_SURFACE_Z;
}

// how thick we pretend the surface at view depth z is
float slab(float z) {
    return thickness + gFootK * (-z);
}

// view-space point -> homogeneous pixel coordinates (xy / w = pixel position)
vec4 toPixelH(vec3 viewPos) {
    vec4 c = projection * vec4(viewPos, 1.0);
    return vec4((c.xy + c.w) * 0.5 * gTexSize, c.z, c.w);
}

// cheap per-pixel noise in [0,1), breaks up the banding that a stride > 1 gives
float ign(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

// binary search between sLo (ray should be infront of the surface) and sHi (behind it)
// returns true if the result is a real hit
bool refineHit(float sLo, float sHi, vec3 rayDirWorld, out ivec2 pix, out float gap, out float slabT, out float facing) {
    for (int i = 0; i < binarySteps; ++i) {
        float sMid = 0.5 * (sLo + sHi);
        if (rayZ(sMid) < sceneZ(rayPixel(sMid))) sHi = sMid; else sLo = sMid;
    }

    pix = rayPixel(sHi);
    float surfZ = sceneZ(pix);
    slabT = slab(surfZ);
    gap = surfZ - rayZ(sHi); // > 0: ray is behind the surface
    vec3 hitN = texelFetch(normalTex, pix, 0).xyz;   // world space, like the rest of the gbuffer
    facing = -dot(hitN, rayDirWorld) * inversesqrt(max(dot(hitN, hitN), 1e-8));

    return gap >= 0.0 && gap <= slabT && facing > 0.0;
}

void main() {
    gTexSize = vec2(textureSize(gPosition, 0));
    ivec2 pix = clamp(ivec2(TexCoord * gTexSize), ivec2(0), ivec2(gTexSize) - 1);

    vec3 P = texelFetch(gPosition, pix, 0).xyz;
    vec3 rawN = texelFetch(normalTex,  pix, 0).xyz;
    if (dot(rawN, rawN) < 0.001 || P.z >= 0.0) {fragColor = vec4(0.0); return;}

    vec3 material = texelFetch(materialTex, pix, 0).rgb;
    float roughness = material.g;
    float metallic = material.b;
    if (roughness >= maxRoughness) { fragColor = vec4(0.0); return; }

    vec3 V = normalize(P); // camera -> surface
    vec3 N = normalize(mat3(view) * rawN);
    vec3 R = normalize(reflect(V, N));

    float toCamera = dot(-V, R); // 1 = pointing straight back at the camera
    if (toCamera > 0.95) { fragColor = vec4(0.0); return; }

    float pxScale = 2.0 / (projection[1][1] * gTexSize.y); // view-space size of one pixel at depth 1

    vec3 start = P + N * (2.0 * pxScale * (-P.z)); // ~2 pixels off the surface
    float rayLength = maxDistance;
    if (R.z > 0.0) rayLength = min(rayLength, (RAY_NEAR_Z - start.z) / R.z);
    if (start.z >= RAY_NEAR_Z || rayLength <= 0.0) { fragColor = vec4(0.0); return; }
    vec3 end = start + R * rayLength;

    vec4 H0 = toPixelH(start);
    vec4 H1 = toPixelH(end);
    float k0 = 1.0 / H0.w;
    float k1 = 1.0 / H1.w;
    vec3 Q0 = start * k0;
    vec3 Q1 = end * k1;
    vec2 S = H0.xy * k0;
    vec2 E = H1.xy * k1;
    vec2 delta = E - S;

    // how much of the line is on screen
    float tx = delta.x > 0.0 ? (gTexSize.x - S.x) / delta.x : delta.x < 0.0 ? -S.x / delta.x : 1e9;
    float ty = delta.y > 0.0 ? (gTexSize.y - S.y) / delta.y : delta.y < 0.0 ? -S.y / delta.y : 1e9;
    float tExit = clamp(min(tx, ty), 0.0, 1.0);

    // march along the longer axis
    gPermute = abs(delta.x) < abs(delta.y);
    if (gPermute) { S = S.yx; delta = delta.yx; }

    float lenPx = abs(delta.x) * tExit;
    if (lenPx < 2.0) { fragColor = vec4(0.0); return; }

    float jitter = ign(gl_FragCoord.xy);
    float strideEff = max(stride, 1.0) * (1.0 + ROUGH_STRIDE_BOOST * (roughness / maxRoughness));
    strideEff = max(strideEff, lenPx / float(maxSteps + 1));  // long line: stretch the stride instead of cutting the ray
    int steps = min(int(floor(lenPx / strideEff - jitter)), maxSteps);
    if (steps < 1) { fragColor = vec4(0.0); return; }

    float invdx = 1.0 / abs(delta.x);
    gP0 = S;
    gdP = vec2(sign(delta.x), delta.y * invdx) * strideEff;
    gQz0 = Q0.z;
    gdQz = (Q1.z - Q0.z) * invdx * strideEff;
    gk0 = k0;
    gdk = (k1 - k0) * invdx * strideEff;
    gFootK = strideEff * pxScale;

    vec3 rayDirWorld = normalize(mat3(inverseView) * R);

    bool hit = false;
    ivec2 hitPix = ivec2(0);
    float hitGap = 0.0, hitT = 1.0, hitFacing = 0.0;

    float zPrev = rayZ(jitter);   // ray depth at the start of the stretch
    for (int n = 1; n <= steps; ++n) {
        float sNext = float(n) + jitter; // end of the stretch
        float zNext = rayZ(sNext); // ray depth at the end of the stretch

        float surfZ = sceneZ(rayPixel(n - 0.5 + jitter)); // current scene depth at the middle of the ray stretch
        float T = slab(surfZ); // current thickness at this depth

        float zLo = min(zPrev, zNext); // the beginning of the stretch range
        float zHi = max(zPrev, zNext); // the end of the stretch range
        zPrev = zNext;

        // does the ray's depth range overlap the surface's [surfZ - T, surfZ]?
        if (zHi >= surfZ - T && zLo <= surfZ) {
            if (refineHit(sNext - 1.0, sNext, rayDirWorld, hitPix, hitGap, hitT, hitFacing)) {
                hit = true;
                break;
            }
        }
    }

    if (!hit) {fragColor = vec4(0.0); return;}

    vec3 hitPos = texelFetch(gPosition, hitPix, 0).xyz;
    float hitDist = length(hitPos - P);
    vec2 hitUV = (vec2(hitPix) + 0.5) / gTexSize;

    float confidence = 1.0 - smoothstep(0.5, 0.95, toCamera); // ray points at the camera
    confidence *= 1.0 - smoothstep(0.5, 1.0, hitDist / maxDistance); // long reflections fade
    confidence *= 1.0 - smoothstep(0.25 * hitT, hitT, hitGap); // far from the real surface / silhouette edge
    confidence *= smoothstep(0.0, 0.3, hitFacing); // hit surface barely faces the ray
    vec2 edge = min(hitUV, 1.0 - hitUV);
    confidence *= smoothstep(0.0, EDGE_FADE, min(edge.x, edge.y)); // near the screen border
    confidence *= 1.0 - smoothstep(0.5 * maxRoughness, maxRoughness, roughness);

    vec3 albedo = texelFetch(albedoTex, pix, 0).rgb;
    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    float cosTheta = clamp(dot(N, -V), 0.0, 1.0);
    vec3 F = F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(1.0 - cosTheta, 5.0);

    float pixelSize = pxScale * (-hitPos.z);
    float blurRadius = roughness * roughness * hitDist * BLUR_SCALE;
    float lod = clamp(log2(max(blurRadius / pixelSize, 1.0)), 0.0, maxMip);
    vec3 reflection = min(textureLod(sceneColor, hitUV, lod).rgb, vec3(REFLECTION_CLAMP));

    float strength = confidence * dot(F, vec3(1.0 / 3.0));
    fragColor = vec4(reflection * F * confidence, strength);
}
