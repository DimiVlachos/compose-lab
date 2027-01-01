package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

internal enum class GlassSound {
    Tick,
    Slide,
    Melt,
}

internal enum class GlassRow {
    Save,
    Copy,
    Mute,
    Report,
}

internal enum class GlassPart {
    TopBar,
    TabBar,
    Door,
}

internal sealed interface GlassEvent {
    data class Sound(val sound: GlassSound) : GlassEvent

    data class Chose(val row: GlassRow) : GlassEvent
}

private class Sprung {
    var at by mutableFloatStateOf(0f)
    var speed = 0f

    fun step(to: Float, stiffness: Float, seconds: Float) {
        var x = at
        var v = speed
        val steps = max(1, ceil(seconds / SpringStep).toInt())
        val step = seconds / steps
        repeat(steps) {
            v += (stiffness * stiffness * (to - x) - 2 * stiffness * v) * step
            x += v * step
        }
        // Far down a page a Float's steps are coarser than the spring's last ones, so it stops
        // short.
        val stuck = seconds > 0f && x == at && abs(to - x) < Unseen
        val there = stuck || abs(to - x) < .0004f && abs(v) < .004f
        at = if (there) to else x
        speed = if (there) 0f else v
    }

    fun put(x: Float) {
        at = x
        speed = 0f
    }
}

internal class GlassWindow {
    var part by mutableStateOf(GlassPart.Door)
        private set

    var x by mutableFloatStateOf(0f)
        private set

    var y by mutableFloatStateOf(0f)
        private set

    private val radius = Sprung()
    private var to = 0f

    val r: Float
        get() = max(0f, radius.at)

    val moving: Boolean
        get() = radius.at != to || radius.speed != 0f

    fun open(part: GlassPart, at: Offset, to: Float) {
        this.part = part
        x = at.x
        y = at.y
        this.to = to
        radius.put(0f)
    }

    fun take(other: GlassWindow) {
        part = other.part
        x = other.x
        y = other.y
        radius.at = other.radius.at
        radius.speed = other.radius.speed
        to = 0f
    }

    fun follow(at: Offset) {
        x = at.x
        y = at.y
    }

    fun grow(to: Float) {
        this.to = to
    }

    fun step(seconds: Float, atOnce: Boolean) {
        if (atOnce) {
            radius.put(to)
            return
        }
        radius.step(to, if (to > 40f) 11f else 15f, seconds)
        if (to == 0f && radius.at < .15f) radius.put(0f)
    }
}

private enum class Zone {
    Tabs,
    Top,
    Door,
    Outside,
    Feed,
}

private enum class Mode {
    Hold,
    Scroll,
    Pager,
    Lens,
    Slide,
    Peek,
    DoorScroll,
    Done,
}

private sealed interface Hit {
    data object Close : Hit

    data class Row(val row: GlassRow) : Hit

    data class Photo(val photo: Int, val tap: Tap) : Hit
}

private enum class Tap {
    Nothing,
    Like,
    Open,
}

private class Sample(val time: Long, val at: Offset)

private class Press(
    val id: Long,
    var from: Offset,
    val zone: Zone,
    val hit: Hit?,
    val atGrip: Boolean,
    // It stopped a page that was still flying, so it is no tap.
    val caught: Boolean,
    val doorScrollFrom: Float,
    time: Long,
) {
    var mode = Mode.Hold
    var scrollFrom = 0f
    var pageFrom = 0f
    var doorFrom = 0f
    var at = from
    var held = 0f
    var far = 0f
    var lensOff = 0f
    var nearTab: Int? = null
    val samples = ArrayDeque(listOf(Sample(time, from)))
}

private const val SpringStep = .006f
private const val Unseen = .05f
private const val LongestFrame = .05f

private const val PageStiffness = 13f
private const val LensStiffness = 38f
private const val TrailStiffness = 17f
private const val DoorStiffness = 12f
private const val EdgeStiffness = 14f
private const val GoalStiffness = 9f

