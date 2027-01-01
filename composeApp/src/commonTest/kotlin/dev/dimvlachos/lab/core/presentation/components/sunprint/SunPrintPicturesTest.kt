package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Minute = 60_000L
private const val Now = 1_800_000_000_000L

internal class FakeFolder : PictureFolder {
    val files = mutableMapOf<String, ByteArray>()

    override fun names(): List<String> = files.keys.toList()

    override fun write(name: String, bytes: ByteArray) {
        files[name] = bytes
    }

    override fun delete(name: String) {
        files.remove(name)
    }
}

class SunPrintPicturesTest {
    @Test
    fun twoNamesNeverMatch() {
        val folder = FakeFolder()
        repeat(500) { folder.write(folder.freshName(Now), ByteArray(0)) }
        assertEquals(500, folder.files.size)

        // The same draw twice over: the second must not take the first one's name.
        val first = folder.freshName(Now, Random(7))
        folder.write(first, ByteArray(0))
        folder.write(folder.freshName(Now, Random(7)), ByteArray(0))
        assertEquals(502, folder.files.size)
        assertTrue(first.startsWith("sun-print-$Now-") && first.endsWith(".png"), first)
    }

    @Test
    fun onlyPicturesOverAnHourOldGo() {
        val folder = FakeFolder()
        val kept =
            listOf(
                "sun-print-${Now - 59 * Minute}-1a.png",
                "sun-print-${Now - 60 * Minute}-2b.png",
                "sun-print-${Now + 5 * Minute}-3c.png",
                "notes.txt",
                "sun-print-old.png",
                "sun-print-1-zz.png",
                "my-sun-print-1-4d.png",
                "sun-print-1-4d.png.part",
            )
        val old = listOf("sun-print-${Now - 61 * Minute}-5e.png", "sun-print-1-6f.png")
        (kept + old).forEach { folder.write(it, ByteArray(0)) }

        folder.clearOld(Now)

        assertEquals(kept.toSet(), folder.files.keys)
    }
}
