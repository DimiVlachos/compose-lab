@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.catalog

import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_amberpin
import dev.dimvlachos.lab.resources.demo_bedsheet
import dev.dimvlachos.lab.resources.demo_birdcage
import dev.dimvlachos.lab.resources.demo_book_turn
import dev.dimvlachos.lab.resources.demo_bookshelf
import dev.dimvlachos.lab.resources.demo_buttermelt
import dev.dimvlachos.lab.resources.demo_cardfile
import dev.dimvlachos.lab.resources.demo_charcoalrubbing
import dev.dimvlachos.lab.resources.demo_cloudsteam
import dev.dimvlachos.lab.resources.demo_coinsorter
import dev.dimvlachos.lab.resources.demo_coldbreath
import dev.dimvlachos.lab.resources.demo_crtpip
import dev.dimvlachos.lab.resources.demo_crystalball
import dev.dimvlachos.lab.resources.demo_decoderring
import dev.dimvlachos.lab.resources.demo_fishing
import dev.dimvlachos.lab.resources.demo_fog
import dev.dimvlachos.lab.resources.demo_fog_bathroom
import dev.dimvlachos.lab.resources.demo_fog_reflection
import dev.dimvlachos.lab.resources.demo_frenchpress
import dev.dimvlachos.lab.resources.demo_fridgedoor
import dev.dimvlachos.lab.resources.demo_frostcard
import dev.dimvlachos.lab.resources.demo_geode
import dev.dimvlachos.lab.resources.demo_graveundo
import dev.dimvlachos.lab.resources.demo_jackolantern
import dev.dimvlachos.lab.resources.demo_keyhook
import dev.dimvlachos.lab.resources.demo_knittedwool
import dev.dimvlachos.lab.resources.demo_leafveins
import dev.dimvlachos.lab.resources.demo_locket
import dev.dimvlachos.lab.resources.demo_magnet_filter
import dev.dimvlachos.lab.resources.demo_mailbox
import dev.dimvlachos.lab.resources.demo_marblecrop
import dev.dimvlachos.lab.resources.demo_morph_app
import dev.dimvlachos.lab.resources.demo_movingstripes
import dev.dimvlachos.lab.resources.demo_navbar
import dev.dimvlachos.lab.resources.demo_padlock
import dev.dimvlachos.lab.resources.demo_paintroller
import dev.dimvlachos.lab.resources.demo_paper_plane
import dev.dimvlachos.lab.resources.demo_paperbag
import dev.dimvlachos.lab.resources.demo_paperfan
import dev.dimvlachos.lab.resources.demo_pencilcup
import dev.dimvlachos.lab.resources.demo_peppersghost
import dev.dimvlachos.lab.resources.demo_photocopier
import dev.dimvlachos.lab.resources.demo_pianoroll
import dev.dimvlachos.lab.resources.demo_pigeonhole
import dev.dimvlachos.lab.resources.demo_pinholeroom
import dev.dimvlachos.lab.resources.demo_popup
import dev.dimvlachos.lab.resources.demo_puffernylon
import dev.dimvlachos.lab.resources.demo_pull_cord
import dev.dimvlachos.lab.resources.demo_punchedcalendar
import dev.dimvlachos.lab.resources.demo_ribbedglass
import dev.dimvlachos.lab.resources.demo_rubberband
import dev.dimvlachos.lab.resources.demo_sandmandala
import dev.dimvlachos.lab.resources.demo_secretmirror
import dev.dimvlachos.lab.resources.demo_shadowsculpture
import dev.dimvlachos.lab.resources.demo_shipinbottle
import dev.dimvlachos.lab.resources.demo_singingglasses
import dev.dimvlachos.lab.resources.demo_sinkplug
import dev.dimvlachos.lab.resources.demo_smoke
import dev.dimvlachos.lab.resources.demo_snowfootprints
import dev.dimvlachos.lab.resources.demo_snowglobe
import dev.dimvlachos.lab.resources.demo_soapdrop
import dev.dimvlachos.lab.resources.demo_spider
import dev.dimvlachos.lab.resources.demo_stereocard
import dev.dimvlachos.lab.resources.demo_stickers
import dev.dimvlachos.lab.resources.demo_stickynote
import dev.dimvlachos.lab.resources.demo_sunprint
import dev.dimvlachos.lab.resources.demo_teasteep
import dev.dimvlachos.lab.resources.demo_treering
import dev.dimvlachos.lab.resources.demo_typewriter
import dev.dimvlachos.lab.resources.demo_underdrawing
import dev.dimvlachos.lab.resources.demo_vanishingglass
import dev.dimvlachos.lab.resources.demo_waterglass
import dev.dimvlachos.lab.resources.demo_watermark
import dev.dimvlachos.lab.resources.demo_zipper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.getString

