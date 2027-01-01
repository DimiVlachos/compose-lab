package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.ui.graphics.RenderEffect

internal enum class PaneEdge {
    Bottom,
    Top,
    Left,
}

internal class GlassPane(val edge: PaneEdge) {
    val rect = FloatArray(4)
    val corner = FloatArray(1)
    val pitch = FloatArray(1)
    val lens = FloatArray(4)
    val lensHalf = FloatArray(2)
    val spot = FloatArray(3)
    val fading = FloatArray(3)
}

internal class GlassLook {
    val screen = FloatArray(2)
    val origin = FloatArray(2)
    val extent = FloatArray(2)
    val density = FloatArray(1)
    val night = FloatArray(1)
}

internal interface RibbedGlass {
    fun effect(pane: GlassPane, look: GlassLook): RenderEffect
}

internal expect fun compileRibbedGlass(): RibbedGlass?

internal inline fun uniformsOf(
    pane: GlassPane,
    look: GlassLook,
    set: (String, FloatArray) -> Unit,
) {
    set("uScreen", look.screen)
    set("uOrigin", look.origin)
    set("uExtent", look.extent)
    set("uDensity", look.density)
    set("uNight", look.night)
    set("uPane", pane.rect)
    set("uCorner", pane.corner)
    set("uPitch", pane.pitch)
    set("uEdge", EdgeCodes[pane.edge.ordinal])
    set("uLens", pane.lens)
    set("uLensHalf", pane.lensHalf)
    set("uSpot", pane.spot)
    set("uFading", pane.fading)
}

// 1 the bottom edge, 2 the top, 3 the left, as the shader reads them.
internal val EdgeCodes = List(PaneEdge.entries.size) { floatArrayOf(it + 1f) }

