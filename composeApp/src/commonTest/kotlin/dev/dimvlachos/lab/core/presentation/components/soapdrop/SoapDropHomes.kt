package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.ui.geometry.Rect

internal fun testHomes(width: Float, height: Float): List<Rect?> {
    val homes = arrayOfNulls<Rect>(SoapPieces.Count)
    fun put(index: Int, x: Float, y: Float, w: Float, h: Float) {
        homes[index] = Rect(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f)
    }
    put(SoapPieces.Back, 35f, 35f, 46f, 46f)
    put(SoapPieces.Place, width / 2f - 26f, 35f, 140f, 28f)
    put(SoapPieces.Hdr, width / 2f + 78f, 35f, 48f, 28f)
    put(SoapPieces.More, width - 35f, 35f, 46f, 46f)
    val foot = height - 24f
    put(SoapPieces.Like, 56f, foot - 23f, 80f, 46f)
    put(SoapPieces.Comments, 140f, foot - 23f, 72f, 46f)
    put(SoapPieces.Save, width - 93f, foot - 23f, 46f, 46f)
    put(SoapPieces.Share, width - 39f, foot - 23f, 46f, 46f)
    val caption = foot - 61f
    for (word in 0 until SoapPieces.CaptionWords) {
        put(
            SoapPieces.Caption + word,
            30f + (word % 6) * 48f,
            caption - 30f + (word / 6) * 20f,
            36f,
            20f,
        )
    }
    put(SoapPieces.TitleFirst, 82f, caption - 64f, 130f, 40f)
    put(SoapPieces.TitleLast, 196f, caption - 64f, 80f, 40f)
    val name = caption - 103f
    put(SoapPieces.Avatar, 30f, name, 28f, 28f)
    put(SoapPieces.FirstName, 70f, name, 34f, 20f)
    put(SoapPieces.LastName, 126f, name, 70f, 20f)
    put(SoapPieces.Time, 194f, name, 50f, 20f)
    return homes.toList()
}

internal fun testState(
    width: Float = 411f,
    height: Float = 803f,
    reduced: Boolean = false,
): SoapDropState {
    val state = SoapDropState()
    state.reducedMotion = reduced
    state.layout(width, height, testHomes(width, height))
    return state
}

internal fun SoapDropState.run(seconds: Float, rate: Int = 60, each: () -> Unit = {}) {
    repeat((seconds * rate + .5f).toInt()) {
        advance(1f / rate)
        each()
    }
}
