package com.postpole.dartlane.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class BoardCodeTest {
    @Test
    fun fixturesRoundTrip() {
        assertEquals(CHAIN, BoardCode.encode(board(CHAIN)))
        assertEquals(DEADLOCK, BoardCode.encode(board(DEADLOCK)))
    }

    @Test
    fun encodeSortsById() {
        val b = Board(
            4,
            4,
            listOf(Dart(2, Cell(3, 1), Dir.DOWN, 2), Dart(1, Cell(1, 0), Dir.RIGHT, 2)),
        )
        assertEquals("v1;4x4;1,1,0,R,2|2,3,1,D,2", BoardCode.encode(b))
    }

    @Test
    fun trimsWhitespace() {
        assertEquals(board(CHAIN), board("  $CHAIN\n"))
    }

    private fun error(text: String) = (BoardCode.decode(text) as DecodeResult.Error).reason

    @Test
    fun eachDecodeError() {
        assertEquals(DecodeError.BAD_VERSION, error("v2;4x4;1,0,0,R,1"))
        assertEquals(DecodeError.BAD_SIZE, error("v1;4by4;1,0,0,R,1"))
        assertEquals(DecodeError.BAD_DART, error("v1;4x4;1,0,0,X,1"))
        assertEquals(DecodeError.EMPTY, error(""))
        assertEquals(DecodeError.EMPTY, error("   "))
    }

    @Test
    fun decodeNeverThrowsOnRandomStrings() {
        val rng = SplitMix64(7)
        val alphabet = "v1;x|,UDLRX0123456789 -"
        repeat(1000) {
            val text = String(CharArray(rng.nextInt(40)) { alphabet[rng.nextInt(alphabet.length)] })
            BoardCode.decode(text)
        }
        // Also mutate a valid code so deeper parsing paths are exercised.
        repeat(1000) {
            val chars = CHAIN.toCharArray()
            chars[rng.nextInt(chars.size)] = alphabet[rng.nextInt(alphabet.length)]
            BoardCode.decode(String(chars))
        }
    }
}
