package dev.dimvlachos.lab.core.presentation.components.sunprint

import kotlin.random.Random

internal interface PictureFolder {
    fun names(): List<String>

    fun write(name: String, bytes: ByteArray)

    fun delete(name: String)
}

private val OurName = Regex("sun-print-(\\d+)-[0-9a-f]+\\.png")

// Long enough for an app that reads a shared picture late.
private const val KeptMillis = 60 * 60 * 1000L

internal fun PictureFolder.clearOld(now: Long) {
    for (name in names()) {
        val time = OurName.matchEntire(name)?.groupValues?.get(1)?.toLongOrNull() ?: continue
        if (now - time > KeptMillis) delete(name)
    }
}

internal fun PictureFolder.freshName(now: Long, random: Random = Random): String {
    val taken = names().toSet()
    while (true) {
        val name = "sun-print-$now-${random.nextInt().toUInt().toString(16)}.png"
        if (name !in taken) return name
    }
}
