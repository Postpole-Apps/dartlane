package com.postpole.dartlane.data

import com.postpole.dartlane.engine.Board
import com.postpole.dartlane.engine.LevelGenerator
import com.postpole.dartlane.engine.Track

/** Where boards come from; tests and the game screen can inject fixed boards. */
interface LevelSource {
    fun load(n: Int, track: Track = Track.MAIN): Board
}

class GeneratedLevelSource(private val generator: LevelGenerator = LevelGenerator()) : LevelSource {
    override fun load(n: Int, track: Track): Board = generator.generate(n, track)
}
