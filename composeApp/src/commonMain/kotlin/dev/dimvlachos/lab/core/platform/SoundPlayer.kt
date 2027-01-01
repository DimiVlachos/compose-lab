package dev.dimvlachos.lab.core.platform

import androidx.compose.runtime.Composable

/**
 * The short clips the demos play, synthesized by `scripts/synth-sounds.py` into
 * `composeResources/files/sounds/`.
 */
internal enum class Sound(val file: String) {
    Strike1("strike_1"),
    Strike2("strike_2"),
    Strike3("strike_3"),
    Bell("bell"),
    CarriageReturn("carriage_return"),
    RatchetTick("ratchet_tick"),
    SheetRelease("sheet_release"),
    Tape("tape"),
    BurnLoop("burn_loop"),
    MistWhoosh("mist_whoosh"),
    Inhale("inhale"),
    GlobeSwish("globe_swish"),
    MusicBoxPhrase("music_box_phrase"),
    CardTick("card_tick"),
    BookSlide("book_slide"),
    BookOpen("book_open"),
    RingTick("ring_tick"),
    PageTurn("page_turn"),
    PageLand("page_land"),
    BagDrop("bag_drop"),
    BagLift("bag_lift"),
    BagTip("bag_tip"),
    StickerPeel("sticker_peel"),
    StickerPress("sticker_press"),
    StickerSettle("sticker_settle"),
    TinTunk("tin_tunk"),
    FlagTwang("flag_twang"),
    DoorCreak("door_creak"),
    EnvelopeSlip("envelope_slip"),
    MailTick("mail_tick"),
    PadlockClunk("padlock_clunk"),
    PadlockPop("padlock_pop"),
    PadlockRattle("padlock_rattle"),
    PadlockSwing("padlock_swing"),
    PencilClink("pencil_clink"),
    PencilLift("pencil_lift"),
    PencilPick("pencil_pick"),
    LocketOpen("locket_open"),
    LocketSnap("locket_snap"),
    LocketPlace("locket_place"),
    LocketLift("locket_lift"),
    LocketBack("locket_back"),
    LocketChain("locket_chain"),
    BirdcageChirp("birdcage_chirp"),
    BirdcageSettle("birdcage_settle"),
    BirdcageLift("birdcage_lift"),
    BirdcageRustle("birdcage_rustle"),
    BirdcageSwish("birdcage_swish"),
    ZipClack("zip_clack"),
    ZipTick("zip_tick"),
    ZipTeeth("zip_teeth"),
    ZipLift("zip_lift"),
    KeyTink("key_tink"),
    KeyClack("key_clack"),
    KeyLift("key_lift"),
    PaperFanFwap("paperfan_fwap"),
    PaperFanClick("paperfan_click"),
    PaperFanSwish("paperfan_swish"),
    PaperFanClack("paperfan_clack"),
    NoteGrain("note_grain"),
    NoteTick("note_tick"),
    NoteRip("note_rip"),
    NoteStick("note_stick"),
    NotePat("note_pat"),
    NoteLift("note_lift"),
    RollerDip("roller_dip"),
    RollerSet("roller_set"),
    RollerRoll("roller_roll"),
    PressPour("press_pour"),
    PressRise("press_rise"),
    PressTick("press_tick"),
    PressTink("press_tink"),
    PressGlug("press_glug"),
    PressLift("press_lift"),
    PressHiss("press_hiss"),
    CopierRise("copier_rise"),
    CopierLidUp("copier_lidup"),
    CopierThunk("copier_thunk"),
    CopierSlap("copier_slap"),
    CopierBeep("copier_beep"),
    CopierHum("copier_hum"),
    CopierPaper("copier_paper"),
    CopierFeed("copier_feed"),
    CopierLift("copier_lift"),
    CopierSettle("copier_settle"),
    CopierTick("copier_tick"),
    PigeonholeLift("pigeonhole_lift"),
    PigeonholeFold("pigeonhole_fold"),
    PigeonholeSlide("pigeonhole_slide"),
    PigeonholeTock("pigeonhole_tock"),
    PigeonholeRack("pigeonhole_rack"),
    PigeonholeTick("pigeonhole_tick"),
    CrtOff("crt_off"),
    CrtFly("crt_fly"),
    CrtOn("crt_on"),
    BandSend("band_send"),
    BandGrab("band_grab"),
    BandTaut("band_taut"),
    BandBoing("band_boing"),
    BandYank("band_yank"),
    BandBurst("band_burst"),
    BandTick("band_tick"),
    BandTwang("band_twang"),
    CoinClink("coin_clink"),
    CoinRattle("coin_rattle"),
    CoinTick("coin_tick"),
    CoinTip("coin_tip"),
    CoinOut("coin_out"),
    CoinThunk("coin_thunk"),
    DecoderTick("decoder_tick"),
    DecoderSettle("decoder_settle"),
    DecoderDone("decoder_done"),
    DecoderBack("decoder_back"),
    SpiderArm("spider_arm"),
    SpiderDisarm("spider_disarm"),
    SpiderPatter("spider_patter"),
    SpiderClimb("spider_climb"),
    SpiderSpin("spider_spin"),
    SpiderCatch("spider_catch"),
    SpiderSettle("spider_settle"),
    SpiderEmpty("spider_empty"),
    GraveTick("grave_tick"),
    GraveSwipe("grave_swipe"),
    GraveThud("grave_thud"),
    GraveCrumble("grave_crumble"),
    GraveOoo("grave_ooo"),
    GraveClick("grave_click"),
    GraveLift("grave_lift"),

