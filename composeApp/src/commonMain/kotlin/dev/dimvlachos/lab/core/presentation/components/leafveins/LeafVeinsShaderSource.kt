package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.ui.LeafVeinsColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min

// The map scales are written out here and have to match LaceScale, ToneScale and GoldScale.
internal const val LeafVeinsShaderSource =
    """
    uniform shader lace;
    uniform shader tone;
    uniform shader sapA;
    uniform shader sapB;
    uniform shader gold;
    uniform float2 origin;
    uniform float wash;
    uniform float3 sapped1;
    uniform float3 sapped2;
    uniform float z;
    uniform float sq;
    uniform float dark;
    uniform float green;
    uniform float veil;
    uniform float3 paper;
    uniform float3 light;
    uniform float3 deep;
    uniform float3 warm;
    uniform float3 vein;
    uniform float3 bone;
    uniform float3 boneWarm;

    half4 main(float2 p) {
        float2 at = p - origin;
        float3 shade = tone.eval(at * 1.5).rgb;
        float3 line = lace.eval(at * 2.5).rgb;
        float read = gold.eval(at * 0.25).r;

        float washed = smoothstep(0.0, 0.17, shade.g + 0.17 - wash * 1.2);
        float3 a = smoothstep(float3(0.0), float3(0.13), sapped1 * 1.16 - sapA.eval(at * 1.5).rgb);
        float3 b = smoothstep(float3(0.0), float3(0.13), sapped2 * 1.16 - sapB.eval(at * 1.5).rgb);
        float flesh = max(washed, max(max(max(a.x, a.y), a.z), max(max(b.x, b.y), b.z)));

        float across = shade.b;
        float greened = smoothstep(0.0, 1.0, green * 1.6 - across * 0.6);
        float lit = clamp(
            shade.r + 0.10 * (across - 0.5) + 0.25 * pow(1.0 - sq, 4.0) * (line.b * 2.0 - 1.0),
            0.0,
            1.0);
        float3 body = mix(deep, light, smoothstep(0.12, 0.92, lit));
        body = mix(body, body * 0.5 + warm * 0.52, read * 0.62);
        body = mix(body, mix(body, vein, 0.6), (1.0 - smoothstep(0.0, 0.9, flesh)) * 0.8);
        float3 page = mix(paper, body, greened);
        float fold = smoothstep(0.09, 0.0, across) * 0.10 * (1.0 - z)
            + smoothstep(0.86, 1.0, across) * 0.10 * (1.0 - z);
        page *= 1.0 - fold * greened;
        float3 colour = page * flesh;
        float alpha = flesh;

        float3 skin = mix(bone, boneWarm, read);
        float film = (1.0 - flesh) * mix(0.13, 0.10, dark) * (0.6 + 0.8 * shade.r)
            * (1.0 + 0.8 * read);
        colour += skin * film;
        alpha += film;

        float fine = line.r * veil * mix(0.80, 0.26, flesh) * mix(1.0, 0.95, dark);
        float thick = line.g * veil
            * mix(0.88, 0.62 * smoothstep(0.62, 1.0, line.g) + 0.10, flesh);
        float3 fineInk = mix(skin, vein, flesh * 0.75);
        float3 thickInk = mix(skin * mix(0.82, 1.06, dark), vein, flesh);
        colour = colour * (1.0 - fine) + fineInk * fine;
        alpha = alpha * (1.0 - fine) + fine;
        colour = colour * (1.0 - thick) + thickInk * thick;
        alpha = alpha * (1.0 - thick) + thick;
        // Android cuts a shader's colour off at its alpha, and Skia does not.
        return half4(min(colour, float3(alpha)), alpha);
    }
    """

private const val Rows = 96
private const val Strips = 26

// The sheet has a column more at each edge, clear, so its rim fades.
private const val Columns = Strips + 3
private const val RimPixels = 1.3f

// The sheet's rows stand closer at the tips, where the outline turns fastest.
internal fun sheetRow(even: Float): Float = lerp(even, .5f - .5f * cos(even * PI.toFloat()), .85f)

