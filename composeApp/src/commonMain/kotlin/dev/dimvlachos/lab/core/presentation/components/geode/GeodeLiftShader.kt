package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import kotlin.math.log2
import kotlin.math.sqrt

// The lifted crystal and the photo it becomes, in one draw. Its colours never pass its alpha.
internal class GeodeLiftShader(private val shader: PixelShader) {
    private var boundPhotos: GeodePhotos? = null
    private var boundFull: ImageBitmap? = null
    private val none by lazy { imageBitmapOf(IntArray(1), 1, 1) }
    private val low = FloatArray(4)
    private val high = FloatArray(4)
    private val planes = FloatArray(24)

    // A uniform holds its image until it is given another.
    fun forget() {
        boundPhotos = null
        boundFull = null
        shader.set("atlas", none)
        shader.set("atlasSmall", none)
        shader.set("photo", none)
    }

    // full is the photo at its own size, null until it is decoded.
    fun DrawScope.drawLift(
        lift: GeodeLiftPose,
        photos: GeodePhotos,
        full: ImageBitmap?,
        light: GeodeLight,
    ) {
        if (photos !== boundPhotos) {
            boundPhotos = photos
            shader.set("atlas", photos.full)
            shader.set("atlasSmall", photos.half)
        }
        val picture = full ?: none
        if (picture !== boundFull) {
            boundFull = picture
            shader.set("photo", picture)
        }
        val crystal = lift.crystal
        for (i in 0 until 8) {
            planes[3 * i] = lift.planes[3 * i]
            planes[3 * i + 1] = lift.planes[3 * i + 1]
            planes[3 * i + 2] = lift.planes[3 * i + 2] / density
        }
        LowSides.copyInto(low, 0, 4 * lift.index, 4 * lift.index + 4)
        HighSides.copyInto(high, 0, 4 * lift.index, 4 * lift.index + 4)
        val lx = light.x.coerceIn(-LightReach, LightReach)
        val ly = light.y.coerceIn(-LightReach, LightReach)
        val length = sqrt(lx * lx + ly * ly + LightHeight * LightHeight)
        val tip = sqrt(maxOf(0f, 1f - lift.squash * lift.squash))

        shader.set("center", lift.center.x, lift.center.y)
        shader.set("dp", density)
        shader.set("soft", .6f / density)
        shader.set("size", lift.size.width / density, lift.size.height / density)
        shader.set("planes", planes)
        shader.set("bevel", lift.bevel / density)
        shader.set("axis", lift.axis.x, lift.axis.y)
        shader.set("squash", lift.squash)
        shader.set("focus", lift.focus)
        shader.set("u", lift.u.coerceIn(0f, 1f))
        shader.set("id", lift.index.toFloat())
        shader.set("seed", crystal.random)
        shader.set("shadow", lift.shadow / density)
        shader.set("normal", -lift.axis.x * tip, -lift.axis.y * tip, lift.squash)
        shader.set("light", lx / length, -ly / length, LightHeight / length)
        shader.set("ridge", lift.ridge.x, lift.ridge.y, lift.ridgeAt / density)
        shader.set("whole", if (full == null) 0f else geodeFullShare(lift.u))
        shader.set("lod", log2(CellWidth / lift.size.width).coerceIn(0f, 1f))
        shader.set("sidesLow", low)
        shader.set("sidesHigh", high)
        shader.set("photoSize", picture.width.toFloat(), picture.height.toFloat())

        val reach =
            Offset(lift.size.width * .75f, lift.size.width * .95f) + Offset(40f, 40f) * density
        drawRect(
            brush = ShaderBrush(shader.shader()),
            topLeft = lift.center - reach,
            size = Size(2f * reach.x, 2f * reach.y),
        )
    }
}