    // Jack-o'-lantern theme.
    LanternStrike("lantern_strike"),
    LanternCatch("lantern_catch"),
    LanternBlow("lantern_blow"),
    LanternCrackle("lantern_crackle"),

    // Sand mandala.
    SandHiss("sand_hiss"),
    SandBowl("sand_bowl"),
    SandSettle("sand_settle"),
    SandSweep("sand_sweep"),

    // Frost freeze card.
    FrostFreeze("frost_freeze"),
    FrostTick("frost_tick"),
    FrostHiss("frost_hiss"),
    FrostDrip("frost_drip"),
    FrostSet("frost_set"),
    FrostThawed("frost_thawed"),

    // Under-drawing skeleton.
    UnderDrawingPencil("underdrawing_pencil"),
    UnderDrawingNib("underdrawing_nib"),
    UnderDrawingWash("underdrawing_wash"),
    UnderDrawingErase("underdrawing_erase"),
    UnderDrawingTick("underdrawing_tick"),

    // Cloud steam backup.
    CloudHiss("cloud_hiss"),
    CloudSafe("cloud_safe"),
    CloudDone("cloud_done"),
    CloudStart("cloud_start"),
    CloudRain("cloud_rain"),
    CloudDrip("cloud_drip"),
    // Hold it to the light.
    WatermarkPick("watermark_pick"),
    WatermarkLift("watermark_lift"),
    WatermarkGlow("watermark_glow"),
    WatermarkLower("watermark_lower"),

    // Marble chisel crop.
    MarbleStrike1("marble_strike_1"),
    MarbleStrike2("marble_strike_2"),
    MarbleStrike3("marble_strike_3"),
    MarbleFuse("marble_fuse"),
    MarblePolish("marble_polish"),

    // Ship in a bottle.
    ShipFold("ship_fold"),
    ShipTink("ship_tink"),
    ShipCreak("ship_creak"),
    ShipCork("ship_cork"),
    ShipPop("ship_pop"),

    // Amber pin.
    AmberPour("amber_pour"),
    AmberTink("amber_tink"),
    AmberLift("amber_lift"),
    AmberLand("amber_land"),
    AmberTap("amber_tap"),
    AmberSoften("amber_soften"),
    AmberPlip("amber_plip"),

    // Crystal ball search.
    CrystalKey("crystal_key"),
    CrystalTink1("crystal_tink_1"),
    CrystalTink2("crystal_tink_2"),
    CrystalTink3("crystal_tink_3"),
    CrystalTink4("crystal_tink_4"),
    CrystalTink5("crystal_tink_5"),
    CrystalTink6("crystal_tink_6"),
    CrystalTink7("crystal_tink_7"),
    CrystalShimmer1("crystal_shimmer_1"),
    CrystalShimmer2("crystal_shimmer_2"),
    CrystalShimmer3("crystal_shimmer_3"),
    CrystalShimmer4("crystal_shimmer_4"),
    CrystalSwallow("crystal_swallow"),
    CrystalStir("crystal_stir"),

