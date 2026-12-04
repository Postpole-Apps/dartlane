package com.postpole.dartlane.engine

const val CHAPTER_SIZE = 50
const val MAX_LEVEL = 9_999

object LevelCatalog {
    const val chapterCount = 200

    fun chapterOf(n: Int): Int {
        require(n in 1..MAX_LEVEL) { "level out of range: $n" }
        return (n - 1) / CHAPTER_SIZE + 1
    }

    fun levelsIn(chapter: Int): IntRange {
        require(chapter in 1..chapterCount) { "chapter out of range: $chapter" }
        val first = (chapter - 1) * CHAPTER_SIZE + 1
        return first..minOf(MAX_LEVEL, first + CHAPTER_SIZE - 1)
    }
}