// Owns [shader]: nothing else sets its uniforms.
internal class LeafBlade(
    private val shape: LeafVeinsShape,
    private val maps: LeafMaps,
    private val shader: PixelShader,
) {
    private val sheet = FloatArray((Rows + 1) * (Strips + 1) * LeafCorner)
    private val placed = FloatArray((Rows + 1) * (Strips + 1) * 2)
    val vertices = (Rows + 1) * Columns
    val positions = FloatArray(vertices * 2)
    private val leaf = FloatArray(vertices * 2)
    val vertexColours =
        IntArray(vertices) {
            val column = it % Columns
            if (column == 0 || column == Columns - 1) 0x00FFFFFF else -1
        }
    val indices = ShortArray(Rows * (Columns - 1) * 6)
    private val paint = Paint().also { it.color = Color.White }
    private var gold: ImageBitmap? = null
    private var bound = false

    init {
        val corner = FloatArray(LeafCorner)
        for (i in 0..Rows) {
            val down = sheetRow(i / Rows.toFloat())
            for (j in 0..Strips) {
                shape.sheetCorner(j / Strips.toFloat() * 2f - 1f, down, corner)
                corner.copyInto(sheet, (i * (Strips + 1) + j) * LeafCorner)
            }
        }
        var next = 0
        for (i in 0 until Rows) {
            for (j in 0 until Columns - 1) {
                val k = i * Columns + j
                for (vertex in
                    intArrayOf(k, k + 1, k + Columns, k + 1, k + Columns + 1, k + Columns)) {
                    indices[next++] = vertex.toShort()
                }
            }
        }
    }

    fun place(z: Float, scroll: Float, density: Float) {
        val corner = FloatArray(LeafCorner)
        for (i in 0 until placed.size / 2) {
            sheet.copyInto(corner, 0, i * LeafCorner, (i + 1) * LeafCorner)
            val at = shape.place(corner, z, scroll)
            placed[2 * i] = at.x * density
            placed[2 * i + 1] = at.y * density
        }
        for (i in 0..Rows) {
            val row = i * (Strips + 1)
            val out = i * Columns
            vertex(out, row, row, 0f)
            vertex(out + 1, row, row + 1, rim(row, row + 1))
            for (j in 1 until Strips) vertex(out + j + 1, row + j, row + j, 0f)
            vertex(
                out + Columns - 2,
                row + Strips,
                row + Strips - 1,
                rim(row + Strips, row + Strips - 1),
            )
            vertex(out + Columns - 1, row + Strips, row + Strips, 0f)
        }
    }

    private fun rim(from: Int, to: Int): Float {
        val length =
            hypot(placed[2 * to] - placed[2 * from], placed[2 * to + 1] - placed[2 * from + 1])
        return if (length > 0f) min(1f, RimPixels / length) else 1f
    }

    private fun vertex(out: Int, from: Int, to: Int, share: Float) {
        for (axis in 0..1) {
            positions[2 * out + axis] = lerp(placed[2 * from + axis], placed[2 * to + axis], share)
            leaf[2 * out + axis] =
                lerp(sheet[from * LeafCorner + 2 + axis], sheet[to * LeafCorner + 2 + axis], share)
        }
    }

    fun draw(
        canvas: Canvas,
        look: LeafLook,
        sap: FloatArray,
        read: ImageBitmap,
        colours: LeafVeinsColors,
        dark: Boolean,
        scroll: Float,
        density: Float,
    ) {
        place(look.z, scroll, density)
        // Here and not when the blade is made: that is off the main thread, and the shader is the
        // one thing a bake that was given up shares with the next.
        if (!bound) {
            bound = true
            shader.set("origin", maps.box.x, maps.box.y)
            shader.set("lace", maps.lace)
            shader.set("tone", maps.tone)
            shader.set("sapA", maps.sapA)
            shader.set("sapB", maps.sapB)
        }
        if (gold !== read) {
            gold = read
            shader.set("gold", read)
        }
        shader.set("wash", look.wash)
        shader.set("sapped1", sap[0], sap[1], sap[2])
        shader.set("sapped2", sap[3], sap[4], sap[5])
        shader.set("z", look.z)
        shader.set("sq", seqOf(look.z))
        shader.set("dark", if (dark) 1f else 0f)
        shader.set("green", look.green)
        shader.set("veil", look.lace)
        set("paper", colours.paper)
        set("light", colours.leafLight)
        set("deep", colours.leafDeep)
        set("warm", colours.leafGold)
        set("vein", colours.vein)
        set("bone", colours.skeleton)
        set("boneWarm", colours.skeletonGold)
        paint.shader = shader.shader()
        drawLeafMesh(canvas, positions, leaf, vertexColours, vertices, indices, indices.size, paint)
    }

    private fun set(name: String, colour: Color) =
        shader.set(name, colour.red, colour.green, colour.blue)
}