internal const val GeodeLiftSource =
    """
uniform float2 center;
uniform float dp;
uniform float soft;
uniform float2 size;
uniform float3 planes[8];
uniform float bevel;
uniform float2 axis;
uniform float squash;
uniform float focus;
uniform float u;
uniform float id;
uniform float seed;
uniform float shadow;
uniform float3 normal;
uniform float3 light;
uniform float3 ridge;
uniform float whole;
uniform float lod;
uniform float4 sidesLow;
uniform float4 sidesHigh;
uniform float2 photoSize;
uniform shader atlas;
uniform shader atlasSmall;
uniform shader photo;

float4 fullAt(float2 uv) { return float4(photo.eval(clamp(uv, 0.004, 0.996) * photoSize)); }

float2 cellAt(float n, float2 uv) {
    float row = floor((n + 0.5) / 5.0);
    return float2(n - 5.0 * row, row) + clamp(uv, 0.004, 0.996);
}

// The crystal's own picture, the full photo, or on the way from one to the other.
float4 photoSmallAt(float n, float2 uv) {
    if (whole >= 1.0) return fullAt(uv);
    float4 own = float4(atlasSmall.eval(cellAt(n, uv) * float2(192.0, 240.0)));
    if (whole <= 0.0) return own;
    return mix(own, fullAt(uv), whole);
}

float4 photoBetween(float n, float2 uv, float small) {
    if (whole >= 1.0) return fullAt(uv);
    float2 at = cellAt(n, uv);
    float4 own = small >= 1.0 ? float4(atlasSmall.eval(at * float2(192.0, 240.0)))
        : float4(atlas.eval(at * float2(384.0, 480.0)));
    if (small > 0.0 && small < 1.0) {
        own = mix(own, float4(atlasSmall.eval(at * float2(192.0, 240.0))), small);
    }
    if (whole <= 0.0) return own;
    return mix(own, fullAt(uv), whole);
}
$GeodeGemSource
half4 main(float2 p) {
    float2 e = (p - center) / dp;
    float2 q = e + axis * dot(e, axis) * (1.0 / squash - 1.0);
    float first = -100000.0;
    float second = -100000.0;
    float cut = 0.0;
    float2 kn = float2(0.0);
    for (int i = 0; i < 8; i++) {
        float v = dot(q, planes[i].xy) - planes[i].z;
        if (v > first) {
            second = first;
            first = v;
            cut = float(i);
            kn = planes[i].xy;
        } else {
            second = max(second, v);
        }
    }
    float blend = mix(2.0, 9.0, u);
    float s = first + max(0.0, 1.0 - abs(first - second) / blend) * blend * 0.25 * u;
    float2 z = abs(q) - size * 0.5 + 14.0;
    s = mix(s, length(max(z, 0.0)) + min(max(z.x, z.y), 0.0) - 14.0, smoothstep(0.55, 1.0, u));
    float al = 1.0 - smoothstep(-soft, soft, s - bevel);

    float2 e2 = e - float2(0.0, shadow * 0.55);
    e2 += axis * dot(e2, axis) * (1.0 / squash - 1.0);
    float d = -100000.0;
    for (int i = 0; i < 8; i++) d = max(d, dot(e2, planes[i].xy) - planes[i].z);
    float shade = 0.5 * min(1.0, shadow / 10.0)
        * (1.0 - smoothstep(-shadow * 0.5, shadow * 1.5 + 1.0, d));

    float3 col = float3(0.0);
    if (al > 0.0) {
        float2 uv = q / size + float2(0.5, 0.5 + focus);
        float3 V = float3(0.0, 0.0, 1.0);
        float3 N = normal;
        float ft = 0.0;
        float rd = dot(q, ridge.xy) - ridge.z;
        if (rd > 0.0) {
            N = normalize(float3(normal.xy / normal.z + 0.36 * (1.0 - u) * ridge.xy, 1.0));
        }
        if (s > 0.0) {
            ft = cut + 1.0;
            N = normalize(float3(kn * 2.1, 1.0));
        }
        float ed = (1.0 - smoothstep(0.4, 1.5, abs(s))) * (1.0 - u);
        if (s < 0.0) ed = max(ed, 0.7 * (1.0 - u) * (1.0 - smoothstep(0.2, 1.0, abs(rd))));
        if (s > 0.0) ed = max(ed, 1.0 - smoothstep(0.3, 1.3, first - second));
        float4 four = ft < 4.5 ? sidesLow : sidesHigh;
        float slot = ft < 4.5 ? ft - 1.0 : ft - 5.0;
        float k = slot < 0.5 ? four.x : slot < 1.5 ? four.y : slot < 2.5 ? four.z : four.w;
        float4 g = gem(id, ft, k, uv, kn, N, V, light, seed, ed, lod,
            ft > 0.0 ? 0.0 : smoothstep(0.55, 1.0, u));
        float3 bare = float3(0.11, 0.055, 0.19) * (0.6 + 0.9 * max(dot(N, light), 0.0))
            + ed * float3(0.20, 0.14, 0.30);
        col = mix(bare, g.rgb, g.a);
    }
    col = clamp(col, 0.0, 1.0);
    return half4(half3(col * al), half(al + (1.0 - al) * shade));
}
"""

private const val CellWidth = 384f
