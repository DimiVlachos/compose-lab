package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sqrt

// Texels of the crystal maps in one stone unit.
private const val MapTexels = 443f
internal const val LightHeight = .82f
internal const val LightReach = 1.3f
private const val CrystalCount = 10
private const val PebbleCount = 7

// The prototype places its pebbles and slanted facets with fract(sin(n * 127.1) * 43758.5453), on
// which no two processors agree. These are the numbers its own shader came to on the GPU that drew
// the reference pictures.
private val PebblePlaces =
    floatArrayOf(
        .70459f,
        .00781f,
        .84766f,
        .08398f,
        .74365f,
        .14062f,
        .44141f,
        .80078f,
        .72949f,
        .28125f,
        .05078f,
        .3125f,
        .70312f,
        .44281f,
    )

// Four of a crystal's eight slanted sides in each table.
internal val LowSides =
    floatArrayOf(
        .21094f,
        .76562f,
        .95215f,
        .85742f,
        .07031f,
        .70508f,
        .27002f,
        .40234f,
        .57421f,
        .10352f,
        .58593f,
        .60937f,
        .41798f,
        .2699f,
        .27344f,
        .75f,
        .11524f,
        .9375f,
        .7539f,
        .93164f,
        .7163f,
        .48048f,
        .82031f,
        .67871f,
        .07227f,
        .04688f,
        .8789f,
        .27393f,
        .89258f,
        .87891f,
        .76367f,
        .2793f,
        .56249f,
        .92187f,
        .14038f,
        .78906f,
        .76562f,
        .23242f,
        .28613f,
        .01953f,
    )

internal val HighSides =
    floatArrayOf(
        .44923f,
        .30273f,
        .44141f,
        .0625f,
        .41798f,
        .31031f,
        .23047f,
        .60546f,
        .65625f,
        .5957f,
        .63672f,
        .52734f,
        .62011f,
        .22656f,
        .30079f,
        .0625f,
        .7793f,
        .49609f,
        .52734f,
        .0506f,
        .69336f,
        .46484f,
        .11524f,
        .05469f,
        .03516f,
        .53516f,
        .43213f,
        .85938f,
        .46485f,
        .21289f,
        .36328f,
        .48048f,
        .25781f,
        .31934f,
        .95703f,
        .46094f,
        .55468f,
        .11621f,
        .33985f,
        .26172f,
    )

internal data class GeodeStoneFrame(
    val pose: GeodePose,
    val sandDim: Float,
    val light: GeodeLight = GeodeLight.Rest,
    // 0 while there are none.
    val photos: Float = 1f,
    val lifted: Int = -1,
    val lift: Float = 0f,
    val lit: Float = smoothStep(0f, .42f, pose.open),
    val spill: Float = smoothStep(0f, .07f, pose.open) * (1f - smoothStep(.1f, .62f, pose.open)),
)

// Its colours never pass its alpha, which Android would cut them to.
internal class GeodeStoneShader(private val shader: PixelShader) {
    private var boundMaps: GeodeMaps? = null
    private var boundPhotos: GeodePhotos? = null
    private var photosBound = false
    private val none by lazy { imageBitmapOf(IntArray(1), 1, 1) }

    init {
        val crystals = GeodeShape.crystals
        val boxes = FloatArray(CrystalCount * 4)
        val facets = FloatArray(CrystalCount * 3)
        val focus = FloatArray(CrystalCount)
        crystals.forEachIndexed { i, crystal ->
            boxes[4 * i] = crystal.center.x
            boxes[4 * i + 1] = crystal.center.y
            boxes[4 * i + 2] = crystal.size.width
            boxes[4 * i + 3] = crystal.size.height
            facets[3 * i] = crystal.tilt.x
            facets[3 * i + 1] = crystal.tilt.y
            facets[3 * i + 2] = crystal.random
            focus[i] = crystal.focus
        }
        shader.set("crystals", boxes)
        shader.set("facets", facets)
        shader.set("focus", focus)
        setPebbles()
        shader.set("sidesLow", LowSides)
        shader.set("sidesHigh", HighSides)
    }

