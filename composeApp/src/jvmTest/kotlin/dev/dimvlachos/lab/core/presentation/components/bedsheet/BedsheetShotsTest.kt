package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlinx.coroutines.runBlocking

private val Form = TestForm(411f, 891f)
private const val Dense = 2f

// Writes the states of the plan's references to build/bedsheet, when asked to by
// BEDSHEET_SHOTS=1.
@OptIn(ExperimentalTestApi::class)
class BedsheetShotsTest {
    @Test
    fun writesTheStatesOfTheReferences() {
        if (System.getenv("BEDSHEET_SHOTS") == null) return
        registerComposeGraphics()
        runComposeUiTest {
            var tools: Pair<TestFonts, TextMeasurer>? = null
            setContent { tools = testFonts() to rememberTextMeasurer() }
            waitForIdle()
            val (fonts, measurer) = checkNotNull(tools)
            val out = File("build/bedsheet").apply { mkdirs() }
            for ((theme, colors) in
                listOf("light" to BedsheetColors.Light, "dark" to BedsheetColors.Dark)) {
                val linen = runBlocking { Form.linen(colors) }

                fun shot(name: String, sheet: BedsheetState, booked: Boolean = false) {
                    val stay = if (booked) 2 else 1
                    val guests = if (booked) 3 else 2
                    val skin = BedsheetSkin(sheet.cloth)
                    skin.shape(Dense)
                    val print =
                        if (sheet.moving || sheet.dragging) {
                            picture(
                                skin.widthPx(Dense),
                                (Form.visible * Dense).roundToInt(),
                                Dense,
                            ) {
                                drawTestForm(measurer, fonts, colors, Form, stay, guests, booked)
                            }
                        } else {
                            null
                        }
                    val image =
                        picture((411 * Dense).toInt(), (891 * Dense).toInt(), Dense) {
                            drawRect(colors.page)
                            drawRect(
                                Color(red = .72f, green = .75f, blue = .72f),
                                size = Size(size.width, 330 * Dense),
                            )
                            with(BedsheetPainter(skin, colors)) {
                                drawSheet(linen, 1f, Form.band(stay), 0f, print)
                            }
                            if (print == null) {
                                translate(skin.leftPx(Dense).toFloat(), sheet.hemY * Dense) {
                                    drawTestForm(
                                        measurer,
                                        fonts,
                                        colors,
                                        Form,
                                        stay,
                                        guests,
                                        booked,
                                    )
                                }
                            }
                        }
                    write(image, File(out, "$name-$theme.png"))
                }

                val sheet = sheetAt(Form.place)
                val finger = Finger(sheet)
                shot("sheet--closed", sheet)
                finger.down(at = sheet.hemSeen + 30f)
                finger.run(.05f)
                finger.move(finger.y - 170f, 130)
                finger.up()
                finger.run(.19f)
                shot("sheet--rising", sheet)
                finger.run(.26f)
                shot("sheet--billow", sheet)
                finger.run(.45f)
                shot("sheet--settling", sheet)
                finger.run(5f)
                shot("sheet--open", sheet)
                finger.down(at = sheet.hemSeen + 34f)
                finger.run(.05f)
                finger.move(finger.y + 180f, 450)
                shot("sheet--pulled", sheet)
                finger.up()
                sheet.step(SheetEnd.Open)
                shot("sheet--reserved", sheet, booked = true)
            }
        }
    }

    private fun write(image: ImageBitmap, file: File) {
        ImageIO.write(image.toAwtImage(), "png", file)
    }
}
