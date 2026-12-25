package com.gugugaga.ds.glass

/*
 * Adapted from liquid_glass_widgets (MIT, Copyright (c) 2024-2026 Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets
 * @ v1.16.0, shaders/liquid_glass_render.frag (main(): the spherical-lens path), shaders/render.glsl (applyGlassColor, applySaturation,
 * getHighlightColor), shaders/liquid_glass_geometry_blended.frag (the bevel); see native/NOTICE. Rewritten for SkSL / AGSL.
 */

























const val LIQUID_GLASS_V4_SKSL: String = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float4 geo;
uniform float4 opt;
uniform float4 tint;
uniform float4 lit;
uniform float4 misc;
uniform float4 backer;

float sdBox(float2 p, float2 hb, float r) {
    float2 q = abs(p) - hb + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float2 outward(float2 p, float2 hb, float r) {
    float2 q = abs(p) - hb + r;
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    if (q.x > 0.0 && q.y > 0.0) return s * (q / max(length(q), 0.00001));
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

float3 tap(float2 local) {
    // inside the element box only: Kyant records the backdrop for the box (+ the blur padding), past it the layer is transparent
    float2 q = clamp(local, float2(0.5), size - float2(0.5));
    return float3(content.eval(q + offset).rgb);
}

float3 highlightColor(float3 bg) {
    // render.glsl getHighlightColor(bg, 1.0)
    float l = dot(bg, float3(0.2126, 0.7152, 0.0722));
    float mx = max(max(bg.r, bg.g), bg.b);
    float lf = l * 2.5; lf = lf / (1.0 + lf);
    float sf = mx * 2.5; sf = sf / (1.0 + sf);
    return mix(float3(1.0), bg / max(l, 0.001), lf * sf);
}

half4 main(float2 coord) {
    float2 local = coord - offset;
    float2 hb = size * 0.5;
    float2 p = local - hb;
    float r = min(geo.x, min(hb.x, hb.y));
    float T = max(geo.y, 0.5);
    float dpr = geo.z;

    // geometry (geometry_blended.frag): the normal leans out by c = (T - depth) / T, the height is the quarter circle
    float sd = sdBox(p, hb, r);
    float depth = max(-sd, 0.0);
    float c = clamp(1.0 - depth / T, 0.0, 1.0);
    float nz = sqrt(max(0.0, 1.0 - c * c));
    float height = depth >= T ? T : sqrt(max(0.0, T * T - (T - depth) * (T - depth)));
    float nh = height / T;
    float2 g = outward(p, hb, r);

    // spherical lens: refract((0,0,-1), N, 1/n) onto the plane height + 8T below, capped at half the smaller side
    float2 disp = float2(0.0);
    if (c > 0.0001) {
        float eta = 1.0 / max(opt.x, 0.001);
        float k = 1.0 - eta * eta * (1.0 - nz * nz);
        if (k > 0.0) {
            float coef = sqrt(k) - eta * nz;
            float rz = -eta - coef * nz;
            float len = (height + 8.0 * T) / max(0.001, abs(rz));
            disp = -g * (coef * c * len);
            float reach = length(disp);
            float maxReach = min(hb.x, hb.y);
            if (reach > maxReach) disp = disp * (maxReach / reach);
        }
    }

    // the refracted backdrop, red / blue split by the chromatic aberration
    float3 rc;
    if (opt.y < 0.01) {
        rc = tap(local + disp);
    } else {
        float ds = opt.y * 0.5;
        rc = float3(tap(local + disp * (1.0 + ds)).r, tap(local + disp).g, tap(local + disp * (1.0 - ds)).b);
    }
    float bl = dot(rc, float3(0.2126, 0.7152, 0.0722));

    // applyGlassColor (render.glsl, body mode adaptive): direct mix for an achromatic glass, luminosity mix for a coloured one
    float tl = dot(tint.rgb, float3(0.2126, 0.7152, 0.0722));
    float3 direct = mix(rc, tint.rgb, tint.a);
    float3 lumMix = mix(rc, clamp(tint.rgb + (bl - tl), 0.0, 1.0), tint.a);
    float chroma = max(max(tint.r, tint.g), tint.b) - min(min(tint.r, tint.g), tint.b);
    float3 col = mix(direct, lumMix, clamp(chroma * 8.0, 0.0, 1.0));

    // content-adaptive saturation, then the tint pull that follows it
    float adapt = mix(1.2, 0.8, bl);
    float lc = dot(col, float3(0.2126, 0.7152, 0.0722));
    col = clamp(float3(lc) + (col - float3(lc)) * (opt.z * adapt), 0.0, 1.0);
    col = mix(col, tint.rgb, tint.a * 0.12 * (adapt - 1.0));

    // our text-contrast backer (Panel / Pop only): dark theme darkens a bright backdrop, light theme lightens a dark one
    if (backer.w > 0.5) col = col * (1.0 - backer.x * smoothstep(backer.y, backer.z, bl));
    else if (backer.w < -0.5) col = mix(col, float3(1.0), backer.x * (1.0 - smoothstep(backer.y, backer.z, bl)));

    // the edge band: directional (main + 0.8 opposite) and ambient highlight toward the backdrop's highlight colour
    float tS = clamp(40.0 * (dpr / 3.0) / max(T, 1.0), 1.0, 4.0);
    float eF = 1.0 - smoothstep(0.0, mix(0.8, 0.5, 1.0 / tS), nh);
    if (eF > 0.01 && (lit.x > 0.0 || lit.y > 0.0)) {
        float along = dot(g, misc.xy);
        float tot = max(0.0, along) + max(0.0, -along) * 0.8;
        float raw = (tot * sqrt(tot) * lit.x * 3.0 + lit.y * 0.5) * eF * tS * 0.8;
        col = mix(col, highlightColor(rc), raw / (1.0 + raw));
    }

    // Fresnel rim
    col = clamp(col + float3((1.0 - nz) * eF * 0.12 * lit.z), 0.0, 1.0);

    float a = opt.w;
    return half4(half3(col * a), half(a));
}
"""