private const val PeekAfter = .24f
// A finger that has gone this far in its first moments is starting something else.
private const val Still = 3f
private const val PeekRadius = 84f
private const val PeekAbove = 12f
private const val DoorSpot = 26f
private const val TabSpot = 20f
private const val TopSpot = 24f

private const val ScrollSlop = 6f
private const val PagerSlop = 9f
private const val LensSlop = 5f
private const val SlideSlop = 8f
private const val PeekSlop = 10f
private const val GripAcross = 64f
private const val GripDown = 44f

private const val Friction = 2.3f
private const val Stopped = 6f
private const val Flying = 40f
private const val FastestFling = 3600f
private const val SampledMillis = 90L
private const val StaleMillis = 70L

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private const val ScrollGive = .8f
private const val PagerGive = .3f
private const val DoorGive = .15f

private fun pulledScroll(to: Float, furthest: Float): Float =
    when {
        to < 0f -> -(-to).pow(ScrollGive)
        to > furthest -> furthest + (to - furthest).pow(ScrollGive)
        else -> to
    }

private fun scrollPull(at: Float, furthest: Float): Float =
    when {
        at < 0f -> -(-at).pow(1 / ScrollGive)
        at > furthest -> furthest + (at - furthest).pow(1 / ScrollGive)
        else -> at
    }

private fun pulledPage(to: Float): Float =
    when {
        to < 0f -> to * PagerGive
        to > 3f -> 3f + (to - 3f) * PagerGive
        else -> to
    }

private fun pagePull(at: Float): Float =
    when {
        at < 0f -> at / PagerGive
        at > 3f -> 3f + (at - 3f) / PagerGive
        else -> at
    }

private fun pulledDoor(to: Float) = max(0f, if (to > 1f) 1f + (to - 1f) * DoorGive else to)

private fun doorPull(at: Float) = if (at > 1f) 1f + (at - 1f) / DoorGive else at