// The prototype's glass in what AGSL and SkSL share. Lengths are stage dp. It has no mipmaps to
// blur with, so it takes taps instead: four of green, two of red and blue, two more at the edge.
internal const val RibbedGlassSource =
    """
uniform shader content;
uniform float2 uScreen;
uniform float2 uOrigin;
uniform float2 uExtent;
uniform float uDensity;
uniform float uNight;
uniform float4 uPane;
uniform float uCorner;
uniform float uPitch;
uniform float uEdge;
uniform float4 uLens;
uniform float2 uLensHalf;
uniform float3 uSpot;
uniform float3 uFading;

// smoothstep, which may also fall: a above b is undefined for the built-in one.
float ramp(float a, float b, float x) {
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

float hash(float n) {
    return fract(sin(n * 91.7) * 4371.5);
}

float box(float2 p, float2 centre, float2 halfSize, float corner) {
    float2 d = abs(p - centre) - halfSize + corner;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - corner;
}

float blend(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}

float smoothSpot(float2 p) {
    float d = 1000.0;
    if (uLensHalf.x > 0.0) {
        d = box(
            p,
            float2((uLens.x + uLens.y) * 0.5, uLens.z),
            float2(abs(uLens.x - uLens.y) * 0.5 + uLensHalf.x, uLensHalf.y),
            uLens.w);
    }
    if (uSpot.z > 0.0) d = blend(d, length(p - uSpot.xy) - uSpot.z, 22.0);
    if (uFading.z > 0.0) d = blend(d, length(p - uFading.xy) - uFading.z, 22.0);
    return d;
}

float3 page(float2 p) {
    float wide = uScreen.x / uDensity;
    p.x = p.x > wide ? 2.0 * wide - p.x : abs(p.x);
    p.y = abs(p.y);
    float2 at = clamp(p * uDensity - uOrigin, float2(0.5), uExtent - 0.5);
    return float3(content.eval(at).rgb);
}

float lum(float3 c) {
    return dot(c, float3(0.2126, 0.7152, 0.0722));
}

float3 setY(float3 c, float y) {
    float3 scaled = c * (y / max(lum(c), 0.0005));
    float top = max(scaled.r, max(scaled.g, scaled.b));
    if (top > 1.0) scaled = mix(float3(y), scaled, (1.0 - y) / max(top - y, 0.0001));
    return scaled;
}

half4 main(float2 fragCoord) {
    float2 q = (fragCoord + uOrigin) / uDensity;
    bool door = uEdge > 2.5;
    float2 halfSize = uPane.zw * 0.5;
    float2 centre = uPane.xy + halfSize;
    float sd = box(q, centre, halfSize, uCorner);

    float rx = (q.x - uPane.x) / uPitch;
    float id = floor(rx);
    float u = fract(rx) * 2.0 - 1.0;

    float sp = smoothSpot(q);
    float e = 1.2;
    float2 gr = float2(
        smoothSpot(q + float2(e, 0.0)) - smoothSpot(q - float2(e, 0.0)),
        smoothSpot(q + float2(0.0, e)) - smoothSpot(q - float2(0.0, e))) / (2.0 * e);
    float amp = ramp(-3.0, 15.0, sp);
    float inl = 1.0 - amp;
    float rim = ramp(-9.0, 0.0, sp) * ramp(15.0, 2.0, sp) * step(sp, 900.0);

    float4 under = float4(0.0);
    if (sd > 0.0) {
        float2 off = float2(5.0, 8.0);
        float thrown = box(q - off, centre, halfSize, uCorner + 4.0);
        float a = 0.34 * exp(-max(thrown + 9.0, 0.0) * 0.13);
        a = max(a, exp(-max(sd, 0.0) * 0.42) * 0.30);
        float rr = fract((q.x - off.x * 1.3 - uPane.x) / uPitch) * 2.0 - 1.0;
        float striped = door ? 0.0 : amp;
        float line = exp(-rr * rr * 9.0);
        a *= mix(1.0, 1.12 - 0.75 * line, striped);
        a *= mix(1.0, 1.5, uNight);
        float glint = striped * line * 0.16 * exp(-max(sd, 0.0) * 0.13) * (1.0 - 0.6 * uNight);
        // Gone before the layer ends.
        float reach = ramp(34.0, 24.0, sd);
        a = min(a, 0.6) * reach;
        glint *= reach;
        under = float4(float3(glint), a + glint * (1.0 - a));
        if (sd >= 1.0) return half4(under);
    }

    float ed = uEdge < 1.5 ? uPane.y + uPane.w - q.y : (door ? q.x - uPane.x : q.y - uPane.y);
    float front = 5.0 + (door ? 0.0 : 2.4 * amp * (1.0 - u * u) - 1.2);

    float slope = u * (0.62 + 0.38 * u * u) * amp;
    float jit = hash(id + uPane.w) - 0.5;
    float bend = -slope * uPitch * (1.28 + 0.22 * jit);
    float dy = amp * (jit * 9.0 + 1.6 * sin(q.y * 0.045 + id * 2.1));
    // Only the tab bar's spot pulls what is under it; a window is a plain look through.
    float2 pull = float2(0.0);
    if (uEdge > 1.5 && !door && uLensHalf.x > 0.0) {
        pull = (q - float2((uLens.x + uLens.y) * 0.5, uLens.z)) * -0.16 * ramp(6.0, -14.0, sp);
    }
    float2 mv = gr * rim * -7.0;
    float2 at = q + float2(bend, dy) + pull + mv;

    float r = (exp2(mix(0.9, 1.6, door ? 1.0 : 0.0) * amp) - 1.0) * 0.5;
    float2 spread = float2(bend * 0.055 + mv.x * 0.12, 0.0);
    float red = 0.5 * (page(at + spread + float2(-0.7, 0.7) * r).r +
        page(at + spread + float2(0.7, -0.7) * r).r);
    float green = 0.25 * (page(at + float2(-1.0, -0.4) * r).g +
        page(at + float2(0.4, -1.0) * r).g +
        page(at + float2(1.0, 0.4) * r).g +
        page(at + float2(-0.4, 1.0) * r).g);
    float blue = 0.5 * (page(at - spread + float2(-0.7, -0.7) * r).b +
        page(at - spread + float2(0.7, 0.7) * r).b);
    float3 raw = float3(red, green, blue);

    float3 col = raw * raw;
    float au = abs(u);
    float groove = au * au * au * au * au * au * au * amp;
    col *= 1.0 - 0.50 * groove;
    col *= 1.0 - 0.16 * amp * ramp(0.1, 1.0, u);
    col *= mix(float3(1.0), float3(0.90, 1.0, 0.955), 0.75);
    float y = lum(col);
    float win = 0.55 + 0.45 * sin(q.x * 0.012 + q.y * 0.010 + 0.8);
    float left = (u + 0.50) / 0.13;
    float right = (u - 0.66) / 0.10;
    float hi = exp(-left * left) * 0.85 + exp(-right * right) * 0.28;
    hi *= amp * (0.45 + 0.75 * win);
    float shine = ramp(0.0, 1.0, win) * 0.05;
    float rimL = rim * ramp(-0.2, 1.0, dot(gr, normalize(float2(-0.55, -0.8))));
    float rimD = rim * ramp(0.1, 1.0, dot(gr, normalize(float2(0.55, 0.8))));

    // The glass is never darker than its dark labels can take, nor lighter than its light ones.
    float3 day = setY(col + 0.004, mix(0.262, 0.93, pow(y, 0.82)));
    day = mix(day, float3(1.0), clamp(hi * 0.62 + shine + rimL * 0.75 + inl * 0.10, 0.0, 1.0));
    day *= 1.0 - rimD * 0.30;
    if (lum(day) < 0.262) day = setY(day + 0.002, 0.262);
    float3 dusk = setY(col + 0.0006, 0.165 * pow(y, 0.55) * (1.0 - 0.12 * inl));
    dusk += float3(0.9, 1.0, 0.96) * (hi * 0.055 + rimL * 0.16 + rimD * 0.05 + shine * 0.06);
    if (lum(dusk) > 0.172) dusk = setY(dusk, 0.172);
    float3 g = sqrt(clamp(mix(day, dusk, uNight), 0.0, 1.0));

    if (door) {
        float peek = 0.0;
        if (uSpot.z > 0.0) peek = ramp(4.0, -12.0, length(q - uSpot.xy) - uSpot.z);
        if (uFading.z > 0.0) peek = max(peek, ramp(4.0, -12.0, length(q - uFading.xy) - uFading.z));
        g = mix(g, raw, peek);
    }

    float edge = ramp(0.7, -0.7, ed - front);
    if (edge > 0.0) {
        float2 off = uEdge < 1.5 ? float2(0.0, 9.0) : (door ? float2(-9.0, 0.0) : float2(0.0, -9.0));
        float2 from = q + off + float2(bend * 0.4, 0.0);
        float3 deep = 0.5 * (page(from - float2(2.5, 1.5)) + page(from + float2(2.5, 1.5)));
        float ft = clamp(ed / front, 0.0, 1.0);
        float3 fc = mix(float3(0.20, 0.50, 0.41), deep, 0.34) * mix(1.22, 0.66, ft);
        fc *= mix(1.0, 0.55, uNight);
        fc += float3(0.55, 0.85, 0.72) * ramp(1.3, 0.0, ed) * mix(0.50, 0.22, uNight);
        fc *= 1.0 - 0.22 * groove;
        g = mix(g, fc, edge);
    }
    float ar = ramp(1.1, 0.0, abs(ed - front - 0.3));
    g = mix(g, float3(0.96, 1.0, 0.98), ar * mix(0.85, 0.42, uNight) * (0.65 + 0.35 * win));
    if (uEdge > 1.5) {
        float w = -sd;
        float n = ramp(1.6, 0.2, w) * (1.0 - edge);
        float lit = ramp(0.15, 0.85, (q.x - uPane.x) / uPane.z);
        g = mix(g, mix(float3(1.0), float3(0.16, 0.40, 0.33), lit), n * mix(0.6, 0.35, uNight));
    }
    float cov = ramp(0.5, -0.5, sd);
    float4 glass = float4(clamp(g, 0.0, 1.0), 1.0);
    return half4(mix(under * step(0.0, sd), glass, cov));
}
"""
