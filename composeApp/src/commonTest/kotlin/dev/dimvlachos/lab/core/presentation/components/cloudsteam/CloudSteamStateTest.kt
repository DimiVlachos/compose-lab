package dev.dimvlachos.lab.core.presentation.components.cloudsteam

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CloudSteamStateTest {
    private val events = mutableListOf<CloudSteamEvent>()

    // The prototype's phone at 427 × 844 dp: the grid under the strip, the cloud in the bar.
    private fun library(reduced: Boolean = false, cloudY: Float = 66f): CloudSteamState {
        val s = CloudSteamState(Random(7))
        s.reducedMotion = reduced
        s.onEvent = { events += it }
        s.layout(427f, 844f, GridX, GridY, GridW, GridH, cloudX = 349f, cloudY = cloudY)
        return s
    }

    private fun CloudSteamState.run(seconds: Float, each: () -> Unit = {}) {
        var t = 0f
        while (t < seconds) {
            step(H)
            each()
            t += H
        }
    }

    private fun CloudSteamState.runUntil(phase: CloudPhase, seconds: Float = 30f) {
        var t = 0f
        while (this.phase != phase && t < seconds) {
            step(H)
            t += H
        }
        assertEquals(phase, this.phase)
    }

    private fun CloudSteamState.tap() {
        pressStart(10f, 10f)
        step(H)
        pressEnd()
    }

    @Test
    fun eachActionMovesThePhaseOnAndBackToTheStart() {
        val s = library()
        assertEquals(CloudPhase.Idle, s.phase)
        assertEquals(24, s.pending)
        s.cloudAction()
        assertEquals(CloudPhase.BackingUp, s.phase)
        s.runUntil(CloudPhase.BackedUp)
        assertEquals(0, s.pending)
        s.pillAction()
        assertEquals(CloudPhase.Freeing, s.phase)
        s.runUntil(CloudPhase.Empty)
        assertEquals(0, s.here)
        s.cloudAction()
        assertEquals(CloudPhase.Restoring, s.phase)
        s.runUntil(CloudPhase.Restored)
        assertEquals(24, s.here)
        s.pillAction()
        assertEquals(CloudPhase.Idle, s.phase)
        assertEquals(24, s.pending)
    }

    @Test
    fun thePillOffersTheNextActionAndIsGoneWhileSomethingRuns() {
        val s = library()
        assertEquals(PillModel(CloudPill.BackUp, ghost = false), s.pill)
        s.pillAction()
        assertNull(s.pill.label)
        s.runUntil(CloudPhase.BackedUp)
        assertEquals(PillModel(CloudPill.FreeUp, ghost = true), s.pill)
        s.pillAction()
        assertNull(s.pill.label)
        s.runUntil(CloudPhase.Empty)
        assertEquals(PillModel(CloudPill.Restore, ghost = false), s.pill)
        s.pillAction()
        assertNull(s.pill.label)
        s.runUntil(CloudPhase.Restored)
        assertEquals(PillModel(CloudPill.StartOver, ghost = true), s.pill)
    }

    @Test
    fun aPullOfMoreThan36DpOrAQuickTapActs() {
        val pulled = library()
        pulled.pressStart(0f, 0f)
        pulled.pressMove(1f, 40f)
        pulled.run(1f)
        assertTrue(pulled.pull > 20f, "${pulled.pull}")
        pulled.pressEnd()
        assertEquals(CloudPhase.BackingUp, pulled.phase)

        val tapped = library()
        tapped.pressStart(0f, 0f)
        tapped.pressMove(5f, 5f)
        tapped.run(.5f)
        tapped.pressEnd()
        assertEquals(CloudPhase.BackingUp, tapped.phase)
    }

    @Test
    fun aShortSlowSidewaysOrUpwardPullDoesNothing() {
        fun gesture(dx: Float, dy: Float, hold: Float): CloudPhase {
            val s = library()
            s.pressStart(0f, 0f)
            s.pressMove(dx, dy)
            s.run(hold)
            s.pressEnd()
            s.run(1f)
            assertTrue(s.pull < .5f, "${s.pull}")
            return s.phase
        }
        assertEquals(CloudPhase.Idle, gesture(0f, 30f, .2f))
        assertEquals(CloudPhase.Idle, gesture(0f, 8f, .7f))
        assertEquals(CloudPhase.Idle, gesture(-30f, -4f, .2f))
        assertEquals(CloudPhase.Idle, gesture(0f, -60f, .2f))
    }

    @Test
    fun theBackupStartsNearestTheCloud() {
        val s = library()
        s.backUp()
        val byOrder = s.cells.sortedBy { it.order }
        val dist = byOrder.map { hypot(it.x - s.cloudX, it.y - s.cloudY) }
        assertEquals(dist.sorted(), dist)
        s.run(1f)
        assertTrue(byOrder.first().warm > .5f)
        assertEquals(0f, byOrder.last().warm)
    }

    @Test
    fun everyWispHasFadedOutWhenItIsAbsorbed() {
        val s = library()
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        assertTrue(s.absorbed > 30, "${s.absorbed}")
        assertTrue(s.goneAlpha <= 1e-6f, "${s.goneAlpha}")
    }

    @Test
    fun everyWispHasFadedOutWhenItExpires() {
        // A cloud far above the screen: no wisp reaches it, every one runs out of time.
        val s = library(cloudY = -4000f)
        s.backUp()
        s.run(8f)
        assertTrue(s.expired > 30, "${s.expired}")
        assertTrue(s.goneAlpha <= 1e-6f, "${s.goneAlpha}")
    }

    @Test
    fun theTintEasesToItsFloorAndNeverJumpsUpOutsideABackup() {
        val s = library()
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        // The last wisps still arriving add to the tint, as steam should.
        s.run(6f)
        assertTrue(s.wisps.isEmpty())
        assertTrue(s.tint > .3f, "${s.tint}")
        var jump = 0f
        var last = s.tint
        val track = {
            jump = max(jump, s.tint - last)
            last = s.tint
        }
        s.freeUp()
        s.run(3f, track)
        s.restore()
        s.run(12f, track)
        assertEquals(CloudPhase.Restored, s.phase)
        s.run(4f, track)
        assertTrue(s.tint > .4f, "${s.tint}")
        assertTrue(jump < .01f, "the tint rose by $jump in one step")
    }

    @Test
    fun theLoopCanSleepOnceABackupHasSettled() {
        val s = library()
        assertTrue(s.settled)
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        s.run(12f)
        assertTrue(s.tint > .4f, "${s.tint}")
        assertTrue(s.settled, "still busy after the backup")
        s.tap()
        assertTrue(!s.settled)
        s.run(12f)
        assertTrue(s.settled, "still busy after a tap")
    }

    @Test
    fun theTintDriftEasesToAStopAndBackOnATap() {
        val s = library()
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        var lastSpeed = s.ambientSpeed
        var biggest = 0f
        val track = {
            biggest = max(biggest, abs(s.ambientSpeed - lastSpeed))
            lastSpeed = s.ambientSpeed
        }
        s.run(12f, track)
        assertEquals(0f, s.ambientSpeed)
        val stopped = s.ambientMs
        s.run(1f, track)
        assertEquals(stopped, s.ambientMs)
        s.pressStart(10f, 10f)
        s.step(H)
        track()
        s.pressEnd()
        s.run(.5f, track)
        assertTrue(s.ambientMs > stopped)
        assertTrue(biggest <= H / 1f + 1e-4f, "the drift's speed moved $biggest in one step")
    }

    @Test
    fun theTintBlobsKeepTheirPlacesAndFadeInAndOut() {
        val s = library()
        val seen = HashMap<Int, Float>()
        var added = 0
        var left = 0
        var worst = 0f
        val track = {
            val now = s.tints.associate { it.id to it.a }
            for ((id, a) in now) {
                val was = seen[id]
                if (was == null) {
                    added++
                    worst = max(worst, a)
                } else {
                    worst = max(worst, abs(a - was))
                }
            }
            for ((id, a) in seen) if (id !in now) {
                left++
                worst = max(worst, a * s.tint)
            }
            assertEquals(s.tints.map { it.id }.sorted(), s.tints.map { it.id })
            seen.clear()
            seen.putAll(now)
        }
        s.backUp()
        s.run(16f, track)
        assertEquals(CloudPhase.BackedUp, s.phase)
        assertTrue(added > CloudSteamState.MaxTints, "$added")
        assertTrue(left > 0, "$left")
        assertTrue(s.tints.count { !it.leaving } <= CloudSteamState.MaxTints)
        s.startOver()
        s.step(H)
        track()
        assertTrue(s.tints.isNotEmpty(), "Start over cut the tint")
        s.run(4f, track)
        assertEquals(0f, s.tint)
        assertTrue(s.tints.isEmpty())
        assertTrue(worst < .05f, "a blob's alpha moved $worst in one step")
    }

    @Test
    fun aTapWhenEverythingIsSafeSwellsTheCloudSmoothly() {
        val s = library()
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        s.run(4f)
        events.clear()
        var last = s.swell
        var biggest = 0f
        var peak = 0f
        s.tap()
        s.run(1f) {
            biggest = max(biggest, abs(s.swell - last))
            peak = max(peak, s.swell)
            last = s.swell
        }
        assertEquals(CloudPhase.BackedUp, s.phase)
        assertTrue(CloudSteamEvent.Say(CloudSay.AllSafe) in events, "$events")
        assertTrue(peak > .15f, "$peak")
        assertTrue(biggest < .06f, "the swell moved $biggest in one step")
    }

    @Test
    fun theStandingWaterFadesAcrossThePoolToPhotoSwitch() {
        val s = library()
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        s.freeUp()
        s.runUntil(CloudPhase.Empty)
        s.restore()
        val last = FloatArray(24) { s.waterAlpha(s.cells[it]) }
        var biggest = 0f
        var switched = 0
        val wasPool = BooleanArray(24) { s.cells[it].mode == CellMode.Pool }
        s.run(14f) {
            for (c in s.cells) {
                val a = s.waterAlpha(c)
                biggest = max(biggest, abs(a - last[c.index]))
                last[c.index] = a
                if (wasPool[c.index] && c.mode == CellMode.Photo) switched++
                wasPool[c.index] = c.mode == CellMode.Pool
            }
        }
        assertEquals(24, switched)
        assertTrue(biggest < .01f, "the water's darkening moved $biggest in one step")
    }

    @Test
    fun aResizeMidRainKeepsEveryDropAndPuddleOnItsOwnPhoto() {
        val s = library()
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        s.freeUp()
        s.runUntil(CloudPhase.Empty)
        s.restore()
        s.run(2.5f)
        assertTrue(s.drops.size > 3, "${s.drops.size}")
        s.layout(387f, 844f, GridX, GridY, GridW - 40f, GridH, cloudX = 309f, cloudY = 66f)
        s.step(H)
        for (d in s.drops) {
            val c = s.cells[d.cell]
            assertTrue(d.x >= c.x - 3f && d.x <= c.x + s.cellSize + 3f, "${d.x} vs ${c.x}")
        }
        for (c in s.cells) for (p in c.puddles) {
            assertTrue(p.x in 0f..1f && p.y in 0f..1f, "${p.x}, ${p.y}")
        }
        s.runUntil(CloudPhase.Restored)
    }

    @Test
    fun reducedMotionBacksUpAndRestoresAtOnceAndCrossfadesTheTiles() {
        val s = library(reduced = true)
        s.backUp()
        assertEquals(CloudPhase.BackedUp, s.phase)
        s.run(2f)
        assertTrue(s.wisps.isEmpty())
        s.freeUp()
        s.run(.3f)
        assertTrue(s.cells.any { it.vis in .01f..0.99f }, "${s.cells.map { it.vis }}")
        s.runUntil(CloudPhase.Empty)
        s.restore()
        assertEquals(CloudPhase.Restored, s.phase)
        assertTrue(s.cells.all { it.vis == 0f })
        s.run(.3f)
        assertTrue(s.cells.all { it.vis in .3f..0.7f }, "${s.cells.map { it.vis }}")
        s.run(1f)
        assertTrue(s.cells.all { it.vis == 1f })
        assertTrue(s.drops.isEmpty())
        assertTrue(s.splashes.isEmpty() && s.rings.isEmpty())
    }

    @Test
    fun theStripSaysWhereThePhotosAre() {
        val s = library()
        fun strip() = Text.title(s) to Text.sub(s)
        assertEquals("24 photos only on this phone" to "Tap the cloud, or pull it down", strip())
        assertEquals("Back up 24 photos", Text.cloudLabel(s))
        s.backUp()
        assertEquals("Backing up… 0 of 24" to "Keep the app open", strip())
        assertEquals("Backing up", Text.cloudLabel(s))
        s.runUntil(CloudPhase.BackedUp)
        assertEquals("All 24 backed up" to "Safe in Keepsake Cloud", strip())
        assertEquals("All photos backed up", Text.cloudLabel(s))
        s.freeUp()
        assertEquals("Freeing up space…" to "Your photos stay in the cloud", strip())
        assertEquals("Freeing up space", Text.cloudLabel(s))
        s.runUntil(CloudPhase.Empty)
        assertEquals("24 photos in the cloud" to "86 MB freed · tap the cloud", strip())
        assertEquals("Restore 24 photos", Text.cloudLabel(s))
        s.restore()
        assertEquals("Restoring… 0 of 24" to "Raining them back", strip())
        assertEquals("Restoring", Text.cloudLabel(s))
        s.runUntil(CloudPhase.Restored)
        assertEquals("All 24 here and backed up" to "On this phone and in the cloud", strip())
        assertEquals("All photos backed up", Text.cloudLabel(s))
    }

    @Test
    fun theCountBadgeShrinksIntoTheCheckAsTheLastPhotoIsSafeThenGrowsBack() {
        val s = library()
        assertEquals(1f, s.badgeA)
        assertEquals(0f, s.checkA)
        s.backUp()
        var safeAt = -1
        var badgeFrom = -1
        var checkFrom = -1
        var together = false
        var steps = 0
        s.run(16f) {
            steps++
            if (safeAt < 0 && s.pending == 0) safeAt = steps
            if (badgeFrom < 0 && s.badgeA < 1f) badgeFrom = steps
            if (checkFrom < 0 && s.checkA > 0f) checkFrom = steps
            if (s.badgeA in .05f..0.95f && s.checkA in .05f..0.95f) together = true
        }
        assertEquals(CloudPhase.BackedUp, s.phase)
        assertEquals(0f, s.badgeA)
        assertEquals(1f, s.checkA)
        assertEquals(1, s.badgeN)
        assertTrue(badgeFrom - safeAt in 0..1, "the badge left ${badgeFrom - safeAt} steps late")
        assertEquals(badgeFrom, checkFrom)
        assertTrue(together, "the badge and the check never moved together")
        s.startOver()
        s.step(H)
        assertTrue(s.badgeA < .5f)
        s.run(1f)
        assertEquals(1f, s.badgeA)
        assertEquals(0f, s.checkA)
        assertEquals(24, s.badgeN)
    }

    @Test
    fun theBackupAndRestoreAreAnnounced() {
        val s = library()
        s.backUp()
        s.runUntil(CloudPhase.BackedUp)
        s.freeUp()
        s.runUntil(CloudPhase.Empty)
        s.restore()
        s.runUntil(CloudPhase.Restored)
        s.startOver()
        val said = events.filterIsInstance<CloudSteamEvent.Say>().map { it.what }
        assertEquals(
            listOf(
                CloudSay.BackingUp,
                CloudSay.BackedUp,
                CloudSay.Freed,
                CloudSay.Restoring,
                CloudSay.Restored,
                CloudSay.StartedOver,
            ),
            said,
        )
        assertEquals(24, events.count { it is CloudSteamEvent.Safe })
        assertTrue(events.any { it is CloudSteamEvent.Drip })
    }

    private companion object {
        const val H = 1f / 60f
        const val GridX = 14f
        const val GridY = 190f
        const val GridW = 399f
        const val GridH = 580f

        val Text =
            CloudSteamText(
                idleTitle = "24 photos only on this phone",
                idleSub = "Tap the cloud, or pull it down",
                backingTitle = "Backing up… %1\$d of 24",
                backingSub = "Keep the app open",
                backedTitle = "All 24 backed up",
                backedSub = "Safe in Keepsake Cloud",
                freeingTitle = "Freeing up space…",
                freeingSub = "Your photos stay in the cloud",
                emptyTitle = "24 photos in the cloud",
                emptySub = "86 MB freed · tap the cloud",
                restoringTitle = "Restoring… %1\$d of 24",
                restoringSub = "Raining them back",
                restoredTitle = "All 24 here and backed up",
                restoredSub = "On this phone and in the cloud",
                cloudIdle = "Back up 24 photos",
                cloudBacking = "Backing up",
                cloudSafe = "All photos backed up",
                cloudFreeing = "Freeing up space",
                cloudEmpty = "Restore 24 photos",
                cloudRestoring = "Restoring",
            )
    }
}