    // px is one pixel of the target in the scope's units: more than 1 in a smaller layer.
    fun DrawScope.drawStone(
        frame: GeodeStoneFrame,
        maps: GeodeMaps,
        photos: GeodePhotos?,
        px: Float = 1f,
    ) {
        bind(maps, photos)
        val pose = frame.pose
        val tile = pose.tile
        val lx = frame.light.x.coerceIn(-LightReach, LightReach)
        val ly = frame.light.y.coerceIn(-LightReach, LightReach)
        val length = sqrt(lx * lx + ly * ly + LightHeight * LightHeight)
        val lift = frame.lift.coerceIn(0f, 1f)

        shader.set("tile", tile.left, tile.top, tile.width, tile.height)
        shader.set("radius", pose.radius)
        shader.set("center", pose.center.x, pose.center.y)
        shader.set("unit", pose.unit)
        shader.set("px", px)
        shader.set("dp", density)
        shader.set("turn", cos(pose.tilt), sin(pose.tilt))
        shader.set("hinge", cos(pose.hinge), sin(pose.hinge))
        shader.set("grow", pose.grow)
        shader.set("lit", frame.lit)
        shader.set("spill", frame.spill)
        shader.set("sandDim", frame.sandDim)
        shader.set("photoDim", smoothStep(0f, 1f, lift))
        shader.set("parallax", -lx / length * .1f * pose.grow, ly / length * .08f * pose.grow)
        shader.set("light", lx / length, ly / length, LightHeight / length)
        shader.set("lifted", if (lift > .0005f) frame.lifted.toFloat() else -9f)
        shader.set("lift", lift)
        shader.set("photos", if (photos == null) 0f else frame.photos)
        shader.set("small", (log2(MapTexels * px / pose.unit) / 2f).coerceIn(0f, 1f))

        // One pixel more each way, where the shader smooths the tile's rounded edge.
        drawRect(
            brush = ShaderBrush(shader.shader()),
            topLeft = tile.topLeft - Offset(px, px),
            size = Size(tile.width + 2 * px, tile.height + 2 * px),
        )
    }

    // A uniform holds its image until it is given another.
    fun forget() {
        photosBound = false
        boundPhotos = null
        shader.set("photoMap", none)
        shader.set("photoSmall", none)
    }

    private fun setPebbles() {
        val places = FloatArray(PebbleCount * 4)
        val looks = FloatArray(PebbleCount * 2)
        for (i in 0 until PebbleCount) {
            val x = PebblePlaces[2 * i]
            val y = PebblePlaces[2 * i + 1]
            val around = i * .93f + .5f
            val away = 1.02f + .42f * x
            places[4 * i] = cos(around) * 1.52f * away
            places[4 * i + 1] = sin(around) * 1.06f * away
            places[4 * i + 2] = cos(y * 3f)
            places[4 * i + 3] = sin(y * 3f)
            looks[2 * i] = .035f + .075f * x * y
            looks[2 * i + 1] = y
        }
        shader.set("pebbles", places)
        shader.set("pebbleLooks", looks)
    }

    private fun bind(maps: GeodeMaps, photos: GeodePhotos?) {
        if (maps !== boundMaps) {
            boundMaps = maps
            shader.set("sandStrip", maps.sand)
            shader.set("normalMap", maps.normal)
            shader.set("normalSmall", maps.normalSmall)
            shader.set("heightMap", maps.height)
            shader.set("heightSmall", maps.heightSmall)
            shader.set("idMap", maps.id, smooth = false)
            shader.set("agateMap", maps.agate)
            shader.set("agateSmall", maps.agateSmall)
            shader.set("skinMap", maps.skin)
            shader.set("skinSmall", maps.skinSmall)
        }
        if (!photosBound || photos !== boundPhotos) {
            photosBound = true
            boundPhotos = photos
            val full: ImageBitmap = photos?.full ?: none
            val half: ImageBitmap = photos?.half ?: none
            shader.set("photoMap", full)
            shader.set("photoSmall", half)
        }
    }
}