@Stable
internal class RibbedGlassState(
    private val authors: List<String>,
    var emit: (GlassEvent) -> Unit = {},
) {
    var layout: RibbedGlassLayout? = null
        set(value) {
            field = value
            if (value == null) return
            for (tab in GlassTab.entries) {
                val scroll = scrolls[tab.ordinal]
                if (scroll.at > furthest(tab)) scroll.put(furthest(tab))
                goals[tab.ordinal] = goals[tab.ordinal]?.coerceAtMost(furthest(tab))
            }
            doorScroll = doorScroll.coerceIn(0f, value.doorContent - value.door.height)
        }

    var reducedMotion = false
    var longPressMillis = 400L

    private val pageSpring = Sprung()
    private val trailSpring = Sprung()
    private val doorSpring = Sprung()
    private val scrolls = List(GlassTab.entries.size) { Sprung() }
    private val goals = arrayOfNulls<Float>(GlassTab.entries.size)

    val windows = listOf(GlassWindow(), GlassWindow())

    val page: Float
        get() = pageSpring.at

    val trail: Float
        get() = trailSpring.at

    val door: Float
        get() = doorSpring.at

    var tab by mutableStateOf(GlassTab.Home)
        private set

    var doorOpen by mutableStateOf(false)
        private set

    var doorPhoto by mutableStateOf(0)
        private set

    var doorScroll by mutableFloatStateOf(0f)
        private set

    var liked by mutableStateOf(setOf(GlassShot.Tulips.ordinal))
        private set

    var saved by
        mutableStateOf(
            listOf(GlassShot.Lake, GlassShot.Pool, GlassShot.Canyon, GlassShot.Beach).map {
                it.ordinal
            },
        )
        private set

    var muted by mutableStateOf(emptySet<String>())
        private set

    var copied by mutableStateOf<Int?>(null)
        private set

    var reported by mutableStateOf(emptySet<Int>())
        private set

    var moving by mutableStateOf(false)
        private set

    private var press: Press? = null
    private var chase: Float? = null
    private var backing = false
    private var backFrom = 0f

    fun scroll(tab: GlassTab): Float = scrolls[tab.ordinal].at

    fun isMuted(photo: Int): Boolean = authors[photo] in muted

    fun lensX(page: Float): Float {
        val bar = layout?.bar ?: return 0f
        return bar.left + (page + .5f) * bar.width / 4
    }

    fun doorX(): Float {
        val at = layout ?: return 0f
        return lerp(at.width + 16f, at.door.left, door)
    }

    private fun furthest(tab: GlassTab): Float {
        val at = layout ?: return 0f
        return max(0f, at.pages[tab.ordinal].height - at.height)
    }

    fun down(id: Long, at: Offset, time: Long) {
        val stage = layout ?: return
        // A second finger ends what the first was doing and starts nothing.
        if (press != null) {
            cancel()
            return
        }
        val doorX = doorX()
        val onDoor =
            door > .02f && at.x > doorX && at.y > stage.door.top && at.y < stage.door.bottom
        val zone =
            when {
                onDoor && stage.doorOverBars -> Zone.Door
                stage.bar.contains(at) -> Zone.Tabs
                at.y < stage.top.bottom -> Zone.Top
                onDoor -> Zone.Door
                doorOpen -> Zone.Outside
                else -> Zone.Feed
            }
        var caught = false
        if (zone == Zone.Feed) {
            val scroll = scrolls[tab.ordinal]
            caught = abs(scroll.speed) > Flying
            scroll.speed = 0f
            goals[tab.ordinal] = null
        }
        press =
            Press(
                id = id,
                from = at,
                zone = zone,
                hit =
                    when (zone) {
                        Zone.Door -> doorHit(at - Offset(doorX, stage.door.top - doorScroll))
                        Zone.Feed -> pageHit(at + Offset(0f, scroll(tab)))
                        else -> null
                    },
                atGrip =
                    zone == Zone.Door &&
                        at.x - doorX < GripAcross &&
                        abs(at.y - stage.grip) < GripDown,
                caught = caught,
                doorScrollFrom = doorScroll,
                time = time,
            )
        when (zone) {
            Zone.Door -> spot(GlassPart.Door, at - Offset(0f, PeekAbove), DoorSpot)
            Zone.Tabs -> spot(GlassPart.TabBar, at, TabSpot)
            Zone.Top -> spot(GlassPart.TopBar, at, TopSpot)
            else -> Unit
        }
        moving = true
    }

    private fun spot(part: GlassPart, at: Offset, radius: Float) {
        windows[1].take(windows[0])
        windows[0].open(part, at, radius)
    }

    private fun doorHit(at: Offset): Hit? {
        val stage = layout ?: return null
        if (stage.close.contains(at)) return Hit.Close
        val row = stage.rows.indexOfFirst { it.contains(at) }
        return if (row < 0) null else Hit.Row(GlassRow.entries[row])
    }

    private fun pageHit(at: Offset): Hit? {
        val here = layout?.pages?.get(tab.ordinal) ?: return null
        for (mark in here.marks) {
            if (!mark.rect.contains(at)) continue
            if (mark.mark == GlassMark.Like) return Hit.Photo(mark.photo, Tap.Like)
            if (mark.mark == GlassMark.More) return Hit.Photo(mark.photo, Tap.Open)
        }
        val photo = here.photos.lastOrNull { it.rect.contains(at) } ?: return null
        return Hit.Photo(photo.photo, if (tab == GlassTab.Home) Tap.Nothing else Tap.Open)
    }

    fun move(id: Long, at: Offset, time: Long) {
        val stage = layout ?: return
        val q = press?.takeIf { it.id == id } ?: return
        q.at = at
        q.samples.addLast(Sample(time, at))
        while (q.samples.size > 2 && time - q.samples.first().time > SampledMillis) {
            q.samples.removeFirst()
        }
        if (q.held <= PeekAfter) q.far = max(q.far, (at - q.from).getDistance())
        if (q.mode == Mode.Hold) claim(q, stage)
        when (q.mode) {
            Mode.Scroll -> {
                val to = q.scrollFrom - (at.y - q.from.y)
                scrolls[tab.ordinal].at = pulledScroll(to, furthest(tab))
            }
            Mode.Pager -> {
                val to = q.pageFrom - (at.x - q.from.x) / (stage.width + GlassPageGap)
                pageSpring.at = pulledPage(to)
                chase = null
            }
            Mode.Lens -> {
                val bar = stage.bar
                val to = (at.x + q.lensOff - bar.left) / (bar.width / 4) - .5f
                chase = to.coerceIn(-.06f, 3.06f)
                val near = to.coerceIn(0f, 3f).roundToInt()
                if (near != q.nearTab) {
                    if (q.nearTab != null) sound(GlassSound.Tick)
                    q.nearTab = near
                }
            }
            Mode.Slide -> {
                val to = q.doorFrom - (at.x - q.from.x) / (stage.width - stage.door.left)
                doorSpring.at = pulledDoor(to)
            }
            Mode.DoorScroll ->
                doorScroll =
                    (q.doorScrollFrom - (at.y - q.from.y)).coerceIn(
                        0f,
                        stage.doorContent - stage.door.height,
                    )
            Mode.Peek -> windows[0].follow(at - Offset(0f, PeekAbove))
            Mode.Hold ->
                when (q.zone) {
                    Zone.Door -> windows[0].follow(at - Offset(0f, PeekAbove))
                    Zone.Tabs,
                    Zone.Top -> windows[0].follow(at)
                    else -> Unit
                }
            Mode.Done -> Unit
        }
        moving = true
    }

    private fun claim(q: Press, stage: RibbedGlassLayout) {
        val across = q.at.x - q.from.x
        val down = q.at.y - q.from.y
        when (q.zone) {
            Zone.Feed ->
                if (abs(down) > ScrollSlop && abs(down) >= abs(across)) {
                    q.mode = Mode.Scroll
                    q.from = Offset(q.from.x, q.at.y)
                    q.scrollFrom = scrollPull(scroll(tab), furthest(tab))
                } else if (abs(across) > PagerSlop) {
                    q.mode = Mode.Pager
                    q.from = Offset(q.at.x, q.from.y)
                    q.pageFrom = pagePull(page)
                }
            Zone.Tabs ->
                if (abs(across) > LensSlop) {
                    q.mode = Mode.Lens
                    val off = lensX(page) - q.from.x
                    q.lensOff = if (abs(off) < stage.bar.width / 8) off else 0f
                    windows[0].grow(0f)
                }
            Zone.Door ->
                if (abs(across) > SlideSlop && abs(across) > abs(down)) {
                    q.mode = Mode.Slide
                    q.from = Offset(q.at.x, q.from.y)
                    q.doorFrom = doorPull(door)
                    windows[0].grow(0f)
                } else if (abs(down) > PeekSlop) {
                    // A door too short for its words scrolls them: a still finger still peeks.
                    if (stage.doorContent > stage.door.height) {
                        q.mode = Mode.DoorScroll
                        windows[0].grow(0f)
                    } else {
                        peek(q)
                    }
                }
            else -> Unit
        }
    }

    private fun peek(q: Press) {
        q.mode = Mode.Peek
        windows[0].grow(PeekRadius)
        sound(GlassSound.Melt)
    }

    fun up(id: Long, at: Offset, time: Long) {
        val stage = layout ?: return
        val q = press?.takeIf { it.id == id } ?: return
        if (at != q.at) move(id, at, time)
        press = null
        windows[0].grow(0f)
        val first = q.samples.first()
        val last = q.samples.last()
        val seconds = (last.time - first.time) / 1000f
        val fresh = time - last.time < StaleMillis && seconds > .012f
        val speed = if (fresh) (last.at - first.at) / seconds else Offset.Zero
        when (q.mode) {
            Mode.Scroll ->
                scrolls[tab.ordinal].speed = (-speed.y).coerceIn(-FastestFling, FastestFling)
            Mode.Pager -> {
                pageSpring.speed = (-speed.x / stage.width).coerceIn(-8f, 8f)
                val to = (page - speed.x * .22f / stage.width).roundToInt()
                go(to.coerceIn(tab.ordinal - 1, tab.ordinal + 1), quiet = true)
            }
            Mode.Lens -> {
                pageSpring.speed = 0f
                val carried = (speed.x * .05f / (stage.bar.width / 4)).coerceIn(-.4f, .4f)
                go((page + carried).coerceIn(0f, 3f).roundToInt(), quiet = true)
            }
            Mode.Slide -> {
                doorSpring.speed = (-speed.x / stage.width).coerceIn(-7f, 7f)
                settleDoor(door - speed.x * .16f / stage.width)
            }
            Mode.Hold -> if (!q.caught) tap(q, at)
            else -> Unit
        }
        moving = true
    }

    private fun tap(q: Press, at: Offset) {
        val stage = layout ?: return
        when (q.zone) {
            Zone.Tabs -> {
                val under = floor((at.x - stage.bar.left) / (stage.bar.width / 4)).toInt()
                choose(GlassTab.entries[under.coerceIn(0, 3)])
            }
            Zone.Top -> if (at.x > stage.me.left - 6f) choose(GlassTab.You) else scrollToTop(tab)
            Zone.Outside -> closeDoor()
            else ->
                when (val hit = q.hit) {
                    Hit.Close -> closeDoor()
                    is Hit.Row -> choose(hit.row)
                    is Hit.Photo ->
                        when (hit.tap) {
                            Tap.Like -> like(hit.photo)
                            Tap.Open -> openDoor(hit.photo)
                            Tap.Nothing -> Unit
                        }
                    null -> Unit
                }
        }
    }

    fun cancel() {
        val q = press ?: return
        press = null
        windows[0].grow(0f)
        when (q.mode) {
            Mode.Scroll -> scrolls[tab.ordinal].speed = 0f
            Mode.Pager -> {
                pageSpring.speed = 0f
                go(page.roundToInt().coerceIn(tab.ordinal - 1, tab.ordinal + 1), quiet = true)
            }
            Mode.Lens -> {
                pageSpring.speed = 0f
                go(page.roundToInt(), quiet = true)
            }
            Mode.Slide -> {
                doorSpring.speed = 0f
                settleDoor(door)
            }
            else -> Unit
        }
        moving = true
    }

    private fun settleDoor(reach: Float) {
        if (reach > .6f) {
            doorOpen = true
        } else {
            closeDoor()
        }
    }

    private fun go(to: Int, quiet: Boolean) {
        val next = GlassTab.entries[to.coerceIn(0, 3)]
        if (!quiet && next == tab && chase == null) {
            scrollToTop(next)
            closeDoor()
            return
        }
        chase = null
        if (next != tab) {
            tab = next
            sound(GlassSound.Tick)
        }
        closeDoor()
        moving = true
    }

    private fun scrollToTop(tab: GlassTab) {
        goals[tab.ordinal] = 0f
        scrolls[tab.ordinal].speed = 0f
        moving = true
    }

    fun choose(tab: GlassTab) = go(tab.ordinal, quiet = false)

    fun scrollBy(dy: Float) = sendTo((goals[tab.ordinal] ?: scroll(tab)) + dy)

    fun reveal(y: Float) {
        val stage = layout ?: return
        sendTo(y - stage.height / 2)
    }

    private fun sendTo(to: Float) {
        goals[tab.ordinal] = to.coerceIn(0f, furthest(tab))
        scrolls[tab.ordinal].speed = 0f
        moving = true
    }

    fun openDoor(photo: Int) {
        doorPhoto = photo
        copied = null
        doorOpen = true
        doorScroll = 0f
        sound(GlassSound.Slide)
        moving = true
    }

    fun closeDoor() {
        if (!doorOpen) return
        doorOpen = false
        backing = false
        sound(GlassSound.Slide)
        moving = true
    }

    fun like(photo: Int) {
        liked = if (photo in liked) liked - photo else liked + photo
        sound(GlassSound.Tick)
    }

    fun choose(row: GlassRow) {
        val photo = doorPhoto
        when (row) {
            GlassRow.Save -> saved = if (photo in saved) saved - photo else listOf(photo) + saved
            GlassRow.Copy -> copied = photo
            GlassRow.Mute -> {
                val author = authors[photo]
                muted = if (author in muted) muted - author else muted + author
            }
            GlassRow.Report -> reported = reported + photo
        }
        emit(GlassEvent.Chose(row))
    }

    fun backProgress(progress: Float) {
        if (!doorOpen) return
        if (!backing) {
            letGo()
            if (!doorOpen) return
            backFrom = door
            backing = true
        }
        doorSpring.put(backFrom * (1f - progress.coerceIn(0f, 1f)))
        moving = true
    }

    fun backCancelled() {
        backing = false
        moving = true
    }

    fun backCompleted() {
        letGo()
        closeDoor()
    }

    // Not cancel for a dragged door, which would settle it: the back gesture has it now.
    private fun letGo() {
        if (press?.mode == Mode.Slide) press = null else cancel()
    }

    private fun sound(sound: GlassSound) = emit(GlassEvent.Sound(sound))

    private val doorTarget: Float
        get() = if (doorOpen) 1f else 0f

    fun step(seconds: Float) {
        val h = seconds.coerceIn(0f, LongestFrame)
        val q = press
        if (q != null) q.held += h
        if (q?.mode != Mode.Pager) {
            val chased = chase
            when {
                chased != null -> pageSpring.step(chased, LensStiffness, h)
                reducedMotion -> pageSpring.put(tab.ordinal.toFloat())
                else -> pageSpring.step(tab.ordinal.toFloat(), PageStiffness, h)
            }
        }
        if (reducedMotion) trailSpring.put(page) else trailSpring.step(page, TrailStiffness, h)
        if (q?.mode != Mode.Slide && !backing) {
            if (reducedMotion) {
                doorSpring.put(doorTarget)
            } else {
                doorSpring.step(doorTarget, DoorStiffness, h)
            }
        }
        for (window in windows) window.step(h, reducedMotion)
        for (other in GlassTab.entries) {
            if (q?.mode != Mode.Scroll || other != tab) coast(other, h)
        }
        if (q != null) hold(q)
        moving = !settled()
    }

    private fun coast(tab: GlassTab, h: Float) {
        val scroll = scrolls[tab.ordinal]
        val furthest = furthest(tab)
        val goal = goals[tab.ordinal]
        when {
            scroll.at < 0f || scroll.at > furthest ->
                scroll.step(scroll.at.coerceIn(0f, furthest), EdgeStiffness, h)
            goal != null -> {
                scroll.step(goal, GoalStiffness, h)
                if (scroll.at == goal) goals[tab.ordinal] = null
            }
            scroll.speed != 0f -> {
                scroll.at += scroll.speed * h
                scroll.speed *= exp(-h * Friction)
                if (abs(scroll.speed) < Stopped) scroll.speed = 0f
            }
        }
    }

    private fun hold(q: Press) {
        if (q.mode != Mode.Hold) return
        if (q.zone == Zone.Door && !q.atGrip && q.held > PeekAfter && q.far < Still) peek(q)
        val hit = q.hit
        if (q.zone == Zone.Feed && hit is Hit.Photo && q.held * 1000 > longPressMillis) {
            openDoor(hit.photo)
            q.mode = Mode.Done
        }
    }

    private fun settled(): Boolean =
        press == null &&
            !backing &&
            chase == null &&
            page == tab.ordinal.toFloat() &&
            pageSpring.speed == 0f &&
            trail == page &&
            door == doorTarget &&
            windows.none { it.moving } &&
            GlassTab.entries.all {
                val scroll = scrolls[it.ordinal]
                scroll.speed == 0f && goals[it.ordinal] == null && scroll.at in 0f..furthest(it)
            }
}
