package com.postpole.dartlane.data

import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.LevelGenerator

/** Where boards come from; tests and the game screen can inject fixed boards. */
interface LevelSource {
    fun load(n: Int): Board
}

class GeneratedLevelSource(private val generator: LevelGenerator = LevelGenerator()) : LevelSource {
    override fun load(n: Int): Board = generator.generate(n)
}
