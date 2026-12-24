package com.remontyash.relay.ui.components

/**
 * AGSL shaders ported from astat-liquid-poc (SkSL -> Android API 33+ RuntimeShader).
 *
 * Key Android adaptation:
 * - RenderEffect.createRuntimeShaderEffect(shader, "uInput") exposes ONE input shader directly
 *   (no multi-input ImageFilter DAG like Skiko).
 * - Fluted glass cards sample `sourceLayer` directly with an inline lightweight 3-tap blur strictly
 *   inside the chamfer band (zero CPU readbacks!).
 * - Crystal switches, node pill, and ConnectOrb sample the shared cascaded `blurredDeepLayer`.
 * - All pow() bases are clamped >= 1e-4 to prevent Adreno/Mali NaN artifacts.
 * - All outputs strictly obey premultiplied alpha (rgb <= a).
 */
object OpticalShaders {
    const val BACKDROP_SCULPTURE_V2_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uConnected;
uniform float uConnecting;
uniform float uDark;
uniform float uIntensity;
uniform float uShapeSeed;
uniform float2 uRippleOrigin;
uniform float uRippleProg;
uniform float3 uBase;
uniform float3 uCore;
uniform float3 uMid;
uniform float3 uCrown;
uniform float3 uBloom;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float3 evalArc(float2 p, float2 center, float2 axisScale, float rot, float majorR, float tubeW) {
    float c = cos(rot);
    float s = sin(rot);
    float2 q = p - center;
    float2 r = float2(c * q.x - s * q.y, s * q.x + c * q.y) * axisScale;
    float distCenter = length(r);
    float dRing = abs(distCenter - majorR) - tubeW;
    float crossTube = (distCenter - majorR) / max(tubeW, 0.0001);
    float ang = atan(r.y, r.x);
    return float3(dRing, crossTube, ang);
}

float3 shadeTube(
    float3 arc,
    float3 cPrim,
    float3 cSec,
    float3 cHi,
    float3 Lkey,
    float3 Lrim,
    float phase,
    float sharpness,
    float isDark
) {
    float d = arc.x;
    float ct = clamp(arc.y, -1.0, 1.0);
    float ang = arc.z;
    if (d > 0.24) return float3(0.0);

    float z = sqrt(max(1.0 - ct * ct, 0.01));
    float twist = sin(ang * 2.0 + phase) * 0.45;
    float2 tanDir = float2(cos(ang), sin(ang));
    float3 N = normalize(float3(tanDir * ct + float2(-tanDir.y, tanDir.x) * twist * 0.25, z));
    float3 V = float3(0.0, 0.0, 1.0);

    float coreBand = 1.0 - smoothstep(-0.009, 0.009, d);
    float softHalo = exp(-max(d, 0.0) * 14.5) * (isDark > 0.5 ? 0.30 : 0.20);
    float diffKey = pow(max(clamp(dot(N, Lkey) * 0.55 + 0.45, 0.0, 1.0), 0.0001), 1.35);
    float rim = pow(max(clamp(1.0 - abs(dot(N, V)), 0.0, 1.0), 0.0001), 2.2);
    float specKey = pow(max(clamp(dot(reflect(-Lkey, N), V), 0.0, 1.0), 0.0001), sharpness);
    float specRim = pow(max(clamp(dot(reflect(-Lrim, N), V), 0.0, 1.0), 0.0001), sharpness * 0.65);

    float colorFlow = 0.5 + 0.5 * sin(ang * 1.6 + phase * 1.1);
    float3 albedo = mix(cPrim, cSec, smoothstep(0.15, 0.85, colorFlow));
    float ribMod = 0.72 + 0.28 * smoothstep(-0.2, 0.9, sin(ct * 6.2 + ang * 2.0 - phase * 0.8));

    float3 body = albedo * ((isDark > 0.5 ? 0.20 : 0.34) + (isDark > 0.5 ? 0.82 : 0.66) * diffKey) * ribMod;
    body += mix(cSec, cHi, 0.42) * rim * (isDark > 0.5 ? 0.56 : 0.40);
    body += cHi * (specKey * (isDark > 0.5 ? 0.58 : 0.52) + specRim * (isDark > 0.5 ? 0.24 : 0.22));
    float threadT = (ct + 0.32 - 0.14 * sin(ang + phase)) / 0.15;
    float thread = exp(-(threadT * threadT));
    body += mix(cSec, cHi, 0.65) * thread * (isDark > 0.5 ? 0.30 : 0.24);

    return body * coreBand + albedo * softHalo * (0.45 + 0.35 * colorFlow);
}

float3 toVividPigment(float3 c, float satBoost, float valScale) {
    float luma = dot(c, float3(0.299, 0.587, 0.114));
    float3 chroma = c - float3(luma);
    float3 sat = clamp(float3(luma) + chroma * satBoost, 0.0, 1.0);
    return clamp(sat * valScale, 0.04, 0.96);
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0));
    float2 uv = fragCoord / res;
    float minDim = max(min(res.x, res.y), 1.0);
    float2 p = (fragCoord - res * 0.5) / minDim;
    float t = uTime;
    float connP = clamp(uConnecting, 0.0, 1.0);
    float connM = clamp(uConnected, 0.0, 1.0);
    float isDark = uDark;

    // Soft state tint (~0.35 emerald in Connected so chosen presets like Amber remain recognizable!)
    float3 cPrim = mix(uCore, uMid, isDark > 0.5 ? 0.55 : 0.30);
    float3 cSec = mix(uMid, uCrown, 0.45);
    float3 cHi = mix(uCrown, uBloom, 0.65);

    if (isDark > 0.5) {
        cPrim = mix(cPrim, float3(0.06, 0.26, 0.68), connP * 0.42);
        cSec  = mix(cSec,  float3(0.18, 0.48, 0.92), connP * 0.42);
        cHi   = mix(cHi,   float3(0.76, 0.87, 0.99), connP * 0.30);
        cPrim = mix(cPrim, float3(0.06, 0.40, 0.33), connM * 0.35);
        cSec  = mix(cSec,  float3(0.14, 0.64, 0.50), connM * 0.35);
        cHi   = mix(cHi,   float3(0.74, 0.94, 0.87), connM * 0.25);
    } else {
        // Architectural studio pigments for Light Mode so fluted glass refracts vivid 3D form (zero snow!)
        cPrim = toVividPigment(uMid, 2.75, 0.62);
        cSec  = toVividPigment(uCore, 2.35, 0.72);
        cHi   = mix(toVividPigment(uCrown, 1.45, 0.94), float3(1.0), 0.38);
        cPrim = mix(cPrim, float3(0.10, 0.38, 0.86), connP * 0.42);
        cSec  = mix(cSec,  float3(0.24, 0.58, 0.96), connP * 0.38);
        cPrim = mix(cPrim, float3(0.06, 0.54, 0.42), connM * 0.35);
        cSec  = mix(cSec,  float3(0.16, 0.70, 0.56), connM * 0.35);
    }

    float amp = clamp(uIntensity, 0.35, 1.35) * (0.76 + 0.05 * connM + 0.05 * connP);

    float radial = length(p * float2(0.78, 0.92));
    float3 col = isDark > 0.5
        ? mix(uBase * 1.28, uBase * 0.76, smoothstep(0.0, 1.05, radial))
        : mix(uBase * float3(0.95, 0.96, 0.985), uBase * float3(0.84, 0.87, 0.915), smoothstep(0.0, 1.15, radial));

    float3 Lkey = normalize(float3(0.58 + sin(t * 0.16) * 0.15, -0.54, 0.62));
    float3 Lrim = normalize(float3(-0.72, 0.52, 0.46));

    // Calm meditative phases (~2.5-3x slower in Connecting!)
    float3 arcMain = evalArc(
        p,
        float2(-0.14 + sin(t * 0.14 + uShapeSeed) * 0.05 + 0.03 * connM - 0.02 * connP, 0.04 + cos(t * 0.12) * 0.04 - 0.02 * connM),
        float2(0.84 + 0.04 * connM, 1.24 - 0.05 * connM),
        -0.46 + sin(t * 0.10 + uShapeSeed * 0.4) * 0.06 + 0.12 * connM - 0.08 * connP,
        0.52 + 0.02 * connM,
        0.095
    );
    float3 colMain = shadeTube(arcMain, cPrim, cSec, cHi, Lkey, Lrim, t * (0.14 + 0.06 * connP) + uShapeSeed, 24.0, isDark);

    float3 arcCross = evalArc(
        p,
        float2(0.28 + cos(t * 0.16 - uShapeSeed * 0.6) * 0.05 - 0.03 * connM, -0.10 + sin(t * 0.13 + uShapeSeed) * 0.04 + 0.03 * connP),
        float2(1.06, 0.78 + 0.04 * connP),
        0.58 + cos(t * 0.09) * 0.05 - 0.10 * connM + 0.08 * connP,
        0.44,
        0.068
    );
    float3 colCross = shadeTube(arcCross, mix(cPrim, cSec, 0.45), cHi * 0.92, cHi, Lrim, Lkey, -t * (0.16 + 0.07 * connP) + uShapeSeed * 1.3, 28.0, isDark);

    float3 arcThin = evalArc(
        p,
        float2(-0.02 + sin(t * 0.12) * 0.04, 0.02 + cos(t * 0.13) * 0.03),
        float2(0.95, 1.05),
        0.18,
        0.64,
        0.012
    );
    float thinT = max(arcThin.x, 0.0) / 0.016;
    float thinLine = exp(-(thinT * thinT));
    float3 colThin = mix(cSec, cHi, 0.58) * thinLine * (0.28 + 0.16 * sin(arcThin.z * 2.0 + t * 0.35));

    // Sculpted floating sphere behind hero zone
    float2 sphC = float2(-0.34 + sin(t * 0.15 + uShapeSeed) * 0.06, -0.24 + cos(t * 0.12) * 0.04);
    float sphR = 0.20;
    float dSph = length(p - sphC) - sphR;
    float3 colSph = float3(0.0);
    if (dSph < 0.18) {
        float sphMask = 1.0 - smoothstep(-0.005, 0.005, dSph);
        float2 sp = (p - sphC) / sphR;
        float sz = sqrt(max(1.0 - dot(sp, sp), 0.0));
        float3 Ns = normalize(float3(sp, sz));
        float diffS = clamp(dot(Ns, Lkey) * 0.62 + 0.28, 0.0, 1.0);
        float fresS = pow(max(1.0 - sz, 0.0001), 2.8);
        float specS = pow(max(clamp(dot(reflect(-Lkey, Ns), float3(0.0, 0.0, 1.0)), 0.0, 1.0), 0.0001), 32.0);
        float3 sBody = mix(cPrim * 0.65, cSec, smoothstep(-0.6, 0.7, sp.x - sp.y)) * ((isDark > 0.5 ? 0.28 : 0.58) + 0.72 * diffS);
        sBody += cHi * (specS * (isDark > 0.5 ? 0.55 : 0.28) + fresS * (isDark > 0.5 ? 0.44 : 0.22));
        colSph = sBody * sphMask + cPrim * exp(-max(dSph, 0.0) * 14.0) * (isDark > 0.5 ? 0.14 : 0.08);
    }

    // Secondary tilted sphere for tablet/landscape right column
    float2 sph2C = float2(0.56 + cos(t * 0.12) * 0.04, 0.26 + sin(t * 0.14) * 0.03);
    float sph2R = 0.16;
    float dSph2 = length(p - sph2C) - sph2R;
    float3 colSph2 = float3(0.0);
    if (dSph2 < 0.16) {
        float m2 = 1.0 - smoothstep(-0.005, 0.005, dSph2);
        float2 sp2 = (p - sph2C) / sph2R;
        float sz2 = sqrt(max(1.0 - dot(sp2, sp2), 0.0));
        float3 Ns2 = normalize(float3(sp2, sz2));
        float rim2 = pow(max(1.0 - sz2, 0.0001), 2.4);
        float spec2 = pow(max(clamp(dot(reflect(-Lrim, Ns2), float3(0.0, 0.0, 1.0)), 0.0, 1.0), 0.0001), 24.0);
        colSph2 = (cPrim * 0.42 * clamp(dot(Ns2, Lrim) * 0.5 + 0.5, 0.0, 1.0) + cSec * rim2 * 0.56 + cHi * spec2 * 0.48) * m2;
    }

    float3 figure = colSph + colSph2 + colCross * 0.90 + colMain + colThin;

    // Slow meditative traveling wave during Connecting (t * 1.5!)
    if (connP > 0.01) {
        float pBandT = abs(arcMain.x) / 0.036;
        float pBand = exp(-(pBandT * pBandT)) * (0.5 + 0.5 * sin(arcMain.z * 3.0 - t * 1.5));
        figure += mix(cSec, float3(0.45, 0.80, 1.0), 0.45) * pBand * connP * 0.28;
    }

    if (isDark > 0.5) {
        col += figure * amp;
        col = col / (1.0 + col * 0.62);
    } else {
        // Soft studio ambient occlusion cast shadow under the 3D arcs & sphere
        float shMain = exp(-max(arcMain.x + 0.02, 0.0) * 14.0) * smoothstep(-0.08, 0.16, length(p - float2(-0.14, 0.04)));
        float shSph = exp(-max(dSph, 0.0) * 11.0);
        float shCross = exp(-max(arcCross.x + 0.015, 0.0) * 16.0);
        float ao = clamp((shMain * 0.11 + shCross * 0.08 + shSph * 0.14) * amp, 0.0, 0.24);
        col *= (1.0 - ao * float3(0.92, 0.88, 0.82));

        float mainCov = 1.0 - smoothstep(-0.008, 0.012, arcMain.x);
        float crossCov = 1.0 - smoothstep(-0.008, 0.012, arcCross.x);
        float sphCov = 1.0 - smoothstep(-0.006, 0.008, dSph);
        float sph2Cov = 1.0 - smoothstep(-0.006, 0.008, dSph2);
        float thinCov = thinLine * 0.65;
        float solidMask = clamp(max(max(mainCov, crossCov * 0.92), max(sphCov, sph2Cov * 0.90)) + thinCov, 0.0, 1.0);
        float haloMask = clamp(length(figure) * 0.30 * amp, 0.0, 0.32);
        float3 figTone = figure / (1.0 + figure * 0.26);
        col = mix(col, mix(col, figTone, 0.56), haloMask);
        col = mix(col, clamp(figTone, 0.0, 1.0), solidMask * clamp(0.76 * amp + 0.14, 0.52, 0.90));
    }

    // Soft velvet ripple wash on connect
    if (uRippleProg > 0.002 && uRippleProg < 0.998) {
        float2 diff = (fragCoord - uRippleOrigin) / minDim;
        float dist = length(diff);
        float maxRad = length(res / minDim) * 0.95;
        float rad = pow(max(uRippleProg, 0.0001), 0.72) * maxRad * 0.76;
        float fade = smoothstep(0.0, 0.16, uRippleProg) * pow(max(1.0 - uRippleProg, 0.0001), 1.5);
        float washT = (dist - rad) / 0.26;
        float wash = exp(-(washT * washT)) * fade;
        col = mix(col, cHi, wash * (isDark > 0.5 ? 0.08 : 0.05));
    }

    float dither = (hash12(fragCoord) + hash12(fragCoord + float2(17.3, 31.7)) - 1.0) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);
    return half4(half3(col), half(1.0));
}
"""

    const val FLUTED_GLASS_AGSL = """
