package dev.dimvlachos.lab.core.presentation.components.punchedcalendar

// The lamp behind the page. Noise is read through the one pixel gutter round it, as it can't
// repeat.
private const val Lamp =
    """
    uniform float4 uLamp;
    uniform float uHot;
    uniform float uDark;
    uniform shader uNoise;

    float noise(float2 texel) {
        return uNoise.eval(mod(texel, 256.0) + 1.0).r;
    }

    float3 lampAt(float2 s) {
        float2 d = ((s - uLamp.xy) / uLamp.zw - float2(0.5, 0.46)) * float2(1.2, 1.05);
        float g = exp(-dot(d, d) * 3.4);
        float3 dim = mix(
            mix(float3(0.880, 0.585, 0.335), float3(0.990, 0.850, 0.610), g),
            mix(float3(0.270, 0.140, 0.072), float3(0.740, 0.450, 0.200), g),
            uDark);
        float3 on = mix(
            mix(float3(1.0, 0.735, 0.34), float3(1.0, 0.945, 0.74), g),
            mix(float3(0.93, 0.56, 0.22), float3(1.0, 0.86, 0.56), g),
            uDark);
        return mix(dim, on, uHot) + (noise(s / 230.0 * 256.0) - 0.5) * mix(0.10, 0.05, uHot);
    }
    """

internal const val PaneShader =
    Lamp +
        """
    uniform float uLedge;
    uniform float3 uShade;
    uniform float3 uBack;

    half4 main(float2 s) {
        float2 c = uLamp.xy + uLamp.zw * 0.5;
        float2 q = abs(s - c) - uLamp.zw * 0.5 + 13.0;
        float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 13.0;
        float a = 1.0 - smoothstep(-0.6, 0.6, d);
        float3 col = lampAt(s);
        col *= 1.0 - 0.20 * smoothstep(-9.0, 0.0, d) * (1.0 - uHot * 0.6);
        float e = s.y - uShade.x;
        col *= 1.0 - uShade.y * smoothstep(-24.0, -4.0, e) * exp(-max(e, 0.0) / uShade.z)
            * step(abs(s.x - c.x), uLamp.z * 0.5 - 7.0);
        float l = smoothstep(uLedge - 1.0, uLedge + 1.0, s.y);
        float3 wood = mix(float3(0.72, 0.42, 0.20), float3(0.23, 0.13, 0.08), uDark);
        col = mix(col, wood * (1.15 - 0.5 * smoothstep(uLedge, uLedge + 7.0, s.y)), l * 0.75);
        col += float3(0.25, 0.16, 0.07) * exp(-abs(s.y - uLedge) * 1.4) * (1.0 - uDark * 0.6);
        float glow = exp(-max(d, 0.0) / 9.0) * (0.16 + 0.20 * uHot);
        float3 halo = mix(float3(1.0, 0.66, 0.28), float3(1.0, 0.55, 0.2), uDark);
        float al = a + glow * (1.0 - a) * mix(1.0, 0.55, uDark);
        // Laid over the background here: Android cuts a colour off at its alpha, and this light
        // is brighter than that.
        float3 lit = col * a + halo * glow * (1.0 - a) + uBack * (1.0 - al);
        return half4(clamp(lit, 0.0, 1.0), 1.0);
    }
    """

