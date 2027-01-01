package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.sunprint_back_to_chat
import dev.dimvlachos.lab.resources.sunprint_cancel
import dev.dimvlachos.lab.resources.sunprint_drag_the_sun
import dev.dimvlachos.lab.resources.sunprint_leave_out
import dev.dimvlachos.lab.resources.sunprint_message
import dev.dimvlachos.lab.resources.sunprint_message_button
import dev.dimvlachos.lab.resources.sunprint_move_sun_across
import dev.dimvlachos.lab.resources.sunprint_move_the_sun
import dev.dimvlachos.lab.resources.sunprint_no_room
import dev.dimvlachos.lab.resources.sunprint_on_paper
import dev.dimvlachos.lab.resources.sunprint_preparing
import dev.dimvlachos.lab.resources.sunprint_pull_down
import dev.dimvlachos.lab.resources.sunprint_put_back
import dev.dimvlachos.lab.resources.sunprint_rinse
import dev.dimvlachos.lab.resources.sunprint_rinse_the_paper
import dev.dimvlachos.lab.resources.sunprint_rinsing
import dev.dimvlachos.lab.resources.sunprint_said_cleared
import dev.dimvlachos.lab.resources.sunprint_said_in_chat
import dev.dimvlachos.lab.resources.sunprint_said_laid
import dev.dimvlachos.lab.resources.sunprint_said_left_out
import dev.dimvlachos.lab.resources.sunprint_said_nothing_left
import dev.dimvlachos.lab.resources.sunprint_said_printed
import dev.dimvlachos.lab.resources.sunprint_said_put_back
import dev.dimvlachos.lab.resources.sunprint_said_select_first
import dev.dimvlachos.lab.resources.sunprint_said_sun_first
import dev.dimvlachos.lab.resources.sunprint_said_sun_moving
import dev.dimvlachos.lab.resources.sunprint_select_messages
import dev.dimvlachos.lab.resources.sunprint_selected
import dev.dimvlachos.lab.resources.sunprint_share
import dev.dimvlachos.lab.resources.sunprint_share_as_image
import dev.dimvlachos.lab.resources.sunprint_share_failed
import dev.dimvlachos.lab.resources.sunprint_share_messages
import dev.dimvlachos.lab.resources.sunprint_share_n
import dev.dimvlachos.lab.resources.sunprint_share_the_print
import dev.dimvlachos.lab.resources.sunprint_slide_aside
import dev.dimvlachos.lab.resources.sunprint_sun_slider
import dev.dimvlachos.lab.resources.sunprint_swipe_to_rinse
import dev.dimvlachos.lab.resources.sunprint_tap_to_add
import dev.dimvlachos.lab.resources.sunprint_washes_white
import dev.dimvlachos.lab.resources.sunprint_your_print
import org.jetbrains.compose.resources.stringResource

// Every text the chat shows or says, read away from anything that follows the phase, so that a
// change of phase reads no resource. Lists with "by item" go by SunPrintItem.index - 1.
@Immutable
internal data class SunPrintWords(
    val selectMessages: String,
    val swipeToRinse: String,
    val dragTheSun: String,
    val rinsing: String,
    val yourPrint: String,
    val noRoom: String,
    val tapToAdd: String,
    val slideAside: String,
    val washesWhite: String,
    val pullDown: String,
    val shareFailed: String,
    val backToChat: String,
    val shareMessages: String,
    val cancel: String,
    val putBack: String,
    val shareAsImage: String,
    val rinse: String,
    val moveTheSun: String,
    val share: String,
    val message: String,
    val rinseThePaper: String,
    val moveSunAcross: String,
    val shareThePrint: String,
    val preparing: String,
    val sunSlider: String,
    val leaveOut: String,
    val saidCleared: String,
    val saidSelectFirst: String,
    val saidLaid: String,
    val saidSunFirst: String,
    val saidSunMoving: String,
    val saidPrinted: String,
    val saidInChat: String,
    val saidNothingLeft: String,
    // By count, from one.
    val selected: List<String>,
    val shareCount: List<String>,
    // By item.
    val messages: List<String>,
    val onPaper: List<String>,
    val leftOut: List<String>,
    val putBackOnPaper: List<String>,
)

@Composable
internal fun rememberSunPrintWords(items: List<SunPrintItem>): SunPrintWords {
    fun text(item: SunPrintItem) = item.message.text.orEmpty()
    return SunPrintWords(
        selectMessages = stringResource(Res.string.sunprint_select_messages),
        swipeToRinse = stringResource(Res.string.sunprint_swipe_to_rinse),
        dragTheSun = stringResource(Res.string.sunprint_drag_the_sun),
        rinsing = stringResource(Res.string.sunprint_rinsing),
        yourPrint = stringResource(Res.string.sunprint_your_print),
        noRoom = stringResource(Res.string.sunprint_no_room),
        tapToAdd = stringResource(Res.string.sunprint_tap_to_add),
        slideAside = stringResource(Res.string.sunprint_slide_aside),
        washesWhite = stringResource(Res.string.sunprint_washes_white),
        pullDown = stringResource(Res.string.sunprint_pull_down),
        shareFailed = stringResource(Res.string.sunprint_share_failed),
        backToChat = stringResource(Res.string.sunprint_back_to_chat),
        shareMessages = stringResource(Res.string.sunprint_share_messages),
        cancel = stringResource(Res.string.sunprint_cancel),
        putBack = stringResource(Res.string.sunprint_put_back),
        shareAsImage = stringResource(Res.string.sunprint_share_as_image),
        rinse = stringResource(Res.string.sunprint_rinse),
        moveTheSun = stringResource(Res.string.sunprint_move_the_sun),
        share = stringResource(Res.string.sunprint_share),
        message = stringResource(Res.string.sunprint_message_button),
        rinseThePaper = stringResource(Res.string.sunprint_rinse_the_paper),
        moveSunAcross = stringResource(Res.string.sunprint_move_sun_across),
        shareThePrint = stringResource(Res.string.sunprint_share_the_print),
        preparing = stringResource(Res.string.sunprint_preparing),
        sunSlider = stringResource(Res.string.sunprint_sun_slider),
        leaveOut = stringResource(Res.string.sunprint_leave_out),
        saidCleared = stringResource(Res.string.sunprint_said_cleared),
        saidSelectFirst = stringResource(Res.string.sunprint_said_select_first),
        saidLaid = stringResource(Res.string.sunprint_said_laid),
        saidSunFirst = stringResource(Res.string.sunprint_said_sun_first),
        saidSunMoving = stringResource(Res.string.sunprint_said_sun_moving),
        saidPrinted = stringResource(Res.string.sunprint_said_printed),
        saidInChat = stringResource(Res.string.sunprint_said_in_chat),
        saidNothingLeft = stringResource(Res.string.sunprint_said_nothing_left),
        selected = items.map { stringResource(Res.string.sunprint_selected, it.index) },
        shareCount = items.map { stringResource(Res.string.sunprint_share_n, it.index) },
        messages =
            items.map {
                stringResource(Res.string.sunprint_message, it.message.author, text(it))
            },
        onPaper = items.map { stringResource(Res.string.sunprint_on_paper, text(it)) },
        leftOut = items.map { stringResource(Res.string.sunprint_said_left_out, text(it)) },
        putBackOnPaper = items.map { stringResource(Res.string.sunprint_said_put_back, text(it)) },
    )
}
