package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorBrass
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import kotlin.math.abs
import kotlin.math.exp

// Everything is drawn in dp. The card's contents and the mirror come from one bake, which is drawn
// stretched over the new layout until the next one is ready.
internal class SecretMirrorPainter(
    val art: SecretMirrorArtwork,
    private val text: MirrorText,
) {
    private val inks = List(3) { MirrorInkMesh(seed = it + 1) }
    private val body = MirrorBodyMesh()
    private val brass = MeshBatch(art.reflected, art.scale, art.reflectedBorder.toFloat())
    private val fan = MirrorFanMesh()
    private val sheen = MirrorSheenMesh()
    private val light = MeshBatch(sheenTexture(), through = null, adds = true)
    private val colors: SecretMirrorColors = art.colors

    // Kept, because Android's OpenGL renderer makes a new mask for every new path.
    private val outline =
        Path().apply {
            val card = art.layout.card
            addRoundRect(RoundRect(0f, 0f, card.width, card.height, CornerRadius(CardCorner)))
        }
    private val trends =
        text.trends.mapIndexed { i, trend ->
            MirrorTrend(trend, art.layout.card.width, art.layout.rowHeight * (i + .5f))
        }
    private val icons = List(text.scenery.tabs.size, ::tabIcon)

    fun DrawScope.draw(layout: MirrorLayout, progress: Float, pose: MirrorPose, glint: Float) {
        drawRect(colors.background)
        val stageWidth = size.width / density
        val stageHeight = size.height / density
        scale(density, density, Offset.Zero) {
            header(layout, progress)
            card(layout, progress)
            if (layout.showActions) actions(layout)
            if (!layout.wide) tabs(stageWidth, stageHeight)
            eye(layout.eye, smoothstep(0f, 1f, progress))
        }
        mirror(layout, pose, glint)
    }

    private fun DrawScope.line(
        layout: TextLayoutResult,
        x: Float,
        baseline: Float,
        k: Float,
        color: Color,
    ) {
        drawIntoCanvas { it.drawLine(layout, x, baseline, k, color) }
    }

    private fun DrawScope.centered(
        layout: TextLayoutResult,
        x: Float,
        baseline: Float,
        color: Color,
    ) {
        val wide = layout.multiParagraph.getLineWidth(0) / text.density
        line(layout, x - wide / 2f, baseline, text.density, color)
    }

    private fun DrawScope.header(layout: MirrorLayout, progress: Float) {
        val scenery = text.scenery
        val baseline = layout.titleBaseline
        line(scenery.title, 18f, baseline, text.density, colors.text)
        val wide = scenery.title.multiParagraph.getLineWidth(0) / text.density
        val x = if (layout.wide) 18f + wide + 8f else 18f
        val under = if (layout.wide) baseline else baseline + 21f
        val rolled = smoothstep(0f, 1f, progress) * 22f
        clipRect(0f, under - 15f, layout.park.x - 34f, under + 7f) {
            line(scenery.bank, x, under - rolled, text.density, colors.muted)
            line(scenery.hint, x, under + 22f - rolled, text.density, colors.muted)
        }
    }

    private fun DrawScope.image(
        bitmap: ImageBitmap,
        at: Offset,
        acrossScale: Float,
        downScale: Float = acrossScale,
        blend: BlendMode = BlendMode.SrcOver,
    ) {
        withTransform(
            {
                translate(at.x, at.y)
                scale(acrossScale, downScale, Offset.Zero)
            },
        ) {
            drawImage(bitmap, blendMode = blend)
        }
    }

    private fun DrawScope.card(layout: MirrorLayout, progress: Float) {
        val from = art.layout.card
        val to = layout.card
        val across = to.width / from.width
        val down = to.height / from.height
        image(
            art.cardShadow,
            to.topLeft - Offset(CardShadowMargin * across, CardShadowMargin * down),
            across,
            down,
        )
        withTransform(
            {
                translate(to.left, to.top)
                scale(across, down, Offset.Zero)
            },
        ) {
            clipPath(outline) {
                val edge = -BakeBorder / art.scale
                val under = if (progress >= 1f) art.page else art.paper
                image(under, Offset(edge, edge), 1f / art.scale)
                if (progress < 1f) {
                    extras(from, progress)
                    rings(progress)
                    for (account in inks.indices) row(account, progress)
                }
            }
        }
    }

    private fun DrawScope.extras(card: Rect, progress: Float) {
        val wipe = smoothstep(0f, .45f, progress) * 1.15f
        fun ink(alpha: Float): Brush {
            val colour = colors.ink.copy(alpha = alpha)
            if (progress <= 0f) return SolidColor(colour)
            return Brush.horizontalGradient(
                listOf(colour.copy(alpha = 0f), colour),
                startX = (wipe - .12f) * card.width,
                endX = wipe * card.width,
            )
        }
        val divider = ink(.16f)
        val line = ink(.75f)
        val chevron = ink(.45f)
        trends.forEachIndexed { i, trend ->
            if (i > 0) {
                val top = art.layout.rowHeight * i
                drawRect(divider, Offset(18f, top), Size(card.width - 36f, 1f))
            }
            drawPath(trend.line, line, style = FineStroke)
            drawPath(trend.chevron, chevron, style = FirmStroke)
        }
    }

    private fun DrawScope.rings(progress: Float) {
        val swept = smoothstep(.35f, .98f, progress) * (1f + FanEdge)
        if (swept <= 0f) return
        drawIntoCanvas { canvas -> for (ring in art.rings) ring.draw(canvas, fan, swept) }
    }

    private fun DrawScope.row(account: Int, progress: Float) {
        val row = rowProgress(progress, account)
        val layout = art.layout
        if (row > 0f) {
            val ink = inks[account]
            ink.shape(layout, account, progress)
            drawIntoCanvas { art.brush.draw(it, ink, account, inkGrowth(row)) }
            return
        }
        // At rest the list is set from the text itself, so it is crisp.
        val r = layout.r
        val grown = layout.textScale
        val top =
            layout.rowHeight * (account + .5f) +
                (MirrorOptics.BlockTop - MirrorOptics.BlockBottom) / 2f * r * grown
        val lines = text.rows[account]
        val faint = colors.ink.copy(alpha = .74f)
        withTransform(
            {
                translate(20f, top)
                scale(grown, grown, Offset.Zero)
            },
        ) {
            val k = text.blocks.scale
            line(lines.name, 2f, NameBaseline * r, k, faint)
            line(lines.amount, 2f, AmountBaseline * r, k, colors.ink)
            line(lines.last, 2f, LastBaseline * r, k, faint)
        }
    }

    private fun DrawScope.actions(layout: MirrorLayout) {
        val wide = (layout.card.width - 20f) / 3f
        val top = layout.card.bottom + 12f
        text.scenery.actions.forEachIndexed { i, action ->
            val x = layout.card.left + i * (wide + 10f)
            drawRoundRect(colors.chip, Offset(x, top), Size(wide, 48f), CornerRadius(14f))
            centered(action, x + wide / 2f, top + 29f, colors.text)
        }
    }

    private fun DrawScope.tabs(width: Float, height: Float) {
        val top = height - 80f
        drawRect(colors.line, Offset(0f, top), Size(width, 1f))
        text.scenery.tabs.forEachIndexed { i, tab ->
            val x = width * (i + .5f) / 4f
            val colour = if (i == 0) colors.accent else colors.muted
            withTransform({ translate(x, top) }) {
                drawPath(icons[i], colour, style = FineStroke)
            }
            centered(tab, x, top + 44f, colour)
        }
    }

    private fun DrawScope.eye(at: Offset, shut: Float) {
        drawCircle(colors.chip, 20f, at)
        val bend = lerp(-8.5f, 5.5f, shut) * 1.6f
        val lids = Path()
        lids.moveTo(at.x - 10.5f, at.y)
        lids.quadraticTo(at.x, at.y + bend, at.x + 10.5f, at.y)
        lids.quadraticTo(at.x, at.y + 10f, at.x - 10.5f, at.y)
        lids.close()
        clipPath(lids) { drawCircle(colors.text, 3.6f, at) }
        drawPath(lids, colors.text, style = FirmStroke)
        if (shut <= .4f) return
        val long = smoothstep(.4f, 1f, shut) * 3.6f
        for ((from, lean) in Lashes) {
            val root = at + from
            drawLine(
                colors.text,
                root,
                root + Offset(lean * long, long),
                strokeWidth = 1.8f,
                cap = StrokeCap.Round,
            )
        }
    }

    private fun DrawScope.put(
        sprite: MirrorSprite,
        foot: Offset,
        grown: Float,
        blend: BlendMode = BlendMode.SrcOver,
    ) {
        image(
            sprite.image,
            foot + Offset(sprite.left * grown, sprite.top * grown),
            sprite.pixel * grown,
            blend = blend,
        )
    }

    private fun DrawScope.mirror(layout: MirrorLayout, pose: MirrorPose, glint: Float) {
        if (layout.r * pose.scale < .5f) return
        scale(density, density, Offset.Zero) {
            put(art.sprites.shadow, pose.foot, layout.r * pose.scale / art.layout.r)
        }
        cylinder(layout, pose, glint)
    }

    fun DrawScope.cylinder(layout: MirrorLayout, pose: MirrorPose, glint: Float) {
        val r = layout.r * pose.scale
        val foot = pose.foot
        val grown = r / art.layout.r
        val ring = layout.rings[nearestRing(foot, layout.rings)]
        body.shape(foot, r, ring, layout.r, layout.card.topLeft, 1f / density)
        if (layout.card != art.layout.card) {
            val across = art.layout.card.width / layout.card.width
            val down = art.layout.card.height / layout.card.height
            for (coords in body.taps) {
                for (i in coords.indices) coords[i] *= if (i % 2 == 0) across else down
            }
        }
        scale(density, density, Offset.Zero) {
            drawIntoCanvas {
                // Each drawn at one over its place in line, which leaves the three in equal parts.
                body.taps.forEachIndexed { i, coords ->
                    brass.draw(it, body.mesh.positions, coords, body.mesh.indices, 1f / (i + 1))
                }
            }
            put(art.sprites.shade, foot, grown)
            put(art.sprites.gleam, foot, grown, BlendMode.Plus)
            val shining = abs(glint) < 1.7f
            if (shining) {
                sheen.shape(foot, r, glint, 1f / density)
                val mesh = sheen.mesh
                drawIntoCanvas {
                    light.draw(it, mesh.positions, mesh.texCoords, mesh.indices)
                }
            }
            put(art.sprites.lid, foot, grown)
            if (shining) lidSheen(foot, r, glint)
        }
    }

    private fun DrawScope.lidSheen(foot: Offset, r: Float, glint: Float) {
        val centre = Offset(foot.x, foot.y - MirrorOptics.Height * r)
        val half = Offset(r, MirrorOptics.Squash * r)
        // The band lies where x - .4 y, in radii of the lid, comes to the glint's place.
        val slope = Offset(1f / half.x, -.4f / half.y)
        fun along(value: Float) = centre + slope * (value / slope.getDistanceSquared())
        val stops =
            Array(11) { n ->
                val t = (n - 5) / 2f
                val alpha = if (n == 0 || n == 10) 0f else .2f * exp(-t * t)
                n / 10f to SecretMirrorBrass.LidGlint.copy(alpha = alpha)
            }
        drawOval(
            Brush.linearGradient(
                *stops,
                start = along(glint * 1.2f - .75f),
                end = along(glint * 1.2f + .75f),
            ),
            topLeft = centre - half,
            size = Size(half.x * 2f, half.y * 2f),
            blendMode = BlendMode.Plus,
        )
    }
}