class CatalogTest {
    @Test
    fun keepsTheFinishedDemoOfEachComponent() {
        assertEquals(
            listOf(
                "navbar.all",
                "morph.app",
                "fog.mirror.bathroom",
                "fog.mirror.camera",
                "book.turn",
                "chat.plane",
                "lamp.cord",
                "magnet.filter",
                "feed.fishing",
                "tour.popup",
                "typewriter.composer",
                "smoke.delete",
                "snowglobe.weather",
                "cardfile.contacts",
                "bookshelf.reading",
                "paperbag.cart",
                "stickers.rating",
                "mailbox.badge",
                "padlock.password",
                "pencilcup.fab",
                "locket.avatar",
                "birdcage.mute",
                "zipper.scrollbar",
                "keyhook.signout",
                "paperfan.faq",
                "stickynote.swipe",
                "paintroller.accent",
                "frenchpress.summary",
                "photocopier.duplicate",
                "pigeonhole.move",
                "crtpip.minimize",
                "rubberband.unsend",
                "coinsorter.sort",
                "decoderring.translate",
                "spider.refresh",
                "graveundo.undo",
                "jackolantern.theme",
                "sandmandala.history",
                "frostcard.freeze",
                "underdrawing.feed",
                "cloudsteam.backup",
                "watermark.info",
                "marblecrop.crop",
                "shipinbottle.offline",
                "amberpin.pin",
                "crystalball.search",
                "shadowsculpture.launch",
                "treering.jump",
                "movingstripes.preview",
                "stereocard.merge",
                "secretmirror.reveal",
                "charcoalrubbing.copy",
                "pinholeroom.camera",
                "singingglasses.equalizer",
                "snowfootprints.share",
                "pianoroll.listen",
                "vanishingglass.erase",
                "coldbreath.captions",
                "leafveins.outline",
                "peppersghost.room",
                "sunprint.share",
                "punchedcalendar.repeat",
                "geode.album",
                "ribbedglass.bars",
                "knittedwool.controls",
                "sinkplug.clear",
                "fridgedoor.menu",
                "waterglass.swap",
                "bedsheet.reserve",
                "buttermelt.undo",
                "teasteep.warmth",
                "soapdrop.controls",
                "puffernylon.player",
            ),
            Catalog.demos.map { it.id },
        )
        assertEquals(
            listOf(
                Res.string.demo_navbar,
                Res.string.demo_morph_app,
                Res.string.demo_fog_bathroom,
                Res.string.demo_fog_reflection,
                Res.string.demo_book_turn,
                Res.string.demo_paper_plane,
                Res.string.demo_pull_cord,
                Res.string.demo_magnet_filter,
                Res.string.demo_fishing,
                Res.string.demo_popup,
                Res.string.demo_typewriter,
                Res.string.demo_smoke,
                Res.string.demo_snowglobe,
                Res.string.demo_cardfile,
                Res.string.demo_bookshelf,
                Res.string.demo_paperbag,
                Res.string.demo_stickers,
                Res.string.demo_mailbox,
                Res.string.demo_padlock,
                Res.string.demo_pencilcup,
                Res.string.demo_locket,
                Res.string.demo_birdcage,
                Res.string.demo_zipper,
                Res.string.demo_keyhook,
                Res.string.demo_paperfan,
                Res.string.demo_stickynote,
                Res.string.demo_paintroller,
                Res.string.demo_frenchpress,
                Res.string.demo_photocopier,
                Res.string.demo_pigeonhole,
                Res.string.demo_crtpip,
                Res.string.demo_rubberband,
                Res.string.demo_coinsorter,
                Res.string.demo_decoderring,
                Res.string.demo_spider,
                Res.string.demo_graveundo,
                Res.string.demo_jackolantern,
                Res.string.demo_sandmandala,
                Res.string.demo_frostcard,
                Res.string.demo_underdrawing,
                Res.string.demo_cloudsteam,
                Res.string.demo_watermark,
                Res.string.demo_marblecrop,
                Res.string.demo_shipinbottle,
                Res.string.demo_amberpin,
                Res.string.demo_crystalball,
                Res.string.demo_shadowsculpture,
                Res.string.demo_treering,
                Res.string.demo_movingstripes,
                Res.string.demo_stereocard,
                Res.string.demo_secretmirror,
                Res.string.demo_charcoalrubbing,
                Res.string.demo_pinholeroom,
                Res.string.demo_singingglasses,
                Res.string.demo_snowfootprints,
                Res.string.demo_pianoroll,
                Res.string.demo_vanishingglass,
                Res.string.demo_coldbreath,
                Res.string.demo_leafveins,
                Res.string.demo_peppersghost,
                Res.string.demo_sunprint,
                Res.string.demo_punchedcalendar,
                Res.string.demo_geode,
                Res.string.demo_ribbedglass,
                Res.string.demo_knittedwool,
                Res.string.demo_sinkplug,
                Res.string.demo_fridgedoor,
                Res.string.demo_waterglass,
                Res.string.demo_bedsheet,
                Res.string.demo_buttermelt,
                Res.string.demo_teasteep,
                Res.string.demo_soapdrop,
                Res.string.demo_puffernylon,
            ),
            Catalog.demos.map { it.title },
        )
    }

