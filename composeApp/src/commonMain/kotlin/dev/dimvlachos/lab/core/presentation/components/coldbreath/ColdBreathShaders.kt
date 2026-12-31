package dev.dimvlachos.lab.core.presentation.components.coldbreath

internal object WordUniforms {
    const val Crisp = "crisp"
    const val Blurs = "blurs"
    const val CrispScale = "crispScale"
    const val BlurScale = "blurScale"
    const val Cell = "cell"
    const val Formed = "formed"
    const val Thin = "thin"
    const val Time = "time"
    const val Seed = "seed"
    const val Side = "side"
    const val Visibility = "visibility"
    const val Mist = "mist"
    const val Extras = "extras"
}

// Gathering bends letters only while they are still cloud, and thinning never does: a legible
// letter that bends reads as a squiggle.
internal const val ColdBreathWordShader =
    """
uniform shader crisp;
uniform shader blurs;
uniform float2 crispScale;
uniform float2 blurScale;
uniform float4 cell;
uniform float formed;
uniform float thin;
uniform float time;
uniform float seed;
uniform float side;
uniform float visibility;
uniform float mist;
uniform float extras;

float hash(float2 a) {
    a = fract(a * float2(123.34, 456.21));
    a += dot(a, a + 45.32);
    return fract(a.x * a.y);
}

float noise(float2 a) {
    float2 i = floor(a);
    float2 f = fract(a);
    f = f * f * (3.0 - 2.0 * f);
    float top = mix(hash(i), hash(i + float2(1.0, 0.0)), f.x);
    float bottom = mix(hash(i + float2(0.0, 1.0)), hash(i + float2(1.0, 1.0)), f.x);
    return mix(top, bottom, f.y);
}

float fractal(float2 a) {
    return 0.55 * noise(a) + 0.3 * noise(a * 2.1 + 7.3) + 0.15 * noise(a * 4.3 + 3.1);
}

float4 soft(float2 q) {
    float2 at = cell.xy + clamp(q, float2(1.0), cell.zw - 1.0);
    return float4(blurs.eval(at * blurScale));
}

half4 main(float2 q) {
    float2 drift = q * 0.052 + float2(seed * 3.7, seed * 1.9 - time * 0.55);
    float2 w = (float2(noise(drift), noise(drift + float2(5.2, 1.3))) - 0.5) * 2.0;
    float f = fractal(q * 0.085 + float2(seed, time * 0.8));
    float broad = noise(q * 0.03 + float2(seed * 2.3, time * 0.25));

    float across = clamp((q.x - $CellPadding) / (cell.z - 2.0 * $CellPadding), 0.0, 1.0);
    across = mix(across, 1.0 - across, side);
    float gathered = clamp(formed * 1.35 - 0.35 * across, 0.0, 1.0);
    float loose = 1.0 - gathered;
    float broken = max(loose, thin);

    float2 s = q + w * loose * loose * 20.0 + float2(0.0, thin * 7.0);
    float2 inside =
        smoothstep(float2(0.0), float2(6.0), s) * smoothstep(float2(0.0), float2(6.0), cell.zw - s);
    float k = inside.x * inside.y;
    float4 so = soft(s);
    float2 sharp = cell.xy + clamp(s, float2(1.0), cell.zw - 1.0);
    float c = float(crisp.eval(sharp * crispScale).a);

    float sf = max(smoothstep(0.0, 0.5, loose), smoothstep(0.0, 0.5, thin));
    float d = sf > 0.5 ? mix(so.r * 1.1, so.g, sf * 2.0 - 1.0) : mix(c, so.r * 1.1, sf * 2.0);
    d *= mix(1.0, 0.35 + 1.35 * f, broken);
    d *= 1.0 - smoothstep(broad * 0.3, broad * 0.3 + 0.3, thin);

    float2 torn = q + w * thin * float2(9.0, 7.0) + float2(0.0, thin * 16.0);
    float bank = soft(torn).b * (0.45 + 0.75 * f) * smoothstep(0.04, 0.34, thin)
        * (1.0 - smoothstep(0.40, 0.96, thin)) * 0.62 * extras;
    d = d + bank * (1.0 - d);
    float A = clamp(d, 0.0, 1.0) * k * visibility;

    float2 trail = q + w * float2(13.0, 9.0) + float2(0.0, 7.0);
    float misty = mist * extras;
    float m = soft(trail).g * smoothstep(0.22, 0.75, f) * k * misty * (1.0 - thin)
        * visibility * 0.5;
    A *= mix(1.0, 0.80 + 0.3 * f, misty * gathered);
    float fresh = (1.0 - thin) * (1.0 - thin);
    float halo = max(so.r * 0.72, so.g * 0.72) * k * gathered * fresh * fresh * visibility
        * (1.0 - mist * 0.4) * extras;

    float lit = clamp(A * 1.2 + gathered * 0.3, 0.0, 1.0);
    float3 colour = mix(float3(0.80, 0.89, 0.98), float3(0.985, 0.992, 1.0), lit);
    float under = halo + (1.0 - halo) * m * 0.8;
    float3 behind = float3(0.72, 0.83, 0.94) * m * 0.8;
    return half4(colour * A + behind * (1.0 - A), A + under * (1.0 - A));
}
"""

