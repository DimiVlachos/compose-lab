package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.runtime.snapshots.Snapshot
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import java.lang.ref.Reference
import java.lang.ref.WeakReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi

private const val Frame = 1f / 60f

// What nothing holds any longer, which only a JVM test can ask the collector.
class PufferLettingGoTest {
    init {
        registerComposeGraphics()
    }

    private val held = Held()
    private val jacket =
        PufferJacket(held) { maps, scope -> PufferTouched(maps, scope, nanos = { 0L }) }
    private val state = PufferPlayerState()

    private fun fit(dark: Boolean, width: Float = 320f, height: Float = 480f) {
        val pattern = jacket.fit(width, height, 1f, dark, state.song, state.volume)
        repeat(40) {
            held.runAll()
            state.advance(Frame, pattern)
            jacket.advance(Frame, state)
            Snapshot.sendApplyNotifications()
        }
        assertEquals(dark, jacket.shown?.dark)
    }

    private fun pictures(set: PufferSet? = jacket.shown): Map<String, WeakReference<*>> {
        val lit = assertNotNull(set?.lit)
        val all = HashMap<String, WeakReference<*>>()
        for (level in 0 until PufferLevel.Count) {
            for (song in 0 until Songs) {
                lit[level, song]?.let { all["$level of $song"] = WeakReference(it.image) }
            }
        }
        all["painter"] = WeakReference(lit.painter)
        return all
    }

    private fun assertGone(all: Map<String, WeakReference<*>>) {
        repeat(100) {
            System.gc()
            if (all.values.all { it.get() == null }) return
            Thread.sleep(10)
        }
        assertEquals(emptySet(), all.filterValues { it.get() != null }.keys)
    }

    @Test
    fun theOldThemeIsLetGoOnceTheNewOneIsShown() {
        fit(dark = false)
        val light = pictures()
        fit(dark = true)
        assertGone(light)
        val dark = pictures()
        fit(dark = false)
        assertGone(dark)
        jacket.close()
    }

    @Test
    fun onLeavingEverythingIsLetGo() {
        fit(dark = false)
        val all = pictures() + worn()
        jacket.close()
        Snapshot.sendApplyNotifications()
        assertGone(all)
    }

    // A state may hold on to the set it had, so the test does too.
    @Test
    fun aNewSizeLetsGoOfTheOldPicturesMapsAndTiles() {
        fit(dark = false)
        val kept = jacket.shown
        val old = pictures() + worn()
        fit(dark = false, width = 480f, height = 320f)
        assertGone(old)
        Reference.reachabilityFence(kept)
        jacket.close()
    }

    @Test
    fun aNewSizeDuringAThemeChangeLetsGoOfBothSets() {
        fit(dark = false)
        jacket.fit(320f, 480f, 1f, true, state.song, state.volume)
        held.runUntil { jacket.wanted?.lit != null }
        val kept = listOf(jacket.shown, jacket.wanted)
        val old =
            pictures().mapKeys { "shown ${it.key}" } +
                pictures(jacket.wanted).mapKeys { "wanted ${it.key}" } +
                worn()
        jacket.fit(480f, 320f, 1f, true, state.song, state.volume)
        held.runAll()
        assertGone(old)
        Reference.reachabilityFence(kept)
        jacket.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun worn(): Map<String, WeakReference<*>> {
        val cut = assertNotNull(jacket.shown?.cut)
        return mapOf(
            "cut" to WeakReference(cut),
            "maps" to WeakReference(cut.maps.getCompleted()),
            "touched" to WeakReference(cut.touched),
            "strip" to WeakReference(cut.touched?.strips?.first()),
        )
    }
}