    // Shadow sculpture launch.
    SculptureOn("sculpture_on"),
    SculptureLock("sculpture_lock"),
    SculptureGrab("sculpture_grab"),
    SculptureLand("sculpture_land"),
    SculptureLandHigh("sculpture_land_high"),
    SculptureGather("sculpture_gather"),
    SculptureHome("sculpture_home"),

    // Tree-ring jump to date.
    TreeRingTick("treering_tick"),
    TreeRingSettle("treering_settle"),
    TreeRingLand("treering_land"),
    StripesSlide("stripes_slide"),
    StripesPaw("stripes_paw"),
    StereoSlide("stereo_slide"),
    StereoGrab("stereo_grab"),
    StereoLock("stereo_lock"),
    StereoKeep("stereo_keep"),

    // Secret mirror privacy.
    SecretMirrorFall("secretmirror_fall"),
    SecretMirrorRise("secretmirror_rise"),
    SecretMirrorGrab("secretmirror_grab"),
    SecretMirrorSet("secretmirror_set"),
    SecretMirrorNear("secretmirror_near"),
    CharcoalPaper("charcoal_paper"),
    CharcoalRead1("charcoal_read_1"),
    CharcoalRead2("charcoal_read_2"),
    CharcoalRead3("charcoal_read_3"),
    CharcoalRead4("charcoal_read_4"),
    CharcoalTick("charcoal_tick"),
    CharcoalDone("charcoal_done"),
    CharcoalRub("charcoal_rub"),

    // Pinhole room camera.
    PinholeGrab("pinhole_grab"),
    PinholeShut("pinhole_shut"),
    PinholeThumb("pinhole_thumb"),
    PinholeTurn("pinhole_turn"),
    PinholeFound("pinhole_found"),
    PinholeBird1("pinhole_bird_1"),
    PinholeBird2("pinhole_bird_2"),
    PinholeStreetNoise("pinhole_street"),
    FootprintsCrunch("footprints_crunch"),
    FootprintsSwish("footprints_swish"),
    FootprintsFall("footprints_fall"),
    PianoRollNote1("pianoroll_note_1"),
    PianoRollNote2("pianoroll_note_2"),
    PianoRollNote3("pianoroll_note_3"),
    PianoRollOpen("pianoroll_open"),
    VanishingGlassDrain("vanishingglass_drain"),
    VanishingGlassColor("vanishingglass_color"),
    VanishingGlassSet("vanishingglass_set"),
    VanishingGlassGone("vanishingglass_gone"),
    VanishingGlassFlow("vanishingglass_flow"),
    ColdBreathHer1("coldbreath_her_1"),
    ColdBreathHer2("coldbreath_her_2"),
    ColdBreathHer3("coldbreath_her_3"),
    ColdBreathHim1("coldbreath_him_1"),
    ColdBreathHim2("coldbreath_him_2"),
    ColdBreathHim3("coldbreath_him_3"),
    ColdBreathBreath("coldbreath_breath"),
    ColdBreathCold("coldbreath_cold"),
    ColdBreathWarm("coldbreath_warm"),

    // Leaf veins outline.
    LeafVeinsVein("leafveins_vein"),
    LeafVeinsOpen("leafveins_open"),
    LeafVeinsLand("leafveins_land"),
    LeafVeinsRustleBright("leafveins_rustle_bright"),
    LeafVeinsRustleDull("leafveins_rustle_dull"),

    // Pepper's ghost.
    GhostGrab("ghost_grab"),
    GhostTing("ghost_ting"),
    GhostTingLow("ghost_ting_low"),
    GhostSet("ghost_set"),
    GhostFlat("ghost_flat"),
    GhostThud("ghost_thud"),
    GhostBrush("ghost_brush"),
    GhostSlide("ghost_slide"),
    SunPrintBrush("sunprint_brush"),
    SunPrintLift("sunprint_lift"),
    SunPrintPick("sunprint_pick"),
    SunPrintDrop("sunprint_drop"),
    SunPrintWater("sunprint_water"),
    SunPrintHum("sunprint_hum"),
    PunchedCalendarFold("punchedcalendar_fold"),
    PunchedCalendarOpen("punchedcalendar_open"),
    PunchedCalendarGrab("punchedcalendar_grab"),
    PunchedCalendarStack("punchedcalendar_stack"),
    PunchedCalendarCut("punchedcalendar_cut"),
    PunchedCalendarTick("punchedcalendar_tick"),
    PunchedCalendarPat("punchedcalendar_pat"),
    PunchedCalendarPick("punchedcalendar_pick"),
    GeodeTick("geode_tick"),
    GeodeKnock("geode_knock"),
    GeodeCrack("geode_crack"),
    GeodeShut("geode_shut"),
    GeodeThud("geode_thud"),
    GeodeLift("geode_lift"),
    GeodeDrop("geode_drop"),
    RibbedGlassTick("ribbedglass_tick"),
    RibbedGlassSlide("ribbedglass_slide"),
    RibbedGlassMelt("ribbedglass_melt"),

