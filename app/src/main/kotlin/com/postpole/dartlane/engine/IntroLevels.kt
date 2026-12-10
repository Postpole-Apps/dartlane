package com.postpole.dartlane.engine

/** The three hand-made levels that teach the rules. */
object IntroLevels {
    const val COUNT = 3

    private val codes = listOf(
        "v1;4x4;1,2,1,R,2",
        "v1;4x4;1,1,2,R,2|2,2,3,D,2",
        "v1;4x4;1,1,0,R,2|2,3,1,D,2|3,2,3,L,2|4,1,2,U,1",
    )

    fun code(level: Int): String {
        require(level in 1..COUNT) { "not an intro level: $level" }
        return codes[level - 1]
    }

    fun board(level: Int): Board =
        (BoardCode.decode(code(level)) as DecodeResult.Ok).board
}