// The light on a photo crystal, shared by the stone and the lifted crystal, which each say how a
// photo is read.
internal const val GeodeGemSource =
    """
float3 env(float3 r, float3 L) {
    float up = 0.5 - 0.5 * r.y;
    float3 e = mix(float3(0.10, 0.06, 0.15), float3(0.50, 0.45, 0.60), up * up);
    e += float3(1.25, 1.08, 0.84) * pow(max(dot(r, L), 0.0), 26.0) * 1.5;
    e += float3(0.95, 0.55, 0.42) * 0.4
        * pow(max(dot(r, normalize(float3(-L.x, -L.y * 0.4 + 0.3, 0.7))), 0.0), 9.0);
    return e;
}

// One face of a photo crystal: ft 0 is the flat front, anything else a slanted side. flatten goes to
// 1 as a front becomes a plain photo. The alpha is 0 where there is no photo.
float4 gem(float id, float ft, float k, float2 uv, float2 kn, float3 N, float3 V, float3 L,
    float rn, float ed, float lod, float flatten) {
    float3 R = reflect(-V, N);
    float nv = max(dot(N, V), 0.0);
    float F = 0.045 + 0.6 * pow(max(1.0 - nv, 0.0), 4.0);
    float3 e = env(R, L);
    float df = max(dot(N, L), 0.0);
    if (ft < 0.5) {
        float2 off = N.xy * 0.10 * (1.0 - flatten);
        float2 split = ((uv - 0.5) * 0.022 + N.xy * 0.012) * (1.0 - flatten);
        float4 mid = photoBetween(id, uv + off, lod);
        float3 q = float3(photoBetween(id, uv + off - split, lod).r, mid.g,
            photoBetween(id, uv + off + split, lod).b);
        float2 w = float2(dot(uv, float2(0.8, 0.6)), dot(uv, float2(-0.55, 0.83)));
        float flaw = (1.0 - smoothstep(0.0, 0.02, abs(fract(w.x * 1.3 + rn * 3.0) - 0.5) - 0.016))
            * 0.10
            + (1.0 - smoothstep(0.0, 0.5, abs(fract(w.y * 0.9 + rn * 5.0) - 0.5))) * 0.06;
        float3 g = q * (0.86 + 0.46 * df) + float3(0.80, 0.70, 1.0) * flaw * df;
        g += e * F * 0.8;
        g += float3(1.0, 0.93, 0.82) * 0.20 * smoothstep(0.95, 1.0, dot(R, L));
        g += ed * float3(0.95, 0.86, 1.0) * (0.18 + 0.5 * df);
        return float4(mix(g, q, flatten), mid.a);
    }
    float2 m = uv - kn * (0.30 + 0.22 * k);
    m = mix(m, float2(1.0 - m.x, m.y), step(0.5, k));
    float2 split = kn * 0.03;
    float4 mid = photoSmallAt(id, m);
    float3 q = float3(photoSmallAt(id, m - split).r, mid.g, photoSmallAt(id, m + split).b);
    float3 body = mix(q * 1.15,
        float3(0.62, 0.46, 0.88) * (dot(q, float3(0.33)) * 0.9 + 0.28), 0.42);
    float inside = pow(max(dot(reflect(refract(-V, N, 0.66),
        normalize(float3(k - 0.5, rn - 0.5, 0.8))), float3(-L.xy, L.z)), 0.0), 2.0);
    float3 g = body * (0.24 + 0.95 * df + 0.35 * inside);
    g += e * F * 1.6 + float3(1.0, 0.95, 0.9) * 0.42 * pow(max(dot(R, L), 0.0), 18.0);
    g += ed * float3(1.0, 0.93, 1.0) * (0.14 + 0.5 * df);
    return float4(g, mid.a);
}
"""

