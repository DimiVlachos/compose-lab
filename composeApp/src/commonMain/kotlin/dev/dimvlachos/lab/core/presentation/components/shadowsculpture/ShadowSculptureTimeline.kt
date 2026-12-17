package dev.dimvlachos.lab.core.presentation.components.shadowsculpture

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.LampAway
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.LampHome
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.LampLow
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

internal class PiecePose(
    val x: Float,
    val y: Float,
    val scale: Float,
    val rot: Float,
    val landed: Float,
)

internal class WindowMorph(
    val rect: Rect,
    val corner: Float,
    val homeZoom: Float,
    val dim: Float,
    val iconArt: Float,
)

internal object ShadowSculptureTimeline {
    const val Start = -1f
    const val LampFrom = .35f
    const val LampTo = 2.5f
    const val LightFrom = .6f
    const val LightTo = 2.3f
    const val SwingFrom = 4.6f
    const val SwingTo = 6.0f
    const val RoomFrom = 5.6f
    const val RoomTo = 7.3f
    const val DimFrom = 5.4f
    const val DimTo = 6.9f
    const val TumbleFrom = 5.2f
    const val TumbleStep = .09f
    const val TumbleFor = 1.55f
    const val TextFrom = 7.2f
    const val TextTo = 7.9f
    const val End = 8.0f
    const val Hold = SwingFrom

    const val RateIn = 1f
    const val RateOut = 1.8f
    const val RateFast = 3.2f

    fun ease(t: Float): Float = if (t < .5f) 2f * t * t else 1f - (-2f * t + 2f).pow(2) / 2f

    fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun lamp(tau: Float, offset: Offset = Offset.Zero): Offset {
        val up = ease(smooth(LampFrom, LampTo, tau))
        val sw = ease(smooth(SwingFrom, SwingTo, tau))
        var x = lerp(LampLow.x, LampHome.x, up)
        var y = lerp(LampLow.y, LampHome.y, up)
        x = lerp(x, LampAway.x, sw)
        y = lerp(y, LampAway.y, sw) + sin(sw * PI.toFloat()) * .18f
        return Offset(x + offset.x, y + offset.y)
    }

    fun light(tau: Float): Float =
        smooth(LightFrom, LightTo, tau) * (1f - smooth(DimFrom, DimTo, tau))

    fun room(tau: Float): Float = 1f - smooth(RoomFrom, RoomTo, tau)

    fun words(tau: Float): Float = smooth(TextFrom, TextTo, tau)

    fun home(tau: Float): Float = smooth(0f, 1f, -tau)

    fun tumble(order: Int, tau: Float): Float =
        ((tau - (TumbleFrom + order * TumbleStep)) / TumbleFor).coerceIn(0f, 1f)

    fun pose(piece: ShadowPiece, tau: Float): PiecePose {
        val u = ease(tumble(piece.order, tau))
        val slot = piece.slot.center
        return PiecePose(
            x = lerp(piece.heap.x, slot.x, u),
            y = lerp(piece.heap.y, slot.y, u) - sin(u * PI.toFloat()) * 34f,
            scale = lerp(piece.heapScale, 1f, u),
            rot = lerp(piece.part.rot, 0f, u),
            landed = u,
        )
    }

    // The app's window grows out of the icon: its rect and corner radius morph together, the Home
    // screen zooms a little and dims behind it, and the icon's art gives way to the room inside it
    // over the first 40 % of the growth.
    fun window(scene: ShadowSculptureScene, tau: Float): WindowMorph {
        val e = 1f - home(tau)
        val icon = scene.icon
        val x = lerp(icon.left, 0f, e)
        val y = lerp(icon.top, 0f, e)
        val w = lerp(icon.width, scene.width, e)
        val h = lerp(icon.height, scene.height, e)
        return WindowMorph(
            rect = Rect(x, y, x + w, y + h),
            corner = lerp(icon.width * .24f, 0f, e),
            homeZoom = 1f + .07f * e,
            dim = .35f * e,
            iconArt = 1f - smooth(0f, .4f, e),
        )
    }
}