internal object AirUniforms {
    const val WarmPorch = "warmPorch"
    const val ColdPorch = "coldPorch"
    const val Art = "art"
    const val Film = "film"
    const val Lamp = "lamp"
    const val Chill = "chill"
    const val Time = "time"
    const val Snow = "snow"
    const val Flicker = "flicker"
}

internal const val ColdBreathAirShader =
    """
uniform shader warmPorch;
uniform shader coldPorch;
uniform float2 art;
uniform float2 film;
uniform float2 lamp;
uniform float chill;
uniform float time;
uniform float snow;
uniform float flicker;

float hash(float2 a) {
    a = fract(a * float2(123.34, 456.21));
    a += dot(a, a + 45.32);
    return fract(a.x * a.y);
}

half4 main(float2 p) {
    float2 u = p / film;
    float water = smoothstep(0.63, 0.645, u.y) * (1.0 - smoothstep(0.69, 0.705, u.y));
    float2 at = p;
    at.x += water * 0.0035 * film.x
        * sin(u.y * 420.0 + time * 1.3 + sin(u.x * 30.0 + time * 0.6) * 1.4);
    float t = smoothstep(0.0, 1.0, clamp(chill * 1.4 - 0.4 * u.y, 0.0, 1.0));
    float3 c = mix(float3(warmPorch.eval(at * art).rgb), float3(coldPorch.eval(at * art).rgb), t);

    float d = length((p - lamp) / film.y);
    c += float3(1.0, 0.62, 0.28) * (0.16 + 0.10 * t) * exp(-d * d * 42.0) * flicker;
    c += float3(1.0, 0.55, 0.25) * 0.055 * exp(-d * 3.4) * flicker;

    if (snow > 0.001) {
        float flakes = 0.0;
        for (int i = 0; i < 4; i++) {
            float k = float(i);
            float size = 0.028 + 0.014 * k;
            float2 q = p / film.y / size
                + float2(sin(time * 0.35 + k) * 0.8 + k * 3.7, -time * (1.5 - 0.1 * k));
            float2 id = floor(q);
            float2 f = fract(q) - 0.5;
            float2 r = float2(hash(id + k * 9.0), hash(id + 31.0 + k));
            float there = step(0.62, hash(id + k * 5.0 + 11.0));
            flakes += there * (1.0 - smoothstep(0.02, 0.085, length(f - (r - 0.5) * 0.7)))
                * (0.35 + 0.16 * k);
        }
        c += float3(0.82, 0.90, 1.0) * flakes * snow * (1.0 - smoothstep(0.70, 0.80, u.y));
    }

    c *= 1.0 - 0.352 * pow(length((u - 0.5) * float2(1.15, 1.0)), 2.2);
    return half4(half3(clamp(c, float3(0.0), float3(1.0))), 1.0);
}
"""
