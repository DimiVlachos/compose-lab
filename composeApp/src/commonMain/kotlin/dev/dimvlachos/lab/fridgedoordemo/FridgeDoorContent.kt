package dev.dimvlachos.lab.fridgedoordemo

import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeHousehold
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgePage
import dev.dimvlachos.lab.core.presentation.components.fridgedoor.FridgeRow

internal object FridgeDoorContent {
    val household =
        FridgeHousehold(
            name = "Hollis family",
            place = "Burlington, Vermont",
            faces = listOf("M", "S", "T"),
            photoTitle = "Lake Placid",
            photoNote = "Seven days to go",
            photoDescription = "A calm mountain lake at dawn",
        )

    val pages =
        listOf(
            FridgePage(
                name = "Home",
                title = "Friday",
                subtitle = "June 12. Everyone is home by 6.",
                rows =
                    listOf(
                        FridgeRow("Dinner", "Lemon chicken, Maya cooks", "6:30 PM"),
                        FridgeRow("Soccer practice", "Theo, Leddy Park field 3", "4:15 PM"),
                        FridgeRow("Recycling goes out", "Sam", "Tonight"),
                        FridgeRow("Library books", "Two are due", "Saturday"),
                        FridgeRow("Call Grandma Ruth", "Birthday on Sunday", "Sunday"),
                    ),
                photo = true,
                checks = false,
                icon = "M4 11.5L12 4.5l8 7M6.5 10v9h11v-9M10.5 19v-5h3v5",
            ),
            FridgePage(
                name = "Meals",
                title = "Meals",
                subtitle = "Dinners for this week",
                rows =
                    listOf(
                        FridgeRow("Lemon chicken", "Maya cooks", "Tonight"),
                        FridgeRow("Corn chowder", "Sam cooks", "Saturday"),
                        FridgeRow("Grandma’s birthday", "Dinner out, 5:30 PM", "Sunday"),
                        FridgeRow("Black bean tacos", "Theo helps", "Monday"),
                        FridgeRow("Pasta and peas", "Maya cooks", "Tuesday"),
                        FridgeRow("Leftovers", "Nobody cooks", "Wednesday"),
                    ),
                photo = false,
                checks = false,
                // The prototype's arcs, with their flags written apart.
                icon = "M7.5 4v5.5a2.5 2.5 0 0 1 -5 0V4M5 4v16M16 4c-2.5 1.5-3 5-3 8h4M17 4v16",
            ),
            FridgePage(
                name = "Shopping",
                title = "Shopping",
                subtitle = "For Saturday morning",
                rows =
                    listOf(
                        FridgeRow("Lemons", "4", null),
                        FridgeRow("Chicken thighs", "2 pounds", null),
                        FridgeRow("Sweet corn", "6 ears", null),
                        FridgeRow("Black beans", "2 cans", null),
                        FridgeRow("Whole milk", "Half gallon", null),
                        FridgeRow("Birthday candles", "For Ruth", null),
                    ),
                photo = false,
                checks = true,
                icon = "M4 9.5h16l-1.8 9.5H5.8zM8 9.5l3-5.5M16 9.5l-3-5.5M10 13v3M14 13v3",
            ),
            FridgePage(
                name = "Calendar",
                title = "Calendar",
                subtitle = "The next seven days",
                rows =
                    listOf(
                        FridgeRow("Soccer practice", "Theo, Leddy Park", "Today"),
                        FridgeRow("Farmers market", "Sam and Maya", "Saturday"),
                        FridgeRow("Ruth turns 74", "Dinner at 5:30 PM", "Sunday"),
                        FridgeRow("Dentist", "Theo, 3:40 PM", "Tuesday"),
                        FridgeRow("Last day of school", "Out at noon", "Wednesday"),
                        FridgeRow("Drive to the lake", "Leave by 8 AM", "Friday"),
                    ),
                photo = false,
                checks = false,
                icon = "M4.5 6.5h15v13h-15zM4.5 10.5h15M8.5 4v4M15.5 4v4M9 15h2",
            ),
            FridgePage(
                name = "Chores",
                title = "Chores",
                subtitle = "Done by Sunday night",
                rows =
                    listOf(
                        FridgeRow("Recycling", "Sam", null),
                        FridgeRow("Feed the cat", "Theo", null),
                        FridgeRow("Water the porch plants", "Maya", null),
                        FridgeRow("Vacuum upstairs", "Sam", null),
                        FridgeRow("Fold the laundry", "Theo", null),
                    ),
                photo = false,
                checks = true,
                icon = "M4 7l1.8 1.8L9 5.5M4 16l1.8 1.8L9 14.5M13 7.5h7M13 16.5h7",
            ),
        )

    fun notes(left: (page: Int) -> Int): List<String> {
        val toBuy = left(2)
        val chores = left(4)
        return listOf(
            "It’s Friday",
            "Chicken tonight",
            if (toBuy > 0) "$toBuy to buy" else "All done",
            "Soccer at 4:15",
            if (chores > 0) "$chores left" else "All done",
        )
    }
}
