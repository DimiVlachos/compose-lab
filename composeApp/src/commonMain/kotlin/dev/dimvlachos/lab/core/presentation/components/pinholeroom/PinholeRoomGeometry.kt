package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

internal object PinholeTimeline {
    const val IrisFrom = .75f
    const val IrisTo = 2.2f
    const val TurnFrom = 2.75f
    const val TurnTo = 5f
    const val GrowFrom = 2.95f
    const val GrowTo = 5.2f
    const val WordsFrom = 4.5f
    const val WordsTo = 5.4f
    const val End = 5.4f
}

internal object PinholeSizes {
    const val Wide = 18f
    const val Pin = 4.2f
    const val Cover = 25f
    const val Slide = 84f
    const val Ring = 32f

    const val Grip = 40f
    const val HoleGrip = 42f

    const val PlankAbove = 42f

    const val Margin = 26f

    const val Finds = 102f

    const val Result = 66f

    const val MinRoom = 160f

    const val Foot = 44f
}

internal fun pinholeSmooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

internal fun pinholeSmoother(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6 - 15) + 10)
}

internal fun pinholeEase(t: Float): Float = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).pow(2) / 2

// The inverse of the cover's smoothstep, so a dragged cover and the timeline agree.
internal fun pinholeTauUnder(open: Float): Float =
    .5f - kotlin.math.sin(kotlin.math.asin(1 - 2 * open.coerceIn(0f, 1f)) / 3)

internal fun pinholeCover(tau: Float, thumbCover: Float): Float =
    max(pinholeSmooth(0f, 1f, tau), thumbCover)

internal fun pinholeIris(tau: Float): Float =
    lerp(
        PinholeSizes.Wide,
        PinholeSizes.Pin,
        pinholeSmooth(PinholeTimeline.IrisFrom, PinholeTimeline.IrisTo, tau),
    )

internal fun pinholeTurn(tau: Float): Float =
    pinholeSmoother(PinholeTimeline.TurnFrom, PinholeTimeline.TurnTo, tau)

internal fun pinholeGrow(tau: Float): Float =
    pinholeSmoother(PinholeTimeline.GrowFrom, PinholeTimeline.GrowTo, tau)

internal fun pinholeExposed(hole: Float, offset: Float): Float {
    val r = PinholeSizes.Cover
    val a = hole
    val d = offset
    if (d >= r + a) return 1f
    if (d <= r - a) return 0f
    val p = a * a * acos(((d * d + a * a - r * r) / (2 * d * a)).coerceIn(-1f, 1f))
    val q = r * r * acos(((d * d + r * r - a * a) / (2 * d * r)).coerceIn(-1f, 1f))
    val s = .5f * sqrt(max(0f, (-d + a + r) * (d + a - r) * (d - a + r) * (d + a + r)))
    return 1 - (p + q - s) / (PI.toFloat() * a * a)
}

// Compressed, as eyes do.
internal fun pinholeEye(hole: Float): Float =
    .58f +
        .42f *
            ((hole - PinholeSizes.Pin) / (PinholeSizes.Wide - PinholeSizes.Pin))
                .coerceIn(0f, 1f)
                .pow(1.2f)

internal fun pinholeThumbOcclusion(tau: Float, thumb: Float): Float =
    thumb * (.3f + .7f * (1 - pinholeSmooth(.8f, 3.4f, tau)))

internal fun pinholeLight(tau: Float, cover: Float, thumb: Float): Float {
    val iris = pinholeIris(tau)
    return pinholeExposed(iris, cover * PinholeSizes.Slide) *
        pinholeEye(iris) *
        (1 - pinholeThumbOcclusion(tau, thumb))
}

// The eye gets used to the dark as the picture turns.
internal fun pinholeImageBrightness(tau: Float, light: Float): Float =
    min(1f, light * lerp(1f, 1 / pinholeEye(PinholeSizes.Pin), pinholeTurn(tau)))

internal fun pinholeBlur(tau: Float): Float = max(0f, pinholeIris(tau) - PinholeSizes.Pin) * 1.35f

// Large enough that turning the street leaves no gaps.
internal fun pinholeSceneSide(width: Float, height: Float): Float = ceil(hypot(width, height)) + 8

// By the height on a wide stage: by its width, the road and cyclist would fall below it.
internal fun pinholeStreetUnit(width: Float, height: Float): Float = min(width, height) / 360f

internal fun pinholeCyclistX(time: Float, width: Float, height: Float): Float {
    val e = pinholeSceneSide(width, height) / pinholeStreetUnit(width, height) / 2
    val span = 2 * e + 120
    return ((-190 + 40 * time + e + 60) % span + span) % span - e - 60
}

internal class PinholeCardLines(
    val title: Float = 29f,
    val detail: Float = 48f,
    val height: Float = PinholeSizes.Result,
)

