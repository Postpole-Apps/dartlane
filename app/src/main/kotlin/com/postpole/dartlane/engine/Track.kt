package com.postpole.dartlane.engine

/** The two endless level tracks. MAIN is free; EXPERT (harder boards) is part of Pro. */
enum class Track(val code: String) {
    MAIN("main"),
    EXPERT("expert"),
    ;

    companion object {
        /** The track for a route/argument [code]; unknown or missing values mean MAIN. */
        fun fromCode(code: String?): Track = entries.firstOrNull { it.code == code } ?: MAIN
    }
}
