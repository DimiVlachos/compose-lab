package dev.dimvlachos.lab.catalog

import dev.dimvlachos.lab.amberpindemo.AmberPinDemos
import dev.dimvlachos.lab.bedsheetdemo.BedsheetDemos
import dev.dimvlachos.lab.birdcagedemo.BirdcageDemos
import dev.dimvlachos.lab.bookdemo.BookDemos
import dev.dimvlachos.lab.bookshelfdemo.BookshelfDemos
import dev.dimvlachos.lab.buttermeltdemo.ButterMeltDemos
import dev.dimvlachos.lab.cardfiledemo.CardFileDemos
import dev.dimvlachos.lab.charcoalrubbingdemo.CharcoalRubbingDemos
import dev.dimvlachos.lab.cloudsteamdemo.CloudSteamDemos
import dev.dimvlachos.lab.coinsorterdemo.CoinSorterDemos
import dev.dimvlachos.lab.coldbreathdemo.ColdBreathDemos
import dev.dimvlachos.lab.core.demo.Demo
import dev.dimvlachos.lab.crtpipdemo.CrtPipDemos
import dev.dimvlachos.lab.crystalballdemo.CrystalBallDemos
import dev.dimvlachos.lab.decoderringdemo.DecoderRingDemos
import dev.dimvlachos.lab.fishingdemo.FishingDemos
import dev.dimvlachos.lab.fogdemo.FogDemos
import dev.dimvlachos.lab.frenchpressdemo.FrenchPressDemos
import dev.dimvlachos.lab.fridgedoordemo.FridgeDoorDemos
import dev.dimvlachos.lab.frostcarddemo.FrostCardDemos
import dev.dimvlachos.lab.gallerydemo.GalleryDemos
import dev.dimvlachos.lab.geodedemo.GeodeDemos
import dev.dimvlachos.lab.graveundodemo.GraveUndoDemos
import dev.dimvlachos.lab.jackolanterndemo.JackOLanternDemos
import dev.dimvlachos.lab.keyhookdemo.KeyHookDemos
import dev.dimvlachos.lab.knittedwooldemo.KnittedWoolDemos
import dev.dimvlachos.lab.leafveinsdemo.LeafVeinsDemos
import dev.dimvlachos.lab.locketdemo.LocketDemos
import dev.dimvlachos.lab.magnetdemo.MagnetDemos
import dev.dimvlachos.lab.mailboxdemo.MailboxDemos
import dev.dimvlachos.lab.marblecropdemo.MarbleCropDemos
import dev.dimvlachos.lab.movingstripesdemo.MovingStripesDemos
import dev.dimvlachos.lab.navbardemo.NavBarDemos
import dev.dimvlachos.lab.padlockdemo.PadlockDemos
import dev.dimvlachos.lab.paintrollerdemo.PaintRollerDemos
import dev.dimvlachos.lab.paperbagdemo.PaperBagDemos
import dev.dimvlachos.lab.paperfandemo.PaperFanDemos
import dev.dimvlachos.lab.pencilcupdemo.PencilCupDemos
import dev.dimvlachos.lab.peppersghostdemo.PeppersGhostDemos
import dev.dimvlachos.lab.photocopierdemo.PhotocopierDemos
import dev.dimvlachos.lab.pianorolldemo.PianoRollDemos
import dev.dimvlachos.lab.pigeonholedemo.PigeonholeDemos
import dev.dimvlachos.lab.pinholeroomdemo.PinholeRoomDemos
import dev.dimvlachos.lab.planedemo.PlaneDemos
import dev.dimvlachos.lab.popupdemo.PopUpDemos
import dev.dimvlachos.lab.puffernylondemo.PufferNylonDemos
import dev.dimvlachos.lab.pullcorddemo.PullCordDemos
import dev.dimvlachos.lab.punchedcalendardemo.PunchedCalendarDemos
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.demo_fog
import dev.dimvlachos.lab.resources.demo_fog_description
import dev.dimvlachos.lab.resources.ic_demo_fog
import dev.dimvlachos.lab.ribbedglassdemo.RibbedGlassDemos
import dev.dimvlachos.lab.rubberbanddemo.RubberBandDemos
import dev.dimvlachos.lab.sandmandalademo.SandMandalaDemos
import dev.dimvlachos.lab.secretmirrordemo.SecretMirrorDemos
import dev.dimvlachos.lab.shadowsculpturedemo.ShadowSculptureDemos
import dev.dimvlachos.lab.shipinbottledemo.ShipBottleDemos
import dev.dimvlachos.lab.singingglassesdemo.SingingGlassesDemos
import dev.dimvlachos.lab.sinkplugdemo.SinkPlugDemos
import dev.dimvlachos.lab.smokedemo.SmokeDemos
import dev.dimvlachos.lab.snowfootprintsdemo.SnowFootprintsDemos
import dev.dimvlachos.lab.snowglobedemo.SnowGlobeDemos
import dev.dimvlachos.lab.soapdropdemo.SoapDropDemos
import dev.dimvlachos.lab.spiderdemo.SpiderDemos
import dev.dimvlachos.lab.stereocarddemo.StereoCardDemos
import dev.dimvlachos.lab.stickersdemo.StickerDemos
import dev.dimvlachos.lab.stickynotedemo.StickyNoteDemos
import dev.dimvlachos.lab.sunprintdemo.SunPrintDemos
import dev.dimvlachos.lab.teasteepdemo.TeaSteepDemos
import dev.dimvlachos.lab.treeringdemo.TreeRingDemos
import dev.dimvlachos.lab.typewriterdemo.TypewriterDemos
import dev.dimvlachos.lab.underdrawingdemo.UnderDrawingDemos
import dev.dimvlachos.lab.vanishingglassdemo.VanishingGlassDemos
import dev.dimvlachos.lab.waterglassdemo.WaterGlassDemos
import dev.dimvlachos.lab.watermarkdemo.WatermarkDemos
import dev.dimvlachos.lab.zipperdemo.ZipperDemos

