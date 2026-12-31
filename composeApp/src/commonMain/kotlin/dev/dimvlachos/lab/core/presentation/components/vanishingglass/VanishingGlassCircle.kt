package dev.dimvlachos.lab.core.presentation.components.vanishingglass

internal enum class GlassObject {
    PasserBy,
    Umbrella,
    TrashCan,
}

// Which object a change to the photo at u, v (0 to 1) belongs to: the passer-by and the umbrella
// share the upper part, the passer-by's legs and the can the lower one.
internal fun ownerOf(u: Float, v: Float): GlassObject {
    val high = v < .6185f && !(u < .25f && v > .6145f)
    return when {
        high -> if (u > .730f) GlassObject.PasserBy else GlassObject.Umbrella
        u > .5f && v < .75f -> GlassObject.PasserBy
        else -> GlassObject.TrashCan
    }
}
