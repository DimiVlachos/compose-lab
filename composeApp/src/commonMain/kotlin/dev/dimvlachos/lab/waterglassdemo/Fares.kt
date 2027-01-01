package dev.dimvlachos.lab.waterglassdemo

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal data class Fare(
    val departs: String,
    val arrives: String,
    val flight: String,
    val price: Int,
)

internal object Fares {
    // By the side the glass stands on: Boston to Denver, then back.
    val all =
        listOf(
            listOf(
                Fare("7:10 AM", "10:02 AM", "Kestrel 412, nonstop, 4h 52m", 148),
                Fare("8:45 AM", "11:40 AM", "Kestrel 418, nonstop, 4h 55m", 172),
                Fare("12:30 PM", "3:20 PM", "Kestrel 426, nonstop, 4h 50m", 131),
                Fare("4:05 PM", "6:58 PM", "Kestrel 434, nonstop, 4h 53m", 189),
                Fare("6:50 PM", "9:42 PM", "Kestrel 440, nonstop, 4h 52m", 156),
                Fare("8:15 PM", "11:06 PM", "Kestrel 446, nonstop, 4h 51m", 118),
            ),
            listOf(
                Fare("6:25 AM", "12:18 PM", "Kestrel 411, nonstop, 3h 53m", 164),
                Fare("9:40 AM", "3:31 PM", "Kestrel 417, nonstop, 3h 51m", 139),
                Fare("1:15 PM", "7:10 PM", "Kestrel 425, nonstop, 3h 55m", 187),
                Fare("3:30 PM", "9:22 PM", "Kestrel 433, nonstop, 3h 52m", 152),
                Fare("5:05 PM", "10:58 PM", "Kestrel 439, nonstop, 3h 53m", 144),
                Fare("5:55 PM", "11:47 PM", "Kestrel 445, nonstop, 3h 52m", 126),
            ),
        )
}

@Stable
internal class Booking {
    var pick by mutableIntStateOf(0)
        private set

    var held by mutableStateOf(false)
        private set

    fun pick(fare: Int) {
        pick = fare
        held = false
    }

    fun toggleHold() {
        held = !held
    }

    // A hold is for one way round, and a swap turns the route.
    fun routeSwapped() {
        held = false
    }
}