internal const val GeodeStoneSource =
    """
uniform float4 tile;
uniform float radius;
uniform float2 center;
uniform float unit;
uniform float px;
uniform float dp;
uniform float2 turn;
uniform float2 hinge;
uniform float grow;
uniform float lit;
uniform float spill;
uniform float sandDim;
uniform float photoDim;
uniform float2 parallax;
uniform float3 light;
uniform float lifted;
uniform float lift;
uniform float photos;
uniform float small;
uniform float4 crystals[10];
uniform float3 facets[10];
uniform float focus[10];
uniform float4 pebbles[7];
uniform float2 pebbleLooks[7];
uniform float4 sidesLow[10];
uniform float4 sidesHigh[10];
uniform shader sandStrip;
uniform shader normalMap;
uniform shader normalSmall;
uniform shader heightMap;
uniform shader heightSmall;
uniform shader idMap;
uniform shader agateMap;
uniform shader agateSmall;
uniform shader skinMap;
uniform shader skinSmall;
uniform shader photoMap;
uniform shader photoSmall;

// Half a stone is 1 wide: its half height and half depth, the camera's distance and the cavity's
// depth.
const float B = 0.67;
const float C = 0.74;
const float NN = 2.35;
const float DM = 7.0;
const float DX = 0.42;
const float2 MAP_FROM = float2(-1.12, -1.58);
const float2 MAP_SPAN = float2(2.24, 3.16);
const float2 MAP_SIZE = float2(992.0, 1400.0);
const float2 MAP_SMALL = float2(248.0, 350.0);
const float3 SUN = float3(-0.50, 0.60, 0.62);

float h2(float2 p) {
    p = fract(p * float2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

float vn(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + float2(1.0, 0.0)), f.x),
        mix(h2(i + float2(0.0, 1.0)), h2(i + float2(1.0, 1.0)), f.x), f.y);
}

float wob(float3 p) {
    return 1.0 + 0.034 * sin(2.1 * p.x + 1.3 + p.z * 1.3) + 0.026 * sin(3.3 * p.z - 1.9 * p.x + 0.6)
        + 0.02 * sin(4.2 * p.y + 2.4 * p.x);
}

float rho(float3 p) {
    float3 a = abs(p) / float3(1.0, B, C);
    return pow(pow(a.x, NN) + pow(a.y, NN) + pow(a.z, NN), 1.0 / NN) * wob(p);
}

float3 grho(float3 p) {
    float3 a = max(abs(p) / float3(1.0, B, C), 0.0001);
    float r = pow(pow(a.x, NN) + pow(a.y, NN) + pow(a.z, NN), 1.0 / NN);
    return sign(p) * pow(a / r, float3(NN - 1.0)) / float3(1.0, B, C);
}

float2 octE(float3 n) {
    n /= abs(n.x) + abs(n.y) + abs(n.z);
    if (n.z >= 0.0) return n.xy;
    return (1.0 - abs(n.yx)) * float2(n.x < 0.0 ? -1.0 : 1.0, n.y < 0.0 ? -1.0 : 1.0);
}

float3 octD(float2 e) {
    float3 n = float3(e, 1.0 - abs(e.x) - abs(e.y));
    if (n.z < 0.0) {
        n.xy = (1.0 - abs(n.yx)) * float2(n.x < 0.0 ? -1.0 : 1.0, n.y < 0.0 ? -1.0 : 1.0);
    }
    return normalize(n);
}

float3 sandFull(float2 uv) { return float3(sandStrip.eval(fract(uv) * 512.0 + 4.0).rgb); }

float3 sandHalf(float2 uv) {
    return float3(sandStrip.eval(fract(uv) * 256.0 + float2(524.0, 4.0)).rgb);
}

float3 sandQuarter(float2 uv) {
    return float3(sandStrip.eval(fract(uv) * 128.0 + float2(788.0, 4.0)).rgb);
}

float3 normalAt(float2 t) {
    float3 a = float3(normalMap.eval(t * MAP_SIZE).rgb);
    if (small > 0.0) a = mix(a, float3(normalSmall.eval(t * MAP_SMALL).rgb), small);
    return a;
}

float3 heightAt(float2 t) {
    float3 a = float3(heightMap.eval(t * MAP_SIZE).rgb);
    if (small > 0.0) a = mix(a, float3(heightSmall.eval(t * MAP_SMALL).rgb), small);
    return a;
}

float3 agateAt(float2 t) {
    float3 a = float3(agateMap.eval(t * MAP_SIZE).rgb);
    if (small > 0.0) a = mix(a, float3(agateSmall.eval(t * MAP_SMALL).rgb), small);
    return a;
}

// The march reads one size only.
float depthAt(float2 q) {
    float2 t = (q - MAP_FROM) / MAP_SPAN;
    float h = small < 0.5 ? float(heightMap.eval(t * MAP_SIZE).r)
        : float(heightSmall.eval(t * MAP_SMALL).r);
    return (1.0 - h) * DX;
}

float3 skinAt(float2 at) {
    float3 a = float3(skinMap.eval(at * 1024.0).rgb);
    // Half as much of the small copy as the maps take: the prototype works its skin out unfiltered,
    // and the whole share smooths its grain away.
    if (small > 0.0) a = mix(a, float3(skinSmall.eval(at * 256.0).rgb), 0.5 * small);
    return a;
}

float4 photoAt(float n, float2 uv) {
    float row = floor((n + 0.5) / 5.0);
    float2 at = float2(n - 5.0 * row, row) + clamp(uv, 0.004, 0.996);
    return float4(photoMap.eval(at * float2(384.0, 480.0)));
}

float4 photoSmallAt(float n, float2 uv) {
    float row = floor((n + 0.5) / 5.0);
    float2 at = float2(n - 5.0 * row, row) + clamp(uv, 0.004, 0.996);
    return float4(photoSmall.eval(at * float2(192.0, 240.0)));
}

float4 photoBetween(float n, float2 uv, float lod) {
    if (lod <= 0.0) return photoAt(n, uv);
    if (lod >= 1.0) return photoSmallAt(n, uv);
    return mix(photoAt(n, uv), photoSmallAt(n, uv), lod);
}

float roundBox(float2 q, float2 h, float r) {
    q = abs(q) - h + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float3 sandColour(float2 u) {
    float k = log2(unit / px / 512.0 * 1.9);
    float k0 = floor(k);
    float f = k - k0;
    float2 w = float2(0.13, 0.41);
    // The two reads are one level apart, at 0.93 - f and 1.93 - f.
    float level = clamp(0.926 - f, 0.0, 1.0);
    float2 fine = u * exp2(k0) + w;
    float2 broad = u * exp2(k0 + 1.0) + w;
    float3 s = mix(mix(sandFull(fine), sandHalf(fine), level),
        mix(sandHalf(broad), sandQuarter(broad), level), f);
    float n = vn(u * float2(1.3, 2.1) + 3.0);
    float ripple = sin((u.y * 1.1 + u.x * 0.35 + n * 1.2) * 5.4);
    float grit = vn(u * float2(2.7, 6.0) + 8.0);
    s *= 1.0 + 0.085 * ripple * (0.5 + n) + 0.12 * (grit - 0.5);
    s = mix(s, s * float3(0.93, 0.90, 0.88), smoothstep(0.5, 0.8, vn(u * 1.1 + 17.0)));
    for (int i = 0; i < 7; i++) {
        float2 e = u - pebbles[i].xy;
        float ca = pebbles[i].z;
        float sa = pebbles[i].w;
        float z = pebbleLooks[i].x;
        float tone = pebbleLooks[i].y;
        float2 q = float2(ca * e.x + sa * e.y, (-sa * e.x + ca * e.y) * 1.4) / z;
        float2 o = e - float2(z * 0.5, z * 0.6);
        float2 shade = float2(ca * o.x + sa * o.y, (-sa * o.x + ca * o.y) * 1.4) / z;
        s *= 1.0 - 0.42 * (1.0 - smoothstep(0.6, 1.35, length(shade)));
        float l = length(q);
        float soft = px / (unit * z) * 1.4;
        float3 stone = mix(float3(0.50, 0.45, 0.41), float3(0.80, 0.73, 0.66), tone);
        float facing = dot(float3(e / z, sqrt(max(0.0, 1.0 - l * l))), float3(-0.5, -0.55, 0.67));
        s = mix(s, stone * (0.62 + 0.45 * clamp(facing, 0.0, 1.0)),
            1.0 - smoothstep(1.0 - soft, 1.0 + soft, l));
    }
    return s;
}

$GeodeGemSource
half4 main(float2 p) {
    float2 halfTile = tile.zw * 0.5;
    float mask = 1.0 - smoothstep(-0.5 * px, 0.5 * px,
        roundBox(p - tile.xy - halfTile, halfTile, radius));
    if (mask <= 0.0) return half4(0.0);
    float2 u = (p - center) / unit;
    u = float2(turn.x * u.x + turn.y * u.y, -turn.y * u.x + turn.x * u.y);
    float2 uw = u;
    u.y += (0.024 * sin(u.x * 3.4 + 0.8) + 0.012 * sin(u.x * 9.1))
        * (1.0 - smoothstep(0.0, 0.5, grow));
    float sd = u.y < 0.0 ? -1.0 : 1.0;
    float X = u.x;
    float Y = abs(u.y);
    float ct = hinge.x;
    float st = hinge.y;
    // The stone space of this half: y into the half, z from the hinge.
    float3 ro = float3(0.0, -DM * st, DM * ct);
    float3 rd = float3(X, Y * ct + DM * st, Y * st - DM * ct);
    float3 cz = float3(0.0, 0.0, C);
    float3 iv = 1.0 / float3(1.0, B, C);
    float3 oe = (ro - cz) * iv;
    float3 de = rd * iv;
    float tm = -dot(oe, de) / dot(de, de);
    float tf = DM * st / max(rd.y, 0.00001);
    float ts = max(tm, tf);
    float m = rho(ro + rd * ts - cz) - 1.0;
    float onePx = px / unit;
    float wm = max(1.2 * onePx, 0.0001) * 1.1;
    float aS = 1.0 - smoothstep(-wm * 0.6, wm * 0.6, m);
    float3 q = ro + rd * tf - cz;
    q.y = 0.0;
    float E = rho(q) - 1.0;
    // The cut face's edge is as wide as the face's slope on screen: seen at a grazing angle, one
    // pixel spans far more of it.
    float dt = -tf * ct / max(Y * ct + DM * st, 0.00001);
    float dz = tf * st + (Y * st - DM * ct) * dt;
    float3 gE = grho(q);
    float wf = max(0.8 * onePx * length(float2(gE.x * tf, gE.x * X * dt + gE.z * dz)), 0.0001);
    float aF = (1.0 - smoothstep(-wf, wf, E)) * smoothstep(0.0005, 0.03, st);
    if (tf > tm) aS = 1.0 - smoothstep(-wf, wf, m);

    float3 col = float3(0.0);
    if (aS < 1.0) {
        col = sandColour(uw);
        float ry = mix(B, C, st);
        float yc = C * st;
        float2 a = uw - float2(0.13, 0.15) * mix(1.0, 0.8, grow);
        float2 wide = a / float2(1.05, ry * 1.08);
        float s = min(length(wide - float2(0.0, yc / ry)), length(wide + float2(0.0, yc / ry)));
        float blur = mix(0.30, 0.42, grow);
        col *= 1.0 - 0.62 * (1.0 - smoothstep(1.0 - blur, 1.0 + blur * 0.8, s));
        float2 close = uw / float2(1.06, ry * 1.06);
        float s0 = min(length(close - float2(0.0, yc / ry)), length(close + float2(0.0, yc / ry)));
        col *= 1.0 - 0.45 * (1.0 - smoothstep(0.94, 1.12, s0));
        float3 dusk = col * float3(0.86, 0.80, 1.0) * sandDim;
        col = mix(col, dusk, smoothstep(0.0, 0.8, grow));
        if (lit > 0.01) {
            float2 oc = uw - float2(0.0, uw.y / sqrt(uw.y * uw.y + 0.06) * C * st);
            float ol = length(oc);
            float2 od = oc / max(ol, 0.01);
            float2 rot = float2(light.x, -light.y) * 0.5;
            float n1 = vn(od * 5.5 + rot * 2.0 + 3.0);
            float n2 = vn(od * 13.0 + rot * 3.0 + 9.0);
            float n3 = vn(float2(dot(od, float2(3.1, 1.7)), ol * 3.0) + rot);
            float ray = smoothstep(0.45, 0.95, n1) * 0.7 + smoothstep(0.55, 1.0, n2) * 0.6 * n3;
            float fall = exp(-max(0.0, s0 - 0.95) * 3.0);
            float3 tint = mix(float3(0.80, 0.50, 0.92), float3(1.0, 0.74, 0.52),
                smoothstep(0.35, 0.65, n3));
            col += (col * 1.5 + 0.10)
                * (tint * ray * 0.9 + float3(0.52, 0.32, 0.60) * 0.40) * fall * lit;
        }
    }
    if (aS > 0.0) {
        float3 sk = float3(0.0);
        float3 fc = float3(0.0);
        if (aF < 1.0) {
            float3 mid = oe + de * tm;
            float t = max(tf, tm - sqrt(max(0.0, 1.06 - dot(mid, mid)) / dot(de, de)));
            for (int i = 0; i < 4; i++) {
                float3 at = ro + rd * t - cz;
                float f = rho(at) - 1.0;
                float g = dot(grho(at), rd);
                t -= clamp(f / min(g, -0.25), -0.12, 0.12);
            }
            t = min(max(t, tf), max(tm, tf));
            float3 P = ro + rd * t - cz;
            float3 Q = float3(P.x, sd * P.y, P.z);
            float3 N0 = normalize(grho(P));
            float3 flip = float3(1.0, sd, 1.0);
            float3 skin = skinAt(octE(normalize(Q / float3(1.0, B, C))) * 0.5 + 0.5);
            float3 N = octD(octE(N0 * flip) + (skin.gb - 0.5) * 0.5) * flip;
            float3 Nw = float3(N.x, (N.y * ct + N.z * st) * -sd, N.z * ct - N.y * st);
            float df = dot(Nw, normalize(SUN));
            float3 base = skin.r * float3(1.0, 0.987, 0.953);
            sk = base * (0.34 + 0.80 * smoothstep(-0.35, 1.0, df)) * float3(1.02, 1.0, 0.97);
            sk *= mix(0.50, 1.0, smoothstep(0.0, 0.62, Nw.z));
            sk += float3(0.20, 0.15, 0.10) * 0.30
                * (1.0 - smoothstep(-0.6, 0.3, Nw.y + Nw.x * -0.6)) * (1.0 - Nw.z);
            sk *= mix(1.0, mix(sandDim, 1.0, 0.45), smoothstep(0.1, 0.9, grow));
            // The hairline, measured in dp.
            float sy = Y * unit / dp;
            float closed = 1.0 - smoothstep(0.0, 0.10, st);
            float line = (1.0 - smoothstep(0.35, 1.15, sy)) * closed;
            sk *= 1.0 - line * 0.30;
            sk += 0.055 * closed * (1.0 - smoothstep(1.3, 2.2, sy)) * smoothstep(0.9, 1.4, sy)
                * step(0.0, u.y);
            sk += float3(0.92, 0.62, 0.80) * spill * exp(-max(0.0, P.y) / 0.13) * 0.42;
        }
        if (aF > 0.0) {
            // The face's own axes: x right, y down the open page, z out of the face.
            float2 qf = float2(q.x, sd * (q.z + C));
            float3 ax = sd < 0.0 ? float3(0.0, -st, -ct) : float3(0.0, -st, ct);
            float3 up = sd < 0.0 ? float3(0.0, -ct, st) : float3(0.0, ct, st);
            float3 L0 = float3(light.x, dot(light, ax), dot(light, up));
            float3 L = normalize(float3(
                L0.xy * 1.35 - float2(qf.x, (abs(qf.y) - C) * sd) * 0.55 * st, max(L0.z, 0.35)));
            float2 slope = clamp(float2(rd.x, sd * rd.z) / max(rd.y, 0.05) + parallax, -2.6, 2.6);
            float3 V = normalize(float3(-slope, 1.0));
            float dep = 0.0;
            float first = depthAt(qf);
            if (first > 0.006) {
                // Five steps down, then one closer look between the two around the floor.
                float d = 0.0;
                float before = 0.0;
                float above = first;
                float below = 0.0;
                bool hit = false;
                for (int i = 0; i < 5; i++) {
                    d += DX / 5.0;
                    float gap = depthAt(qf + slope * d) - d;
                    if (gap <= 0.0) {
                        below = gap;
                        hit = true;
                        break;
                    }
                    before = d;
                    above = gap;
                }
                dep = d;
                if (hit) {
                    float guess = mix(before, d, above / (above - below));
                    float gap = depthAt(qf + slope * guess) - guess;
                    dep = gap > 0.0 ? mix(guess, d, gap / (gap - below))
                        : mix(before, guess, above / (above - gap));
                }
            }
            float2 Q = qf + slope * dep;
            float2 t = (Q - MAP_FROM) / MAP_SPAN;
            float3 a = normalAt(t);
            float3 hm = heightAt(t);
            float3 N = float3(a.rg * 2.0 - 1.0, 0.0);
            N.z = sqrt(max(0.02, 1.0 - dot(N.xy, N.xy)));
            N = normalize(N);
            float rim = hm.g;
            if (rim > 0.5 && dep < 0.03) {
                float3 agate = agateAt(t);
                float3 R = reflect(-V, N);
                float wv = (vn(Q * 7.0) - 0.5) * 0.12;
                float hs = max(dot(normalize(R + float3(wv, -wv, 0.0)), L), 0.0);
                fc = agate * (0.34 + 0.52 * max(dot(N, L), 0.0));
                fc = mix(fc, fc * fc * 1.35 + fc * 0.1, 0.25);
                fc += float3(1.0, 0.95, 0.86)
                    * (0.17 * smoothstep(0.93, 0.998, hs) + 0.06 * pow(hs, 8.0));
                fc += agate * float3(0.9, 0.7, 1.0) * 0.06;
            } else {
                float3 mark = float3(idMap.eval(t * MAP_SIZE).rgb);
                float code = floor(mark.r * 255.0 + 0.5);
                float pid = floor((code + 0.5) / 16.0);
                float ft = code - pid * 16.0;
                float ed = rim < 0.5 ? hm.b : 0.0;
                if (pid > 0.5) {
                    int n = int(pid - 0.5);
                    float4 box = float4(0.0);
                    float3 facet = float3(0.0);
                    float shift = 0.0;
                    float4 low = float4(0.0);
                    float4 high = float4(0.0);
                    for (int i = 0; i < 10; i++) {
                        if (i == n) {
                            box = crystals[i];
                            facet = facets[i];
                            shift = focus[i];
                            low = sidesLow[i];
                            high = sidesHigh[i];
                        }
                    }
                    // Dark amethyst until there is a photo, and while it is out.
                    float3 bare = float3(0.11, 0.055, 0.19) * (0.6 + 0.9 * max(dot(N, L), 0.0))
                        + ed * float3(0.20, 0.14, 0.30);
                    fc = bare;
                    float show = photos * smoothstep(0.0, 0.1, lit);
                    if (show > 0.0) {
                        float2 uv = (Q - box.xy) / box.zw + float2(0.5, 0.5 + shift);
                        float4 four = ft < 4.5 ? low : high;
                        float slot = ft < 4.5 ? ft - 1.0 : ft - 5.0;
                        float k = slot < 0.5 ? four.x
                            : slot < 1.5 ? four.y : slot < 2.5 ? four.z : four.w;
                        float4 g = gem(pid - 1.0, ft, k, uv,
                            normalize(N.xy / N.z + facet.xy + 0.0001), N, V, L,
                            ft < 0.5 ? facet.z : mark.g, ed,
                            clamp(log2(384.0 * onePx / box.z), 0.0, 1.0), 0.0);
                        fc = mix(fc, g.rgb, show * g.a);
                    }
                    if (abs(pid - 1.0 - lifted) < 0.5) {
                        fc = mix(fc, bare, smoothstep(0.0, 0.35, lift) * 0.92);
                    }
                } else {
                    float k = hm.r;
                    float3 T = refract(-V, N, 0.66);
                    float3 mm = normalize(float3(mark.g - 0.5, mark.b - 0.5, 0.62));
                    float inside = pow(max(dot(reflect(T, mm), float3(-L.xy, L.z)), 0.0), 2.5);
                    float df = max(dot(N, L), 0.0);
                    float hh = smoothstep(0.12, 0.98, k) + (mark.g - 0.5) * 0.34;
                    float3 bs = mix(float3(0.13, 0.04, 0.27), float3(0.42, 0.21, 0.66),
                        smoothstep(0.0, 0.55, hh));
                    bs = mix(bs, float3(0.74, 0.60, 0.90), smoothstep(0.55, 1.15, hh));
                    bs = mix(bs, float3(0.90, 0.72, 0.62), smoothstep(0.82, 1.0, k) * 0.5);
                    float3 R = reflect(-V, N);
                    fc = bs * (0.17 + 0.70 * df + 1.15 * inside)
                        + env(R, L) * (0.06 + 0.5 * pow(max(1.0 - dot(N, V), 0.0), 4.0));
                    fc += ed * bs * 0.55 * (0.3 + df);
                    float3 sR = reflect(-V,
                        normalize(N + (float3(mark.g, mark.b, 0.5) - 0.5) * 0.5));
                    float sp = smoothstep(0.955, 1.0, dot(sR, L)) * smoothstep(0.35, 0.8, mark.b);
                    fc += float3(1.0, 0.94, 0.98) * sp * 0.95;
                }
                float shade = a.b;
                fc *= mix(0.35, 1.0, shade);
                fc += float3(0.34, 0.15, 0.42) * (1.0 - shade) * 0.22;
            }
            float3 over = max(fc - 0.70, 0.0);
            fc = min(fc, 0.70) + 0.30 * (1.0 - exp(-over / 0.30));
            fc *= mix(0.10, 1.0, lit);
            fc *= 1.0 - 0.72 * photoDim;
        }
        float heart = length(float2(q.x, q.z / C));
        fc += mix(float3(0.62, 0.30, 0.86), float3(1.0, 0.74, 0.52),
            1.0 - smoothstep(0.2, 0.95, heart))
            * spill * 0.80 * (1.0 - smoothstep(0.25, 1.02, heart)) * (1.0 - 0.6 * fc);
        col = mix(col, mix(sk, fc, aF), aS);
    }
    col *= 1.0 - 0.30 * photoDim * (1.0 - aS);
    // A printed photo at rest: a slight fall-off to the corners.
    float2 vv = (p - tile.xy) / tile.zw - 0.5;
    col *= 1.0 - 0.30 * dot(vv, vv) * (1.0 - 0.4 * grow);
    return half4(half3(clamp(col, 0.0, 1.0) * mask), half(mask));
}
"""
