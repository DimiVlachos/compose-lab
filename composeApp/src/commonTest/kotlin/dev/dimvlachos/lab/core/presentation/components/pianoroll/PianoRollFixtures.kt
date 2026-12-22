package dev.dimvlachos.lab.core.presentation.components.pianoroll

// The demo's article, copied: core tests must not reach into the demo's package, and the measured
// voice below was timed on these words.
internal object TestArticle {
    const val Kicker = "Long read"
    val Title = listOf("The Piano That", "Kept Playing")
    const val Byline = "June Hadley  ·  Winter issue"
    val Paragraphs =
        listOf(
            "When the Orpheum Cafe in Duluth closed for the winter, nobody thought to switch off " +
                "the piano. It stood by the window and played to the empty chairs, one waltz " +
                "after another, until the roll ran out.",
            "Walt Brennan found it in the spring. He is a retired bus mechanic, and he had never " +
                "played a note. But he knew what worn bellows sound like, and he could hear that " +
                "this one was only short of breath.",
            "He took it home in a borrowed truck. For eleven months he patched cloth, cleaned " +
                "brass and learned to read the paper rolls by eye. Long holes are long notes, he " +
                "will tell you. High notes live on the right. Once you see it, a roll is just a " +
                "song written down by somebody with a very small hammer.",
            "On the first night of snow he carried in the last roll, pumped the pedals and sat " +
                "back. The same waltz came out, a little slower than before. His neighbors stood " +
                "in the yard to listen. Did anyone dance? Walt smiles. Everyone did, he says. " +
                "Even the dog.",
        )
}

// Letter widths in ems, close enough to a serif to break lines and crowd words as the real face
// does.
private fun ems(text: String): Float =
    text.fold(0f) { sum, c ->
        sum +
            when {
                c == ' ' -> .25f
                c in "ijl.,'!:;" -> .28f
                c in "ftr" -> .35f
                c in "mw" -> .76f
                c in "MW" -> .9f
                c.isUpperCase() -> .65f
                else -> .48f
            }
    }

internal fun testLayout(
    stage: RollStage,
    score: RollScore = RollScore.estimated(TestArticle.Paragraphs),
): RollLayout = rollLayout(score, stage, { ems(it) * stage.fontSize }, { ems(it) * 16f })

// The article as the macOS compact en-US voice timed it: each word's start and end, in seconds.
private const val MeasuredWordTimes =
    """
0.000 0.210  0.210 0.349  0.349 0.808  0.808 1.257  1.257 1.387  1.387 1.694
1.726 2.110  2.110 2.250  2.250 2.360  2.360 3.028  3.028 3.427  3.427 3.707
3.707 3.806  3.806 4.146  4.146 4.345  4.345 4.445  4.445 5.033  5.453 5.603
5.603 5.882  5.882 6.052  6.052 6.162  6.162 6.551  6.551 6.681  6.681 6.960
6.960 7.070  7.070 7.249  7.249 7.569  7.569 8.277  8.277 8.546  8.546 8.856
8.856 9.235  9.235 9.933  9.933 10.223  10.223 10.352  10.352 10.602  10.602 10.841
10.841 11.150  11.920 12.198  12.229 12.588  12.588 12.928  12.928 13.027  13.027 13.147
13.147 13.227  13.227 13.703  14.123 14.303  14.303 14.443  14.443 14.512  14.512 15.031
15.031 15.281  15.281 16.104  16.104 16.214  16.214 16.353  16.353 16.533  16.533 16.822
16.822 17.112  17.112 17.161  17.161 17.498  17.918 18.078  18.078 18.158  18.158 18.357
18.357 18.557  18.557 18.826  18.826 19.216  19.216 19.515  19.515 20.104  20.104 20.213
20.213 20.343  20.343 20.532  20.533 20.742  20.742 20.952  20.952 21.161  21.161 21.361
21.361 21.530  21.530 21.835  21.835 22.114  22.114 22.202  22.244 22.636  23.406 23.566
23.566 23.845  23.845 23.945  23.945 24.175  24.175 24.294  24.294 24.364  24.364 24.773
24.773 25.205  25.625 25.855  25.855 26.224  26.224 26.533  26.533 26.653  26.653 27.032
27.062 27.498  27.745 28.089  28.095 28.444  28.444 28.573  28.573 28.833  28.833 28.953
28.953 29.172  29.172 29.252  29.252 29.656  29.656 29.973  29.985 30.185  30.185 30.498
30.918 31.198  31.198 31.527  31.527 31.647  31.647 31.896  31.896 32.578  32.580 32.709
32.709 32.849  32.849 33.108  33.108 33.380  33.800 34.049  34.049 34.359  34.359 34.548
34.548 34.708  34.708 34.808  34.808 35.140  35.560 35.910  35.910 36.019  36.019 36.249
36.249 36.663  36.663 36.753  36.753 36.992  36.992 37.101  37.122 37.431  37.431 37.481
37.481 37.790  37.790 38.080  38.080 38.379  38.379 38.539  38.539 39.008  39.008 39.197
39.197 39.257  39.257 39.576  39.576 39.945  39.945 40.359  41.129 41.309  41.309 41.389
41.389 41.738  41.738 41.997  41.997 42.097  42.097 42.406  42.406 42.536  42.536 42.955
42.955 43.085  43.085 43.160  43.160 43.489  43.489 44.048  44.048 44.357  44.357 44.437
44.437 44.866  44.866 44.985  44.985 45.253  45.285 45.647  46.067 46.187  46.187 46.536
46.536 46.819  46.845 47.125  47.125 47.654  47.654 47.723  47.723 48.003  48.003 48.392
48.392 48.571  48.571 49.022  49.442 49.661  49.661 50.060  50.060 50.290  50.290 50.410
50.410 50.480  50.480 50.779  50.779 50.909  50.909 51.351  51.771 51.940  51.940 52.319
52.319 52.810  53.230 53.560  53.560 54.207  54.627 55.096  55.096 55.643  55.644 55.774
55.774 56.216  56.636 56.936  56.936 57.015  57.015 57.364
    """

internal fun measuredVoiceScore(): RollScore {
    val estimated = RollScore.estimated(TestArticle.Paragraphs)
    val times = MeasuredWordTimes.trim().split(Regex("\\s+")).map { it.toFloat() }.chunked(2)
    require(times.size == estimated.words.size)
    val words =
        estimated.words.zip(times) { word, (start, end) -> word.copy(start = start, end = end) }
    return RollScore(words, estimated.sentences, words.last().end + .6f, RollSource.Voice)
}
