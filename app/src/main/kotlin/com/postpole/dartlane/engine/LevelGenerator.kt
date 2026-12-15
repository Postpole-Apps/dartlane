package com.postpole.dartlane.engine

import kotlin.math.ceil

/** Bump when generation changes; boards players have already seen must not change silently. */
const val GENERATOR_VERSION = 1

private const val ATTEMPTS = 200
private const val MAX_REJECTIONS = 400
private const val EXPERT_SEED_OFFSET = 500_000_000L

/**
 * Builds levels backwards: every dart is placed with a lane free of all earlier darts, so
 * removing darts in reverse placement order always works. Pure and seeded: same `n`, same board.
 */
class LevelGenerator {
    fun generate(n: Int, track: Track = Track.MAIN): Board {
        require(n in 1..MAX_LEVEL) { "level out of range: $n" }
        if (track == Track.MAIN && n <= IntroLevels.COUNT) return IntroLevels.board(n)
        val expert = track == Track.EXPERT
        val spec = if (expert) LevelSpec.expert(n) else LevelSpec.forLevel(n)
        val seedBase = n.toLong() * 1_000_003L + if (expert) EXPERT_SEED_OFFSET else 0L
        var best: Board? = null
        var bestDepth = -1
        for (attempt in 0 until ATTEMPTS) {
            val board = candidate(spec, SplitMix64(seedBase + attempt))
            val depth = Solver.solve(board).depth
            if (depth >= spec.minDepth) return checked(board)
            if (depth > bestDepth) {
                best = board
                bestDepth = depth
            }
        }
        return checked(best!!)
    }

    private fun checked(board: Board): Board {
        require(LevelValidator.validate(board).isEmpty()) { "generated an invalid board" }
        return board
    }

    private fun candidate(spec: LevelSpec, rng: SplitMix64): Board {
        val w = spec.width
        val h = spec.height
        val occupied = Array(h) { BooleanArray(w) }
        val placed = ArrayList<Dart>()
        val target = ceil(spec.fill * w * h).toInt()
        var covered = 0
        var rejections = 0
        while (covered < target && rejections < MAX_REJECTIONS) {
            val x = rng.nextInt(w)
            val y = rng.nextInt(h)
            val dir = Dir.entries[rng.nextInt(4)]
            val roll = rng.nextInt(100)
            val length = if (roll < 15) 1 else if (roll < 65) 2 else 3
            val dart = Dart(0, Cell(x, y), dir, length)
            if (fits(dart, w, h, occupied)) {
                for (c in dart.cells) occupied[c.y][c.x] = true
                placed.add(dart)
                covered += length
                rejections = 0
            } else {
                rejections++
            }
        }
        val numbered = placed
            .sortedWith(compareBy({ it.head.y }, { it.head.x }))
            .mapIndexed { i, d -> d.copy(id = i + 1) }
        return Board(w, h, numbered)
    }

    private fun fits(dart: Dart, w: Int, h: Int, occupied: Array<BooleanArray>): Boolean {
        for (c in dart.cells) {
            if (c.x !in 0 until w || c.y !in 0 until h || occupied[c.y][c.x]) return false
        }
        var x = dart.head.x + dart.dir.dx
        var y = dart.head.y + dart.dir.dy
        while (x in 0 until w && y in 0 until h) {
            if (occupied[y][x]) return false
            x += dart.dir.dx
            y += dart.dir.dy
        }
        return true
    }
}
