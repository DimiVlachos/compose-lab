package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import dev.dimvlachos.lab.resources.instrument_sans_medium
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.Font

private const val Width = 427f
private const val Height = 844f
private const val Columns = 110
private const val Lines = 44

@OptIn(ExperimentalTestApi::class)
class SecretMirrorArtworkTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val layout = mirrorLayout(Width, Height)
    private val r = layout.r

    private val accounts =
        listOf(
            account("Everyday Checking", "CHECKING", "$4,218.36", "Fernway Market", "−$62"),
            account("Rainy Day Savings", "SAVINGS", "$18,940.07", "Interest", "+$31"),
            account("Travel Card", "TRAVEL", "$736.80", "Birch Motel", "−$118"),
        )

    private fun account(
        name: String,
        short: String,
        amount: String,
        place: String,
        last: String,
    ) =
        MirrorAccount(
            name,
            short,
            amount,
            amount,
            place,
            last,
            listOf(.3f, .5f, .4f, .8f),
            owed = false,
        )

    private val words =
        MirrorWords(
            "Accounts",
            "Ridgeline Credit Union",
            "Stand the mirror on a ring",
            listOf("Transfer", "Pay a bill", "Deposit"),
            listOf("Accounts", "Cards", "Activity", "Profile"),
        )

    private class Baked(val art: SecretMirrorArtwork, val text: MirrorText, val density: Float) {
        val painter = SecretMirrorPainter(art, text)
    }

    private fun withText(
        colors: SecretMirrorColors,
        density: Float,
        check: (Baked) -> Unit,
    ) = runComposeUiTest {
        var measurer: TextMeasurer? = null
        var family: FontFamily? = null
        setContent {
            family =
                FontFamily(
                    Font(Res.font.instrument_sans_medium, weight = FontWeight.Medium),
                    Font(Res.font.instrument_sans_bold, weight = FontWeight.Bold),
                )
            val resolver = LocalFontFamilyResolver.current
            measurer =
                remember(resolver) {
                    TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, cacheSize = 0)
                }
        }
        runOnIdle {
            val text = setMirrorText(measurer!!, family!!, accounts, words, colors, layout, density)
            val art = bakeMirrorArtwork(layout, colors, text.blocks, text.labels)
            check(Baked(art, text, density))
        }
    }

    private fun frame(
        density: Float,
        under: Color? = null,
        draw: DrawScope.() -> Unit,
    ): PixelMap {
        val width = (Width * density).roundToInt()
        val height = (Height * density).roundToInt()
        val image = ImageBitmap(width, height)
        val canvas = Canvas(image)
        if (under != null) {
            canvas.drawRect(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                Paint().apply { color = under },
            )
        }
        CanvasDrawScope()
            .draw(
                Density(density),
                LayoutDirection.Ltr,
                canvas,
                Size(width.toFloat(), height.toFloat()),
                draw,
            )
        return image.toPixelMap()
    }

    private fun Baked.stage(progress: Float, foot: Offset = layout.park): PixelMap {
        val scale = if (foot == layout.park) .4f else 1f
        val pose = MirrorPose(foot, if (progress >= 1f) scale else 0f)
        return frame(density) { with(painter) { draw(layout, progress, pose, 9f) } }
    }

    // Normalised correlation of two equal-size grids.
    private fun correlation(a: FloatArray, b: FloatArray): Float {
        val meanA = a.average().toFloat()
        val meanB = b.average().toFloat()
        var both = 0f
        var onlyA = 0f
        var onlyB = 0f
        for (i in a.indices) {
            val x = a[i] - meanA
            val y = b[i] - meanB
            both += x * y
            onlyA += x * x
            onlyB += y * y
        }
        return both / sqrt(onlyA * onlyB + 1e-9f)
    }

    // How much ink the upright account has, on a grid over its block.
    private fun Baked.upright(account: Int): FloatArray {
        val block = text.blocks.images[account].toPixelMap()
        val scale = text.blocks.scale
        val width = 2f * MirrorOptics.HalfWidth * r
        val height = (MirrorOptics.BlockBottom - MirrorOptics.BlockTop) * r
        return FloatArray(Columns * Lines) { at ->
            var sum = 0f
            for (a in -2..2) for (b in -2..2) {
                val x = (at % Columns + .5f + a / 5f) / Columns * width
                val y = (at / Columns + .5f + b / 5f) / Lines * height
                val px = (x * scale).toInt() + BakeBorder
                sum +=
                    max(
                        block[px, (y * scale).toInt() + BakeBorder].alpha,
                        block[px, ((y + text.blocks.shift) * scale).toInt() + BakeBorder].alpha,
                    )
            }
            sum / 25f
        }
    }

    // What a frame shows where a mirror standing at foot puts the block, as ink.
    private fun Baked.seen(pixels: PixelMap, foot: Offset): FloatArray {
        val sign = if (art.colors.dark) 1f else -1f
        val width = 2f * MirrorOptics.HalfWidth * r
        val height = (MirrorOptics.BlockBottom - MirrorOptics.BlockTop) * r
        return FloatArray(Columns * Lines) { at ->
            var sum = 0f
            for (a in -1..1) for (b in -1..1) {
                val x = foot.x - width / 2f + (at % Columns + .5f + a / 3f) / Columns * width
                val y =
                    foot.y +
                        MirrorOptics.BlockTop * r +
                        (at / Columns + .5f + b / 3f) / Lines * height
                val color = pixels[(x * density).toInt(), (y * density).toInt()]
                // Ink is blended in sRGB, so half an ink is half way here and not in luminance.
                sum += (color.red + color.green + color.blue) / 3f
            }
            sign * sum / 9f
        }
    }

    private fun theMirrorReadsOnlyOnItsRing(colors: SecretMirrorColors) =
        withText(colors, 2f) { baked ->
            for (account in 0..2) {
                val ring = layout.rings[account]
                val wanted = baked.upright(account)
                val on = correlation(baked.seen(baked.stage(1f, ring), ring), wanted)
                assertTrue(on > .75f, "account $account reads $on on its ring")
                val away =
                    listOf(Offset(40f, 0f), Offset(-40f, 0f), Offset(0f, 40f), Offset(0f, -40f))
                for (off in away) {
                    val foot = ring + off
                    val seen = correlation(baked.seen(baked.stage(1f, foot), foot), wanted)
                    assertTrue(seen < .35f, "account $account reads $seen at $off")
                }
            }
        }

    @Test
    fun theMirrorReadsOnlyOnItsRingInLight() = theMirrorReadsOnlyOnItsRing(SecretMirrorColors.Light)

    @Test
    fun theMirrorReadsOnlyOnItsRingInDark() = theMirrorReadsOnlyOnItsRing(SecretMirrorColors.Dark)

    // Looks for each balance's digits anywhere on the hidden page, either way round, at any width.
    private fun noBalanceIsOnTheRawPage(colors: SecretMirrorColors) =
        withText(colors, 2f) { baked ->
            val sign = if (colors.dark) 1f else -1f
            val page = baked.art.page.toPixelMap()
            val step = 2f
            val across = (layout.card.width / step).toInt()
            val down = (layout.card.height / step).toInt()
            val tones =
                FloatArray(across * down) {
                    val x = ((it % across + .5f) * step * baked.art.scale).toInt() + BakeBorder
                    val y = ((it / across + .5f) * step * baked.art.scale).toInt() + BakeBorder
                    sign * page[x, y].luminance()
                }
            val first = (Lines * .3f).toInt()
            val last = (Lines * .68f).toInt()
            val height =
                ((last - first) / Lines.toFloat() *
                        (MirrorOptics.BlockBottom - MirrorOptics.BlockTop) *
                        r / step)
                    .roundToInt()
            for (account in 0..2) {
                val digits = baked.upright(account)
                var best = 0f
                for (stretch in listOf(1f, 1.6f, 2.4f)) {
                    val width =
                        (2f * MirrorOptics.HalfWidth * r * .92f * stretch / step).roundToInt()
                    if (width >= across) continue
                    for (flip in 0..3) {
                        val wanted =
                            FloatArray(width * height) {
                                var u = (it % width + .5f) / width * .92f
                                var v = (it / width + .5f) / height
                                if (flip and 1 != 0) u = .92f - u
                                if (flip and 2 != 0) v = 1f - v
                                val row = (first + v * (last - first)).toInt()
                                digits[row * Columns + (u * Columns).toInt()]
                            }
                        val patch = FloatArray(width * height)
                        for (top in 0 until down - height step 2) {
                            for (left in 0 until across - width step 3) {
                                for (row in 0 until height) {
                                    tones.copyInto(
                                        patch,
                                        row * width,
                                        (top + row) * across + left,
                                        (top + row) * across + left + width,
                                    )
                                }
                                best = max(best, correlation(patch, wanted))
                            }
                        }
                    }
                }
                assertTrue(best < .35f, "balance $account is found on the page at $best")
            }
        }

    @Test fun noBalanceIsOnTheRawPageInLight() = noBalanceIsOnTheRawPage(SecretMirrorColors.Light)

    @Test fun noBalanceIsOnTheRawPageInDark() = noBalanceIsOnTheRawPage(SecretMirrorColors.Dark)

    // The prototype fades its reflected page into the screen over .004 of the card each side of an
    // edge. A hard border there shows as stair steps, a step for every flat.
    @Test
    fun theCardsEdgeIsSoftInTheBrass() =
        withText(SecretMirrorColors.Light, 2f) { baked ->
            val pixels = baked.art.reflected.toPixelMap()
            val scale = baked.art.scale
            val card = layout.card
            val borderX = (pixels.width - ceil(card.width * scale).toInt()) / 2
            val borderY = (pixels.height - ceil(card.height * scale).toInt()) / 2
            // Halfway along the top and the left side, clear of the ink.
            val top = { share: Float ->
                val y = borderY + (share * card.height * scale).toInt()
                pixels[borderX + 6 * scale.toInt(), y.coerceIn(0, pixels.height - 1)].luminance()
            }
            val side = { share: Float ->
                val x = borderX + (share * card.width * scale).toInt()
                pixels[x.coerceIn(0, pixels.width - 1), borderY + 6 * scale.toInt()].luminance()
            }
            for ((edge, at) in listOf("top" to top, "side" to side)) {
                val outside = at(-.008f)
                val inside = at(.012f)
                assertTrue(inside - outside > .08f, "$edge: $outside to $inside")
                val between = (at(0f) - outside) / (inside - outside)
                assertTrue(between in .3f..(.7f), "$edge: $between of the way at the edge itself")
            }
        }

    @Test
    fun solidInkComesBackSolidInTheBrass() {
        val scale = 3f
        val shift = .91f * r
        val solid =
            ImageBitmap(
                ceil(2 * MirrorOptics.HalfWidth * r * scale).toInt() + 2 * BakeBorder,
                ceil((shift + .77f * r) * scale).toInt() + 2 * BakeBorder,
            )
        Canvas(solid)
            .drawRect(
                BakeBorder.toFloat(),
                BakeBorder.toFloat(),
                solid.width - BakeBorder.toFloat(),
                solid.height - BakeBorder.toFloat(),
                Paint().apply { color = SecretMirrorColors.Light.ink },
            )
        // The decoy's block is left empty, so whatever the mirror takes in from a pleat shows.
        val blocks =
            MirrorBlocks(
                listOf(solid, solid, solid, ImageBitmap(solid.width, solid.height)),
                shift,
                scale,
            )
        val labels = List(3) { MirrorLabel(ImageBitmap(1, 1), 0f) }
        val art = bakeMirrorArtwork(layout, SecretMirrorColors.Light, blocks, labels)
        val target = ImageBitmap((Width * scale).toInt(), (500 * scale).toInt())
        val canvas = Canvas(target)
        canvas.scale(scale, scale)
        val foot = layout.rings[0]
        val body = MirrorBodyMesh()
        body.shape(foot, r, foot, r, layout.card.topLeft, 1f / scale)
        MeshBatch(art.reflected, art.scale, art.reflectedBorder.toFloat())
            .draw(canvas, body.mesh.positions, body.mesh.texCoords, body.mesh.indices)
        val pixels = target.toPixelMap()

        var light = 0
        var seen = 0
        val left = ((foot.x - MirrorOptics.HalfWidth * r) * scale).toInt() + 3
        val right = ((foot.x + MirrorOptics.HalfWidth * r) * scale).toInt() - 3
        val top = ((foot.y + MirrorOptics.BlockTop * r) * scale).toInt() + 3
        val bottom = ((foot.y + MirrorOptics.BlockBottom * r) * scale).toInt() - 3
        // The balance's own line gaps run across, so each pixel is held against its row.
        for (y in top..bottom) {
            val row = FloatArray(right - left + 1) { pixels[left + it, y].red }
            val usual = row.sorted()[row.size / 2]
            seen += row.size
            light += row.count { it > usual + .2f }
        }
        assertTrue(seen > 30_000, "only $seen")
        assertTrue(light < seen / 1000, "$light of $seen pixels inside the ink are paper")
    }

    @Test
    fun nothingIsDrawnRoundAnAccountInTheBrass() =
        withText(SecretMirrorColors.Light, 2f) { baked ->
            // Far enough in to be clear of the edge's fade.
            val inward = baked.art.reflectedBorder + 16
            val bare = baked.art.reflected.toPixelMap()[inward, inward].luminance()
            for (account in 0..2) {
                val ring = layout.rings[account]
                val pixels = baked.stage(1f, ring)
                // The ink runs a little past the text block, above and below, and is empty there.
                // Each row is read clear of the machined bands, which cross it near the middle
                // above and near the sides below.
                val above = listOf(-.75f..-.5f, .5f..(.75f))
                val below = listOf(-.6f..(.6f))
                for ((band, spans) in listOf(-.475f to above, .375f to below)) {
                    val y = ((ring.y + band * r) * baked.density).toInt()
                    var sum = 0f
                    var count = 0
                    for (span in spans) {
                        val left = ((ring.x + span.start * r) * baked.density).toInt()
                        val right = ((ring.x + span.endInclusive * r) * baked.density).toInt()
                        for (x in left..right) {
                            sum += pixels[x, y].luminance()
                            count++
                        }
                    }
                    // The brass darkens toward its foot and the paper has its grain.
                    assertTrue(
                        sum / count > bare * .85f,
                        "a line at $band of account $account: ${sum / count} on $bare",
                    )
                }
            }
        }

    @Test
    fun noLineShowsRoundARowAsItStartsToMove() =
        withText(SecretMirrorColors.Light, 2f) { baked ->
            val still = baked.stage(0f)
            val starting = baked.stage(.03f)
            val half =
                (MirrorOptics.BlockBottom - MirrorOptics.BlockTop) / 2f * r * layout.textScale
            val middle = layout.card.top + layout.rowHeight / 2f
            val bands =
                listOf(
                    middle - half - 14f,
                    middle - half - 6f,
                    middle + half + 6f,
                    middle + half + 14f,
                )
            for (band in bands) {
                val y = (band * baked.density).toInt()
                for (x in (40 * baked.density).toInt()..(220 * baked.density).toInt()) {
                    val moved = abs(starting[x, y].luminance() - still[x, y].luminance())
                    assertTrue(moved < .02f, "something at $x $y")
                }
            }
        }

    @Test
    fun theHatchGrowsFromNothing() {
        val ink = MirrorInkMesh(seed = 1)
        var before = FloatArray(ink.lines.size)
        for (hide in listOf(.2f, .3f, .45f, .6f, .75f, .9f, 1f)) {
            ink.shape(layout, account = 0, hide = hide)
            val now = ink.lines.copyOf()
            for (at in now.indices step 2) {
                assertTrue(now[at] >= before[at] - 1e-6f, "a line thins at $hide")
                if (rowProgress(hide, 0) <= .3f) assertTrue(now[at] == 0f, "a line at $hide")
            }
            before = now
        }
        assertTrue(before.filterIndexed { i, _ -> i % 2 == 0 }.max() > .3f)
    }

    @Test
    fun aHatchWithNoWidthLeavesThePaperBare() {
        val scale = 3f
        val blank = ImageBitmap(64, 64)
        val brush = MirrorInkBrush(MirrorBlocks(List(4) { blank }, 40f, scale), Color.Black, r)
        val ink = MirrorInkMesh(seed = 1)
        ink.shape(layout, account = 0, hide = 1f)
        // The ink's top row has no width, so every row is given that one's.
        val lines = ink.lines
        val rows = 13
        for (at in lines.indices step 2) {
            val vertex = at / 2
            val top = vertex / (rows * 2) * rows * 2 + vertex % 2
            lines[at] = lines[top * 2]
        }
        val image = ImageBitmap((layout.card.width * scale).toInt(), (400 * scale).toInt())
        val canvas = Canvas(image)
        canvas.scale(scale, scale)
        brush.draw(canvas, ink, 0, 1f)
        val pixels = image.toPixelMap()
        for (x in 0 until image.width) for (y in 0 until image.height) {
            assertTrue(pixels[x, y].alpha == 0f, "ink at $x $y")
        }
    }

    @Test
    fun aBalanceStaysSolidAndThenOpensIntoLines() {
        val scale = 2f
        val shift = .91f * r
        val block =
            ImageBitmap(
                ceil(2 * MirrorOptics.HalfWidth * r * scale).toInt() + 2 * BakeBorder,
                ceil((shift + .77f * r) * scale).toInt() + 2 * BakeBorder,
            )
        // Only the balance's part of the block is inked.
        Canvas(block)
            .drawRect(
                0f,
                (shift + .2f * r) * scale,
                block.width.toFloat(),
                (shift + .55f * r) * scale,
                Paint(),
            )
        val brush = MirrorInkBrush(MirrorBlocks(List(4) { block }, shift, scale), Color.Black, r)
        val ink = MirrorInkMesh(seed = 1)
        ink.shape(layout, account = 0, hide = 1f)
        ink.lines.fill(0f)
        fun covered(growth: Float): Float {
            val image = ImageBitmap((layout.card.width * scale).toInt(), (400 * scale).toInt())
            val canvas = Canvas(image)
            canvas.scale(scale, scale)
            brush.draw(canvas, ink, 0, growth)
            val pixels = image.toPixelMap()
            var sum = 0f
            for (x in 0 until image.width) for (y in 0 until image.height) sum += pixels[x, y].alpha
            return sum
        }
        val solid = covered(0f)
        val covers = listOf(.2f, .4f, .6f, .75f, .85f, .95f, 1f).map { it to covered(it) / solid }
        var before = 1f
        for ((growth, cover) in covers) {
            assertTrue(cover <= before + .002f, "it closes again at $growth: $covers")
            // The lines' width passes their pitch at .79, and their softened edges a little sooner.
            val least = if (growth <= .6f) .995f else .97f
            if (growth <= .75f) assertTrue(cover > least, "open too soon at $growth: $covers")
            before = cover
        }
        assertTrue(before in .7f..(.93f), "it ends covering $before")
    }

    // A path new to a frame is a new mask to rasterise and upload on Android's OpenGL renderer.
    @Test
    fun aTurningFrameMakesNoPathsButTheEyes() =
        withText(SecretMirrorColors.Light, 2f) { baked ->
            fun asked(progress: Float, glint: Float): PathWatch {
                val pose = MirrorPose(layout.park, .4f * progress)
                var watch: PathWatch? = null
                frame(baked.density) {
                    watch =
                        PathWatch(this).also {
                            with(baked.painter) { it.draw(layout, progress, pose, glint) }
                        }
                }
                return watch!!
            }
            for (glint in listOf(9f, .2f)) {
                val before = asked(.6f, glint)
                val now = asked(.62f, glint)
                assertEquals(0, now.arcs, "arcs at glint $glint")
                assertTrue(now.paths.size > 8, "only ${now.paths.size} paths seen")
                val fresh = now.paths.filter { path -> before.paths.none { it === path } }
                for (bounds in fresh.map { it.getBounds() }) {
                    assertTrue(
                        bounds.width < 24f && bounds.height < 24f,
                        "a new path of $bounds at glint $glint",
                    )
                }
            }
        }

    @Test
    fun theRingsSweepAsArcsWould() {
        val scale = 3f
        val label = ImageBitmap(1, 1)
        val foot = Offset(80f, 60f)
        val ink = SecretMirrorColors.Light.ink
        val brush = MirrorRingBrush(foot, r, MirrorLabel(label, 0f), scale, ink)
        val fan = MirrorFanMesh()
        fun drawn(draw: DrawScope.() -> Unit): PixelMap {
            val image = ImageBitmap((160 * scale).toInt(), (120 * scale).toInt())
            CanvasDrawScope().draw(
                Density(scale),
                LayoutDirection.Ltr,
                Canvas(image),
                Size(image.width.toFloat(), image.height.toFloat()),
            ) {
                scale(scale, scale, Offset.Zero) { draw() }
            }
            return image.toPixelMap()
        }
        for (swept in listOf(.04f, .1f, .33f, .5f, .77f, 1f, 1.06f, 1.1f)) {
            val fanned = drawn { brush.draw(drawContext.canvas, fan, swept) }
            val arcs = drawn {
                for ((share, width, alpha) in
                    listOf(Triple(.97f, 1.2f, .7f), Triple(.91f, .6f, .4f))) {
                    val half = Offset(r * share, r * MirrorOptics.Squash * share)
                    fun part(from: Float, to: Float, strength: Float) {
                        val start = from.coerceIn(0f, 1f)
                        val turn = to.coerceIn(0f, 1f) - start
                        if (turn <= 0f) return
                        drawArc(
                            ink,
                            startAngle = 90f + start * 360f,
                            sweepAngle = turn * 360f,
                            useCenter = false,
                            topLeft = foot - half,
                            size = Size(half.x * 2f, half.y * 2f),
                            alpha = alpha * strength,
                            style = Stroke(width),
                        )
                    }
                    part(0f, swept - .1f, 1f)
                    for (n in 0 until 6) {
                        val from = swept - .1f + n / 60f
                        part(from, from + 1f / 60f, smoothstep(0f, .1f, swept - from - 1f / 120f))
                    }
                }
            }
            var inked = 0
            var apart = 0
            var worst = 0f
            for (x in 0 until arcs.width) for (y in 0 until arcs.height) {
                if (arcs[x, y].alpha > .02f) inked++
                val off = abs(arcs[x, y].alpha - fanned[x, y].alpha)
                if (off > .15f) apart++
                worst = max(worst, off)
            }
            // The arcs' own edges shift by part of a pixel with their sweep, and pale where they
            // meet. Ink that is there in one and not in the other would be .4 off or more.
            assertTrue(inked > 200, "only $inked at $swept")
            assertTrue(worst < .4f, "a pixel is $worst off at $swept")
            assertTrue(apart < inked / 20, "$apart of $inked pixels differ at $swept")
        }
    }

    @Test
    fun aBalancesShadersAreMadeOnceForAWidth() {
        val block = ImageBitmap(64, 64)
        val brush = MirrorInkBrush(MirrorBlocks(List(4) { block }, 40f, 2f), Color.Black, r)
        assertSame(brush.balance(0, .5f), brush.balance(0, .5f))
        assertSame(brush.balance(0, .5f), brush.balance(0, .501f))
        assertNotSame(brush.balance(0, .5f), brush.balance(0, .8f))
        assertNotSame(brush.balance(0, .5f), brush.balance(1, .5f))
    }

    @Test
    fun theMirrorsOutlineIsSoftAllRound() =
        withText(SecretMirrorColors.Light, 2f) { baked ->
            val density = baked.density
            for (part in 0..3) {
                val foot = layout.rings[1] + Offset(part * .25f, part * .25f) / density
                val pixels =
                    frame(density) {
                        with(baked.painter) { cylinder(layout, MirrorPose(foot, 1f), 9f) }
                    }
                fun soft(edges: List<Float>, what: String) {
                    val part = edges.count { it < .97f } / edges.size.toFloat()
                    assertTrue(edges.size > 50, "only ${edges.size} of the $what")
                    assertTrue(part > .9f, "a hard edge on ${1f - part} of the $what")
                }
                val rows =
                    ((foot.y - MirrorOptics.Height * r) * density).toInt() + 2 until
                        (foot.y * density).toInt() - 2
                val columns =
                    ((foot.x - .9f * r) * density).toInt()..((foot.x + .9f * r) * density).toInt()
                fun first(range: IntProgression, alpha: (Int) -> Float): Float =
                    alpha(range.first { alpha(it) > .02f })
                soft(rows.map { y -> first(0 until pixels.width) { pixels[it, y].alpha } }, "left")
                soft(
                    rows.map { y ->
                        first(pixels.width - 1 downTo 0) { pixels[it, y].alpha }
                    },
                    "right",
                )
                soft(
                    columns.map { x -> first(0 until pixels.height) { pixels[x, it].alpha } },
                    "lid",
                )
                soft(
                    columns.map { x ->
                        first(pixels.height - 1 downTo 0) { pixels[x, it].alpha }
                    },
                    "foot",
                )
            }
        }
}

private class PathWatch(private val scope: DrawScope) : DrawScope by scope {
    val paths = mutableListOf<Path>()
    var arcs = 0
        private set

    override val drawContext =
        object : DrawContext by scope.drawContext {
            override val transform =
                object : DrawTransform by scope.drawContext.transform {
                    override fun clipPath(path: Path, clipOp: ClipOp) {
                        this@PathWatch.paths += path
                        this@PathWatch.scope.drawContext.transform.clipPath(path, clipOp)
                    }
                }
        }

    override fun drawPath(
        path: Path,
        color: Color,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        paths += path
        scope.drawPath(path, color, alpha, style, colorFilter, blendMode)
    }

    override fun drawPath(
        path: Path,
        brush: Brush,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        paths += path
        scope.drawPath(path, brush, alpha, style, colorFilter, blendMode)
    }

    override fun drawArc(
        color: Color,
        startAngle: Float,
        sweepAngle: Float,
        useCenter: Boolean,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
        colorFilter: ColorFilter?,
        blendMode: BlendMode,
    ) {
        arcs++
        scope.drawArc(
            color,
            startAngle,
            sweepAngle,
            useCenter,
            topLeft,
            size,
            alpha,
            style,
            colorFilter,
            blendMode,
        )
    }
}