private val FineStroke = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val FirmStroke = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private val Lashes =
    listOf(Offset(-6.5f, 3.2f) to -.6f, Offset(0f, 5f) to 0f, Offset(6.5f, 3.2f) to .6f)

private class MirrorTrend(trend: List<Float>, width: Float, middle: Float) {
    val line =
        Path().apply {
            trend.forEachIndexed { n, value ->
                val x = width - 104f + n * 62f / (trend.size - 1)
                val y = middle - 15f + 30f * (1f - value)
                if (n == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
    val chevron =
        Path().apply {
            moveTo(width - 25f, middle - 5f)
            lineTo(width - 20f, middle)
            lineTo(width - 25f, middle + 5f)
        }
}

private fun tabIcon(tab: Int): Path =
    Path().apply {
        when (tab) {
            0 -> {
                moveTo(-9f, 17f)
                lineTo(0f, 11f)
                lineTo(9f, 17f)
                close()
                for (column in listOf(-6f, 0f, 6f)) {
                    moveTo(column, 20f)
                    lineTo(column, 26f)
                }
                moveTo(-9f, 29f)
                lineTo(9f, 29f)
            }
            1 -> {
                addRoundRect(RoundRect(-10f, 13f, 10f, 27f, CornerRadius(3f)))
                moveTo(-10f, 18f)
                lineTo(10f, 18f)
            }
            2 -> {
                moveTo(-10f, 21f)
                lineTo(-4f, 21f)
                lineTo(-1f, 13f)
                lineTo(3f, 28f)
                lineTo(6f, 21f)
                lineTo(10f, 21f)
            }
            else -> {
                addOval(Rect(Offset(0f, 16f), 4f))
                moveTo(-8f, 29f)
                quadraticTo(0f, 18f, 8f, 29f)
            }
        }
    }
