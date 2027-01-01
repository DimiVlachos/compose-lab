package dev.dimvlachos.lab.core.presentation.components.sunprint

// Its twin on the CPU is [paperAt]: change both.
internal const val PaperShaderSource =
    """
    uniform shader noise;
    uniform shader lightA;
    uniform shader lightB;
    uniform shader print;
    uniform float2 size;
    uniform float sun;
    uniform float lit;
    uniform float3 stopsA;
    uniform float3 stopsB;
    uniform float lay;
    uniform float awake;
    uniform float front;
    uniform float dry;
    uniform float card;
    uniform float dark;
    uniform float time;
    uniform float sunX;
    uniform float sunOn;
    uniform float moving;
    uniform float4 zones[7];
    uniform float cover[7];

    float3 tile(float2 uv) {
        return float3(noise.eval(fract(uv) * 256.0 + 1.0).rgb);
    }

    float erfish(float x) {
        float a = abs(x);
        float d = 1.0 + a * (0.278393 + a * (0.230389 + a * (0.000972 + a * 0.078108)));
        d *= d;
        d *= d;
        float y = 1.0 - 1.0 / d;
        return x < 0.0 ? -y : y;
    }

    float openLight(float across) {
        float c = 0.27 + 0.46 * across;
        float from = erfish(-c / 0.25);
        return (0.12 * sun + 0.22156 * (erfish((sun - c) / 0.25) - from)) /
            (0.12 + 0.22156 * (erfish((1.0 - c) / 0.25) - from));
    }

    float3 rawColour(float e) {
        float3 a = float3(0.875, 0.885, 0.600);
        float3 b = float3(0.640, 0.705, 0.470);
        float3 c = float3(0.435, 0.510, 0.455);
        float3 d = float3(0.395, 0.388, 0.348);
        if (e < 0.4) return mix(a, b, e / 0.4);
        if (e < 0.72) return mix(b, c, (e - 0.4) / 0.32);
        return mix(c, d, (e - 0.72) / 0.28);
    }

    float3 blueColour(float e) {
        float3 a = float3(0.955, 0.948, 0.912);
        float3 b = float3(0.700, 0.795, 0.862);
        float3 c = float3(0.225, 0.420, 0.640);
        float3 d = float3(0.043, 0.150, 0.340);
        if (e < 0.3) return mix(a, b, e / 0.3);
        if (e < 0.68) {
            float t = (e - 0.3) / 0.38;
            return mix(b, c, smoothstep(0.0, 1.0, t) * 0.35 + 0.65 * t);
        }
        return mix(c, d, (e - 0.68) / 0.32);
    }

    half4 main(float2 p) {
        float dk = 0.0;
        if (card > 0.0) {
            dk = (tile(float2(p.x + p.y * 0.7, p.y - p.x * 0.7) / 210.0).r - 0.5) * 3.2 * card;
        }
        float2 q = abs(p - size * 0.5) - size * 0.5 + 3.0 + dk;
        float sd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 3.0;
        sd = mix(sd - 3.0, sd, card);
        float ins = 1.0 - smoothstep(-0.7, 0.5, sd);
        float2 qs = abs(p - size * 0.5 - float2(0.0, 9.0)) - size * 0.5 + 16.0;
        float ds = max(0.0, length(max(qs, 0.0)) - 14.0);
        float shade = card * mix(0.26, 0.55, dark) * exp(-ds * ds / 420.0);

        float ey = lay * (size.y + 150.0) - p.y;
        float on = 1.0;
        float thrown = 0.0;
        float brushed = 1.0;
        if (awake < 0.5) {
            on = smoothstep(-0.6, 0.6, ey);
            thrown = 0.22 * exp(-pow(max(0.0, -ey) / 15.0, 1.4)) * smoothstep(0.0, 0.06, lay);
            float stroke = tile(float2(p.x / 70.0, p.y / 900.0)).g - 0.5;
            float wide = tile(float2(p.x / 330.0, 0.71)).r - 0.5;
            brushed = smoothstep(0.0, 34.0, ey - 62.0 - stroke * 110.0 - wide * 40.0);
        }

        float fw = (tile(float2(p.x / 300.0, 0.13 + time * 0.012)).r - 0.5) * 62.0 +
            (tile(float2(p.x / 84.0, 0.4 + time * 0.02)).g - 0.5) * 20.0;
        float w0 = front + fw - p.y;
        float film = smoothstep(0.0, 10.0, w0) * (1.0 - dry);
        float2 wave = float2(0.5);
        float2 drift = float2(0.5);
        float2 pp = p;
        if (w0 > -28.0) {
            wave = tile(p / 310.0 + float2(time * 0.006, -time * 0.06)).rg;
            drift = tile(p.yx / 250.0 + float2(-time * 0.045, time * 0.012)).rg;
            pp += (wave - drift) * film * mix(4.5, 2.0, smoothstep(0.0, 200.0, w0));
        }

        float3 a = float3(lightA.eval(pp * 2.0).rgb);
        float3 b = float3(lightB.eval(pp * 2.0).rgb);
        float3 map = float3(print.eval(pp * 2.25).rgb);
        float ratio = dot(a, stopsA) + dot(b, stopsB);
        float words = map.r;
        float coat = map.g * brushed;
        float dens = map.b * 1.1;
        if (moving > 0.5) {
            for (int i = 0; i < 7; i++) {
                float4 z = zones[i];
                if (pp.x > z.x && pp.x < z.z && pp.y > z.y && pp.y < z.w) {
                    ratio = mix(1.0, ratio, cover[i]);
                    words = mix(1.0, words, cover[i]);
                }
            }
        }
        float open = openLight(pp.x / size.x);
        float e = (1.0 - exp(-3.4 * open * ratio * words)) / 0.9666267 * lit;

        float tooth = tile(p / 128.0).b - 0.5;
        float gr = tooth * 0.034 + (tile(p / 61.0).r - 0.5) * 0.045;
        float xr = clamp(e * dens + tooth * 0.012, 0.0, 1.0);
        float3 paper = float3(0.957, 0.950, 0.915) * (1.0 + gr * 0.8);
        float3 r = mix(paper, rawColour(xr) * (1.0 + gr) * (1.0 - 0.10 * (1.0 - dens)), coat);
        float ed = xr * coat;
        ed *= 1.0 + gr * 0.9;
        float3 bl = blueColour(clamp(ed * mix(0.93, 1.0, dry), 0.0, 1.0)) * (1.0 + gr * 0.8);
        float wash = smoothstep(2.0, 150.0, w0 + (wave.r - 0.5) * 60.0);
        float3 c = mix(r, bl, smoothstep(0.0, 1.0, wash * 1.15));
        if (film > 0.0) {
            float run = tile(float2(p.x / 46.0, p.y / 420.0 - time * 0.09)).r;
            float stain = coat * film * (1.0 - wash) * smoothstep(0.36, 0.70, run);
            c = mix(c, float3(0.80, 0.835, 0.60), stain * 0.34);
        }
        if (w0 <= 0.0 && front >= -40.0) c *= 1.0 - 0.20 * exp(-pow(max(0.0, -w0) / 9.0, 2.0));
        c *= mix(1.0, 0.95, film);
        if (film > 0.0) {
            float net = pow(clamp(1.0 - abs(wave.r - drift.g) * 2.1, 0.0, 1.0), 6.0);
            float edge = (w0 - 4.0) / 3.2;
            float lip = exp(-edge * edge);
            c += float3(0.92, 0.98, 1.0) * film *
                (net * (0.02 + 0.09 * exp(-max(w0, 0.0) / 130.0)) + lip * 0.26) *
                mix(1.0, 0.5, dark);
        }
        float reach = (p.x - sunX) / (size.x * 0.42);
        float pool = exp(-reach * reach);
        c *= 1.0 + sunOn * float3(1.0, 0.93, 0.70) * (pool * 0.13 - 0.10);
        c *= mix(1.0, 0.86, dark);
        float cp = on * ins;
        // Clamped before the coverage, not after: Android caps a colour at its alpha.
        c = clamp(c, 0.0, 1.0) * cp;
        float alpha = max(cp, (1.0 - cp) * max(shade * (1.0 - ins), thrown * ins));
        return half4(half3(c), alpha);
    }
    """