internal fun pinholeCardLines(
    titleHeight: Float,
    titleBaseline: Float,
    detailHeight: Float,
    detailBaseline: Float,
): PinholeCardLines {
    val usual = PinholeCardLines()
    val title = max(usual.title, titleBaseline + 10)
    val detail = max(usual.detail, title + titleHeight - titleBaseline + detailBaseline + 2)
    return PinholeCardLines(
        title,
        detail,
        max(usual.height, detail + detailHeight - detailBaseline + 10),
    )
}

internal fun pinholeLabelGap(firstHeight: Float, firstBaseline: Float, secondBaseline: Float) =
    max(15f, firstHeight - firstBaseline + secondBaseline)

internal class PinholeRoomAt(
    val grow: Float,
    val clip: Rect,
    val radius: Float,
    val near: Rect,
    val wall: Rect,
    val scale: Float,
    val plank: Float,
    val turn: Float,
)

internal class PinholeLayout(
    val width: Float,
    val height: Float,
    bottomInset: Float,
    headerBottom: Float,
    val wide: Boolean,
    findsHeight: Float = PinholeSizes.Finds,
    val lines: PinholeCardLines = PinholeCardLines(),
) {
    val wordsWidth: Float = wordsWidth(width, wide)
    val header: Rect = Rect(0f, 0f, wordsWidth + 32, headerBottom)
    val findsTop: Float = max(122f, headerBottom + 14)
    val finds: Boolean
    val card: Rect
    val wall: Rect
    val hole: Offset
    val notNow: Rect
    val action: Rect
    val result: Rect

    init {
        if (wide) {
            val bottom = height - max(16f, bottomInset)
            val left = width * .42f
            card = Rect(left, 16f, width - 16, bottom)
            hole = Offset(card.center.x, bottom - PinholeSizes.PlankAbove)
            val notWidth = (wordsWidth - 10) * .38f
            notNow = Rect(Offset(16f, bottom - 48), Size(notWidth, 48f))
            action = Rect(notNow.right + 10, notNow.top, 16 + wordsWidth, bottom)
            result = Rect(16f, bottom - lines.height, 16 + wordsWidth, bottom)
            finds = height > 760 && notNow.top - 16 - findsTop >= findsHeight
        } else {
            val foot = foot(height, bottomInset)
            val cardBottom = cardBottom(height, bottomInset, lines)
            finds = height > 760 && cardBottom - findsTop - findsHeight >= 360
            val top =
                min(
                    findsTop + if (finds) findsHeight else 0f,
                    max(0f, cardBottom - PinholeSizes.MinRoom),
                )
            card = Rect(16f, top, width - 16, max(top, cardBottom))
            hole = Offset(width / 2, foot - 148 - lift(lines))
            val notWidth = (width - 42) * .38f
            notNow = Rect(Offset(16f, foot - 92), Size(notWidth, 48f))
            action = Rect(notNow.right + 10, notNow.top, width - 16, foot - 44)
            result = Rect(16f, foot - 38 - lines.height, width - 16, foot - 38)
        }
        val wallWidth = card.width * .62f
        // A short room keeps its wall above the board.
        val wallHeight = max(0f, minOf(card.height * .46f, wallWidth * .92f, card.height - 24 - 84))
        wall =
            Rect(
                Offset(
                    card.center.x - wallWidth / 2,
                    card.top + max(24f, (card.height - 84 - wallHeight) * .4f),
                ),
                Size(wallWidth, wallHeight),
            )
    }

    fun room(tau: Float): PinholeRoomAt {
        val g = pinholeGrow(tau)
        fun mix(from: Rect, to: Rect) =
            Rect(
                lerp(from.left, to.left, g),
                lerp(from.top, to.top, g),
                lerp(from.right, to.right, g),
                lerp(from.bottom, to.bottom, g),
            )
        return PinholeRoomAt(
            grow = g,
            clip = mix(card, Rect(0f, 0f, width, height)),
            radius = lerp(26f, 0f, g),
            near = mix(card, Rect(-width * .7f, -height * .5f, width * 1.7f, height * 1.5f)),
            wall = mix(wall, Rect(-2f, -2f, width + 2, height + 2)),
            scale = lerp(wall.width / (width * 1.08f), 1f, g),
            plank = lerp(hole.y - PinholeSizes.PlankAbove, height + 40, g),
            turn = PI.toFloat() * (1 - pinholeTurn(tau)),
        )
    }

    companion object {
        fun wordsWidth(width: Float, wide: Boolean): Float =
            if (wide) width * .42f - 32 else width - 32

        fun headerRoom(
            height: Float,
            bottomInset: Float,
            wide: Boolean,
            lines: PinholeCardLines,
        ): Float =
            max(
                0f,
                if (wide) height - max(16f, bottomInset) - 48 - 8
                else cardBottom(height, bottomInset, lines) - PinholeSizes.MinRoom - 14,
            )

        private fun foot(height: Float, bottomInset: Float) =
            height - max(0f, bottomInset - PinholeSizes.Foot)

        private fun lift(lines: PinholeCardLines) = lines.height - PinholeSizes.Result

        private fun cardBottom(height: Float, bottomInset: Float, lines: PinholeCardLines) =
            foot(height, bottomInset) - 106 - lift(lines)
    }
}
