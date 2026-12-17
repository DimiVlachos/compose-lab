package dev.dimvlachos.lab.core.presentation.components.shadowsculpture

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

internal enum class PieceKind(val id: String) {
    AvatarA("avatarA"),
    Bell("bell"),
    Search("search"),
    Chip1("chip1"),
    Chip2("chip2"),
    Event("event"),
    TileL("tileL"),
    TileR("tileR"),
    Notice("notice"),
    Photo("photo"),
    AvatarB("avatarB"),
    Fab("fab"),
    TabBar("tabbar"),
}

internal data class LogoPart(val x: Float, val y: Float, val len: Float, val rot: Float)

internal data class Projected(val x: Float, val y: Float, val scale: Float)

internal class ShadowPiece(
    val kind: PieceKind,
    val slot: Rect,
    val depthK: Float,
    val part: LogoPart,
    val order: Int,
    val shadowHeight: Float,
    val z: Float,
    val world: Offset,
    val worldLength: Float,
    val heap: Offset,
    val heapScale: Float,
) {
    val id: String
        get() = kind.id

    val w: Float
        get() = slot.width

    val h: Float
        get() = slot.height

    val corner: Float
        get() =
            when (kind) {
                PieceKind.TabBar -> 0f
                PieceKind.Search,
                PieceKind.Chip1,
                PieceKind.Chip2 -> h / 2f
                PieceKind.AvatarA,
                PieceKind.AvatarB -> w / 2f
                else -> 14f
            }
}

internal class HomeText(
    val top: Float,
    val eventY: Float,
    val recentY: Float,
    val photo: Float,
    val avatar: Float,
)

