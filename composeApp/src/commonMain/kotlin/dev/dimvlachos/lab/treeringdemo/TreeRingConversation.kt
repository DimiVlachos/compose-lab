package dev.dimvlachos.lab.treeringdemo

import dev.dimvlachos.lab.core.presentation.components.treering.ChatMessage
import dev.dimvlachos.lab.core.presentation.components.treering.MonthRing
import dev.dimvlachos.lab.core.presentation.components.treering.PhotoCard
import dev.dimvlachos.lab.core.presentation.ui.treeRingRgb

private class Said(val me: Boolean, val text: String, val photo: PhotoCard? = null)

private class Month(val count: Int, val photos: Int, val tint: Int, val said: List<Said>)

private fun riley(text: String) = Said(false, text)

private fun you(text: String) = Said(true, text)

private fun photo(me: Boolean, light: Int, deep: Int, caption: String) =
    Said(me, caption, PhotoCard(caption, listOf(treeRingRgb(light), treeRingRgb(deep))))

// Two years of texts with a friend, from January 2025: how many messages and photos each month
// really had, the tint of its photos, and the few that are shown.
private val Months =
    listOf(
        Month(
            24,
            1,
            0x9fb8d0,
            listOf(
                riley("Happy New Year! Did you make it downtown for the fireworks?"),
                you("Fell asleep at 11:40 on the couch. Zero regrets."),
                riley("Classic. Brunch at Little Bear Diner Saturday?"),
                you("Only if we get the cinnamon roll."),
            ),
        ),
        Month(
            18,
            1,
            0xa9b9cc,
            listOf(
                you("Snow day!! Office is closed."),
                photo(false, 0xe4ecf3, 0x93acc6, "Snowman on Alder St."),
                riley("His name is Gerald."),
                you("Gerald is perfect."),
            ),
        ),
        Month(
            46,
            3,
            0x8fb27c,
            listOf(
                riley("First hike of the year? Thinking Multnomah Falls."),
                you("I'm in. I'll bring the good trail mix."),
                photo(false, 0xb7d39a, 0x5e8a4f, "Trailhead"),
                you("My legs are filing a complaint."),
            ),
        ),
        Month(
            63,
            4,
            0xc6a274,
            listOf(
                you("Signed up for the wheel class at Fern & Ember Pottery."),
                riley("Wait, I want in"),
                photo(true, 0xe3c9a4, 0xa8754d, "Bowl #1 (it is a plate)"),
                riley("It's a beautiful plate."),
            ),
        ),
        Month(
            120,
            8,
            0x7fb0bf,
            listOf(
                riley("Coast road trip, Memorial Day. Cannon Beach?"),
                you("Yes. I'll make the playlist."),
                photo(true, 0xbfdde6, 0x5d93a6, "Haystack Rock"),
                riley("Best drive ever. Again next year."),
            ),
        ),
        Month(
            186,
            14,
            0x3f97b0,
            listOf(
                riley("Tahoe cabin is booked!! June 20 to 24"),
                you("I've never packed this fast"),
                photo(false, 0xa9d6e2, 0x2f7f97, "Emerald Bay"),
                you("The water is SO cold"),
                riley("You said that 40 times."),
            ),
        ),
        Month(
            142,
            9,
            0xc2705c,
            listOf(
                you("Fireworks from the roof again?"),
                riley("Obviously. I'm bringing sparklers."),
                photo(false, 0x3b2c4f, 0xc96f5a, "Fourth of July"),
                you("Best Fourth yet."),
            ),
        ),
        Month(
            88,
            4,
            0xd3ab66,
            listOf(
                riley("Moving day is Saturday. I can pay you in pizza."),
                you("Deal. Large pepperoni."),
                you("How do you own 14 boxes of books"),
                riley("Character."),
            ),
        ),
        Month(
            52,
            2,
            0xa7a06a,
            listOf(
                you("Ducks game Saturday?"),
                riley("Only if you explain the rules again"),
                riley("Still don't get it, but the nachos were great"),
            ),
        ),
        Month(
            97,
            7,
            0xd4823a,
            listOf(
                riley("Pumpkin patch at Hollow Creek Farm this weekend!"),
                photo(true, 0xf0c07a, 0xd0782f, "Hollow Creek Farm"),
                you("That one is bigger than your car"),
                riley("We're carving it anyway."),
            ),
        ),
        Month(
            70,
            3,
            0xad7a52,
            listOf(
                you("Friendsgiving at mine. You're on pie duty."),
                riley("Pecan or pumpkin?"),
                you("Yes."),
                riley("Bold answer."),
            ),
        ),
        Month(
            131,
            10,
            0xb65a4e,
            listOf(
                riley("Ugly sweater party at Juniper Hall on the 19th"),
                photo(true, 0xc4544e, 0x4f7a4f, "The sweaters"),
                you("Mine lights up. Be afraid."),
                riley("Merry Christmas, friend."),
            ),
        ),
        Month(
            40,
            3,
            0x9fbcd6,
            listOf(
                you("Ski trip to Mt. Hood?"),
                photo(false, 0xe7eef5, 0x8fb0cc, "Timberline"),
                riley("I fell eleven times."),
                you("I counted twelve."),
            ),
        ),
        Month(
            22,
            0,
            0xb8a6b8,
            listOf(
                riley("Valentine's plans?"),
                you("Me, takeout and a documentary about bees."),
                riley("Living the dream."),
            ),
        ),
        Month(
            75,
            2,
            0x8aa5b8,
            listOf(
                riley("I GOT THE JOB"),
                riley("Copperline Bikes, starting the 16th"),
                you("RILEY!!! Celebrating tonight, my treat"),
                riley("You're the best."),
            ),
        ),
        Month(
            58,
            2,
            0x9fb586,
            listOf(
                you("How's week three at Copperline?"),
                riley("I fixed a tandem today. Two people, one bike."),
                you("Romantic and stressful."),
            ),
        ),
        Month(
            104,
            7,
            0x84b3c0,
            listOf(
                riley("Coast trip, round two?"),
                you("Same playlist, same rock."),
                photo(true, 0xc9e2e8, 0x6a9fb0, "Haystack Rock, again"),
                riley("Tradition."),
            ),
        ),
        Month(
            205,
            16,
            0x5f9466,
            listOf(
                you("Yosemite permits came through!!"),
                riley("No way. Half Dome??"),
                photo(false, 0xa3c49a, 0x4f7a5a, "Half Dome"),
                you("My knees will never forgive us."),
                riley("Worth it."),
            ),
        ),
        Month(
            160,
            11,
            0xc0745f,
            listOf(
                riley("Roof again for the Fourth?"),
                you("Roof forever."),
                photo(true, 0x2c2a45, 0xd07a5e, "Fourth, year two"),
            ),
        ),
        Month(
            66,
            3,
            0xc9a768,
            listOf(you("Heat wave. I'm living in the river now."), riley("Bring me with you")),
        ),
        Month(
            49,
            1,
            0xa59c70,
            listOf(
                riley("Want to do the pottery class again?"),
                you("Only if I can finally make a bowl."),
            ),
        ),
        Month(
            112,
            8,
            0xcf8240,
            listOf(
                you("Hollow Creek Farm, round two?"),
                photo(false, 0xf2c27c, 0xc86e2c, "Hollow Creek Farm"),
                riley("Gerald has a cousin"),
                you("We're naming him Gerald Jr."),
            ),
        ),
        Month(
            83,
            3,
            0xa8784f,
            listOf(
                riley("Friendsgiving at mine this year!"),
                you("I'm on pie duty. Pecan AND pumpkin."),
            ),
        ),
        Month(
            31,
            1,
            0xb36153,
            listOf(
                you("Ugly sweater party again on the 18th?"),
                riley("Already ordered a new one"),
                you("This weekend, Little Bear Diner?"),
                riley("Cinnamon roll. Obviously."),
            ),
        ),
    )

internal object TreeRingConversation {
    const val Contact = "Riley Brooks"
    const val FirstName = "Riley"
    const val Initial = "R"

    val months: List<MonthRing> = Months.mapIndexed { i, m ->
        MonthRing(2025 + i / 12, i % 12 + 1, m.count, m.photos, treeRingRgb(m.tint))
    }

    val messages: List<ChatMessage> = buildList {
        Months.forEachIndexed { i, m ->
            m.said.forEach { s ->
                add(ChatMessage(size, 2025 + i / 12, i % 12 + 1, s.me, s.text, s.photo))
            }
        }
    }
}