internal const val SkyShaderSource =
    """
    uniform float3 sunAt;
    uniform float2 view;
    uniform float head;
    uniform float open;
    uniform float sun;
    uniform float card;
    uniform float4 track;
    uniform float3 background;
    uniform float3 line;
    uniform float3 dots;
    uniform float3 lowDawn;
    uniform float3 lowDay;
    uniform float3 lowDusk;
    uniform float3 highDawn;
    uniform float3 highDay;
    uniform float3 glow;
    uniform float glowStrength;
    uniform float3 disc;
    uniform float3 bright;

    half4 main(float2 p) {
        float d = length(p - sunAt.xy);
        float3 low = mix(lowDawn, mix(lowDay, lowDusk, smoothstep(0.55, 1.0, sun)),
            smoothstep(0.0, 0.45, sun));
        float3 high = mix(highDawn, highDay, smoothstep(0.0, 0.5, sun));
        float beside = (p.x - sunAt.x) / (view.x * 0.62);
        float3 sky = mix(high, low,
            smoothstep(0.25, 1.0, p.y / head) * exp(-beside * beside) * 0.8);
        float past = max(d - sunAt.z, 0.0);
        sky = mix(sky, glow,
            (0.62 * exp(-past / 26.0) + 0.28 * exp(-past / 80.0)) * glowStrength);
        // track: the path's left end, right end, height at its ends and rise at its middle.
        float u = (p.x - track.x) / (track.y - track.x);
        if (u > -0.01 && u < 1.01) {
            float n = floor(u * 26.0 + 0.5) / 26.0;
            float2 dot_ = float2(mix(track.x, track.y, n), track.z - track.w * sin(n * 3.14159));
            float k = 1.0 - smoothstep(0.9, 1.7, length(p - dot_));
            sky = mix(sky, dots, k * (n < sun ? 0.62 : 0.34) * (1.0 - card));
        }
        float reach = open * view.x * 1.45;
        float3 c = mix(background, sky,
            (1.0 - smoothstep(reach - 70.0, reach + 1.0, d)) * smoothstep(0.0, 0.05, open));
        float3 body = mix(disc, bright, open);
        body += 0.10 * open * (1.0 - smoothstep(0.0, 1.0, d / sunAt.z));
        c = mix(c, body, 1.0 - smoothstep(-0.75, 0.6, d - sunAt.z));
        float inside = 1.0 - smoothstep(-0.3, 0.3, p.y - head);
        c = mix(c, line, smoothstep(-1.4, -0.6, p.y - head) * (1.0 - open));
        float shade = 0.17 * open * (1.0 - card) * exp(-max(0.0, p.y - head) / 6.0);
        c = clamp(c, 0.0, 1.0);
        return half4(half3(c * inside), max(inside, shade));
    }
    """