    @Test
    fun unknownOrMissingIdsFindNothing() {
        assertNull(Catalog.find(null))
        assertNull(Catalog.find("navbar.nope"))
    }

    @Test
    fun everyScriptFitsInAShortClipAndTheRecorder() {
        // The recorder plays a script twice after a 1.5 s pre-roll, and waits 120 s in all for the
        // app to start and finish. 40 s leaves room for a demo that shows every way in and out,
        // even
        // one that has to wait out a timeout (the grave undo's hand sinks after 6.5 s).
        for (demo in Catalog.demos) {
            assertTrue(
                demo.script.nominalDuration <= 40.seconds,
                "${demo.id} runs ${demo.script.nominalDuration}",
            )
        }
    }

    @Test
    fun everyScriptEndsWhereItStartedSoTheClipLoops() = runTest {
        for (demo in Catalog.demos) {
            val controller = FakeController { testScheduler.currentTime }
            demo.script.play(controller)
            assertEquals(0, controller.selectedIndex, "${demo.id} must end on the first tab")
            assertEquals(0f, controller.netScroll, "${demo.id} must scroll back to the top")
            assertEquals(0, controller.messagesOut, "${demo.id} must take back what it sent")
            assertFalse(controller.lampLit, "${demo.id} must switch the lamp back off")
            assertTrue(controller.magnetsOut.isEmpty(), "${demo.id} must put every magnet back")
            assertNull(controller.fannedOut, "${demo.id} must fold any fanned-out photos")
            assertNull(controller.openedPhoto, "${demo.id} must close any opened photo")
        }
    }