uniform shader uInput;
uniform float2 uRes;
uniform float uRadius;
uniform float uScale;
uniform float uPitchDp;
uniform float uFluteStrength;
uniform float uDispersion; // 1.0 = HIGH (R/G/B edge fringe), 0.0 = BALANCED (1-tap fast)
uniform float uDark;
uniform float uTintOpacity; // 0.27-0.32 dark quartz absorption
uniform float2 uLightDir;
uniform float uAccentMix;
uniform float3 uAccent;

float smax(float a, float b, float k) {
    if (k <= 0.001) return max(a, b);
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(a, b, h) + k * h * (1.0 - h);
}

float sdSmoothBox(float2 p, float2 halfSize, float radius) {
    if (halfSize.x <= 1.0 || halfSize.y <= 1.0) return 100000.0;
    float r = clamp(radius, 0.0, min(halfSize.x, halfSize.y));
    float2 q = abs(p) - halfSize + r;
    float outside = length(max(q, float2(0.0)));
    float smoothK = max(r * 0.72, 12.0);
    float inside = min(smax(q.x, q.y, smoothK), 0.0);
    return outside + inside - r;
}

float bevelHeight(float d, float bevelW) {
    float x = max(-d / max(bevelW, 1.0), 0.0);
    float smoothExp = 1.0 - exp(-x * 2.15);
    float rim = sqrt(max(1.0 - exp(-x * 3.85), 0.0));
    return mix(rim, smoothExp, 0.62);
}