internal object Catalog {
    // The finished demo of each component, each one a clip; the fogged mirror in two versions.
    val entries: List<CatalogEntry> =
        (NavBarDemos.all + GalleryDemos.all).map { CatalogEntry.Single(it) } +
            CatalogEntry.Group(
                id = "fog.mirror",
                title = Res.string.demo_fog,
                description = Res.string.demo_fog_description,
                icon = Res.drawable.ic_demo_fog,
                demos = FogDemos.all,
            ) +
            (BookDemos.all +
                    PlaneDemos.all +
                    PullCordDemos.all +
                    MagnetDemos.all +
                    FishingDemos.all +
                    PopUpDemos.all +
                    TypewriterDemos.all +
                    SmokeDemos.all +
                    SnowGlobeDemos.all +
                    CardFileDemos.all +
                    BookshelfDemos.all +
                    PaperBagDemos.all +
                    StickerDemos.all +
                    MailboxDemos.all +
                    PadlockDemos.all +
                    PencilCupDemos.all +
                    LocketDemos.all +
                    BirdcageDemos.all +
                    ZipperDemos.all +
                    KeyHookDemos.all +
                    PaperFanDemos.all +
                    StickyNoteDemos.all +
                    PaintRollerDemos.all +
                    FrenchPressDemos.all +
                    PhotocopierDemos.all +
                    PigeonholeDemos.all +
                    CrtPipDemos.all +
                    RubberBandDemos.all +
                    CoinSorterDemos.all +
                    DecoderRingDemos.all +
                    SpiderDemos.all +
                    GraveUndoDemos.all +
                    JackOLanternDemos.all +
                    SandMandalaDemos.all +
                    FrostCardDemos.all +
                    UnderDrawingDemos.all +
                    CloudSteamDemos.all +
                    WatermarkDemos.all +
                    MarbleCropDemos.all +
                    ShipBottleDemos.all +
                    AmberPinDemos.all +
                    CrystalBallDemos.all +
                    ShadowSculptureDemos.all +
                    TreeRingDemos.all +
                    MovingStripesDemos.all +
                    StereoCardDemos.all +
                    SecretMirrorDemos.all +
                    CharcoalRubbingDemos.all +
                    PinholeRoomDemos.all +
                    SingingGlassesDemos.all +
                    SnowFootprintsDemos.all +
                    PianoRollDemos.all +
                    VanishingGlassDemos.all +
                    ColdBreathDemos.all +
                    LeafVeinsDemos.all +
                    PeppersGhostDemos.all +
                    SunPrintDemos.all +
                    PunchedCalendarDemos.all +
                    GeodeDemos.all +
                    RibbedGlassDemos.all +
                    KnittedWoolDemos.all +
                    SinkPlugDemos.all +
                    FridgeDoorDemos.all +
                    WaterGlassDemos.all +
                    BedsheetDemos.all +
                    ButterMeltDemos.all +
                    TeaSteepDemos.all +
                    SoapDropDemos.all +
                    PufferNylonDemos.all)
                .map {
                    CatalogEntry.Single(it)
                }

    /** Every demo, in or out of a folder: what an id finds, and what a recording plays. */
    val demos: List<Demo> = entries.flatMap {
        when (it) {
            is CatalogEntry.Single -> listOf(it.demo)
            is CatalogEntry.Group -> it.demos
        }
    }

    fun find(id: String?): Demo? = demos.firstOrNull { it.id == id }
}
