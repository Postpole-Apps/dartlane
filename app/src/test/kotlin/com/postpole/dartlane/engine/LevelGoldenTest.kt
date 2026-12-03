package com.postpole.dartlane.engine

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Freezes levels 1..200 of generator version 1.
 *
 * Changing this hash changes boards that players have already seen; it needs
 * `GENERATOR_VERSION + 1` and the owner's OK.
 */
class LevelGoldenTest {
    private val GOLDEN_V1 = "7d0df9546ec6f6cd92a9364d3ab933e9d9d6ff8230e4487752ef4dbc4bdd0276"

    @Test fun firstTwoHundredLevelsAreFrozen() {
        val generator = LevelGenerator()
        val text = (1..200).joinToString("\n") { BoardCode.encode(generator.generate(it)) }
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertEquals(GOLDEN_V1, hash)
    }
}