    @Test
    fun everyScriptedWipeStaysOnTheStage() = runTest {
        for (demo in Catalog.demos) {
            val controller = FakeController { testScheduler.currentTime }
            demo.script.play(controller)
            for (point in controller.wipes.flatten() + controller.magnetPaths.flatten()) {
                assertTrue(point.x in 0f..1f && point.y in 0f..1f, "${demo.id} wipes off at $point")
            }
        }
    }

    @Test
    fun theFoggedMirrorIsAFolderOfItsTwoVersions() {
        val group = Catalog.entries.filterIsInstance<CatalogEntry.Group>().single()
        assertEquals("fog.mirror", group.id)
        assertEquals(Res.string.demo_fog, group.title)
        assertEquals(listOf("fog.mirror.bathroom", "fog.mirror.camera"), group.demos.map { it.id })
        assertEquals(
            listOf(
                "navbar.all",
                "morph.app",
                "book.turn",
                "chat.plane",
                "lamp.cord",
                "magnet.filter",
                "feed.fishing",
                "tour.popup",
                "typewriter.composer",
                "smoke.delete",
                "snowglobe.weather",
                "cardfile.contacts",
                "bookshelf.reading",
                "paperbag.cart",
                "stickers.rating",
                "mailbox.badge",
                "padlock.password",
                "pencilcup.fab",
                "locket.avatar",
                "birdcage.mute",
                "zipper.scrollbar",
                "keyhook.signout",
                "paperfan.faq",
                "stickynote.swipe",
                "paintroller.accent",
                "frenchpress.summary",
                "photocopier.duplicate",
                "pigeonhole.move",
                "crtpip.minimize",
                "rubberband.unsend",
                "coinsorter.sort",
                "decoderring.translate",
                "spider.refresh",
                "graveundo.undo",
                "jackolantern.theme",
                "sandmandala.history",
                "frostcard.freeze",
                "underdrawing.feed",
                "cloudsteam.backup",
                "watermark.info",
                "marblecrop.crop",
                "shipinbottle.offline",
                "amberpin.pin",
                "crystalball.search",
                "shadowsculpture.launch",
                "treering.jump",
                "movingstripes.preview",
                "stereocard.merge",
                "secretmirror.reveal",
                "charcoalrubbing.copy",
                "pinholeroom.camera",
                "singingglasses.equalizer",
                "snowfootprints.share",
                "pianoroll.listen",
                "vanishingglass.erase",
                "coldbreath.captions",
                "leafveins.outline",
                "peppersghost.room",
                "sunprint.share",
                "punchedcalendar.repeat",
                "geode.album",
                "ribbedglass.bars",
                "knittedwool.controls",
                "sinkplug.clear",
                "fridgedoor.menu",
                "waterglass.swap",
                "bedsheet.reserve",
                "buttermelt.undo",
                "teasteep.warmth",
                "soapdrop.controls",
                "puffernylon.player",
            ),
            Catalog.entries.filterIsInstance<CatalogEntry.Single>().map { it.demo.id },
        )
    }

    @Test
    fun everyTagIsUsedAndEveryDemoHasOne() {
        for (demo in Catalog.demos) assertTrue(demo.tags.isNotEmpty(), "${demo.id} has no tags")
        val used = Catalog.demos.flatMap { it.tags }.toSet()
        assertEquals(DemoTag.entries.toSet(), used, "a tag no demo uses")
    }

    @Test
    fun eachCardSaysSomethingOfItsOwn() = runTest {
        val descriptions =
            (Catalog.demos.map { it.description } +
                    Catalog.entries.filterIsInstance<CatalogEntry.Group>().map { it.description })
                .map { getString(it) }
        assertTrue(descriptions.all { it.isNotBlank() })
        assertEquals(descriptions.size, descriptions.toSet().size, "two cards share a description")
    }

    @Test
    fun aFoldersTagsAreItsVersionsTags() {
        val group = Catalog.entries.filterIsInstance<CatalogEntry.Group>().single()
        assertEquals(group.demos.flatMap { it.tags }.toSet(), group.tags)
    }
}