float3 sampleClamped(float2 coord) {
    float2 c = clamp(coord, float2(1.0), max(uRes - float2(1.0), float2(1.0)));
    return float3(uInput.eval(c).rgb);
}

half4 main(float2 fragCoord) {
    float2 halfSize = uRes * 0.5;
    float2 p = fragCoord - halfSize;
    float d = sdSmoothBox(p, halfSize, uRadius);
    if (d > 1.5) return half4(0.0);

    float s = max(uScale, 1.0);
    float bevelW = clamp(min(halfSize.x, halfSize.y) * 0.24, 16.0 * s, 32.0 * s);
    float eps = 3.0 * s;

    float hL = bevelHeight(sdSmoothBox(p - float2(eps, 0.0), halfSize, uRadius), bevelW);
    float hR = bevelHeight(sdSmoothBox(p + float2(eps, 0.0), halfSize, uRadius), bevelW);
    float hU = bevelHeight(sdSmoothBox(p - float2(0.0, eps), halfSize, uRadius), bevelW);
    float hD = bevelHeight(sdSmoothBox(p + float2(0.0, eps), halfSize, uRadius), bevelW);

    float2 bevelGrad = float2(hL - hR, hU - hD) * (1.8 / eps) * (10.5 * s);
    float bgLen = length(bevelGrad);
    if (bgLen > 0.88) bevelGrad *= (0.88 / bgLen);
    float2 outDir = normalize(bevelGrad * -1.0 + float2(0.0001, -0.0001));

    float xIn = max(-d / bevelW, 0.0);
    float bevelBand = exp(-xIn * 2.35);

    // Broad cylindrical optical glass bars (24-29dp!)
    float fluteAmt = clamp(uFluteStrength, 0.0, 1.0);
    float pitch = max(uPitchDp * s, 14.0);
    float cellU = fract(fragCoord.x / pitch) - 0.5;
    float cylX = cellU * 2.0;
    float cylZ = sqrt(max(1.0 - cylX * cylX * 0.86, 0.10));
    float reedFade = smoothstep(0.0, 8.0 * s, -d);

    float lensCurve = 0.64 * sin(cellU * 3.14159265) + 0.36 * cylX * cylX * cylX;
    float bendX = lensCurve * 36.0 * s * fluteAmt * reedFade;
    float bendY = -cylX * cylX * 6.0 * s * fluteAmt * reedFade;
    float2 sampleBase = fragCoord + float2(bendX, bendY) + bevelGrad * (22.0 * bevelBand * s);

    float3 refracted;
    if (uDispersion > 0.5) {
        float edgeFactor = clamp(0.28 + 0.72 * cylX * cylX + 0.60 * bevelBand, 0.0, 1.25);
        float dispPx = 4.6 * s * fluteAmt * reedFade * edgeFactor + 4.2 * bevelBand * s;
        float rCh = sampleClamped(sampleBase + float2(dispPx, 0.0) - outDir * (2.6 * bevelBand * s)).r;
        float gCh = sampleClamped(sampleBase).g;
        float bCh = sampleClamped(sampleBase - float2(dispPx, 0.0) + outDir * (3.0 * bevelBand * s)).b;
        refracted = float3(rCh, gCh, bCh);
        // Inline lightweight 3-tap blur strictly inside edge bevel (no extra full-screen texture needed!)
        if (bevelBand > 0.18) {
            float3 soft = (sampleClamped(sampleBase + float2(2.4 * s, 0.0)) +
                sampleClamped(sampleBase - float2(2.4 * s, 0.0)) +
                sampleClamped(sampleBase + float2(0.0, 2.4 * s))) * 0.3333;
            refracted = mix(refracted, soft, bevelBand * 0.36);
        }
    } else {
        refracted = sampleClamped(sampleBase);
    }

    float3 tintBase = uDark > 0.5 ? float3(0.012, 0.016, 0.024) : float3(0.96, 0.975, 0.995);
    float tint = uDark > 0.5 ? clamp(uTintOpacity, 0.16, 0.44) : clamp(uTintOpacity, 0.10, 0.32);
    float3 glassCol = refracted * (1.0 - tint) + tintBase * tint;

    // Gentle caustic focus & crisp narrow specular ridge (zero dark cardboard stripes & zero white snow!)
    float lensFocus = pow(max(1.0 - abs(cylX - 0.08), 0.0001), 2.2) * reedFade * fluteAmt;
    glassCol *= (1.0 + (uDark > 0.5 ? 0.12 : 0.04) * lensFocus);

    float tightRidge = pow(max(1.0 - abs(cylX + 0.36) * 2.1, 0.0001), 8.0) * reedFade * fluteAmt;
    float broadSheen = pow(max(1.0 - abs(cylX + 0.18), 0.0001), 3.2) * reedFade * fluteAmt;
    float jointT = (0.5 - abs(cellU)) / 0.032;
    float jointCusp = exp(-(jointT * jointT)) * reedFade * fluteAmt;
    float tinyGroove = pow(max(abs(cylX), 0.0001), 8.0) * reedFade * fluteAmt;

    float3 lightCol = mix(float3(0.94, 0.97, 1.0), uAccent, 0.18 * uAccentMix);
    glassCol *= (1.0 - (uDark > 0.5 ? 0.055 : 0.075) * tinyGroove);
    if (uDark > 0.5) {
        glassCol += lightCol * (tightRidge * 0.11 + broadSheen * 0.020 + jointCusp * 0.068);
    } else {
        // Real architectural reed contrast on light studio glass (subtle slate edge + crisp specular glint)
        glassCol -= float3(0.055, 0.062, 0.078) * jointCusp * 0.72;
        glassCol += float3(1.0) * (tightRidge * 0.065 + broadSheen * 0.015);
    }

    float3 N = normalize(float3(bevelGrad + float2(cylX * 0.38 * fluteAmt * reedFade, 0.0), cylZ));
    float3 V = float3(0.0, 0.0, 1.0);
    float fresnel = 0.03 + 0.97 * pow(max(1.0 - clamp(dot(N, V), 0.0, 1.0), 0.0001), 3.6);
    float3 Ldir = normalize(float3(uLightDir.x, uLightDir.y, 0.85));
    float specTilt = pow(max(clamp(dot(N, normalize(Ldir + V)), 0.0, 1.0), 0.0001), 24.0);
    if (uDark > 0.5) {
        glassCol += lightCol * (specTilt * 0.065 + fresnel * 0.12 * bevelBand);
    } else {
        glassCol += float3(1.0) * (specTilt * 0.045 + fresnel * 0.05 * bevelBand);
    }

    float rimT = d / (1.05 * s);
    float razorRim = exp(-(rimT * rimT));
    float wrapTop = 0.5 + 0.5 * dot(outDir, normalize(float2(-0.35, -0.94)));
    float wrapBot = 0.5 + 0.5 * dot(outDir, normalize(float2(0.35, 0.94)));
    if (uDark > 0.5) {
        glassCol += lightCol * razorRim * (0.09 + 0.13 * wrapTop + 0.08 * wrapBot);
    } else {
        // Crisp cool-slate outer edge + delicate sunlit top glint so glass edges never disappear into light bg
        glassCol = mix(glassCol, float3(0.62, 0.67, 0.76), razorRim * (0.28 + 0.18 * wrapBot));
        glassCol += float3(1.0) * razorRim * 0.10 * wrapTop;
    }

    float cov = 1.0 - smoothstep(-0.85, 0.85, d);
    float3 outRgb = clamp(glassCol, 0.0, 1.0) * cov;
    return half4(half3(outRgb), half(cov));
}
"""

    const val CRYSTAL_LENS_AGSL = """
