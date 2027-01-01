package dev.dimvlachos.lab.core.presentation.components.sinkplug

// The prototype's water, drawn opaque over the inside of the basin, in the field's dp. Two things
// differ: AGSL has no dFdx, so the waterline's slope comes from two more places beside the pixel,
// and its ragged edge is read at the water's nominal radius, which the version without a shader can
// follow exactly.
internal val SinkPlugShaderSource =
    """
    uniform shader uTex;
    uniform shader uPhT;
    uniform shader uWave;
    uniform float2 uF;
    uniform float2 uS;
    uniform float2 uGrid;
    uniform float uK;
    uniform float uPhK;
    uniform float uDark;
    uniform float uPh;
    uniform float uT;
    uniform float uIn;
    uniform float uR;
    uniform float uV;
    uniform float uSpin;
    uniform float uFilm;
    uniform float3 uPlug;
    uniform float3 uGlaze;
    uniform float3 uWater;
    uniform float3 uCaustic;
    uniform float3 uPane;
    uniform float3 uGlint;
    uniform float3 uSheen;
    uniform float3 uRim;

    const float3 L = float3(-0.470, -0.596, 0.651);

    float h21(float2 p) {
        p = fract(p * float2(123.34, 456.21));
        p += dot(p, p + 45.32);
        return fract(p.x * p.y);
    }

    float vn(float2 p) {
        float2 i = floor(p);
        float2 f = fract(p);
        f = f * f * (3.0 - 2.0 * f);
        return mix(
            mix(h21(i), h21(i + float2(1.0, 0.0)), f.x),
            mix(h21(i + float2(0.0, 1.0)), h21(i + float2(1.0, 1.0)), f.x),
            f.y);
    }

    float rr(float2 p) {
        float2 q = abs(p - uF * 0.5) - uF * 0.5 + 22.0;
        return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - 22.0;
    }

    float caus(float2 uv, float t) {
        float2 p = mod(uv * 6.28318, 6.28318) - 250.0;
        float2 i = p;
        float c = 1.0;
        for (int n = 0; n < 4; n++) {
            float k = t * (1.0 - 3.5 / float(n + 1));
            i = p + float2(cos(k - i.x) + sin(k + i.y), sin(k - i.y) + cos(k + i.x));
            c += 1.0 / length(float2(
                p.x / (sin(i.x + k) / 0.005),
                p.y / (cos(i.y + k) / 0.005)));
        }
        c = 1.17 - pow(c / 4.0, 1.4);
        return clamp(pow(abs(c), 8.0), 0.0, 1.4);
    }

    float3 base(float2 p) {
        float2 at = p + float2(16.0, 14.0);
        return mix(float3(uTex.eval(at * uK).rgb), uGlaze, float(uPhT.eval(at * uPhK).a) * uPh);
    }

    // The window, lying on the surface: two panes, leaning with the light.
    float pane(float2 q) {
        q.x += q.y * 0.55;
        float2 a = abs(q) - float2(41.0, 17.0);
        return (1.0 - smoothstep(-2.0, 3.0, max(a.x, a.y)))
            * smoothstep(0.8, 2.4, abs(q.x - 4.0))
            * (0.55 + 0.45 * (1.0 - smoothstep(-20.0, 20.0, q.y)));
    }

    // How far inside the water's edge a place is, below 0 where it is dry.
    float inside(float2 p) {
        float2 q = p - uS;
        float r = length(q);
        float th = atan(q.y, q.x + 0.0001);
        float2 at = uS + q / max(r, 0.001) * uR;
        float er = uR - r
            + (vn(at * 0.10 + 3.0) - 0.5) * 9.0 * smoothstep(14.0, 40.0, uR)
            + sin(th * 2.0 + log(max(uR, 0.0) + 1.0) * 4.0 - uSpin)
                * 2.6 * abs(uV) * (1.0 - smoothstep(20.0, 60.0, uR));
        float ed = -rr(p) - uIn;
        float hh = max(7.0 - abs(ed - er), 0.0) / 7.0;
        return min(ed, er) - hh * hh * 1.75;
    }

    half4 main(float2 p) {
        float d = -rr(p);
        if (d <= 0.0) return half4(0.0);
        float2 q = p - uS;
        float r = length(q);
        float2 dir = q / max(r, 0.3);
        float2 across = float2(-dir.y, dir.x);
        float V = uV;
        float av = abs(V);
        float th = atan(q.y, q.x + 0.0001);
        float e = inside(p);
        float2 ge = float2(inside(p + float2(0.5, 0.0)) - e, inside(p + float2(0.0, 0.5)) - e) * 2.0;
        ge /= max(length(ge), 0.2);
        float core = 5.6 * max(V, 0.0);
        float w = smoothstep(-0.1, 0.9, e)
            * smoothstep(core - 1.2, core + 0.6, r + (1.0 - max(V, 0.0)) * 3.0);
        float dep = clamp(e / 11.0, 0.0, 1.0);
        dep = dep * (2.0 - dep);
        float3 wave = (float3(uWave.eval(p / uF * uGrid).rgb) * 255.0 - 128.0) / 127.0;
        float2 g = wave.xy * 0.5;
        float curve = wave.z * 0.64;
        float amp = av * exp(-r / 15.0) * smoothstep(1.0, 7.0, r);
        g += dir * V * 1.25 * exp(-max(r - 4.0, 0.0) / 8.5)
            + (dir * 0.9 + across * 0.38)
                * cos(3.0 * th + 9.0 * log(r + 3.0) - uSpin * 3.0) * amp * 0.62;
        float2 gm = -ge * 1.15 * exp(-max(e, 0.0) / 1.5);
        float2 off = (g * 7.5 * dep + gm * 1.6) * w;
        // Near the drain the light pattern is wound up with the water.
        float tw = uSpin * 0.55 * exp(-r / 20.0) * min(av * 2.0, 1.0);
        float2 pw = uS + float2x2(cos(tw), sin(tw), -sin(tw), cos(tw)) * q;
        float ca = caus((pw + off * 2.2) / 88.0 + 0.13, uT * 0.42 + 2.0);
        float ca2 = caus((pw.yx + off * 1.4) / 131.0 + 0.4, uT * 0.3);
        float3 c = base(p + off);
        c *= mix(float3(1.0), uWater, w * (0.25 + 0.75 * dep));
        float lit = w * dep * (ca * 0.62 + ca2 * 0.24 - 0.10 + clamp(curve * 1.5, -0.35, 0.9));
        c *= 1.0 + lit * mix(0.30, 0.9, uDark);
        c += max(lit, 0.0) * uCaustic;
        // The plug's shadow: tight and dark when it sits, wide and soft when it is lifted. It falls
        // on wet and dry alike.
        float z = uPlug.z;
        float2 pk = p - uPlug.xy;
        c *= 1.0 - (1.0 - smoothstep(11.0 - z * 5.0, 14.5 + z * 5.0,
            length(pk - float2(1.2, 1.8) - float2(6.0, 8.0) * z))) * mix(0.42, 0.26, z);
        float ring = (length(pk) - 13.9) / 0.75;
        c += exp(-ring * ring) * w * (1.0 - smoothstep(0.0, 0.25, z)) * uRim
            * (0.35 + 0.65 * max(dot(normalize(pk + 0.001), -normalize(L.xy)), 0.0));
        float3 n = normalize(float3(-(g + gm), 1.0));
        float fr = 0.03 + 0.97 * pow(max(1.0 - n.z, 0.0), 4.0);
        c += w * pane(p - float2(uF.x * 0.33, 24.0) + (g + gm) * 46.0) * uPane;
        float gl = pow(max(dot(n, normalize(L + float3(0.0, 0.0, 1.0))), 0.0), 90.0);
        c += w * gl * uGlint * smoothstep(0.10, 0.34, length(g + gm));
        c = mix(c, uSheen, w * fr * 0.6);
        float line = (e - 0.5) / 0.6;
        c *= 1.0 - w * mix(0.16, 0.25, uDark) * exp(-line * line);
        // Wet glaze shines a little after the water has gone.
        c += uFilm * (1.0 - w) * smoothstep(9.0, 14.0, d) * step(16.0, r)
            * pane(p - float2(uF.x * 0.33, 24.0)) * mix(0.030, 0.045, uDark);
        c = clamp(c, 0.0, 1.0);
        float a = smoothstep(0.0, 1.0, d);
        return half4(half3(c * a), half(a));
    }
    """
        .trimIndent()