// One panel of the page, or its header, found by turning the pixel back into a place on the paper.
internal const val SheetShader =
    Lamp +
        """
    uniform float4 uPage;
    uniform float4 uCam;
    uniform float4 uAt;
    uniform float4 uLean;
    uniform float4 uSpan;
    uniform float uAngle;
    uniform float uHeader;
    uniform shader uInk;
    uniform float2 uInkAt;
    uniform float uPrintShown;
    uniform float3 uPaper;
    uniform float3 uPrint;
    uniform float3 uFaint;
    uniform float3 uRed;
    uniform float uPhi;
    uniform float uStacked;
    uniform float uCrease;
    uniform float uMarks[5];
    uniform float2 uOcc;
    uniform float4 uPress;
    uniform float2 uRub;
    uniform float4 uRing;
    uniform float3 uCells;
    uniform float4 uHole[7];

    half4 main(float2 s) {
        float px = uCam.w;
        float week = uPage.w;
        bool sheet = uHeader < 0.5;
        float fold = uSpan.z;
        float len = uSpan.w;
        float t = 0.0;
        float step_t = px / len;
        float depth = 0.0;
        float v = 0.0;
        float cover = 1.0;

        if (sheet) {
            float eye = uCam.z;
            float sy = s.y - uLean.z - uCam.y;
            float m = 4.0 * uLean.w * uLean.y / eye;
            float k = 4.0 * uLean.w * (sy * uLean.y / eye + uLean.x);
            float a = -k;
            float b = k + sy * uAt.w / eye - uAt.z;
            float c = sy * (1.0 + uAt.y / eye) - (uAt.x - uCam.y);
            float disc = b * b - 4.0 * a * c;
            if (disc < -0.00001 * b * b) return half4(0.0);
            // The root that subtracts nothing from its like, so a flat panel loses nothing.
            float sum = -b - (b < 0.0 ? -1.0 : 1.0) * sqrt(max(disc, 0.0));
            float best = 1000000.0;
            for (int i = 0; i < 2; i++) {
                float r = -100.0;
                if (i == 0) {
                    if (abs(sum) > 0.000001) r = 2.0 * c / sum;
                } else if (abs(a) > 0.000001) {
                    r = sum / (2.0 * a);
                }
                float slope = b + 2.0 * a * r;
                if (abs(slope) < 0.000001) slope = 0.000001;
                float rise = 1.0 + uAt.y / eye + (m + uAt.w / eye) * r - m * r * r;
                float rate = min(abs(rise / slope) * px, 0.25);
                // A little past the top edge, under the panel in front, so no light leaks there.
                if (r >= -1.3 * rate && r <= 1.0 + 0.5 * rate) {
                    float z = uAt.y + uAt.w * r + uLean.y * uLean.w * 4.0 * r * (1.0 - r);
                    if (z < best) {
                        best = z;
                        t = r;
                        step_t = rate;
                    }
                }
            }
            if (best > 999999.0) return half4(0.0);
            depth = best;
            v = mix(uSpan.x, uSpan.y, t) * week;
            cover = clamp((1.0 - t) / step_t + 0.5, 0.0, 1.0) * clamp(t / step_t + 1.3, 0.0, 1.0);
        } else {
            v = s.y - uPage.y;
            t = 1.0 + v / len;
            cover = clamp((1.0 - t) / step_t + 0.5, 0.0, 1.0) * clamp(t / step_t + 0.5, 0.0, 1.0);
        }

        float w = 1.0 + depth / uCam.z;
        float x = uCam.x + (s.x - uCam.x) * w - uPage.x;
        cover *= clamp(x / (w * px) + 0.5, 0.0, 1.0)
            * clamp((uPage.z - x) / (w * px) + 0.5, 0.0, 1.0);
        if (cover <= 0.0) return half4(0.0);
        float tall = len * step_t;

        float ang = sheet ? uAngle + uLean.w / len * 4.0 * (1.0 - 2.0 * t) : 0.0;
        float n1 = noise(float2(x, v) / 150.0 * 256.0);
        float n2 = noise(float2(x, v + 1.0) / 150.0 * 256.0);
        float n3 = noise((float2(x, v) / 61.0 + 0.4) * 256.0);
        float away = -cos(ang);
        float back = step(0.0, away);
        float2 nm = float2(sin(ang), away) * (back > 0.5 ? -1.0 : 1.0);
        float diff = max(0.0, -nm.x * 0.60 - nm.y * 0.80) / 0.80;
        float sh = mix(0.50, 1.0, min(diff, 1.0)) + max(0.0, diff - 1.0) * 0.32;
        sh += (n1 - n2) * 0.30 + (n3 - 0.5) * 0.035;
        float3 pap = uPaper * mix(float3(1.0), float3(0.955, 0.965, 0.985), back);

        float sp = sin(uPhi) * smoothstep(0.0, 0.3, uPhi);
        if (fold >= 0.0) {
            float dv = (mod(fold, 2.0) < 0.5 ? t : 1.0 - t) * len;
            sh *= 1.0 - 0.34 * sp * exp(-dv / (week * 0.30));
        }
        if (fold >= 1.0) {
            float g = s.y - uOcc.x;
            sh *= 1.0 - 0.46 * clamp(uOcc.y / 10.0, 0.0, 1.0)
                * exp(-max(g, 0.0) / (3.0 + uOcc.y * 0.30)) * step(-1.0, g);
            sh *= 1.0 - 0.07 * uStacked * fold;
        }
        float creases = 0.0;
        float ridges = 0.0;
        for (int i = 0; i < 5; i++) {
            float d = v - uMarks[i] * week;
            creases += exp(-d * d * 2.2);
            ridges += exp(-(d - 1.3) * (d - 1.3) * 1.6);
        }
        float dash = smoothstep(0.30, 0.36, abs(fract(x / 7.0) - 0.5));
        if (sheet) {
            sh *= 1.0 - creases * (0.10 * dash * (1.0 - uCrease) + 0.17 * uCrease)
                * (1.0 - uStacked);
        }
        sh += ridges * 0.06 * uCrease * (1.0 - uStacked);
        float e = (1.0 - t) * len;
        if (sheet) {
            sh += uStacked
                * (0.14 * exp(-e * e * 0.7) - 0.13 * exp(-(e - 2.6) * (e - 2.6) * 0.5));
        } else {
            sh *= 1.0 - 0.10 * sp * exp(-e / 6.0);
        }
        float2 pd = (s - uPress.xy) / uPress.z;
        if (sheet) sh *= 1.0 - uPress.w * 0.42 * exp(-dot(pd, pd) * 1.1);
        float lip = length(pd - float2(0.0, 0.25)) - 1.55;
        sh += uPress.w * 0.05 * exp(-lip * lip * 7.0);
        float rubbed = (s.x - uRub.x) / 26.0;
        if (sheet) sh += uRub.y * uStacked * 0.045 * exp(-rubbed * rubbed);

        float3 col = pap * sh;
        float3 lamp = lampAt(s);
        float thin = exp(-max(fold, 0.0) * uStacked * 2.0)
            * (1.0 - 0.75 * smoothstep(1.5, 2.9, uPhi));
        col += lamp * pap * mix(0.055, 0.11, uDark) * uHot * thin * (1.0 + (n1 - 0.5) * 2.2);

        float2 ink = float2(0.0);
        for (int i = 0; i < 4; i++) {
            float down = v + (float(i) - 1.5) * 0.25 * tall + uInkAt.y;
            ink += uInk.eval(float2(x, down) * uInkAt.x).rg;
        }
        ink *= 0.25;
        float inked = ink.r + ink.g;
        float3 tone = (uPrint * ink.r + uFaint * ink.g) / max(inked, 0.001);
        col = mix(col, tone * min(sh, 1.08),
            min(inked, 1.0) * uPrintShown * mix(1.0, 0.10, back));

        if (uRing.w > 0.003 && sheet && back < 0.5) {
            float2 d = float2(x - uRing.x, v - uRing.y);
            float an = mod(atan(d.y, d.x) + 2.5, 6.2832);
            float rr = length(d * float2(1.0, 1.1)) - uRing.z
                - 0.9 * sin(an * 2.0 + 0.6) - an * 0.22;
            float m = (1.0 - smoothstep(0.55, 1.25, abs(rr))) * step(an, uRing.w * 6.2832);
            col = mix(col, uRed * sh, m * 0.9);
        }

        float al = 1.0;
        if (sheet) {
            float cell = clamp(floor((x - 5.0) / uCells.x), 0.0, 6.0);
            float4 k = float4(0.0);
            for (int i = 0; i < 7; i++) {
                if (float(i) == cell) k = uHole[i];
            }
            if (k.y > 0.0) {
                float2 d = float2(x - 5.0 - (cell + 0.6) * uCells.x,
                    v - (uCells.z + k.x) * week);
                float radius = uCells.y * k.y + (n1 - 0.5) * 1.1;
                float l = length(d);
                float aa = max(max(w * px, tall), 0.35) * 0.75;
                float inside = 1.0 - smoothstep(radius - aa, radius + aa, l);
                float core = 1.0 - smoothstep(radius - 1.5 - aa, radius - 1.5 + aa, l);
                float3 cut = mix(float3(1.0, 0.80, 0.50), float3(1.0, 0.72, 0.38), uDark);
                float rim = (1.0 - smoothstep(radius, radius + 2.6, l)) * (1.0 - inside);
                col = mix(col, cut * mix(0.80, 1.0, uHot),
                    rim * 0.75 * (1.0 - k.z) * mix(0.5, 1.0, uHot));
                col *= 1.0 - 0.10 * (1.0 - smoothstep(radius + 2.0, radius + 4.5, l))
                    * (1.0 - inside) * (1.0 - k.z);
                float sd = (d.x * 0.4 + d.y * 0.9) / max(radius, 0.001);
                float3 plug = pap
                    * (sh * (1.0 + 0.05 * sd) + (noise((d.yx / 90.0 + k.y) * 256.0) - 0.5) * 0.10)
                    + lamp * 0.03 * uHot;
                float seam = inside * (1.0 - core) * k.w;
                float3 joint =
                    mix(col, mix(uPaper * 0.62, cut, 0.35 + 0.65 * uHot), 0.85);
                float3 filled = mix(mix(col, plug, k.w), joint, seam);
                col = mix(col, filled, inside * k.z);
                al = 1.0 - inside * (1.0 - k.z);
            }
        }
        al *= cover;
        // Android cuts a colour off at its alpha, so it is clipped before it is scaled.
        return half4(clamp(col, 0.0, 1.0) * al, al);
    }
    """