uniform shader uInput;
uniform float2 uRes;
uniform float uScale;
uniform float uIsOrb; // 1.0 = circular ConnectOrb, 0.0 = stadium pill / switch
uniform float uDark;
uniform float uTime;
uniform float uConnectMix;
uniform float uConnectingPulse;
uniform float4 uThumb; // cx, cy, halfW, halfH in local px (halfW <= 1 -> no thumb)

float sdPill(float2 p, float2 halfSize) {
    float r = min(halfSize.x, halfSize.y);
    float2 q = abs(p) - halfSize + r;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float bevelHeight(float d, float bevelW) {
    float x = max(-d / max(bevelW, 1.0), 0.0);
    return mix(sqrt(max(1.0 - exp(-x * 3.8), 0.0)), 1.0 - exp(-x * 2.15), 0.62);
}

float3 sampleClamped(float2 coord) {
    float2 c = clamp(coord, float2(1.0), max(uRes - float2(1.0), float2(1.0)));
    return float3(uInput.eval(c).rgb);
}

half4 main(float2 fragCoord) {
    float2 halfSize = uRes * 0.5;
    float2 p = fragCoord - halfSize;
    float d = uIsOrb > 0.5
        ? (length(p) - min(halfSize.x, halfSize.y))
        : sdPill(p, halfSize);
    if (d > 1.5) return half4(0.0);

    float s = max(uScale, 1.0);
    float bevelW = uIsOrb > 0.5 ? min(halfSize.x, halfSize.y) * 0.68 : 15.0 * s;
    float eps = 2.6 * s;

    float dL = uIsOrb > 0.5 ? (length(p - float2(eps, 0.0)) - min(halfSize.x, halfSize.y)) : sdPill(p - float2(eps, 0.0), halfSize);
    float dR = uIsOrb > 0.5 ? (length(p + float2(eps, 0.0)) - min(halfSize.x, halfSize.y)) : sdPill(p + float2(eps, 0.0), halfSize);
    float dU = uIsOrb > 0.5 ? (length(p - float2(0.0, eps)) - min(halfSize.x, halfSize.y)) : sdPill(p - float2(0.0, eps), halfSize);
    float dD = uIsOrb > 0.5 ? (length(p + float2(0.0, eps)) - min(halfSize.x, halfSize.y)) : sdPill(p + float2(0.0, eps), halfSize);

    float hL = bevelHeight(dL, bevelW);
    float hR = bevelHeight(dR, bevelW);
    float hU = bevelHeight(dU, bevelW);
    float hD = bevelHeight(dD, bevelW);
    float2 grad = float2(hL - hR, hU - hD) * (1.42 / eps) * (uIsOrb > 0.5 ? 9.0 * s : 6.0 * s);
    float gLen = length(grad);
    if (gLen > 0.90) grad *= (0.90 / gLen);
    float2 outDir = normalize(float2(dR - dL, dD - dU) + float2(0.0001, -0.0001));

    float xIn = max(-d / max(bevelW, 1.0), 0.0);
    float bevelBand = exp(-xIn * 2.25);
    float dispPx = (uIsOrb > 0.5 ? 5.2 : 3.2) * s * bevelBand;

    float2 sampleBase = fragCoord + grad * (16.0 * bevelBand * s);
    float rCh = sampleClamped(sampleBase - outDir * dispPx).r;
    float gCh = sampleClamped(sampleBase).g;
    float bCh = sampleClamped(sampleBase + outDir * (dispPx * 1.1)).b;
    float3 refracted = float3(rCh, gCh, bCh);

    float smoke = uDark > 0.5
        ? (uIsOrb > 0.5 ? mix(0.42, 0.30, uConnectMix) : 0.56)
        : (uIsOrb > 0.5 ? 0.24 : 0.34);
    float3 tintCol = uDark > 0.5 ? float3(0.016, 0.020, 0.030) : float3(0.84, 0.875, 0.93);
    float3 col = refracted * (1.0 - smoke) + tintCol * smoke;

    float3 accent = mix(float3(0.86, 0.90, 0.98), float3(0.36, 0.72, 1.0), uConnectingPulse);
    accent = mix(accent, float3(0.26, 0.88, 0.72), uConnectMix);

    float3 N = normalize(float3(grad, 1.0));
    float fresnel = 0.03 + 0.97 * pow(max(1.0 - clamp(N.z, 0.0, 1.0), 0.0001), 3.8);
    float3 rimTint = mix(
        uDark > 0.5 ? float3(0.94, 0.96, 1.0) : float3(0.56, 0.62, 0.72),
        accent,
        clamp(uConnectMix * 0.35 + uConnectingPulse * 0.35, 0.0, 0.45)
    );
    col += (uDark > 0.5 ? rimTint : float3(1.0)) * fresnel * (uDark > 0.5 ? 0.14 : 0.08) * bevelBand;

    float rimT = d / (1.05 * s);
    float razorRim = exp(-(rimT * rimT));
    float wrapTop = 0.5 + 0.5 * dot(outDir, normalize(float2(-0.35, -0.94)));
    float wrapBot = 0.5 + 0.5 * dot(outDir, normalize(float2(0.35, 0.94)));
    if (uDark > 0.5) {
        col += rimTint * razorRim * (0.08 + 0.13 * wrapTop + 0.08 * wrapBot);
    } else {
        col = mix(col, rimTint, razorRim * (0.28 + 0.14 * wrapBot));
        col += float3(1.0) * razorRim * 0.14 * wrapTop;
    }

    // Optional lifted smooth thumb inside segmented switch track (zero flutes! shadow ONLY outside thumb!)
    if (uThumb.z > 1.0 && uThumb.w > 1.0 && d < 0.5) {
        float dK = sdPill(fragCoord - uThumb.xy, uThumb.zw);
        if (dK > 0.0 && dK < 8.0 * s) {
            float sh = 1.0 - smoothstep(0.0, 8.0 * s, dK);
            col *= (1.0 - (uDark > 0.5 ? 0.24 : 0.12) * sh);
        }
        if (dK < 1.2) {
            float3 thumbCol = uDark > 0.5
                ? (col * 1.20 + float3(0.055, 0.065, 0.088))
                : mix(col, float3(0.99, 0.995, 1.0), 0.86);
            float rimKT = dK / (0.95 * s);
            float rimK = exp(-(rimKT * rimKT));
            float2 dirK = normalize(fragCoord - uThumb.xy + float2(0.0001, -0.0001));
            float topK = 0.5 + 0.5 * dot(dirK, normalize(float2(-0.25, -0.97)));
            if (uDark > 0.5) {
                thumbCol += rimTint * rimK * (0.10 + 0.14 * topK);
            } else {
                thumbCol = mix(thumbCol, float3(0.68, 0.74, 0.83), rimK * 0.24);
                thumbCol += float3(1.0) * rimK * (0.10 + 0.10 * topK);
            }
            float covK = 1.0 - smoothstep(-0.75, 0.75, dK);
            col = mix(col, thumbCol, covK);
        }
    }

    // Slow meditative ConnectOrb inner iris ring (uTime * 1.25 -> ~2.9x slower!)
    if (uIsOrb > 0.5 && d < 0.0) {
        float innerR = abs(d + 9.0 * s);
        float irisT = innerR / (1.8 * s);
        float iris = exp(-(irisT * irisT));
        float ang = atan(p.y, p.x);
        float sweep = mix(1.0, 0.24 + 0.76 * pow(max(0.5 + 0.5 * cos(ang - uTime * 1.25), 0.0001), 2.5), uConnectingPulse);
        float irisStrength = (0.08 + 0.22 * uConnectMix + 0.24 * uConnectingPulse) * sweep;
        col += mix(float3(0.88, 0.92, 0.98), accent, clamp(uConnectMix + uConnectingPulse, 0.0, 1.0)) * iris * irisStrength;
    }

    float cov = 1.0 - smoothstep(-0.85, 0.85, d);
    float3 outRgb = clamp(col, 0.0, 1.0) * cov;
    return half4(half3(outRgb), half(cov));
}
"""
}
