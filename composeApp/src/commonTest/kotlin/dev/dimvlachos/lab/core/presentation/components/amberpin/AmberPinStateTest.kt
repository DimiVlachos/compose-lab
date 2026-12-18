package dev.dimvlachos.lab.core.presentation.components.amberpin

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AmberPinStateTest {
    private val heard = mutableListOf<AmberEvent>()

    // The prototype's chat on a 360 × 640 dp phone: a 520 dp tall chat, with Carol's message
    // 96 dp tall, 300 dp down, already in view.
    private fun chat(reduced: Boolean = false, msgTop: Float = 300f): AmberPinState {
        val s = AmberPinState()
        s.reducedMotion = reduced
        s.onEvent = { heard += it }
        s.layoutChat(viewH = 520f, maxScroll = 400f, msgTop = msgTop, msgH = 96f)
        return s
    }

    private fun AmberPinState.run(ms: Float) {
        var t = 0f
        while (t < ms) {
            step(1f / 60f)
            t += 1000f / 60f
        }
    }

    // Steps a frame at a time until [done], collecting [sample] after each.
    private fun AmberPinState.sampleUntil(
        limitMs: Float,
        sample: AmberPinState.() -> Float,
        done: AmberPinState.() -> Boolean,
    ): List<Float> {
        val xs = mutableListOf(sample())
        var t = 0f
        while (!done() && t < limitMs) {
            step(1f / 60f)
            t += 1000f / 60f
            xs += sample()
        }
        assertTrue(done(), "not done after $limitMs ms")
        return xs
    }

    private fun maxStep(xs: List<Float>) = xs.zipWithNext { a, b -> abs(b - a) }.maxOrNull() ?: 0f

    private fun AmberPinState.pinByHolding() {
        assertTrue(pressDown(100f, 340f))
        run(AmberPinState.PourAtMs + 50f)
        pressEnd()
        run(9_000f)
        assertEquals(AmberPhase.Pinned, phase)
    }

    @Test
    fun theTimingsAreThePrototypesSoftenedByAThird() {
        assertEquals(585f, AmberPinState.MenuAtMs)
        assertEquals(910f, AmberPinState.BeadAtMs)
        assertEquals(1560f, AmberPinState.PourAtMs)
        assertEquals(1105f, AmberPinState.WarmAtMs)
    }

    @Test
    fun holdingOpensTheMenuThenWellsABeadThenPours() {
        val s = chat()
        assertTrue(s.pressDown(100f, 340f))
        s.run(560f)
        assertFalse(s.menuOpen)
        s.run(50f)
        assertTrue(s.menuOpen)
        assertEquals(AmberEvent.MenuOpened, heard.last())
        s.run(270f)
        assertEquals(AmberPhase.Idle, s.phase)
        assertEquals(0f, s.cover)
        s.run(60f)
        assertEquals(AmberPhase.Pressing, s.phase)
        assertTrue(s.cover > 0f)
        s.run(560f)
        assertEquals(AmberPhase.Pressing, s.phase)
        s.run(60f)
        assertEquals(AmberPhase.Flow, s.phase)
        assertFalse(s.menuOpen)
        assertEquals(AmberEvent.Pour, heard.last())
    }

    @Test
    fun aHeldPourSetsLiftsAndPins() {
        val s = chat()
        s.pinByHolding()
        assertTrue(s.pinned)
        assertEquals(1f, s.set)
        val order = heard.filter { it != AmberEvent.MenuOpened }
        assertEquals(
            listOf(
                AmberEvent.Pour,
                AmberEvent.Tink,
                AmberEvent.Lift,
                AmberEvent.Landed,
            ),
            order,
        )
    }

    @Test
    fun lettingGoBeforeThePourSinksTheBeadAndTheMenuStays() {
        val s = chat()
        s.pressDown(100f, 340f)
        s.run(1_300f)
        assertTrue(s.cover > .05f)
        s.pressEnd()
        val xs = s.sampleUntil(1_000f, { cover }) { phase == AmberPhase.Idle }
        assertEquals(0f, s.cover)
        assertTrue(s.menuOpen)
        assertTrue(xs.zipWithNext().all { (a, b) -> b <= a })
    }

    @Test
    fun pressingAgainWhileTheBeadSinksRegrowsItFromWhereItIs() {
        val s = chat()
        s.pressDown(100f, 340f)
        s.run(1_400f)
        s.pressEnd()
        s.run(200f)
        val c0 = s.cover
        assertTrue(c0 > 0f && s.phase == AmberPhase.Pressing, "$c0 ${s.phase}")
        assertTrue(s.pressDown(100f, 340f))
        val xs = s.sampleUntil(2_000f, { cover }) { phase == AmberPhase.Flow }
        val bead = xs.dropLast(1)
        assertTrue(bead.all { it > 0f }, "never reaches 0")
        assertTrue(bead.zipWithNext().all { (a, b) -> b >= a - 1e-5f }, "never drops")
        assertTrue(bead.first() >= c0 - 1e-5f)
    }

    @Test
    fun pinFromTheMenuPoursFromTheBeadAsItIs() {
        val s = chat()
        s.pressDown(100f, 340f)
        s.run(1_300f)
        s.pressEnd()
        s.run(100f)
        val c0 = s.cover
        assertTrue(c0 > 0f)
        s.tapPin()
        assertEquals(AmberPhase.Flow, s.phase)
        assertEquals(c0, s.cover, 1e-5f)
        assertFalse(s.menuOpen)
        s.run(AmberPinState.FlowMs * (1 - c0 * .6f) - 40f)
        assertEquals(AmberPhase.Flow, s.phase)
        s.run(60f)
        assertEquals(AmberPhase.Set, s.phase)
        assertEquals(1f, s.cover)
    }

    @Test
    fun aQuickTapOnTheBarGoesToTheMessageAndGlows() {
        val s = chat()
        s.pinByHolding()
        s.scroll = 0f
        assertTrue(s.holdDown(200f, 30f))
        s.run(100f)
        s.holdEnd(cancel = false)
        assertTrue(s.scrolling)
        s.run(800f)
        assertTrue(s.glowing)
        assertEquals(AmberEvent.Glow, heard.last())
        assertTrue(s.scroll > 0f)
        s.run(1_800f)
        assertFalse(s.glowing)
        assertTrue(s.pinned)
    }

    @Test
    fun warmingAndCoolingBlendFromTheCurrentWarmth() {
        val s = chat()
        s.pinByHolding()
        s.holdDown(200f, 30f)
        val up = s.sampleUntil(700f, { warm }) { warm > .3f }
        s.holdEnd(cancel = false)
        val down = s.sampleUntil(200f, { warm }) { warm < .2f }
        s.holdDown(200f, 30f)
        val again = s.sampleUntil(900f, { warm }) { warm > .6f }
        val all = up + down + again
        assertTrue(maxStep(all) < .06f, "a step of ${maxStep(all)}")
        s.holdEnd(cancel = true)
        s.run(600f)
        assertEquals(0f, s.warm)
        assertTrue(s.pinned)
    }

    @Test
    fun holdingTheBarComesDownThenMeltsAndFreesTheMessage() {
        val s = chat()
        s.pinByHolding()
        heard.clear()
        s.holdDown(200f, 30f)
        s.run(AmberPinState.WarmAtMs + 30f)
        assertEquals(AmberPhase.Descend, s.phase)
        s.holdEnd(cancel = false)
        s.run(AmberPinState.DescendMs + 30f)
        assertEquals(AmberPhase.Melt, s.phase)
        assertEquals(AmberEvent.Soften, heard.last())
        s.run(1_500f)
        assertTrue(s.drips.any { it.t >= 0f })
        s.run(AmberPinState.MeltMs)
        assertEquals(AmberPhase.Idle, s.phase)
        assertFalse(s.pinned)
        assertEquals(0f, s.cover)
        assertTrue(AmberEvent.Unpinned in heard)
        assertTrue(AmberEvent.Plip in heard)
    }

    @Test
    fun theWarmthBlendsOutAsTheAmberComesDown() {
        val s = chat()
        s.pinByHolding()
        s.holdDown(200f, 30f)
        val warming = s.sampleUntil(2_000f, { warm }) { phase == AmberPhase.Descend }
        val cooling = s.sampleUntil(1_000f, { warm }) { warm == 0f }
        val all = warming + cooling
        assertTrue(maxStep(all) < .1f, "a step of ${maxStep(all)}")
    }

    @Test
    fun aDripFallsAsThePrototypesSoftenedByAThird() {
        val s = chat()
        s.pinByHolding()
        s.holdDown(200f, 30f)
        s.run(AmberPinState.WarmAtMs + AmberPinState.DescendMs + 100f)
        s.holdEnd(cancel = false)
        val d = s.drips.first()
        s.sampleUntil(4_000f, { 0f }) { d.fall }
        val y0 = d.y
        s.sampleUntil(1_000f, { 0f }) { d.ft >= .5f }
        val t = d.ft / 1.3f
        val prototype = 40f * t + 700f * t * t / 2
        assertEquals(prototype, d.y - y0, prototype * .05f)
    }

    @Test
    fun theMenuOpensBelowWhenThereIsNoRoomAbove() {
        val high = chat(msgTop = 30f)
        high.scroll = 0f
        high.openMenu()
        assertTrue(high.menuBelow)
        val low = chat(msgTop = 300f)
        low.scroll = 0f
        low.openMenu()
        assertFalse(low.menuBelow)
        // Under the pinned bar there is less room above.
        assertTrue(AmberPinState.menuGoesBelow(100f, pinned = true))
        assertFalse(AmberPinState.menuGoesBelow(100f, pinned = false))
    }

    @Test
    fun reducedMotionPinsAndUnpinsAtOnce() {
        val s = chat(reduced = true)
        s.tapPin()
        assertEquals(AmberPhase.Pinned, s.phase)
        assertTrue(s.pinned)
        s.tapPin()
        assertEquals(AmberPhase.Idle, s.phase)
        assertFalse(s.pinned)
    }

    @Test
    fun aStrayTouchMidPourDrawsTheScriptsPourBackSmoothly() {
        val s = chat()
        s.pressDown(100f, 340f, scripted = true)
        s.run(AmberPinState.PourAtMs + 900f)
        assertEquals(AmberPhase.Flow, s.phase)
        val c0 = s.cover
        assertTrue(c0 > .3f, "$c0")
        s.stopScript()
        s.reversePour()
        val xs = s.sampleUntil(3_000f, { cover }) { phase == AmberPhase.Idle }
        assertEquals(c0, xs.first(), 1e-5f)
        assertTrue(maxStep(xs) < .04f, "a step of ${maxStep(xs)}")
        assertTrue(xs.zipWithNext().all { (a, b) -> b <= a + 1e-5f })
        assertEquals(0f, s.cover)
        assertFalse(s.pinned)
        s.run(5_000f)
        assertEquals(AmberPhase.Idle, s.phase)
        assertFalse(s.pinned)
    }

    @Test
    fun aRealHoldOnTheMessageTakesTheScriptsPourOver() {
        val s = chat()
        s.pressDown(100f, 340f, scripted = true)
        s.run(AmberPinState.PourAtMs + 900f)
        val c0 = s.cover
        s.stopScript()
        assertTrue(s.takeOverPour())
        val xs = s.sampleUntil(4_000f, { cover }) { phase != AmberPhase.Flow }
        assertTrue(xs.first() >= c0)
        assertTrue(xs.zipWithNext().all { (a, b) -> b >= a })
        s.run(5_000f)
        assertEquals(AmberPhase.Pinned, s.phase)
        assertTrue(s.pinned)
    }

    @Test
    fun aQuickTapOnTheMessageLetsThePourRunThenDrawsItBack() {
        val s = chat()
        s.pressDown(100f, 340f, scripted = true)
        s.run(AmberPinState.PourAtMs + 900f)
        s.stopScript()
        assertTrue(s.takeOverPour())
        val c0 = s.cover
        s.run(AmberPinState.TapMs - 100f)
        assertTrue(s.cover > c0, "the pour runs on under the finger")
        s.takeOverEnd()
        s.run(4_000f)
        assertEquals(AmberPhase.Idle, s.phase)
        assertEquals(0f, s.cover)
        assertFalse(s.pinned)
    }

    @Test
    fun aHoldOnTheMessagePastATapCarriesTheScriptsPourOn() {
        val s = chat()
        s.pressDown(100f, 340f, scripted = true)
        s.run(AmberPinState.PourAtMs + 900f)
        s.stopScript()
        assertTrue(s.takeOverPour())
        s.run(AmberPinState.TapMs + 50f)
        s.takeOverEnd()
        s.run(8_000f)
        assertEquals(AmberPhase.Pinned, s.phase)
        assertTrue(s.pinned)
    }

    @Test
    fun aStrayTouchBeforeThePourSinksTheScriptsBead() {
        val s = chat()
        s.pressDown(100f, 340f, scripted = true)
        s.run(1_300f)
        assertEquals(AmberPhase.Pressing, s.phase)
        s.stopScript()
        s.reversePour()
        s.run(1_000f)
        assertEquals(AmberPhase.Idle, s.phase)
        assertEquals(0f, s.cover)
    }

    @Test
    fun aMessageOutOfViewIsScrolledInBeforeThePour() {
        val s = chat(msgTop = 300f)
        s.scroll = 300f
        s.tapPin()
        assertTrue(s.scrolling)
        assertEquals(0f, s.cover)
        s.run(800f)
        assertFalse(s.scrolling)
        assertEquals(AmberPhase.Flow, s.phase)
    }

    @Test
    fun aDragTakesTheScrollOverFromWhereItIs() {
        val s = chat(msgTop = 300f)
        s.scroll = 300f
        s.showMessage()
        assertTrue(s.scrolling)
        s.run(100f)
        s.takeScroll(260f)
        assertFalse(s.scrolling)
        s.run(800f)
        assertEquals(260f, s.scroll)
    }

    @Test
    fun theChatScrollingUnderAPressEndsItBeforeTheMenu() {
        val s = chat()
        assertTrue(s.pressDown(100f, 340f))
        s.run(200f)
        s.chatScrolled()
        s.run(2_000f)
        assertFalse(s.menuOpen)
        assertEquals(AmberPhase.Idle, s.phase)
    }

    @Test
    fun theChatScrollingLeavesAPressPastTheMenuAndTheScriptsAlone() {
        val held = chat()
        held.pressDown(100f, 340f)
        held.run(AmberPinState.MenuAtMs + 50f)
        held.chatScrolled()
        held.run(1_200f)
        assertEquals(AmberPhase.Flow, held.phase)
        val scripted = chat()
        scripted.pressDown(100f, 340f, scripted = true)
        scripted.run(200f)
        scripted.chatScrolled()
        scripted.run(1_500f)
        assertEquals(AmberPhase.Flow, scripted.phase)
    }
}