// Every lit hole's halo and the shaft of light falling from it.
internal const val GlowShader =
    """
    uniform float4 uLight[42];
    uniform float4 uBeam[42];
    uniform float uCount;
    uniform float uDark;
    uniform float uGain;
    uniform float uCalm;
    uniform float uLow;
    uniform float uOver;

    half4 main(float2 s) {
        float g = 0.0;
        float b = 0.0;
        float sh = 0.0;
        float ed = 0.0;
        for (int i = 0; i < 42; i++) {
            if (float(i) >= uCount) break;
            float4 q = uLight[i];
            float4 beam = uBeam[i];
            float2 d = s - q.xy;
            float r2 = dot(d, d) / (q.z * q.z);
            float along = dot(d, beam.xy);
            float across = d.x * beam.y - d.y * beam.x;
            float len = beam.z;
            float wide = q.z * (0.60 + 0.42 * max(along, 0.0) / len);
            // Past here neither the halo nor the shaft would show.
            if (r2 > 30.0
                && (along < -0.6 * q.z || across * across > 5.6 * wide * wide
                    || along > 3.3 * len)) continue;
            float power = q.w;
            float sq = max(0.16, (beam.w - 0.35) / 0.65);
            float rr = length(float2(d.x, d.y / sq)) / q.z;
            g += power * (exp(-r2 * 0.30) * 0.42 + 0.30 / (1.0 + r2 * 0.9) * exp(-r2 * 0.05));
            b += power * (1.0 - smoothstep(0.30, 1.02, rr));
            ed += power * smoothstep(0.80, 1.02, rr) * exp(-max(rr * rr - 1.0, 0.0) * 1.1);
            sh += power * smoothstep(-q.z * 0.6, q.z * 1.1, along)
                * exp(-max(along, 0.0) / len * 1.7) * exp(-across * across / (wide * wide))
                * beam.w;
        }
        g = 1.0 - exp(-g * uCalm);
        sh = (1.0 - exp(-sh * uGain)) * (1.0 - smoothstep(uLow - 12.0, uLow + 34.0, s.y));
        float3 c = mix(
            mix(float3(1.0, 0.735, 0.30), float3(0.96, 0.55, 0.13), clamp(ed, 0.0, 1.0)),
            float3(1.0, 0.60, 0.24),
            uDark);
        float3 bright = mix(float3(1.0, 0.955, 0.80), float3(1.0, 0.90, 0.68), uDark);
        float ga = clamp(
            g * mix(0.66, 0.60, uDark) + ed * mix(0.34, 0.0, uDark) + sh * mix(0.60, 0.46, uDark),
            0.0, 0.92);
        float ea = clamp(b * mix(0.80, 0.94, uDark), 0.0, 0.94);
        float dim = mix(1.0, 0.72, uDark);
        float3 lit = c * ga * (1.0 - ea) + bright * ea;
        float al = (ga + ea - ga * ea) * dim;
        // Android cuts a colour off at its alpha, so what stands above it is added in a pass of
        // its own.
        if (uOver > 0.5) {
            float3 above = max(lit - al, 0.0);
            return half4(above, max(above.r, max(above.g, above.b)));
        }
        return half4(min(lit, float3(al)), al);
    }
    """