internal class ShadowSculptureScene(
    val width: Float,
    val height: Float,
    val nav: Float = Nav,
    val scale: Float = 1f,
) {
    val compact: Boolean = !fitsTall(width, height, nav)

    val focal: Float = min(.82f * width * Cam.z / 2.5f, 1.28f * height)

    val centreY: Float

    val shiftX: Float

    val pieces: List<ShadowPiece>

    val text: HomeText

    val icon: Rect

    val plinth: Plinth

    init {
        val topY = LY0 + 2.15f * LS
        centreY = max(height * .12f, 64f) + (topY - Cam.y) * focal / Cam.z
        val lampX = width / 2f + (LampHome.x - Cam.x) * focal / (Cam.z - LZ)
        val logoX = width / 2f + (0f - Cam.x) * focal / Cam.z
        shiftX = width / 2f - (lampX * .35f + logoX * .65f)

        val specs = specs()
        val slots = HashMap<PieceKind, Rect>()
        val top = if (compact) 34f else 38f
        fun slot(kind: PieceKind, x: Float, y: Float) {
            val s = specs.getValue(kind)
            slots[kind] = Rect(x, y, x + s.w, y + s.h)
        }
        slot(PieceKind.AvatarA, width - 16f - 36f, top + 2f)
        slot(PieceKind.Bell, width - 16f - 36f - 10f - 36f, top + 2f)
        val ph = specs.getValue(PieceKind.Photo).w
        val ab = specs.getValue(PieceKind.AvatarB).w
        slot(PieceKind.Search, 16f, top + (if (compact) 50f else 58f))
        val chipY = top + (if (compact) 102f else 112f)
        slot(PieceKind.Chip1, 16f, chipY)
        slot(PieceKind.Chip2, 16f + 92f + 8f, chipY)
        val eventY = chipY + 32f + (if (compact) 8f else 38f)
        slot(PieceKind.Event, 16f, eventY)
        val tileY = eventY + specs.getValue(PieceKind.Event).h + (if (compact) 6f else 10f)
        slot(PieceKind.TileL, 16f, tileY)
        slot(PieceKind.TileR, 16f + specs.getValue(PieceKind.TileL).w + 10f, tileY)
        val noticeY = tileY + 72f + (if (compact) 6f else 10f)
        slot(PieceKind.Notice, 16f, noticeY)
        val recentY = noticeY + specs.getValue(PieceKind.Notice).h + (if (compact) 24f else 38f)
        slot(PieceKind.Photo, 16f, recentY)
        slot(PieceKind.AvatarB, 16f + ph + 14f, recentY + 2f)
        slot(PieceKind.TabBar, 0f, height - TabH - nav)
        slot(PieceKind.Fab, width - 16f - 56f, height - TabH - nav - 16f - 56f)
        text = HomeText(top, eventY, recentY, ph, ab)

        val ordered =
            PieceKind.entries.sortedWith(
                compareBy({ slots.getValue(it).center.y }, { slots.getValue(it).center.x }),
            )
        pieces =
            PieceKind.entries.map { kind ->
                val s = specs.getValue(kind)
                val k = (Depth.getValue(kind)).coerceIn(KMin, KMax)
                val z = LZ * (1f - 1f / k)
                val worldLength = s.part.len / k
                val wall = logoToWall(s.part.x, s.part.y)
                val world =
                    Offset(
                        LampHome.x + (wall.x - LampHome.x) / k,
                        LampHome.y + (wall.y - LampHome.y) / k,
                    )
                val q = project(world.x, world.y, z)
                ShadowPiece(
                    kind = kind,
                    slot = slots.getValue(kind),
                    depthK = k,
                    part = s.part,
                    order = ordered.indexOf(kind),
                    shadowHeight = s.shadowH,
                    z = z,
                    world = world,
                    worldLength = worldLength,
                    heap = Offset(q.x, q.y),
                    heapScale = worldLength * q.scale / max(s.w, s.h),
                )
            }

        val size = min(62f, (width - 48f) / 4f - 18f)
        val gap = (width - 4 * size) / 5f
        val iconX = gap + (size + gap)
        val iconY = 76f + (size + 34f)
        icon = Rect(iconX, iconY, iconX + size, iconY + size)

        var x0 = 1e9f
        var x1 = -1e9f
        var z0 = 1e9f
        var z1 = -1e9f
        var y0 = 1e9f
        for (p in pieces) {
            val hw = p.worldLength / 2f
            x0 = min(x0, p.world.x - hw)
            x1 = max(x1, p.world.x + hw)
            z0 = min(z0, p.z)
            z1 = max(z1, p.z)
            y0 = min(y0, p.world.y - hw * .6f)
        }
        plinth =
            Plinth(
                x0 = x0 - .08f,
                x1 = x1 + .08f,
                z0 = z0 - .18f,
                z1 = z1 + .14f,
                top = (y0 - .08f).coerceIn(.12f, .5f),
            )
    }

    fun project(x: Float, y: Float, z: Float): Projected {
        val s = focal / (Cam.z - z)
        return Projected(width / 2f + shiftX + (x - Cam.x) * s, centreY - (y - Cam.y) * s, s)
    }

    fun piece(kind: PieceKind): ShadowPiece = pieces.first { it.kind == kind }

    val byDepth: List<ShadowPiece> = pieces.sortedBy { it.z }

    fun aim(lamp: Offset): Aim {
        var x = 0f
        var y = 0f
        var k = 0f
        for (p in pieces) {
            x += p.world.x
            y += p.world.y
            k += p.depthK
        }
        val n = pieces.size
        val c = Offset(x / n, y / n)
        val kAvg = k / n
        return Aim(
            centre = c,
            centreK = kAvg,
            pool = Offset(lamp.x + (c.x - lamp.x) * kAvg, lamp.y + (c.y - lamp.y) * kAvg),
        )
    }

    // The home bar and its band rise with the nav inset, so 3-button navigation never covers them.
    val barY: Float = BarY + nav - Nav

    val systemZone: Float = SystemZone + nav - Nav

    // In a scaled scene the band keeps a real finger's height, growing up from the system zone.
    private val bandTop: Float =
        if (scale == 1f) barY + 9f else max(barY + 9f, systemZone + MinBand / scale)

    fun onBand(y: Float): Boolean = y > height - bandTop && y < height - systemZone

    fun onPill(x: Float, y: Float): Boolean =
        y > height - barY - 6f && y < height - barY + 12f && kotlin.math.abs(x - width / 2f) < 64f

    fun onIcon(x: Float, y: Float): Boolean =
        x >= icon.left - 6f && x <= icon.right + 6f && y >= icon.top - 6f && y <= icon.bottom + 20f

    val lampScale: Float
        get() = focal / (Cam.z - LZ)

    private class Spec(val w: Float, val h: Float, val part: LogoPart, val shadowH: Float = h)

    private fun specs(): Map<PieceKind, Spec> {
        val iw = width - 32f
        val ta = atan2(.66f, .81f)
        val cA = cos(ta)
        val sA = sin(ta)
        val eaveY = 1.866f
        fun roof(q: Float, len: Float, side: Int): Pair<LogoPart, Float> {
            val t = len * q
            val ex = side * 1.02f
            val ey = eaveY - 1.02f * tan(ta)
            val dx = -side * cA
            val dy = sA
            val nx = side * sA
            val ny = cA
            return LogoPart(
                x = ex + dx * len / 2f + nx * t / 2f,
                y = ey + dy * len / 2f + ny * t / 2f,
                len = len,
                rot = if (side < 0) ta else -ta,
            ) to t
        }
        // Two roof slabs of different thickness, sized so their top edges meet in one ridge point.
        fun roofs(qL: Float, qR: Float): Triple<LogoPart, LogoPart, Float> {
            var xs = 0f
            var lenL = 1f
            var lenR = 1f
            repeat(8) {
                lenL = (1.02f + xs) / (cA - qL * sA)
                lenR = (1.02f - xs) / (cA - qR * sA)
                xs = (qR * lenR - qL * lenL) / (2f * sA)
            }
            val (l, _) = roof(qL, lenL, -1)
            val (r, tR) = roof(qR, lenR, 1)
            return Triple(l, r, tR)
        }
        fun chip(q: Float, side: Int, len: Float): LogoPart {
            val t = len * q
            val px = side * .6f
            val py = eaveY - .6f * tan(ta)
            return LogoPart(
                x = px + (if (side < 0) sA else -sA) * t / 2f,
                y = py - cA * t / 2f,
                len = len,
                rot = if (side < 0) ta else -ta,
            )
        }
        val searchH = 44f
        val (roofL, roofR, roofT) = roofs(searchH / iw, TabH / width)
        val outer = eaveY - .55f * tan(ta) + roofT / cA
        val photo = if (compact) 48f else 92f
        val avatarB = if (compact) 30f else 38f
        val tileW = (iw - 10f) / 2f
        val half = (PI / 2).toFloat()
        return mapOf(
            PieceKind.AvatarA to Spec(36f, 36f, LogoPart(-1f, .19f, .42f, 0f)),
            PieceKind.Bell to Spec(36f, 36f, LogoPart(.5f, .33f, .17f, .3f)),
            PieceKind.Search to Spec(iw, searchH, roofL),
            PieceKind.Chip1 to Spec(92f, 32f, chip(32f / 92f, -1, .6f)),
            PieceKind.Chip2 to Spec(108f, 32f, chip(32f / 108f, 1, .74f)),
            PieceKind.Event to Spec(iw, round(iw / 3.5f), LogoPart(0f, .231f, 1.62f, 0f)),
            PieceKind.TileL to Spec(tileW, 72f, LogoPart(-.52f, .62f, 1.2f, half)),
            PieceKind.TileR to Spec(tileW, 72f, LogoPart(.52f, .62f, 1.2f, -half)),
            PieceKind.Notice to Spec(iw, round(iw / 4.6f), LogoPart(0f, 1.03f, 1.62f, 0f)),
            PieceKind.Photo to Spec(photo, photo, LogoPart(0f, 1.40f, .78f, (PI / 4).toFloat())),
            PieceKind.AvatarB to Spec(avatarB, avatarB, LogoPart(1.02f, .22f, .46f, 0f)),
            PieceKind.Fab to Spec(56f, 56f, LogoPart(.55f, outer + .03f, .25f, 0f)),
            PieceKind.TabBar to Spec(width, TabH + nav, roofR, shadowH = TabH),
        )
    }

    class Plinth(val x0: Float, val x1: Float, val z0: Float, val z1: Float, val top: Float)

    class Aim(val centre: Offset, val centreK: Float, val pool: Offset)

    companion object {
        const val LZ = 3f
        val LampHome = Offset(0f, .42f)
        val LampLow = Offset(0f, .04f)
        val LampAway = Offset(.75f, .3f)

        object Cam {
            const val x = .85f
            const val y = 2.1f
            const val z = 7.5f
        }

        const val LS = .95f
        const val LY0 = 1.32f
        const val KMin = 2.2f
        const val KMax = 7f

        val Depth =
            mapOf(
                PieceKind.Search to 2.4f,
                PieceKind.TabBar to 4.3f,
                PieceKind.Event to 3.1f,
                PieceKind.TileL to 4.7f,
                PieceKind.TileR to 2.6f,
                PieceKind.Notice to 3.7f,
                PieceKind.Photo to 2.9f,
                PieceKind.AvatarA to 5.6f,
                PieceKind.AvatarB to 3.4f,
                PieceKind.Bell to 2.5f,
                PieceKind.Chip1 to 5.1f,
                PieceKind.Chip2 to 3.0f,
                PieceKind.Fab to 4.4f,
            )

        const val Nav = 24f

        const val TabH = 66f

        const val BarY = 37f
        const val BarW = 128f
        const val BarH = 4.5f

        // Android's own home gesture starts in the bottom 24 dp, which an app can't take over.
        const val SystemZone = 24f

        const val MinBand = 24f

        fun logoToWall(x: Float, y: Float): Offset = Offset(x * LS, LY0 + y * LS)

        fun shadowOf(piece: ShadowPiece, lamp: Offset): Offset =
            Offset(
                lamp.x + (piece.world.x - lamp.x) * piece.depthK,
                lamp.y + (piece.world.y - lamp.y) * piece.depthK,
            )

        fun fitsTall(width: Float, height: Float, nav: Float): Boolean {
            val iw = width - 32f
            val needed =
                38f + 182f + round(iw / 3.5f) + 10f + 72f + 10f + round(iw / 4.6f) + 38f + 92f
            return needed <= height - TabH - nav - 8f
        }

        fun fitsCompact(width: Float, height: Float, nav: Float): Boolean {
            val iw = width - 32f
            val needed =
                34f + 142f + round(iw / 3.5f) + 6f + 72f + 6f + round(iw / 4.6f) + 24f + 48f
            return needed <= height - TabH - nav - 8f
        }

        // As JavaScript's Math.round: halves go up.
        private fun round(v: Float): Float = floor(v + .5f)
    }
}