    // Knitted wool controls.
    KnittedWoolPress("knittedwool_press"),
    KnittedWoolNeedles("knittedwool_needles"),
    KnittedWoolWave("knittedwool_wave"),
    SinkPlugPop("sinkplug_pop"),
    SinkPlugSeat("sinkplug_seat"),
    SinkPlugDrop("sinkplug_drop"),
    SinkPlugGurgle("sinkplug_gurgle"),
    SinkPlugRun("sinkplug_run"),

    // Fridge door menu.
    FridgeDoorGive("fridgedoor_give"),
    FridgeDoorShut("fridgedoor_shut"),
    FridgeDoorHum("fridgedoor_hum"),

    // Water glass swap.
    WaterGlassTouch("waterglass_touch"),
    WaterGlassSet("waterglass_set"),
    WaterGlassSlide("waterglass_slide"),

    // Bedsheet.
    BedsheetLow("bedsheet_low"),
    BedsheetHigh("bedsheet_high"),
    // Butter melt.
    ButterMeltDrop("buttermelt_drop"),
    ButterMeltLand("buttermelt_land"),
    ButterMeltBack("buttermelt_back"),
    ButterMeltSizzle("buttermelt_sizzle"),

    // Tea steep.
    TeaSteepDip("teasteep_dip"),
    TeaSteepSqueeze("teasteep_squeeze"),
    TeaSteepDrop("teasteep_drop"),
    TeaSteepDrip("teasteep_drip"),

    // Soap drop.
    SoapDropOpen("soapdrop_open"),
    SoapDropClose("soapdrop_close"),
    SoapDropPlip("soapdrop_plip"),

    // Puffer jacket player.
    PufferPress("puffernylon_press"),
    PufferRefill("puffernylon_refill"),
    PufferWave("puffernylon_wave"),
    PufferRustle("puffernylon_rustle"),
    PufferNoteLow("puffernylon_note_low"),
    PufferNoteHigh("puffernylon_note_high");

    /** The clip's path, as `Res.readBytes` takes it. */
    val path: String
        get() = "files/sounds/$file.wav"
}

/**
 * Plays [Sound]s. Clips load in the background, and one asked for before it has loaded is skipped,
 * not queued: a late click is worse than a missing one. On Android they play as media, at the media
 * volume, whatever the ringer is set to; on iOS the ring/silent switch mutes them. Nothing is heard
 * while the app's sound is off ([LocalSoundOn]).
 */
internal interface SoundPlayer {
    /**
     * Plays [sound] once, at [volume] (0 to 1) and [rate] (0.5 to 2, 1 is as recorded). The rate
     * resamples the clip on both platforms, like a tape run faster or slower: its pitch moves with
     * its speed.
     */
    fun play(sound: Sound, volume: Float = 1f, rate: Float = 1f)

    /**
     * Plays [sound] over and over until the returned loop is stopped. The loop is live at once: it
     * starts sounding when [sound] has loaded.
     */
    fun loop(sound: Sound, volume: Float = 1f): SoundLoop
}

/** A [Sound] playing over and over. */
internal interface SoundLoop {
    fun setVolume(volume: Float)

    fun stop()
}

/** A player that plays nothing: for tests, previews, and before the platform's has been made. */
internal object SilentSoundPlayer : SoundPlayer {
    override fun play(sound: Sound, volume: Float, rate: Float) = Unit

    override fun loop(sound: Sound, volume: Float): SoundLoop = SilentLoop

    private object SilentLoop : SoundLoop {
        override fun setVolume(volume: Float) = Unit

        override fun stop() = Unit
    }
}

/**
 * The platform's player, loading only [sounds], and letting them go when it leaves the composition.
 */
@Composable internal expect fun rememberSoundPlayer(sounds: Set<Sound>): SoundPlayer
