package dev.dimvlachos.lab.core.presentation.components.geode

internal fun Int.alpha(): Int = this ushr 24

internal fun Int.red(): Int = this shr 16 and 255

internal fun Int.green(): Int = this shr 8 and 255

internal fun Int.blue(): Int = this and 255

internal fun Int.light(): Int = (red() * 299 + green() * 587 + blue() * 114) / 1000
